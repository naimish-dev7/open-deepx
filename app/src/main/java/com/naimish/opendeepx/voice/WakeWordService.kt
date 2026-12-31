package com.naimish.opendeepx.voice

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.accessibility.ActionDispatcher
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.VoiceHudState
import com.naimish.opendeepx.ui.MainActivity
import com.naimish.opendeepx.ui.audio.JarvisSfx
import com.naimish.opendeepx.ui.visual.AgentVisualHub
import com.naimish.opendeepx.ui.visual.AgentVisualMode
import org.json.JSONObject
import java.util.Locale

/**
 * Pure-Kotlin background Wake-Word foreground service ("Wake up, daddy's home" / "Hey Jarvis").
 * Works across other apps via Android SpeechRecognizer + partial-result matching,
 * zero heavy native binary bloat, auto-respects Banking-Safe Shield & STOP kill-switch.
 *
 * When triggered:
 *  1. Pops up the glowing Liquid Glass floating HUD orb over the active app.
 *  2. Plays a crisp 45ms haptic pulse + subtle chime + built-in TTS greeting.
 *  3. Dispatches any inline voice command (scroll / home / back / recents / open app)
 *     or launches LiveVoiceService for hands-free conversation.
 */
class WakeWordService : Service(), TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private lateinit var hud: FloatingHudManager
    private var isDestroyedFlag = false
    private var lastTriggeredAt = 0L

    override fun onCreate() {
        super.onCreate()
        hud = FloatingHudManager(this)
        tts = TextToSpeech(this, this)
        startForeground(NOTIF_ID, buildNotification("Armed — say \"Wake up daddy's home\" or \"Hey Jarvis\""))
        AgentStateHub.setWakeWordRunning(true)
        AgentStateHub.setLastWakeEvent("Armed")
        initAndStartRecognizer()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                AgentStateHub.setWakeWordRunning(false)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SIMULATE -> {
                triggerWakeSequence("wake up daddy's home (test)", "")
                return START_STICKY
            }
        }
        AgentStateHub.setWakeWordRunning(true)
        scheduleRestart(250L)
        return START_STICKY
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            val speed = OpenDeepXApp.instance.prefs.voiceSpeed
            tts?.setSpeechRate(speed.coerceIn(0.7f, 1.5f))
            ttsReady = true
        }
    }

    private fun initAndStartRecognizer() {
        mainHandler.post {
            if (isDestroyedFlag) return@post
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                AgentStateHub.setLastWakeEvent("SpeechRecognizer unavailable")
                return@post
            }
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                    setRecognitionListener(listener)
                }
            }
            startListeningOnce()
        }
    }

    private fun startListeningOnce() {
        if (isDestroyedFlag) return
        if (AgentStateHub.pausedForBanking.value ||
            AgentStateHub.autoPausedBankPkg.value != null ||
            AgentStateHub.stopKillSwitch.value
        ) {
            // Respect Banking-Safe Shield and STOP kill-switch silently
            scheduleRestart(2200L)
            return
        }
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            }
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            scheduleRestart(1800L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (isDestroyedFlag) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private val restartRunnable = Runnable {
        if (!isDestroyedFlag) startListeningOnce()
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onError(error: Int) {
            val cd = OpenDeepXApp.instance.prefs.wakeCooldownMs
            val wait = when (error) {
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> (cd * 1.6f).toLong()
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> 5000L
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> 2500L
                else -> cd
            }
            scheduleRestart(wait)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            inspectResults(partialResults)
        }

        override fun onResults(results: Bundle?) {
            inspectResults(results)
            scheduleRestart(OpenDeepXApp.instance.prefs.wakeCooldownMs)
        }
    }

    private fun inspectResults(bundle: Bundle?) {
        val matches = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        val prefs = OpenDeepXApp.instance.prefs
        val phrases = prefs.wakePhrasesCsv
            .split(",")
            .map { normalize(it) }
            .filter { it.isNotBlank() }

        for (raw in matches) {
            val norm = normalize(raw)
            val matched = phrases.firstOrNull { norm.contains(it) }
            if (matched != null) {
                val trailing = norm.substringAfter(matched, "").trim()
                triggerWakeSequence(matched, trailing)
                break
            }
        }
    }

    private fun normalize(s: String): String =
        s.lowercase(Locale.US)
            .replace("'", "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun triggerWakeSequence(matchedPhrase: String, trailingCommand: String) {
        val now = System.currentTimeMillis()
        if (now - lastTriggeredAt < 2600L) return
        lastTriggeredAt = now

        if (AgentStateHub.pausedForBanking.value || AgentStateHub.autoPausedBankPkg.value != null) {
            AgentStateHub.setLastWakeEvent("Ignored (Bank-Safe active)")
            return
        }

        AgentStateHub.setStopKillSwitch(false)
        AgentStateHub.setLastWakeEvent("Triggered: \"$matchedPhrase\"")

        // 1. Tactile haptic pulse + procedural Jarvis WAKE_CHIME
        vibratePulse()
        JarvisSfx.play(JarvisSfx.Effect.WAKE_CHIME)

        // 2. Pop up floating Liquid Glass HUD orb over ANY active app
        val prefs = OpenDeepXApp.instance.prefs
        AgentStateHub.setHud(VoiceHudState.LISTENING, "${prefs.assistantName} - Awake")
        AgentVisualHub.setMode(AgentVisualMode.SPEAKING, "wake_word")
        AgentVisualHub.setSpeechLevel(0.85f)
        hud.show {
            AgentStateHub.setStopKillSwitch(true)
            AgentVisualHub.setMode(AgentVisualMode.IDLE)
            AgentVisualHub.setSpeechLevel(0f)
            JarvisSfx.play(JarvisSfx.Effect.STANDBY_DOWN)
            stopService(Intent(this, LiveVoiceService::class.java))
            hud.hide()
        }

        // 3. Route greeting through Live Gemini Voice if connected; fallback to offline TTS otherwise
        if (AgentStateHub.liveConnected.value) {
            val liveIntent = Intent(this, LiveVoiceService::class.java)
                .setAction(LiveVoiceService.ACTION_SEND_TEXT)
                .putExtra(LiveVoiceService.EXTRA_MESSAGE, "Speak this exact greeting briefly: ${prefs.wakeGreeting}")
            ContextCompat.startForegroundService(this, liveIntent)
        } else if (ttsReady) {
            tts?.setSpeechRate(prefs.voiceSpeed.coerceIn(0.7f, 1.5f))
            tts?.speak(prefs.wakeGreeting, TextToSpeech.QUEUE_FLUSH, null, "deepx_wake")
            mainHandler.postDelayed({
                AgentVisualHub.setSpeechLevel(0f)
                AgentVisualHub.setMode(AgentVisualMode.LISTENING, "voice_ready")
            }, 2400L)
        }

        // 4. Execute trailing inline command immediately if present, else launch LiveVoiceService
        if (trailingCommand.isNotBlank()) {
            val handled = handleInlineCommand(trailingCommand)
            if (handled) return
        }

        // Launch LiveVoiceService so Jarvis starts working hands-free over the current app
        runCatching {
            ContextCompat.startForegroundService(this, Intent(this, LiveVoiceService::class.java))
        }
    }

    private fun handleInlineCommand(cmd: String): Boolean {
        return when {
            cmd.contains("pause") || cmd.contains("banking") -> {
                AgentStateHub.setPausedForBanking(true)
                AgentStateHub.setLastWakeEvent("Cmd: Bank-Safe Pause")
                true
            }
            cmd.contains("scroll down") || cmd.contains("go down") -> {
                ActionDispatcher.executeAction(this, "scroll", JSONObject().put("direction", "down"))
                AgentStateHub.setLastWakeEvent("Cmd: Scroll down")
                true
            }
            cmd.contains("scroll up") || cmd.contains("go up") -> {
                ActionDispatcher.executeAction(this, "scroll", JSONObject().put("direction", "up"))
                AgentStateHub.setLastWakeEvent("Cmd: Scroll up")
                true
            }
            cmd.contains("go home") || cmd == "home" -> {
                ActionDispatcher.executeAction(this, "home", JSONObject())
                AgentStateHub.setLastWakeEvent("Cmd: Home")
                true
            }
            cmd.contains("go back") || cmd == "back" -> {
                ActionDispatcher.executeAction(this, "back", JSONObject())
                AgentStateHub.setLastWakeEvent("Cmd: Back")
                true
            }
            cmd.contains("recent") -> {
                ActionDispatcher.executeAction(this, "recents", JSONObject())
                AgentStateHub.setLastWakeEvent("Cmd: Recents")
                true
            }
            cmd.startsWith("open ") -> {
                val target = cmd.removePrefix("open ").trim()
                val pkg = COMMON_PACKAGES.entries.firstOrNull { target.contains(it.key) }?.value
                if (pkg != null) {
                    ActionDispatcher.executeAction(this, "open_app", JSONObject().put("package_name", pkg))
                    AgentStateHub.setLastWakeEvent("Cmd: Open $target")
                    true
                } else {
                    false
                }
            }
            else -> false
        }
    }

    private fun vibratePulse() {
        runCatching {
            val vib: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vib?.hasVibrator() == true) {
                vib.vibrate(VibrationEffect.createOneShot(55L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    private fun playChime() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 42)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 160)
            mainHandler.postDelayed({ runCatching { tg.release() } }, 320L)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openPi = PendingIntent.getActivity(
            this, 30, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val testPi = PendingIntent.getService(
            this, 31, Intent(this, WakeWordService::class.java).setAction(ACTION_SIMULATE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPi = PendingIntent.getService(
            this, 32, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, OpenDeepXApp.CHANNEL_WAKE)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Jarvis Wake Word Active")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPi)
            .addAction(0, "WAKE NOW", testPi)
            .addAction(0, "STOP", stopPi)
            .build()
    }

    override fun onDestroy() {
        isDestroyedFlag = true
        mainHandler.removeCallbacks(restartRunnable)
        runCatching { recognizer?.destroy() }
        recognizer = null
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        AgentStateHub.setWakeWordRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val NOTIF_ID = 4301
        const val ACTION_STOP = "com.naimish.opendeepx.wake.STOP"
        const val ACTION_SIMULATE = "com.naimish.opendeepx.wake.SIMULATE"

        private val COMMON_PACKAGES = mapOf(
            "youtube" to "com.google.android.youtube",
            "chrome" to "com.android.chrome",
            "whatsapp" to "com.whatsapp",
            "instagram" to "com.instagram.android",
            "settings" to "com.android.settings",
            "camera" to "com.android.camera",
            "maps" to "com.google.android.apps.maps",
            "termux" to "com.termux",
            "spotify" to "com.spotify.music",
            "telegram" to "org.telegram.messenger"
        )
    }
}
