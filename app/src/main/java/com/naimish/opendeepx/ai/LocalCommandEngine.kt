package com.naimish.opendeepx.ai

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import com.naimish.opendeepx.accessibility.ActionDispatcher
import com.naimish.opendeepx.data.AgentPrefs
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.AgentStep
import com.naimish.opendeepx.voice.DeviceTelemetry
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

data class LocalCommandResult(
    val reply: String,
    val steps: List<AgentStep>,
    val enterJarvisMode: Boolean? = null,
    val stopAllServices: Boolean = false
)

/**
 * Zero-token instant deterministic command router.
 * Executes simple phone/hardware/status/navigation requests locally BEFORE calling any cloud LLM.
 * Complex multi-step requests return null and escalate cleanly to AgentExecutor.
 */
object LocalCommandEngine {

    fun tryExecute(context: Context, prefs: AgentPrefs, rawInput: String): LocalCommandResult? {
        val norm = rawInput.lowercase(Locale.US)
            .replace("'", "")
            .replace(Regex("[^a-z0-9%\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (norm.isEmpty()) return null

        // Do not intercept multi-clause compound requests — let AgentExecutor handle them!
        if (norm.contains(" and ") || norm.contains(" then ") || norm.contains(" after ") || norm.length > 48) {
            return null
        }

        val h = prefs.honorific

        // Mode & safety commands
        when (norm) {
            "enter jarvis mode", "jarvis mode", "cinema mode", "hud mode", "full screen hud" ->
                return LocalCommandResult(
                    reply = "Switching to Cinema HUD, $h.",
                    steps = listOf(AgentStep("Local Intent", "Enter Jarvis Mode", "OK")),
                    enterJarvisMode = true
                )
            "exit jarvis mode", "show chat", "cockpit mode", "normal mode" ->
                return LocalCommandResult(
                    reply = "Returning to Cockpit, $h.",
                    steps = listOf(AgentStep("Local Intent", "Exit Jarvis Mode", "OK")),
                    enterJarvisMode = false
                )
            "pause banking", "bank pause", "banking pause", "enable bank shield", "pause agent" -> {
                AgentStateHub.setPausedForBanking(true)
                return LocalCommandResult(
                    reply = "Banking Shield engaged. Automation paused, $h.",
                    steps = listOf(AgentStep("Safety Shield", "pausedForBanking = true", "OK"))
                )
            }
            "resume", "resume agent", "disable bank shield", "unpause" -> {
                AgentStateHub.setPausedForBanking(false)
                AgentStateHub.setStopKillSwitch(false)
                return LocalCommandResult(
                    reply = "Systems resumed, $h.",
                    steps = listOf(AgentStep("Safety Shield", "Automation resumed", "OK"))
                )
            }
            "stop all", "emergency stop", "kill switch", "stop everything" -> {
                AgentStateHub.setStopKillSwitch(true)
                return LocalCommandResult(
                    reply = "Emergency stop engaged. All background services halted, $h.",
                    steps = listOf(AgentStep("Kill-Switch", "stopAllServices = true", "OK")),
                    stopAllServices = true
                )
            }
        }

        // Telemetry / status queries (0 tokens)
        if (norm in setOf("status", "system status", "telemetry", "battery", "battery level", "whats my battery", "check battery", "time", "what time is it")) {
            val s = DeviceTelemetry.read(context)
            val chg = if (s.charging) " and charging" else ""
            val mcp = if (s.mcpOnline) "MCP online" else "MCP offline"
            return LocalCommandResult(
                reply = "Time ${s.clockText}, battery ${s.batteryPct}%$chg, ${s.network} network, $mcp, $h.",
                steps = listOf(AgentStep("DeviceTelemetry", "Read local snapshot (0 tokens)", "OK"))
            )
        }

        // Hardware volume commands
        val volPctMatch = Regex("^(?:set )?volume (?:to )?(\\d{1,3}) ?%?$").find(norm)
        if (volPctMatch != null) {
            val pct = volPctMatch.groupValues[1].toInt().coerceIn(0, 100)
            return setVolume(context, pct, h)
        }
        if (norm in setOf("volume up", "louder", "increase volume")) return adjustVolume(context, +1, h)
        if (norm in setOf("volume down", "quieter", "decrease volume", "lower volume")) return adjustVolume(context, -1, h)
        if (norm in setOf("mute", "mute volume", "silence")) return setVolume(context, 0, h)

        // Hardware brightness commands
        val brPctMatch = Regex("^(?:set )?brightness (?:to )?(\\d{1,3}) ?%?$").find(norm)
        if (brPctMatch != null) {
            val pct = brPctMatch.groupValues[1].toInt().coerceIn(5, 100)
            return setBrightness(context, pct, h)
        }
        if (norm in setOf("dim screen", "lower brightness", "brightness down")) return setBrightness(context, 25, h)
        if (norm in setOf("max brightness", "full brightness", "brighten screen")) return setBrightness(context, 95, h)

        // Single-step global nav & scrolling
        val navAction = when (norm) {
            "home", "go home" -> "home" to "Going home, $h."
            "back", "go back" -> "back" to "Going back, $h."
            "recents", "open recents", "recent apps" -> "recents" to "Opening recents, $h."
            "notifications", "open notifications", "show notifications" -> "notifications" to "Opening notifications, $h."
            "quick settings", "open quick settings" -> "quick_settings" to "Opening quick settings, $h."
            "scroll down", "go down", "page down" -> "scroll_down" to "Scrolling down, $h."
            "scroll up", "go up", "page up" -> "scroll_up" to "Scrolling up, $h."
            "scroll left", "swipe left" -> "scroll_left" to "Scrolling left, $h."
            "scroll right", "swipe right" -> "scroll_right" to "Scrolling right, $h."
            else -> null
        }
        if (navAction != null) {
            val (code, spoken) = navAction
            val res = if (code.startsWith("scroll_")) {
                ActionDispatcher.executeAction(context, "scroll", JSONObject().put("direction", code.removePrefix("scroll_")))
            } else {
                ActionDispatcher.executeAction(context, code, JSONObject())
            }
            return LocalCommandResult(
                reply = if (res.ok) spoken else res.message,
                steps = listOf(AgentStep("Local Action: $code", res.message, if (res.ok) "OK" else if (res.blocked) "BLOCKED" else "ERR"))
            )
        }

        // Single app launcher: "open <app>" or "launch <app>"
        val openMatch = Regex("^(?:open|launch) ([a-z0-9 ]{2,24})$").find(norm)
        if (openMatch != null) {
            val target = openMatch.groupValues[1].trim()
            if (target !in setOf("this", "it", "the", "chat", "settings menu", "screen")) {
                val res = ActionDispatcher.executeAction(context, "open_app", JSONObject().put("package_name", target))
                return LocalCommandResult(
                    reply = if (res.ok) "Opening $target now, $h." else res.message,
                    steps = listOf(AgentStep("Local App Launch", res.message, if (res.ok) "OK" else if (res.blocked) "BLOCKED" else "ERR"))
                )
            }
        }

        return null
    }

    private fun setVolume(context: Context, pct: Int, honorific: String): LocalCommandResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val idx = ((pct / 100f) * max).roundToInt().coerceIn(0, max)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, idx, 0) }
        return LocalCommandResult(
            reply = "Media volume set to $pct%, $honorific.",
            steps = listOf(AgentStep("Hardware Volume", "MUSIC stream -> $idx/$max ($pct%)", "OK"))
        )
    }

    private fun adjustVolume(context: Context, dir: Int, honorific: String): LocalCommandResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val next = (cur + dir * (max / 6).coerceAtLeast(1)).coerceIn(0, max)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0) }
        val pct = ((next.toFloat() / max) * 100f).roundToInt()
        return LocalCommandResult(
            reply = "Media volume at $pct%, $honorific.",
            steps = listOf(AgentStep("Hardware Volume", "$cur -> $next ($pct%)", "OK"))
        )
    }

    private fun setBrightness(context: Context, pct: Int, honorific: String): LocalCommandResult {
        if (!Settings.System.canWrite(context)) {
            return LocalCommandResult(
                reply = "Brightness control needs Modify System Settings permission in Settings, $honorific.",
                steps = listOf(AgentStep("Hardware Brightness", "WRITE_SETTINGS not granted", "BLOCKED"))
            )
        }
        val raw = ((pct / 100f) * 255f).roundToInt().coerceIn(10, 255)
        runCatching { Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, raw) }
        return LocalCommandResult(
            reply = "Screen brightness set to $pct%, $honorific.",
            steps = listOf(AgentStep("Hardware Brightness", "SCREEN_BRIGHTNESS -> $raw ($pct%)", "OK"))
        )
    }
}
