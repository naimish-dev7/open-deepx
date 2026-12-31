package com.naimish.opendeepx.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.naimish.opendeepx.model.PersonaStyle
import com.naimish.opendeepx.model.ProviderType
import com.naimish.opendeepx.ui.visual.AccentPalette
import com.naimish.opendeepx.ui.visual.GraphicsQuality
import com.naimish.opendeepx.ui.visual.HeroVisualStyle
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

    // Mark III Visuals & 3D HUD settings
    var heroVisualStyle: HeroVisualStyle
        get() = runCatching {
            HeroVisualStyle.valueOf(sp.getString("hero_visual_style", HeroVisualStyle.DUAL_SWITCH.name)!!)
        }.getOrDefault(HeroVisualStyle.DUAL_SWITCH)
        set(value) = sp.edit().putString("hero_visual_style", value.name).apply()

    var accentPalette: AccentPalette
        get() = runCatching {
            AccentPalette.valueOf(sp.getString("accent_palette", AccentPalette.OBSIDIAN_CYAN.name)!!)
        }.getOrDefault(AccentPalette.OBSIDIAN_CYAN)
        set(value) = sp.edit().putString("accent_palette", value.name).apply()

    var graphicsQuality: GraphicsQuality
        get() = runCatching {
            GraphicsQuality.valueOf(sp.getString("graphics_quality", GraphicsQuality.AUTO.name)!!)
        }.getOrDefault(GraphicsQuality.AUTO)
        set(value) = sp.edit().putString("graphics_quality", value.name).apply()

    var blinkingEnabled: Boolean
        get() = sp.getBoolean("blinking_enabled", true)
        set(value) = sp.edit().putBoolean("blinking_enabled", value).apply()

    var lipSyncEnabled: Boolean
        get() = sp.getBoolean("lip_sync_enabled", true)
        set(value) = sp.edit().putBoolean("lip_sync_enabled", value).apply()

    var floatingMini3d: Boolean
        get() = sp.getBoolean("floating_mini_3d", true)
        set(value) = sp.edit().putBoolean("floating_mini_3d", value).apply()

    var reducedMotion: Boolean
        get() = sp.getBoolean("reduced_motion", false)
        set(value) = sp.edit().putBoolean("reduced_motion", value).apply()

    var compactBubbles: Boolean
        get() = sp.getBoolean("compact_bubbles", false)
        set(value) = sp.edit().putBoolean("compact_bubbles", value).apply()

    var showTokenBadges: Boolean
        get() = sp.getBoolean("show_token_badges", true)
        set(value) = sp.edit().putBoolean("show_token_badges", value).apply()

    var strictCleanMode: Boolean
        get() = sp.getBoolean("strict_clean_mode", false)
        set(value) = sp.edit().putBoolean("strict_clean_mode", value).apply()

    var tokenSaverMode: Boolean
        get() = sp.getBoolean("token_saver_mode", true)
        set(value) = sp.edit().putBoolean("token_saver_mode", value).apply()

    var historyWindow: Int
        get() = sp.getInt("history_window", 8).coerceIn(2, 24)
        set(value) = sp.edit().putInt("history_window", value.coerceIn(2, 24)).apply()

    var fallbackChainEnabled: Boolean
        get() = sp.getBoolean("fallback_chain_enabled", true)
        set(value) = sp.edit().putBoolean("fallback_chain_enabled", value).apply()

    // Safety & confirmation toggles
    var bankAutoPauseEnabled: Boolean
        get() = sp.getBoolean("bank_auto_pause_enabled", true)
        set(value) = sp.edit().putBoolean("bank_auto_pause_enabled", value).apply()

    var confirmSend: Boolean
        get() = sp.getBoolean("confirm_send", true)
        set(value) = sp.edit().putBoolean("confirm_send", value).apply()

    var confirmDelete: Boolean
        get() = sp.getBoolean("confirm_delete", true)
        set(value) = sp.edit().putBoolean("confirm_delete", value).apply()

    var confirmPayment: Boolean
        get() = sp.getBoolean("confirm_payment", true)
        set(value) = sp.edit().putBoolean("confirm_payment", value).apply()

    // Deepx Live Voice settings (editable — defaulted to gemini-3.8-flash)
    var geminiApiKey: String
        get() = sp.getString("gemini_api_key", "") ?: ""
        set(value) = sp.edit().putString("gemini_api_key", value.trim()).apply()

    var geminiModelId: String
        get() = sp.getString("gemini_model_id", "gemini-3.8-flash") ?: "gemini-3.8-flash"
        set(value) = sp.edit().putString("gemini_model_id", value.trim().ifEmpty { "gemini-3.8-flash" }).apply()

    var liveModelId: String
        get() = sp.getString("live_model_id", "models/gemini-3.8-flash") ?: "models/gemini-3.8-flash"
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

    // V5 Movie-JARVIS persona, SFX & Cinema HUD preferences
    var honorific: String
        get() = sp.getString("honorific", "Sir") ?: "Sir"
        set(value) = sp.edit().putString("honorific", value.trim().ifEmpty { "Sir" }).apply()

    var personaStyle: PersonaStyle
        get() = runCatching {
            PersonaStyle.valueOf(sp.getString("persona_style", PersonaStyle.CINEMATIC_CONCISE.name)!!)
        }.getOrDefault(PersonaStyle.CINEMATIC_CONCISE)
        set(value) = sp.edit().putString("persona_style", value.name).apply()

    var sfxEnabled: Boolean
        get() = sp.getBoolean("sfx_enabled", true)
        set(value) = sp.edit().putBoolean("sfx_enabled", value).apply()

    var sfxVolume: Float
        get() = sp.getFloat("sfx_volume", 0.55f).coerceIn(0f, 1f)
        set(value) = sp.edit().putFloat("sfx_volume", value.coerceIn(0f, 1f)).apply()

    var launchInJarvisMode: Boolean
        get() = sp.getBoolean("launch_in_jarvis_mode", false)
        set(value) = sp.edit().putBoolean("launch_in_jarvis_mode", value).apply()

    // V6 Master Edition: Visual Cursor Overlay, Autonomous Agent Loop & Live Tool Calling
    var showAgentCursor: Boolean
        get() = sp.getBoolean("show_agent_cursor", true)
        set(value) = sp.edit().putBoolean("show_agent_cursor", value).apply()

    var autonomousToolLoop: Boolean
        get() = sp.getBoolean("autonomous_tool_loop", true)
        set(value) = sp.edit().putBoolean("autonomous_tool_loop", value).apply()

    var maxAgentSteps: Int
        get() = sp.getInt("max_agent_steps", 5).coerceIn(1, 8)
        set(value) = sp.edit().putInt("max_agent_steps", value.coerceIn(1, 8)).apply()

    var liveToolCallingEnabled: Boolean
        get() = sp.getBoolean("live_tool_calling_enabled", true)
        set(value) = sp.edit().putBoolean("live_tool_calling_enabled", value).apply()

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

    var openRouterApiKey: String
        get() = sp.getString("openrouter_api_key", "") ?: ""
        set(value) = sp.edit().putString("openrouter_api_key", value.trim()).apply()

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

    // Background Wake-Word & Master Phone Control preferences
    var wakeWordEnabled: Boolean
        get() = sp.getBoolean("wake_word_enabled", false)
        set(value) = sp.edit().putBoolean("wake_word_enabled", value).apply()

    var wakePhrasesCsv: String
        get() = sp.getString(
            "wake_phrases_csv",
            "wake up daddy's home,wake up daddys home,daddy's home,hey jarvis,wake up jarvis,jarvis"
        ) ?: "wake up daddy's home,hey jarvis,jarvis"
        set(value) = sp.edit().putString("wake_phrases_csv", value.trim()).apply()

    var wakeGreeting: String
        get() = sp.getString("wake_greeting", "Systems online, Sir. Standing by.") ?: "Systems online, Sir. Standing by."
        set(value) = sp.edit().putString("wake_greeting", value.trim()).apply()

    var wakeCooldownMs: Long
        get() = sp.getLong("wake_cooldown_ms", 1100L).coerceIn(500L, 3000L)
        set(value) = sp.edit().putLong("wake_cooldown_ms", value.coerceIn(500L, 3000L)).apply()

    var scrollDurationMs: Long
        get() = sp.getLong("scroll_duration_ms", 260L).coerceIn(150L, 650L)
        set(value) = sp.edit().putLong("scroll_duration_ms", value.coerceIn(150L, 650L)).apply()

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
