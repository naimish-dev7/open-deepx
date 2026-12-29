package com.naimish.opendeepx.ai

import com.naimish.opendeepx.data.AgentPrefs
import com.naimish.opendeepx.model.ProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AiReply(
    val ok: Boolean,
    val text: String,
    val httpCode: Int = 200,
    val providerUsed: String = ""
)

/**
 * Lightweight multi-provider REST client (OpenAI, Anthropic, Gemini, xAI, and
 * OpenAI-compatible OpenRouter/Groq/local) with zero heavy vendor SDK bloat.
 */
object AiRouter {

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun chat(
        prefs: AgentPrefs,
        userMessage: String,
        screenContext: String,
        providerOverride: ProviderType? = null
    ): AiReply = withContext(Dispatchers.IO) {
        val provider = providerOverride ?: prefs.activeProvider
        val key = prefs.activeApiKeyFor(provider)
        val systemPrompt = buildSystemPrompt(prefs, screenContext)

        if (key.isBlank() && provider != ProviderType.CUSTOM) {
            return@withContext AiReply(
                ok = false,
                text = "No API key saved for ${provider.label}. Add one in Settings → Connect an AI.",
                httpCode = 401,
                providerUsed = provider.label
            )
        }

        try {
            when (provider) {
                ProviderType.GEMINI -> callGemini(prefs, key, systemPrompt, userMessage)
                ProviderType.ANTHROPIC -> callAnthropic(key, systemPrompt, userMessage)
                ProviderType.OPENAI -> callOpenAiCompat(
                    baseUrl = provider.defaultBaseUrl,
                    apiKey = key,
                    model = provider.defaultModel,
                    systemPrompt = systemPrompt,
                    userMessage = userMessage,
                    providerLabel = provider.label
                )
                ProviderType.XAI -> callOpenAiCompat(
                    baseUrl = provider.defaultBaseUrl,
                    apiKey = key,
                    model = provider.defaultModel,
                    systemPrompt = systemPrompt,
                    userMessage = userMessage,
                    providerLabel = provider.label
                )
                ProviderType.CUSTOM -> callOpenAiCompat(
                    baseUrl = prefs.customBaseUrl.trimEnd('/'),
                    apiKey = key,
                    model = prefs.customModelId.ifBlank { provider.defaultModel },
                    systemPrompt = systemPrompt,
                    userMessage = userMessage,
                    providerLabel = "Custom (${prefs.customModelId})"
                )
            }
        } catch (e: Exception) {
            AiReply(false, "Network error: ${e.message}", httpCode = 0, providerUsed = provider.label)
        }
    }

    private fun buildSystemPrompt(prefs: AgentPrefs, screenContext: String): String {
        val clippedScreen = screenContext.take(2600)
        return """
            You are ${prefs.assistantName} running inside OpenDeepX on Android (Vivo Y35).
            Preferred language mode: ${prefs.languageProfile}. Switch naturally mid-chat if the user speaks Hindi/Hinglish, Urdu, Bangla, Nepali, or English.
            Keep answers concise, crisp, and actionable. Never ask for or echo passwords/UPI PINs.
            Current trimmed screen snapshot:
            $clippedScreen
        """.trimIndent()
    }

    private fun callOpenAiCompat(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String,
        providerLabel: String
    ): AiReply {
        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", 0.4)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", userMessage))
            })
        }
        val reqBuilder = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/chat/completions")
            .post(payload.toString().toRequestBody(jsonType))
            .header("Content-Type", "application/json")
        if (apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer $apiKey")
        }
        http.newCall(reqBuilder.build()).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                return AiReply(false, "HTTP ${res.code} from $providerLabel: ${raw.take(220)}", res.code, providerLabel)
            }
            val text = runCatching {
                JSONObject(raw)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }.getOrDefault(raw.take(500))
            return AiReply(true, text.trim(), res.code, providerLabel)
        }
    }

    private fun callAnthropic(apiKey: String, systemPrompt: String, userMessage: String): AiReply {
        val payload = JSONObject().apply {
            put("model", ProviderType.ANTHROPIC.defaultModel)
            put("max_tokens", 1024)
            put("system", systemPrompt)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "user").put("content", userMessage))
            })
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
                return AiReply(false, "HTTP ${res.code} from Claude: ${raw.take(220)}", res.code, ProviderType.ANTHROPIC.label)
            }
            val text = runCatching {
                JSONObject(raw).getJSONArray("content").getJSONObject(0).getString("text")
            }.getOrDefault(raw.take(500))
            return AiReply(true, text.trim(), res.code, ProviderType.ANTHROPIC.label)
        }
    }

    private fun callGemini(prefs: AgentPrefs, apiKey: String, systemPrompt: String, userMessage: String): AiReply {
        val model = ProviderType.GEMINI.defaultModel
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", userMessage)))))
        }
        val req = Request.Builder().url(url).post(payload.toString().toRequestBody(jsonType)).build()
        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                return AiReply(false, "HTTP ${res.code} from Gemini: ${raw.take(220)}", res.code, ProviderType.GEMINI.label)
            }
            val text = runCatching {
                JSONObject(raw)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
            }.getOrDefault(raw.take(500))
            return AiReply(true, text.trim(), res.code, "Gemini (${prefs.voiceName})")
        }
    }
}
