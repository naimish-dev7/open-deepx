package com.naimish.opendeepx.voice

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.accessibility.OpenDeepXAccessibilityService
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.VoiceHudState
import com.naimish.opendeepx.ui.MainActivity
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
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Bidirectional Gemini Live WebSocket foreground service + draggable cockpit HUD pill.
 * Uses pure Kotlin + OkHttp WebSocket with exponential backoff on HTTP 429/503.
 */
class LiveVoiceService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var hud: FloatingHudManager
    private val wsClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var socket: WebSocket? = null
    private var snapshotJob: Job? = null
    private var reconnectAttempt = 0

    override fun onCreate() {
        super.onCreate()
        hud = FloatingHudManager(this)
        startForeground(NOTIF_ID, buildNotification("Deepx Live ready"))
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
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_NOTIFY -> {
                val msg = intent.getStringExtra(EXTRA_MESSAGE) ?: "Update"
                AgentStateHub.setHud(VoiceHudState.SPEAKING, msg)
                hud.show { stopSelf() }
                return START_STICKY
            }
        }
        AgentStateHub.setStopKillSwitch(false)
        connectWebSocket()
        startThrottledScreenSnapshots()
        return START_STICKY
    }

    private fun connectWebSocket() {
        val prefs = OpenDeepXApp.instance.prefs
        val key = prefs.geminiApiKey
        if (key.isBlank()) {
            AgentStateHub.setHud(VoiceHudState.IDLE, "Add Gemini key")
            return
        }
        val base = prefs.liveEndpointUrl.ifBlank {
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent"
        }
        val url = if (base.contains("?")) "$base&key=$key" else "$base?key=$key"

        AgentStateHub.setHud(VoiceHudState.LISTENING, "Connecting...")
        val req = Request.Builder().url(url).build()

        socket?.cancel()
        socket = wsClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                AgentStateHub.setHud(VoiceHudState.LISTENING, "${prefs.assistantName} · Listening")
                sendSetupFrame(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val obj = runCatching { JSONObject(text) }.getOrNull() ?: return
                if (obj.has("serverContent")) {
                    AgentStateHub.setHud(VoiceHudState.SPEAKING, "${prefs.assistantName} · Speaking")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code ?: 0
                if (code == 429 || code == 503) {
                    AgentStateHub.setHud(VoiceHudState.ERROR, "HTTP $code — retry/switch")
                } else {
                    AgentStateHub.setHud(VoiceHudState.ERROR, "Reconnecting...")
                }
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!AgentStateHub.stopKillSwitch.value) {
                    AgentStateHub.setHud(VoiceHudState.IDLE, "Live closed")
                }
            }
        })
    }

    private fun sendSetupFrame(ws: WebSocket) {
        val prefs = OpenDeepXApp.instance.prefs
        val setup = JSONObject().put(
            "setup",
            JSONObject().apply {
                put("model", prefs.liveModelId)
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseModalities", JSONArray().put("AUDIO").put("TEXT"))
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
                                "You are ${prefs.assistantName}, a concise live voice companion inside OpenDeepX. Language profile: ${prefs.languageProfile}. Target speaking pace: ${"%.1f".format(prefs.voiceSpeed)}x. Explain PDFs/screens line by line when asked."
                            )
                        )
                    )
                )
            }
        )
        ws.send(setup.toString())
    }

    private fun startThrottledScreenSnapshots() {
        snapshotJob?.cancel()
        snapshotJob = scope.launch {
            while (isActive) {
                delay(4500L)
                if (AgentStateHub.pausedForBanking.value || AgentStateHub.stopKillSwitch.value) continue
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
            .addAction(0, "STOP", stopPi)
            .build()
    }

    override fun onDestroy() {
        snapshotJob?.cancel()
        socket?.cancel()
        hud.hide()
        AgentStateHub.setHud(VoiceHudState.IDLE, "Stopped")
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIF_ID = 4101
        const val ACTION_STOP = "com.naimish.opendeepx.voice.STOP"
        const val ACTION_NOTIFY = "com.naimish.opendeepx.voice.NOTIFY"
        const val EXTRA_MESSAGE = "extra_message"
    }
}
