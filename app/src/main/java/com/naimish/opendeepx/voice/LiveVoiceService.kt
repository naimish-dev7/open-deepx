package com.naimish.opendeepx.voice

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.accessibility.ActionDispatcher
import com.naimish.opendeepx.accessibility.OpenDeepXAccessibilityService
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.PersonaStyle
import com.naimish.opendeepx.model.VoiceHudState
import com.naimish.opendeepx.ui.MainActivity
import com.naimish.opendeepx.ui.audio.JarvisSfx
import com.naimish.opendeepx.ui.visual.AgentVisualHub
import com.naimish.opendeepx.ui.visual.AgentVisualMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Full-duplex Gemini Live WebSocket foreground service (pure Kotlin):
 * - Real AudioTrack PCM playback (parses sample rate dynamically from MIME type, default 24000 Hz mono 16-bit)
 * - Real AudioRecord 16000 Hz mono 16-bit mic capture w/ AcousticEchoCanceler & NoiseSuppressor
 * - Real-time chunk RMS drives AgentVisualHub.speechLevel & micLevel (syncs 3D Figure & Fireball)
 * - Barge-in support on serverContent.interrupted == true or strong local speech
 * - Handles both text and binary WebSocket JSON frames + full close code/error diagnostics
 * - Exponential backoff on transient HTTP/WS failures
 */
class LiveVoiceService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var hud: FloatingHudManager
    private val wsClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var socket: WebSocket? = null
    @Volatile
    private var setupReady = false
    @Volatile
    private var isPlayingPcm = false
    @Volatile
    private var pendingGreetingPrompt: String? = null
    @Volatile
    private var audioTrackRate = 24000

    private var audioTrack: AudioTrack? = null
    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var micJob: Job? = null
    private var snapshotJob: Job? = null
    private var reconnectAttempt = 0
    private var pcmChunksRx = 0
    private var micChunksTx = 0

    override fun onCreate() {
        super.onCreate()
        hud = FloatingHudManager(this)
        startForeground(NOTIF_ID, buildNotification("Jarvis Live initializing"))
        hud.show { stopSelf() }

        scope.launch {
            AgentStateHub.hudState.collect { st ->
                hud.update(st, AgentStateHub.hudNote.value)
            }
        }
        scope.launch {
            AgentStateHub.hudNote.collect { note ->
                hud.update(AgentStateHub.hudState.value, note)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                JarvisSfx.play(JarvisSfx.Effect.STANDBY_DOWN)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_NOTIFY -> {
                val msg = intent.getStringExtra(EXTRA_MESSAGE) ?: "Update"
                AgentStateHub.setHud(VoiceHudState.SPEAKING, msg)
                hud.show { stopSelf() }
                return START_STICKY
            }
            ACTION_TEST_GREETING -> {
                val prefs = OpenDeepXApp.instance.prefs
                pendingGreetingPrompt = "Say exactly one calm sentence greeting me as ${prefs.honorific} using your configured persona. Speak now."
                AgentStateHub.setStopKillSwitch(false)
                if (setupReady && socket != null) {
                    sendTextTurn(pendingGreetingPrompt!!)
                    pendingGreetingPrompt = null
                } else {
                    connectWebSocket()
                }
                return START_STICKY
            }
            ACTION_SEND_TEXT -> {
                val msg = intent.getStringExtra(EXTRA_MESSAGE).orEmpty()
                if (msg.isNotBlank()) {
                    if (setupReady && socket != null) {
                        sendTextTurn(msg)
                    } else {
                        pendingGreetingPrompt = msg
                        connectWebSocket()
                    }
                }
                return START_STICKY
            }
        }
        AgentStateHub.setStopKillSwitch(false)
        connectWebSocket()
        startThrottledScreenSnapshots()
        return START_STICKY
    }

    private fun normalizeModelId(raw: String): String {
        val cleaned = raw.trim().replace(Regex("^(models/)+"), "")
        return "models/$cleaned"
    }

    private fun connectWebSocket() {
        val prefs = OpenDeepXApp.instance.prefs
        val key = prefs.geminiApiKey
        if (key.isBlank()) {
            setDiag("ERROR", "Missing Gemini API key", "Add your Gemini API key in Settings -> AI Providers before starting Live Voice.")
            AgentStateHub.setHud(VoiceHudState.ERROR, "Missing Gemini key")
            AgentVisualHub.setMode(AgentVisualMode.ERROR, "missing_key")
            JarvisSfx.play(JarvisSfx.Effect.ALERT_SOFT)
            return
        }
        val base = prefs.liveEndpointUrl.ifBlank {
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent"
        }
        val url = if (base.contains("?")) "$base&key=$key" else "$base?key=$key"
        val normalizedModel = normalizeModelId(prefs.liveModelId)

        pcmChunksRx = 0
        micChunksTx = 0
        setupReady = false
        AgentStateHub.setLiveConnected(false)
        AgentStateHub.updateLiveDiag {
            it.copy(
                wsState = "CONNECTING",
                detail = "Opening WebSocket...",
                lastCloseCode = null,
                lastErrorFull = "",
                pcmChunksRx = 0,
                micChunksTx = 0,
                activeVoice = prefs.voiceName,
                activeModel = normalizedModel,
                lastCaption = "",
                lastUserTranscript = "",
                toolCallsExecuted = 0,
                lastToolName = "",
                sessionStartedAtMs = System.currentTimeMillis()
            )
        }
        AgentStateHub.setHud(VoiceHudState.LISTENING, "Connecting...")
        AgentVisualHub.setMode(AgentVisualMode.LISTENING, "ws_connect")

        val req = Request.Builder().url(url).build()
        socket?.cancel()
        socket = wsClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                setDiag("SETUP_SENT", "Connected (HTTP ${response.code}), sending setup...", "")
                sendSetupFrame(webSocket, normalizedModel)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncomingJson(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                // Gemini Live often sends JSON payloads inside binary WebSocket frames!
                handleIncomingJson(bytes.utf8())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                setupReady = false
                AgentStateHub.setLiveConnected(false)
                val full = "WS closing code=$code reason=${reason.ifBlank { "(empty)" }}"
                AgentStateHub.updateLiveDiag {
                    it.copy(wsState = "CLOSED($code)", detail = full, lastCloseCode = code, lastErrorFull = full)
                }
                AgentStateHub.setHud(VoiceHudState.ERROR, "Closed ($code)")
                stopMicCapture()
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                setupReady = false
                AgentStateHub.setLiveConnected(false)
                stopMicCapture()
                val full = "WS closed code=$code reason=${reason.ifBlank { "(none)" }}"
                AgentStateHub.updateLiveDiag {
                    it.copy(
                        wsState = "CLOSED($code)",
                        detail = if (code == 1000) "Session ended cleanly" else full,
                        lastCloseCode = code,
                        lastErrorFull = if (code == 1000) it.lastErrorFull else full
                    )
                }
                if (!AgentStateHub.stopKillSwitch.value) {
                    AgentStateHub.setHud(VoiceHudState.IDLE, if (code == 1000) "Standing by" else "Closed ($code)")
                    AgentVisualHub.setMode(if (code == 1000) AgentVisualMode.IDLE else AgentVisualMode.ERROR)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                setupReady = false
                AgentStateHub.setLiveConnected(false)
                stopMicCapture()
                val code = response?.code
                val msg = response?.message.orEmpty()
                val body = runCatching { response?.body?.string().orEmpty() }.getOrDefault("")
                val full = buildString {
                    if (code != null) append("HTTP $code $msg\n")
                    append(t.message ?: t.javaClass.simpleName)
                    if (body.isNotBlank()) append("\n$body")
                }
                setDiag("ERROR", "Failure: ${code ?: t.javaClass.simpleName}", full)
                AgentStateHub.setHud(VoiceHudState.ERROR, if (code != null) "HTTP $code" else "WS error")
                AgentVisualHub.setMode(AgentVisualMode.ERROR, "ws_error")
                JarvisSfx.play(JarvisSfx.Effect.ALERT_SOFT)
                if (code != 401 && code != 403 && code != 404) {
                    scheduleReconnect()
                }
            }
        })
    }

    private fun sendSetupFrame(ws: WebSocket, normalizedModel: String) {
        val prefs = OpenDeepXApp.instance.prefs
        val telemetry = DeviceTelemetry.compactLine(this)
        val personaRule = when (prefs.personaStyle) {
            PersonaStyle.CINEMATIC_CONCISE -> "Calm, composed, subtly dry-witted butler-engineer voice. Address the user as ${prefs.honorific}. Reply in 1-2 short spoken sentences unless asked for detail. Never speak markdown, bullet lists, or asterisks. Acknowledge actions crisply."
            PersonaStyle.BALANCED_HINGLISH -> "Natural Hindi/Hinglish/English switching while staying concise and sharp. Address the user as ${prefs.honorific}. No markdown in spoken output."
            PersonaStyle.DIRECT_MINIMAL -> "Ultra-short factual execution confirmations only. Address the user as ${prefs.honorific}."
        }
        val setup = JSONObject().put(
            "setup",
            JSONObject().apply {
                put("model", normalizedModel)
                put(
                    "generationConfig",
                    JSONObject().apply {
                        // Audio-only modality avoids rejections on native-audio Live endpoints
                        put("responseModalities", JSONArray().put("AUDIO"))
                        put(
                            "speechConfig",
                            JSONObject().put(
                                "voiceConfig",
                                JSONObject().put(
                                    "prebuiltVoiceConfig",
                                    JSONObject().put("voiceName", prefs.voiceName)
                                )
                            )
                        )
                    }
                )
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put(
                                "text",
                                "You are ${prefs.assistantName}, inside OpenDeepX on Android. $personaRule Language: ${prefs.languageProfile}. Pace: ${"%.1f".format(prefs.voiceSpeed)}x. Live telemetry: $telemetry. When asked to perform a phone action, invoke the declared tool immediately and give a brief spoken confirmation."
                            )
                        )
                    )
                )
                if (prefs.liveToolCallingEnabled) {
                    put("tools", JSONArray().put(JSONObject().put("functionDeclarations", buildLiveToolDeclarations())))
                }
            }
        )
        ws.send(setup.toString())
    }

    private fun buildLiveToolDeclarations(): JSONArray {
        fun decl(name: String, desc: String, props: Map<String, Pair<String, String>> = emptyMap(), required: List<String> = emptyList()): JSONObject {
            val schema = JSONObject().put("type", "OBJECT")
            if (props.isNotEmpty()) {
                val p = JSONObject()
                props.forEach { (k, pair) ->
                    p.put(k, JSONObject().put("type", pair.first).put("description", pair.second))
                }
                schema.put("properties", p)
            }
            if (required.isNotEmpty()) schema.put("required", JSONArray(required))
            return JSONObject().put("name", name).put("description", desc).put("parameters", schema)
        }
        return JSONArray().apply {
            put(decl("screen_read", "Read compact indexed UI nodes on the active Android screen."))
            put(decl("screen_tap", "Tap screen coordinates or indexed node id.", mapOf(
                "x" to ("NUMBER" to "X pixel coordinate"),
                "y" to ("NUMBER" to "Y pixel coordinate"),
                "id" to ("INTEGER" to "Indexed node id from screen_read")
            )))
            put(decl("screen_scroll", "Scroll the current screen.", mapOf(
                "direction" to ("STRING" to "up, down, left, or right")
            ), listOf("direction")))
            put(decl("screen_type", "Type text into focused non-password field.", mapOf(
                "text" to ("STRING" to "Text to type"),
                "submit" to ("BOOLEAN" to "Press IME enter after typing")
            ), listOf("text")))
            put(decl("nav_action", "Global Android navigation action.", mapOf(
                "action" to ("STRING" to "back, home, recents, notifications, or quick_settings")
            ), listOf("action")))
            put(decl("open_app", "Launch an Android app by visible name or package (blocks banking apps).", mapOf(
                "package_name" to ("STRING" to "App label or package name")
            ), listOf("package_name")))
            put(decl("set_volume", "Set media volume percentage (0-100).", mapOf(
                "percent" to ("INTEGER" to "Volume percent 0 to 100")
            ), listOf("percent")))
            put(decl("device_status", "Read live time, battery, charging, network, and MCP state."))
            put(decl("pause_banking", "Engage Banking Safety Pause to halt automation."))
        }
    }

    private fun handleLiveToolCalls(toolCallObj: JSONObject) {
        val calls = toolCallObj.optJSONArray("functionCalls") ?: return
        scope.launch(Dispatchers.IO) {
            val responses = JSONArray()
            for (i in 0 until calls.length()) {
                val c = calls.optJSONObject(i) ?: continue
                val id = c.optString("id", "call_$i")
                val name = c.optString("name", "")
                val args = c.optJSONObject("args") ?: JSONObject()

                AgentVisualHub.setMode(AgentVisualMode.ACTING, name)
                AgentStateHub.updateLiveDiag {
                    it.copy(
                        lastToolName = name,
                        toolCallsExecuted = it.toolCallsExecuted + 1,
                        detail = "Executed live tool: $name"
                    )
                }

                val resultText = when (name) {
                    "screen_read" -> {
                        val snap = OpenDeepXAccessibilityService.instance?.captureCompactSnapshot()
                        if (snap == null) "Accessibility service is off." else "pkg=${snap.packageName}\n${snap.compactText.take(1800)}"
                    }
                    "device_status" -> DeviceTelemetry.compactLine(this@LiveVoiceService)
                    "pause_banking" -> {
                        AgentStateHub.setPausedForBanking(true)
                        "Banking pause engaged."
                    }
                    "set_volume" -> {
                        val pct = args.optInt("percent", 50).coerceIn(0, 100)
                        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, ((pct / 100f) * max).roundToInt().coerceIn(0, max), 0)
                        "Media volume set to $pct%."
                    }
                    "screen_tap" -> {
                        val act = if (args.has("id") && args.optInt("id", -1) > 0) "tap_node" else "screen_tap"
                        ActionDispatcher.executeAction(this@LiveVoiceService, act, args).message
                    }
                    else -> ActionDispatcher.executeAction(this@LiveVoiceService, name, args).message
                }

                responses.put(
                    JSONObject()
                        .put("id", id)
                        .put("name", name)
                        .put("response", JSONObject().put("result", resultText))
                )
            }
            socket?.send(JSONObject().put("toolResponse", JSONObject().put("functionResponses", responses)).toString())
            if (setupReady && !AgentStateHub.stopKillSwitch.value) {
                AgentVisualHub.setMode(AgentVisualMode.LISTENING, "tool_done")
            }
        }
    }

    private fun handleIncomingJson(raw: String) {
        val obj = runCatching { JSONObject(raw) }.getOrNull()
        if (obj == null) {
            setDiag("ERROR", "Non-JSON frame received", raw)
            return
        }

        if (obj.has("error")) {
            val errTxt = obj.opt("error")?.toString().orEmpty()
            setDiag("ERROR", "Server rejected frame", errTxt)
            AgentStateHub.setHud(VoiceHudState.ERROR, "Server error")
            AgentVisualHub.setMode(AgentVisualMode.ERROR, "server_err")
            JarvisSfx.play(JarvisSfx.Effect.ALERT_SOFT)
            return
        }

        if (obj.has("setupComplete")) {
            setupReady = true
            AgentStateHub.setLiveConnected(true)
            setDiag("READY", "Setup complete — mic & speaker active", "")
            AgentStateHub.setHud(VoiceHudState.LISTENING, "${OpenDeepXApp.instance.prefs.assistantName} · Listening")
            AgentVisualHub.setMode(AgentVisualMode.LISTENING, "live_ready")
            JarvisSfx.play(JarvisSfx.Effect.LISTEN_TICK)
            startMicCapture()
            pendingGreetingPrompt?.let { prompt ->
                pendingGreetingPrompt = null
                sendTextTurn(prompt)
            }
            return
        }

        if (obj.has("toolCall")) {
            val tc = obj.optJSONObject("toolCall")
            if (tc != null) handleLiveToolCalls(tc)
            return
        }

        val serverContent = obj.optJSONObject("serverContent") ?: return

        serverContent.optJSONObject("inputTranscription")?.optString("text", "")?.takeIf { it.isNotBlank() }?.let { tx ->
            AgentStateHub.updateLiveDiag { it.copy(lastUserTranscript = tx.take(180)) }
        }
        serverContent.optJSONObject("outputTranscription")?.optString("text", "")?.takeIf { it.isNotBlank() }?.let { tx ->
            AgentStateHub.updateLiveDiag { it.copy(lastCaption = tx.take(180)) }
        }

        if (serverContent.optBoolean("interrupted", false)) {
            flushPlaybackForBargeIn()
            return
        }

        val modelTurn = serverContent.optJSONObject("modelTurn")
        val parts = modelTurn?.optJSONArray("parts")
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val text = part.optString("text", "")
                if (text.isNotBlank()) {
                    AgentStateHub.updateLiveDiag { it.copy(lastCaption = text.take(180)) }
                }
                val inline = part.optJSONObject("inlineData") ?: continue
                val mime = inline.optString("mimeType", "audio/pcm;rate=24000")
                val dataB64 = inline.optString("data", "")
                if (dataB64.isNotEmpty() && mime.contains("pcm", ignoreCase = true)) {
                    val parsedRate = parseSampleRate(mime)
                    playPcmChunk(dataB64, parsedRate)
                }
            }
        }

        if (serverContent.optBoolean("turnComplete", false)) {
            isPlayingPcm = false
            AgentVisualHub.setSpeechLevel(0f)
            AgentStateHub.updateLiveDiag { it.copy(lastCaption = "") }
            if (setupReady && !AgentStateHub.stopKillSwitch.value) {
                AgentStateHub.setHud(VoiceHudState.LISTENING, "${OpenDeepXApp.instance.prefs.assistantName} · Listening")
                AgentVisualHub.setMode(AgentVisualMode.LISTENING, "turn_done")
            }
        }
    }

    private fun parseSampleRate(mime: String): Int {
        val m = Regex("rate=(\\d+)").find(mime)
        return m?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(8000, 48000) ?: 24000
    }

    private fun ensureAudioTrack(sampleRate: Int): AudioTrack? {
        if (audioTrack != null && audioTrackRate == sampleRate) return audioTrack
        runCatching { audioTrack?.stop(); audioTrack?.release() }
        audioTrackRate = sampleRate
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        return runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also { it.play() }
        }.getOrNull().also { audioTrack = it }
    }

    private fun playPcmChunk(base64Data: String, sampleRate: Int) {
        scope.launch(Dispatchers.IO) {
            val bytes = runCatching { Base64.getDecoder().decode(base64Data) }.getOrNull() ?: return@launch
            val track = ensureAudioTrack(sampleRate)
            if (track == null) {
                setDiag("ERROR", "AudioTrack init failed ($sampleRate Hz)", "Failed to allocate AudioTrack buffer at $sampleRate Hz.")
                return@launch
            }
            isPlayingPcm = true
            val rms = computePcm16Rms(bytes, bytes.size)
            pcmChunksRx++
            AgentVisualHub.setSpeechLevel((rms * 3.8f).coerceIn(0f, 1f))
            AgentVisualHub.setMode(AgentVisualMode.SPEAKING, "audio_rx")
            AgentStateHub.setHud(VoiceHudState.SPEAKING, "${OpenDeepXApp.instance.prefs.assistantName} · Speaking")
            AgentStateHub.updateLiveDiag {
                it.copy(
                    wsState = "AUDIO_RX",
                    detail = "Playing ${sampleRate} Hz PCM",
                    pcmChunksRx = pcmChunksRx,
                    sampleRateHz = sampleRate
                )
            }
            runCatching {
                track.write(bytes, 0, bytes.size, AudioTrack.WRITE_BLOCKING)
            }
        }
    }

    private fun flushPlaybackForBargeIn() {
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
        }
        isPlayingPcm = false
        AgentVisualHub.setSpeechLevel(0f)
        AgentVisualHub.setMode(AgentVisualMode.LISTENING, "barge_in")
        AgentStateHub.setHud(VoiceHudState.LISTENING, "Listening")
    }

    @SuppressLint("MissingPermission")
    private fun startMicCapture() {
        if (micJob?.isActive == true) return
        micJob = scope.launch(Dispatchers.IO) {
            val rate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)
            val rec = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull()
            if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
                setDiag("ERROR", "Mic AudioRecord init failed", "Grant RECORD_AUDIO permission and ensure no other app locks the microphone.")
                return@launch
            }
            audioRecord = rec
            runCatching {
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true }
                }
                if (NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true }
                }
            }
            runCatching { rec.startRecording() }
            val buf = ByteArray(minBuf)
            while (isActive && setupReady && !AgentStateHub.stopKillSwitch.value) {
                if (AgentStateHub.pausedForBanking.value || AgentStateHub.autoPausedBankPkg.value != null) {
                    delay(300L)
                    continue
                }
                val read = rec.read(buf, 0, buf.size)
                if (read > 0) {
                    val rms = computePcm16Rms(buf, read)
                    val smoothed = (rms * 4.2f).coerceIn(0f, 1f)
                    AgentVisualHub.setMicLevel(smoothed)
                    // Strong local barge-in if user speaks loudly while audio plays
                    if (isPlayingPcm && rms > 0.22f) {
                        flushPlaybackForBargeIn()
                    }
                    val b64 = Base64.getEncoder().encodeToString(if (read == buf.size) buf else buf.copyOf(read))
                    val payload = JSONObject().put(
                        "realtimeInput",
                        JSONObject().put(
                            "mediaChunks",
                            JSONArray().put(
                                JSONObject()
                                    .put("mimeType", "audio/pcm;rate=16000")
                                    .put("data", b64)
                            )
                        )
                    )
                    socket?.send(payload.toString())
                    micChunksTx++
                    if (micChunksTx % 15 == 0) {
                        AgentStateHub.updateLiveDiag { it.copy(micChunksTx = micChunksTx) }
                    }
                }
            }
            stopMicCapture()
        }
    }

    private fun stopMicCapture() {
        micJob?.cancel()
        micJob = null
        runCatching { aec?.release() }; aec = null
        runCatching { ns?.release() }; ns = null
        runCatching { audioRecord?.stop(); audioRecord?.release() }
        audioRecord = null
        AgentVisualHub.setMicLevel(0f)
    }

    private fun sendTextTurn(prompt: String) {
        val ws = socket ?: return
        val frame = JSONObject().put(
            "clientContent",
            JSONObject().apply {
                put("turnComplete", true)
                put(
                    "turns",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    )
                )
            }
        )
        ws.send(frame.toString())
    }

    private fun startThrottledScreenSnapshots() {
        snapshotJob?.cancel()
        snapshotJob = scope.launch {
            while (isActive) {
                delay(5000L)
                if (!setupReady || AgentStateHub.pausedForBanking.value || AgentStateHub.stopKillSwitch.value) continue
                val ws = socket ?: continue
                val snap = OpenDeepXAccessibilityService.instance?.captureCompactSnapshot() ?: continue
                if (snap.isBanking || snap.hasPasswordField || snap.compactText.isBlank()) continue
                val frame = JSONObject().put(
                    "clientContent",
                    JSONObject().apply {
                        put("turnComplete", false)
                        put(
                            "turns",
                            JSONArray().put(
                                JSONObject()
                                    .put("role", "user")
                                    .put(
                                        "parts",
                                        JSONArray().put(
                                            JSONObject().put(
                                                "text",
                                                "[SCREEN ${snap.packageName}]\n${snap.compactText.take(1600)}"
                                            )
                                        )
                                    )
                            )
                        )
                    }
                )
                ws.send(frame.toString())
            }
        }
    }

    private fun computePcm16Rms(data: ByteArray, length: Int): Float {
        var sum = 0.0
        var count = 0
        var i = 0
        while (i + 1 < length) {
            val lo = data[i].toInt() and 0xFF
            val hi = data[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort() / 32768.0
            sum += sample * sample
            count++
            i += 2
        }
        return if (count == 0) 0f else sqrt(sum / count).toFloat()
    }

    private fun setDiag(state: String, detail: String, fullError: String) {
        AgentStateHub.updateLiveDiag {
            it.copy(
                wsState = state,
                detail = detail,
                lastErrorFull = if (fullError.isNotBlank()) fullError else it.lastErrorFull
            )
        }
    }

    private fun scheduleReconnect() {
        if (AgentStateHub.stopKillSwitch.value) return
        val backoffMs = min(30_000L, 1500L * (1L shl reconnectAttempt.coerceAtMost(4)))
        reconnectAttempt++
        scope.launch {
            delay(backoffMs)
            if (!AgentStateHub.stopKillSwitch.value) connectWebSocket()
        }
    }

    private fun buildNotification(text: String): Notification {
        val openPi = PendingIntent.getActivity(
            this, 10, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPi = PendingIntent.getService(
            this, 11, Intent(this, LiveVoiceService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, OpenDeepXApp.CHANNEL_VOICE)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("OpenDeepX Live Voice")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPi)
            .addAction(0, "Stop", stopPi)
            .build()
    }

    override fun onDestroy() {
        setupReady = false
        AgentStateHub.setLiveConnected(false)
        snapshotJob?.cancel()
        stopMicCapture()
        socket?.cancel()
        runCatching { audioTrack?.stop(); audioTrack?.release() }
        audioTrack = null
        hud.hide()
        AgentVisualHub.setSpeechLevel(0f)
        AgentVisualHub.setMicLevel(0f)
        AgentStateHub.setHud(VoiceHudState.IDLE, "Standing by")
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIF_ID = 4101
        const val ACTION_STOP = "com.naimish.opendeepx.voice.STOP"
        const val ACTION_NOTIFY = "com.naimish.opendeepx.voice.NOTIFY"
        const val ACTION_TEST_GREETING = "com.naimish.opendeepx.voice.TEST_GREETING"
        const val ACTION_SEND_TEXT = "com.naimish.opendeepx.voice.SEND_TEXT"
        const val EXTRA_MESSAGE = "extra_message"
    }
}
