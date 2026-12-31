package com.naimish.opendeepx.ai

import com.naimish.opendeepx.data.AgentPrefs
import com.naimish.opendeepx.model.ChatMessage
import com.naimish.opendeepx.model.PersonaStyle
import com.naimish.opendeepx.model.ProviderType
import com.naimish.opendeepx.ui.visual.AgentVisualHub
import com.naimish.opendeepx.voice.DeviceTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ChatTurn(val isUser: Boolean, val text: String)

data class AiReply(
    val ok: Boolean,
    val text: String,
    val httpCode: Int = 200,
    val providerUsed: String = "",
    val estimatedTokens: Int = 0
)

/**
 * Multi-provider HTTP router with editable Gemini model default (gemini-3.8-flash),
 * real conversation history window, token estimation, Fetch Models discovery,
 * and optional fallback chain: Gemini -> OpenRouter :free -> Custom/Groq on HTTP 404/429/503.
 */
object AiRouter {

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    fun estimateTokens(text: String): Int = (text.length / 4).coerceAtLeast(1)

    /** Strip markdown formatting tokens for clean natural spoken output. */
    fun cleanForSpeech(raw: String): String =
        raw.replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("[*_`#~>]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun turnsFromMessages(messages: List<ChatMessage>, window: Int): List<ChatTurn> {
        val cap = window.coerceIn(0, 24)
        if (cap == 0) return emptyList()
        return messages.takeLast(cap).map { ChatTurn(it.isUser, it.text.take(650)) }
    }

    suspend fun chat(
        prefs: AgentPrefs,
        userMessage: String,
        screenContext: String,
        providerOverride: ProviderType? = null,
        allowFallback: Boolean = true,
        history: List<ChatTurn> = emptyList(),
        extraInstruction: String = ""
    ): AiReply = withContext(Dispatchers.IO) {
        val primary = providerOverride ?: prefs.activeProvider
        val primaryRes = callProvider(prefs, primary, userMessage, screenContext, history, extraInstruction)
        if (primaryRes.ok) return@withContext primaryRes

        // Fallback chain on 404/429/503 when enabled
        val retryable = primaryRes.httpCode in setOf(404, 429, 503)
        if (allowFallback && prefs.fallbackChainEnabled && retryable) {
            if (primary == ProviderType.GEMINI && prefs.openRouterApiKey.isNotBlank()) {
                val orRes = callOpenAiCompat(
                    baseUrl = "https://openrouter.ai/api/v1",
                    apiKey = prefs.openRouterApiKey,
                    model = "google/gemma-3-27b-it:free",
                    systemPrompt = buildSystemPrompt(prefs, screenContext, extraInstruction),
                    history = history,
                    userMessage = userMessage,
                    providerLabel = "OpenRouter (:free fallback)"
                )
                if (orRes.ok) return@withContext orRes
            }
            if (primary != ProviderType.CUSTOM && prefs.customBaseUrl.isNotBlank() && prefs.customApiKey.isNotBlank()) {
                val customRes = callProvider(prefs, ProviderType.CUSTOM, userMessage, screenContext, history, extraInstruction)
                if (customRes.ok) return@withContext customRes
            }
        }
        primaryRes
    }

    suspend fun fetchModels(prefs: AgentPrefs, provider: ProviderType): List<String> =
        withContext(Dispatchers.IO) {
            val key = prefs.activeApiKeyFor(provider)
            val url = when (provider) {
                ProviderType.GEMINI -> "https://generativelanguage.googleapis.com/v1beta/models?key=$key"
                ProviderType.CUSTOM -> "${prefs.customBaseUrl.trimEnd('/')}/models"
                else -> "${provider.defaultBaseUrl.trimEnd('/')}/models"
            }
            val reqB = Request.Builder().url(url).get()
            if (provider != ProviderType.GEMINI && key.isNotBlank()) {
                reqB.header("Authorization", "Bearer $key")
            }
            if (provider == ProviderType.ANTHROPIC) {
                reqB.header("x-api-key", key).header("anthropic-version", "2023-06-01")
            }
            runCatching {
                http.newCall(reqB.build()).execute().use { res ->
                    if (!res.isSuccessful) return@withContext emptyList()
                    val obj = JSONObject(res.body?.string().orEmpty())
                    val out = mutableListOf<String>()
                    val arr = obj.optJSONArray("models") ?: obj.optJSONArray("data") ?: JSONArray()
                    for (i in 0 until arr.length().coerceAtMost(24)) {
                        val item = arr.optJSONObject(i) ?: continue
                        val id = item.optString("name", item.optString("id", ""))
                        if (id.isNotBlank()) out.add(id.removePrefix("models/"))
                    }
                    out
                }
            }.getOrDefault(emptyList())
        }

    private fun callProvider(
        prefs: AgentPrefs,
        provider: ProviderType,
        userMessage: String,
        screenContext: String,
        history: List<ChatTurn>,
        extraInstruction: String
    ): AiReply {
        val key = prefs.activeApiKeyFor(provider)
        val systemPrompt = buildSystemPrompt(prefs, screenContext, extraInstruction)
        if (key.isBlank() && provider != ProviderType.CUSTOM) {
            return AiReply(
                ok = false,
                text = "No API key saved for ${provider.label}. Add one in Settings -> AI Providers.",
                httpCode = 401,
                providerUsed = provider.label
            )
        }
        return try {
            when (provider) {
                ProviderType.GEMINI -> callGemini(prefs, key, systemPrompt, history, userMessage)
                ProviderType.ANTHROPIC -> callAnthropic(key, systemPrompt, history, userMessage)
                ProviderType.OPENAI -> callOpenAiCompat(
                    provider.defaultBaseUrl, key, provider.defaultModel, systemPrompt, history, userMessage, provider.label
                )
                ProviderType.XAI -> callOpenAiCompat(
                    provider.defaultBaseUrl, key, provider.defaultModel, systemPrompt, history, userMessage, provider.label
                )
                ProviderType.CUSTOM -> callOpenAiCompat(
                    prefs.customBaseUrl.trimEnd('/'),
                    key,
                    prefs.customModelId.ifBlank { provider.defaultModel },
                    systemPrompt,
                    history,
                    userMessage,
                    "Custom (${prefs.customModelId})"
                )
            }
        } catch (e: Exception) {
            AiReply(false, "Network error: ${e.message}", httpCode = 0, providerUsed = provider.label)
        }
    }

    private fun buildSystemPrompt(prefs: AgentPrefs, screenContext: String, extraInstruction: String): String {
        val cap = if (prefs.tokenSaverMode) 2200 else 5000
        val clippedScreen = screenContext.take(cap)
        val telemetry = runCatching { DeviceTelemetry.compactLine(com.naimish.opendeepx.OpenDeepXApp.instance) }.getOrDefault("")
        val persona = when (prefs.personaStyle) {
            PersonaStyle.CINEMATIC_CONCISE -> "Calm, composed butler-engineer voice. Address user as ${prefs.honorific}. Keep replies to 1-2 short spoken sentences unless asked for detail. No markdown bullets or asterisks in voice mode. Acknowledge actions crisply."
            PersonaStyle.BALANCED_HINGLISH -> "Natural Hindi/Hinglish/English switching while staying concise and sharp. Address user as ${prefs.honorific}."
            PersonaStyle.DIRECT_MINIMAL -> "Ultra-short factual execution confirmations only. Address user as ${prefs.honorific}."
        }
        val extra = if (extraInstruction.isNotBlank()) "\n$extraInstruction" else ""
        return """
            You are ${prefs.assistantName} inside OpenDeepX on Android (Vivo Y35).
            $persona
            Language profile: ${prefs.languageProfile}.
            Telemetry: $telemetry$extra
            Never ask for or echo passwords or UPI PINs.
            Screen snapshot:
            $clippedScreen
        """.trimIndent()
    }

    private fun callOpenAiCompat(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        userMessage: String,
        providerLabel: String
    ): AiReply {
        val msgs = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.forEach { t ->
                put(JSONObject().put("role", if (t.isUser) "user" else "assistant").put("content", t.text))
            }
            put(JSONObject().put("role", "user").put("content", userMessage))
        }
        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", 0.35)
            put("messages", msgs)
        }
        val reqB = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/chat/completions")
            .post(payload.toString().toRequestBody(jsonType))
            .header("Content-Type", "application/json")
        if (apiKey.isNotBlank()) reqB.header("Authorization", "Bearer $apiKey")
        http.newCall(reqB.build()).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                return AiReply(false, "HTTP ${res.code} from $providerLabel:\n$raw", res.code, providerLabel)
            }
            val text = runCatching {
                JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
            }.getOrDefault(raw.take(500)).trim()
            val histChars = history.sumOf { it.text.length }
            val inTok = estimateTokens(systemPrompt + userMessage) + histChars / 4
            val outTok = estimateTokens(text)
            AgentVisualHub.addTokens(inTok, outTok)
            return AiReply(true, text, res.code, providerLabel, inTok + outTok)
        }
    }

    private fun callAnthropic(apiKey: String, systemPrompt: String, history: List<ChatTurn>, userMessage: String): AiReply {
        val msgs = JSONArray().apply {
            history.forEach { t ->
                put(JSONObject().put("role", if (t.isUser) "user" else "assistant").put("content", t.text))
            }
            put(JSONObject().put("role", "user").put("content", userMessage))
        }
        val payload = JSONObject().apply {
            put("model", ProviderType.ANTHROPIC.defaultModel)
            put("max_tokens", 1024)
            put("system", systemPrompt)
            put("messages", msgs)
        }
        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .post(payload.toString().toRequestBody(jsonType))
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .build()
        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                return AiReply(false, "HTTP ${res.code} from Claude:\n$raw", res.code, ProviderType.ANTHROPIC.label)
            }
            val text = runCatching {
                JSONObject(raw).getJSONArray("content").getJSONObject(0).getString("text")
            }.getOrDefault(raw.take(500)).trim()
            val histChars = history.sumOf { it.text.length }
            val inTok = estimateTokens(systemPrompt + userMessage) + histChars / 4
            val outTok = estimateTokens(text)
            AgentVisualHub.addTokens(inTok, outTok)
            return AiReply(true, text, res.code, ProviderType.ANTHROPIC.label, inTok + outTok)
        }
    }

    private fun callGemini(
        prefs: AgentPrefs,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatTurn>,
        userMessage: String
    ): AiReply {
        val model = prefs.geminiModelId.ifBlank { "gemini-3.8-flash" }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val contents = JSONArray().apply {
            history.forEach { t ->
                put(JSONObject()
                    .put("role", if (t.isUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", t.text))))
            }
            put(JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", userMessage))))
        }
        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            put("contents", contents)
        }
        val req = Request.Builder().url(url).post(payload.toString().toRequestBody(jsonType)).build()
        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                return AiReply(false, "HTTP ${res.code} from Gemini ($model):\n$raw", res.code, "Gemini ($model)")
            }
            val text = runCatching {
                JSONObject(raw).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            }.getOrDefault(raw.take(500)).trim()
            val histChars = history.sumOf { it.text.length }
            val inTok = estimateTokens(systemPrompt + userMessage) + histChars / 4
            val outTok = estimateTokens(text)
            AgentVisualHub.addTokens(inTok, outTok)
            return AiReply(true, text, res.code, "Gemini ($model)", inTok + outTok)
        }
    }
}
