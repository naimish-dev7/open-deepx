package com.naimish.opendeepx.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.naimish.opendeepx.model.ProviderType
import java.security.SecureRandom
import java.util.Base64

/**
 * Encrypted local configuration store using Android Keystore + EncryptedSharedPreferences
 * with a safe MODE_PRIVATE fallback if a vendor keystore fails on Android 11+.
 * No secrets or API keys are ever hardcoded.
 */
class AgentPrefs(context: Context) {

    private val sp: SharedPreferences = createSecurePrefs(context)

    private fun createSecurePrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Throwable) {
            context.getSharedPreferences("${PREFS_NAME}_fallback", Context.MODE_PRIVATE)
        }
    }

    var activeProvider: ProviderType
        get() = runCatching {
            ProviderType.valueOf(sp.getString("active_provider", ProviderType.GEMINI.name)!!)
        }.getOrDefault(ProviderType.GEMINI)
        set(value) = sp.edit().putString("active_provider", value.name).apply()

    // Deepx Live Voice settings (editable — no fragile hardcoded preview aliases)
    var geminiApiKey: String
        get() = sp.getString("gemini_api_key", "") ?: ""
        set(value) = sp.edit().putString("gemini_api_key", value.trim()).apply()

    var liveModelId: String
        get() = sp.getString("live_model_id", "models/gemini-2.0-flash-exp") ?: "models/gemini-2.0-flash-exp"
        set(value) = sp.edit().putString("live_model_id", value.trim()).apply()

    var liveEndpointUrl: String
        get() = sp.getString(
            "live_endpoint_url",
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent"
        ) ?: ""
        set(value) = sp.edit().putString("live_endpoint_url", value.trim()).apply()

    var voiceName: String
        get() = sp.getString("voice_name", "Puck") ?: "Puck"
        set(value) = sp.edit().putString("voice_name", value.trim().ifEmpty { "Puck" }).apply()

    var assistantName: String
        get() = sp.getString("assistant_name", "Jarvis") ?: "Jarvis"
        set(value) = sp.edit().putString("assistant_name", value.trim().ifEmpty { "Jarvis" }).apply()

    var languageProfile: String
        get() = sp.getString("language_profile", "Auto (Hindi/Hinglish/Urdu/Bangla/Nepali/EN + 70)") ?: "English"
        set(value) = sp.edit().putString("language_profile", value).apply()

    // Fallback provider keys
    var openAiKey: String
        get() = sp.getString("openai_key", "") ?: ""
        set(value) = sp.edit().putString("openai_key", value.trim()).apply()

    var anthropicKey: String
        get() = sp.getString("anthropic_key", "") ?: ""
        set(value) = sp.edit().putString("anthropic_key", value.trim()).apply()

    var xaiKey: String
        get() = sp.getString("xai_key", "") ?: ""
        set(value) = sp.edit().putString("xai_key", value.trim()).apply()

    var customBaseUrl: String
        get() = sp.getString("custom_base_url", "https://api.groq.com/openai/v1") ?: "https://api.groq.com/openai/v1"
        set(value) = sp.edit().putString("custom_base_url", value.trim()).apply()

    var customApiKey: String
        get() = sp.getString("custom_api_key", "") ?: ""
        set(value) = sp.edit().putString("custom_api_key", value.trim()).apply()

    var customModelId: String
        get() = sp.getString("custom_model_id", "openai/gpt-oss-20b") ?: "openai/gpt-oss-20b"
        set(value) = sp.edit().putString("custom_model_id", value.trim()).apply()

    // Liquid Glass UI & Runtime Tuning Sliders
    var glassIntensity: Float
        get() = sp.getFloat("glass_intensity", 0.78f).coerceIn(0.35f, 1.0f)
        set(value) = sp.edit().putFloat("glass_intensity", value.coerceIn(0.35f, 1.0f)).apply()

    var orbScale: Float
        get() = sp.getFloat("orb_scale", 1.0f).coerceIn(0.75f, 1.25f)
        set(value) = sp.edit().putFloat("orb_scale", value.coerceIn(0.75f, 1.25f)).apply()

    var voiceSpeed: Float
        get() = sp.getFloat("voice_speed", 1.0f).coerceIn(0.7f, 1.5f)
        set(value) = sp.edit().putFloat("voice_speed", value.coerceIn(0.7f, 1.5f)).apply()

    var tokenBudgetChars: Int
        get() = sp.getInt("token_budget_chars", 3800).coerceIn(1200, 6000)
        set(value) = sp.edit().putInt("token_budget_chars", value.coerceIn(1200, 6000)).apply()

    // MCP Server (loopback 127.0.0.1 only)
    var mcpServerEnabled: Boolean
        get() = sp.getBoolean("mcp_server_enabled", false)
        set(value) = sp.edit().putBoolean("mcp_server_enabled", value).apply()

    var mcpServerPort: Int
        get() = sp.getInt("mcp_server_port", 8765).coerceIn(1024, 65535)
        set(value) = sp.edit().putInt("mcp_server_port", value.coerceIn(1024, 65535)).apply()

    var mcpBearerToken: String
        get() = sp.getString("mcp_bearer_token", "") ?: ""
        set(value) = sp.edit().putString("mcp_bearer_token", value.trim()).apply()

    init {
        if (mcpBearerToken.isBlank()) {
            mcpBearerToken = generateSecureToken()
        }
    }

    // Outbound MCP Client (OpenDeepX -> external MCP / agy bridge)
    var externalMcpUrl: String
        get() = sp.getString("external_mcp_url", "") ?: ""
        set(value) = sp.edit().putString("external_mcp_url", value.trim()).apply()

    var externalMcpToken: String
        get() = sp.getString("external_mcp_token", "") ?: ""
        set(value) = sp.edit().putString("external_mcp_token", value.trim()).apply()

    fun regenerateMcpToken(): String {
        val next = generateSecureToken()
        mcpBearerToken = next
        return next
    }

    fun activeApiKeyFor(provider: ProviderType): String = when (provider) {
        ProviderType.OPENAI -> openAiKey
        ProviderType.ANTHROPIC -> anthropicKey
        ProviderType.GEMINI -> geminiApiKey
        ProviderType.XAI -> xaiKey
        ProviderType.CUSTOM -> customApiKey
    }

    companion object {
        private const val PREFS_NAME = "opendeepx_secure_prefs"

        val GEMINI_VOICES: List<String> = listOf(
            "Puck", "Charon", "Kore", "Fenrir", "Aoede",
            "Leda", "Orus", "Zephyr", "Callirrhoe", "Autonoe",
            "Enceladus", "Iapetus", "Umbriel", "Algieba", "Despina",
            "Erinome", "Algenib", "Rasalgethi", "Laomedeia", "Achernar",
            "Alnilam", "Schedar", "Gacrux", "Pulcherrima", "Achird",
            "Zubenelgenubi", "Vindemiatrix", "Sadachbia", "Sadaltager", "Sulafat"
        )

        val LANGUAGE_PROFILES: List<String> = listOf(
            "Auto (Hindi/Hinglish/Urdu/Bangla/Nepali/EN + 70)",
            "Hindi / Hinglish",
            "Urdu",
            "Bangla",
            "Nepali",
            "English"
        )

        private fun generateSecureToken(): String {
            val bytes = ByteArray(24)
            SecureRandom().nextBytes(bytes)
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }
    }
}
