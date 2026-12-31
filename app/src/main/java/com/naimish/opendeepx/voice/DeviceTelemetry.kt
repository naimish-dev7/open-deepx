package com.naimish.opendeepx.voice

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.model.AgentStateHub
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DeviceSnapshot(
    val clockText: String,
    val batteryPct: Int,
    val charging: Boolean,
    val network: String,
    val foregroundPkg: String,
    val mcpOnline: Boolean
)

/**
 * Compact live device telemetry (~35 tokens max — safe for Token Saver / Groq 7k ITPM).
 */
object DeviceTelemetry {

    fun read(context: Context): DeviceSnapshot {
        val time = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        val bmIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bmIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = bmIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = bmIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val net = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            else -> "Online"
        }

        return DeviceSnapshot(
            clockText = time,
            batteryPct = pct,
            charging = charging,
            network = net,
            foregroundPkg = AgentStateHub.lastForegroundPkg.value.ifBlank { "none" },
            mcpOnline = AgentStateHub.mcpRunning.value
        )
    }

    fun compactLine(context: Context): String {
        val s = read(context)
        val port = runCatching { OpenDeepXApp.instance.prefs.mcpServerPort }.getOrDefault(8765)
        val chg = if (s.charging) "+" else ""
        val mcp = if (s.mcpOnline) "ON:$port" else "OFF"
        return "time=${s.clockText} bat=${s.batteryPct}%$chg net=${s.network} fg=${s.foregroundPkg} mcp=$mcp"
    }
}
