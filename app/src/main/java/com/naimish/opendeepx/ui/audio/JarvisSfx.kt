package com.naimish.opendeepx.ui.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.model.AgentStateHub
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Pure-Kotlin procedural sci-fi micro-SFX synthesizer (zero MP3/WAV assets).
 * Automatically muted when PAUSED_BANKING or disabled in Settings.
 */
object JarvisSfx {

    enum class Effect {
        WAKE_CHIME,
        LISTEN_TICK,
        ACTION_LOCK,
        STANDBY_DOWN,
        ALERT_SOFT
    }

    private const val SAMPLE_RATE = 24000
    private val exec = Executors.newSingleThreadExecutor()

    fun play(effect: Effect) {
        val prefs = runCatching { OpenDeepXApp.instance.prefs }.getOrNull() ?: return
        if (!prefs.sfxEnabled) return
        if (AgentStateHub.pausedForBanking.value || AgentStateHub.autoPausedBankPkg.value != null) return
        val vol = prefs.sfxVolume.coerceIn(0f, 1f)
        if (vol <= 0.01f) return

        exec.execute {
            val pcm = synthesize(effect, vol)
            playStatic(pcm)
        }
    }

    private fun synthesize(effect: Effect, vol: Float): ShortArray = when (effect) {
        Effect.WAKE_CHIME -> {
            // Soft dual-harmonic ascending glint (~240ms)
            val n = (SAMPLE_RATE * 0.24).toInt()
            ShortArray(n) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val freq = 520f + 420f * (t / 0.24f)
                val env = (1f - exp(-t * 45f)) * exp(-t * 9.5f)
                val s = sin(2.0 * PI * freq * t) * 0.65 + sin(2.0 * PI * freq * 1.5 * t) * 0.35
                (s * env * vol * 16000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
        Effect.LISTEN_TICK -> {
            // Crisp high-precision pulse (~55ms)
            val n = (SAMPLE_RATE * 0.055).toInt()
            ShortArray(n) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val env = (1f - exp(-t * 160f)) * exp(-t * 58f)
                val s = sin(2.0 * PI * 1180.0 * t)
                (s * env * vol * 12500f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
        Effect.ACTION_LOCK -> {
            // Subtle low-mid mechanical blip (~70ms)
            val n = (SAMPLE_RATE * 0.070).toInt()
            ShortArray(n) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val freq = 340f - 110f * (t / 0.070f)
                val env = (1f - exp(-t * 140f)) * exp(-t * 42f)
                val s = sin(2.0 * PI * freq * t)
                (s * env * vol * 12000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
        Effect.STANDBY_DOWN -> {
            // Gentle descending muted tone (~260ms)
            val n = (SAMPLE_RATE * 0.26).toInt()
            ShortArray(n) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val freq = 620f - 280f * (t / 0.26f)
                val env = (1f - exp(-t * 35f)) * exp(-t * 9.0f)
                val s = sin(2.0 * PI * freq * t)
                (s * env * vol * 12500f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
        Effect.ALERT_SOFT -> {
            // Calm two-pulse tone (~280ms)
            val n = (SAMPLE_RATE * 0.28).toInt()
            ShortArray(n) { i ->
                val t = i.toFloat() / SAMPLE_RATE
                val pulse = when {
                    t < 0.095f -> sin(2.0 * PI * 440.0 * t) * (1f - exp(-t * 80f)) * exp(-t * 22f)
                    t > 0.14f -> {
                        val dt = t - 0.14f
                        sin(2.0 * PI * 370.0 * dt) * (1f - exp(-dt * 80f)) * exp(-dt * 20f)
                    }
                    else -> 0.0
                }
                (pulse * vol * 13000f).toInt().coerceIn(-32767, 32767).toShort()
            }
        }
    }

    private fun playStatic(pcm: ShortArray) {
        val byteLen = pcm.size * 2
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(byteLen)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull() ?: return

        runCatching {
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(((pcm.size.toLong() * 1000L) / SAMPLE_RATE) + 45L)
        }
        runCatching {
            track.stop()
            track.release()
        }
    }
}
