package com.naimish.opendeepx

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.naimish.opendeepx.data.AgentPrefs

class OpenDeepXApp : Application() {

    lateinit var prefs: AgentPrefs
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = AgentPrefs(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_VOICE,
                "Deepx Live Voice",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent status for live voice streaming and floating HUD."
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MCP,
                "OpenDeepX Local MCP Server",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Loopback HTTP/SSE MCP server for connecting agy CLI."
            }
        )
    }

    companion object {
        const val CHANNEL_VOICE = "opendeepx_voice"
        const val CHANNEL_MCP = "opendeepx_mcp"

        @Volatile
        lateinit var instance: OpenDeepXApp
            private set
    }
}
