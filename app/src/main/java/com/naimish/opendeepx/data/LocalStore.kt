package com.naimish.opendeepx.data

import android.content.Context
import android.os.Build
import com.naimish.opendeepx.BuildConfig
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.AgentStep
import com.naimish.opendeepx.model.ChatMessage
import com.naimish.opendeepx.model.HistoryEntry
import com.naimish.opendeepx.model.SavedPrompt
import com.naimish.opendeepx.voice.DeviceTelemetry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class PersistedData(
    val messages: List<ChatMessage>,
    val history: List<HistoryEntry>,
    val savedPrompts: List<SavedPrompt>
)

/**
 * Pure-Kotlin atomic JSON local store (zero Room/SQLite bloat).
 * Writes to temp file then renames so process kills never corrupt state.
 */
object LocalStore {

    private const val FILE_NAME = "opendeepx_store.json"
    private const val MAX_MESSAGES = 120
    private const val MAX_HISTORY = 100
    private const val MAX_SAVED = 60

    val DEFAULT_PROMPTS: List<SavedPrompt> = listOf(
        SavedPrompt("read_screen", "Read Screen", "Read the current screen or PDF line by line and explain clearly.", "READ"),
        SavedPrompt("voice_comp", "Voice Chat", "Switch smoothly between Hindi/Hinglish, Urdu, Bangla, Nepali, or English.", "VOICE"),
        SavedPrompt("auto_nav", "Auto Navigate", "Scroll this feed and summarize the key points cleanly.", "NAV"),
        SavedPrompt("draft_reply", "Draft Reply", "Draft a short polite reply. Ask confirmation before tapping Send.", "SAFE")
    )

    private fun storeFile(context: Context): File = File(context.filesDir, FILE_NAME)

    @Synchronized
    fun load(context: Context): PersistedData {
        val f = storeFile(context)
        if (!f.exists()) {
            return PersistedData(emptyList(), emptyList(), DEFAULT_PROMPTS)
        }
        return runCatching {
            val root = JSONObject(f.readText(Charsets.UTF_8))
            val msgs = parseMessages(root.optJSONArray("messages"))
            val hist = parseHistory(root.optJSONArray("history"))
            val saved = parseSaved(root.optJSONArray("savedPrompts")).ifEmpty { DEFAULT_PROMPTS }
            PersistedData(msgs, hist, saved)
        }.getOrElse {
            PersistedData(emptyList(), emptyList(), DEFAULT_PROMPTS)
        }
    }

    @Synchronized
    fun save(
        context: Context,
        messages: List<ChatMessage>,
        history: List<HistoryEntry>,
        savedPrompts: List<SavedPrompt>
    ) {
        runCatching {
            val root = JSONObject().apply {
                put("version", 1)
                put("savedAtMs", System.currentTimeMillis())
                put("messages", JSONArray().apply {
                    messages.takeLast(MAX_MESSAGES).forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("isUser", m.isUser)
                            put("text", m.text)
                            put("estimatedTokens", m.estimatedTokens)
                            put("timestamp", m.timestamp)
                            put("steps", JSONArray().apply {
                                m.steps.forEach { s ->
                                    put(JSONObject()
                                        .put("title", s.title)
                                        .put("detail", s.detail)
                                        .put("status", s.status))
                                }
                            })
                        })
                    }
                })
                put("history", JSONArray().apply {
                    history.take(MAX_HISTORY).forEach { h ->
                        put(JSONObject().apply {
                            put("id", h.id)
                            put("title", h.title)
                            put("provider", h.provider)
                            put("stepCount", h.stepCount)
                            put("timestamp", h.timestamp)
                        })
                    }
                })
                put("savedPrompts", JSONArray().apply {
                    savedPrompts.take(MAX_SAVED).forEach { p ->
                        put(JSONObject().apply {
                            put("id", p.id)
                            put("title", p.title)
                            put("prompt", p.prompt)
                            put("tag", p.tag)
                        })
                    }
                })
            }
            val target = storeFile(context)
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        }
    }

    @Synchronized
    fun clearAll(context: Context) {
        runCatching { storeFile(context).delete() }
    }

    /**
     * Redacted diagnostics bundle — NEVER includes API keys, Bearer tokens, or screen text.
     */
    fun buildDiagnosticsBundle(context: Context, prefs: AgentPrefs): String {
        val snap = runCatching { DeviceTelemetry.read(context) }.getOrNull()
        val live = AgentStateHub.liveDiag.value
        val obj = JSONObject().apply {
            put("app", "OpenDeepX")
            put("versionName", BuildConfig.VERSION_NAME)
            put("versionCode", BuildConfig.VERSION_CODE)
            put("androidSdk", Build.VERSION.SDK_INT)
            put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            put("activeProvider", prefs.activeProvider.name)
            put("geminiModelId", prefs.geminiModelId)
            put("customBaseUrl", prefs.customBaseUrl)
            put("customModelId", prefs.customModelId)
            put("liveModelId", prefs.liveModelId)
            put("voiceName", prefs.voiceName)
            put("tokenSaverMode", prefs.tokenSaverMode)
            put("autonomousToolLoop", prefs.autonomousToolLoop)
            put("maxAgentSteps", prefs.maxAgentSteps)
            put("liveToolCallingEnabled", prefs.liveToolCallingEnabled)
            put("showAgentCursor", prefs.showAgentCursor)
            put("keysConfigured", JSONObject().apply {
                put("gemini", prefs.geminiApiKey.isNotBlank())
                put("openRouter", prefs.openRouterApiKey.isNotBlank())
                put("openai", prefs.openAiKey.isNotBlank())
                put("anthropic", prefs.anthropicKey.isNotBlank())
                put("xai", prefs.xaiKey.isNotBlank())
                put("custom", prefs.customApiKey.isNotBlank())
            })
            if (snap != null) {
                put("telemetry", JSONObject().apply {
                    put("clock", snap.clockText)
                    put("batteryPct", snap.batteryPct)
                    put("charging", snap.charging)
                    put("network", snap.network)
                    put("mcpOnline", snap.mcpOnline)
                })
            }
            put("liveDiag", JSONObject().apply {
                put("wsState", live.wsState)
                put("detail", live.detail)
                put("lastCloseCode", live.lastCloseCode ?: JSONObject.NULL)
                put("pcmChunksRx", live.pcmChunksRx)
                put("micChunksTx", live.micChunksTx)
                put("sampleRateHz", live.sampleRateHz)
                put("toolCallsExecuted", live.toolCallsExecuted)
                put("lastToolName", live.lastToolName)
                put("lastErrorFull", live.lastErrorFull)
            })
            put("mcpRecentLogs", JSONArray().apply {
                AgentStateHub.mcpLogs.value.take(20).forEach { entry ->
                    put(JSONObject()
                        .put("ts", entry.timestamp)
                        .put("tool", entry.tool)
                        .put("status", entry.status)
                        .put("note", entry.note))
                }
            })
        }
        return obj.toString(2)
    }

    private fun parseMessages(arr: JSONArray?): List<ChatMessage> {
        if (arr == null) return emptyList()
        val out = ArrayList<ChatMessage>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val stepsArr = o.optJSONArray("steps")
            val steps = mutableListOf<AgentStep>()
            if (stepsArr != null) {
                for (j in 0 until stepsArr.length()) {
                    val s = stepsArr.optJSONObject(j) ?: continue
                    steps.add(AgentStep(
                        title = s.optString("title"),
                        detail = s.optString("detail"),
                        status = s.optString("status", "OK")
                    ))
                }
            }
            out.add(ChatMessage(
                id = o.optLong("id", System.nanoTime()),
                isUser = o.optBoolean("isUser", false),
                text = o.optString("text"),
                steps = steps,
                estimatedTokens = o.optInt("estimatedTokens", 0),
                timestamp = o.optString("timestamp")
            ))
        }
        return out
    }

    private fun parseHistory(arr: JSONArray?): List<HistoryEntry> {
        if (arr == null) return emptyList()
        val out = ArrayList<HistoryEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(HistoryEntry(
                id = o.optLong("id", System.nanoTime()),
                title = o.optString("title"),
                provider = o.optString("provider"),
                stepCount = o.optInt("stepCount", 0),
                timestamp = o.optString("timestamp")
            ))
        }
        return out
    }

    private fun parseSaved(arr: JSONArray?): List<SavedPrompt> {
        if (arr == null) return emptyList()
        val out = ArrayList<SavedPrompt>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            val title = o.optString("title")
            val prompt = o.optString("prompt")
            if (id.isNotBlank() && title.isNotBlank() && prompt.isNotBlank()) {
                out.add(SavedPrompt(id, title, prompt, o.optString("tag", "CUSTOM")))
            }
        }
        return out
    }
}
