package com.naimish.opendeepx.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.accessibility.ActionCursorOverlay
import com.naimish.opendeepx.accessibility.ActionDispatcher
import com.naimish.opendeepx.accessibility.OpenDeepXAccessibilityService
import com.naimish.opendeepx.ai.AiRouter
import com.naimish.opendeepx.data.AgentPrefs
import com.naimish.opendeepx.data.LocalStore
import com.naimish.opendeepx.mcp.McpClient
import com.naimish.opendeepx.mcp.McpServerService
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.PersonaStyle
import com.naimish.opendeepx.model.ProviderType
import com.naimish.opendeepx.ui.audio.JarvisSfx
import com.naimish.opendeepx.ui.visual.AccentPalette
import com.naimish.opendeepx.ui.visual.AgentVisualHub
import com.naimish.opendeepx.ui.visual.AgentVisualMode
import com.naimish.opendeepx.ui.visual.Fireball3D
import com.naimish.opendeepx.ui.visual.GraphicsQuality
import com.naimish.opendeepx.ui.visual.HeroVisualStyle
import com.naimish.opendeepx.ui.visual.HoloFigure3D
import com.naimish.opendeepx.voice.LiveVoiceService
import com.naimish.opendeepx.voice.WakeWordService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Clean zero-emoji Settings screen organized into 6 grouped obsidian glass cards:
 *  1. VISUALS & 3D HUD (Fireball/Figure/Both, Accent Palette, Graphics Quality, 7 toggles, Live Preview)
 *  2. AI PROVIDERS & TOKEN SAVER (5-provider cards, editable Gemini 3.8 Flash, honest Test Gemini / Test Custom, Fetch Models)
 *  2B. LIVE VOICE, DIAGNOSTICS & PERSONA (Live WS diagnostics, PCM playback/mic counters, SFX, Honorific, Cinema HUD)
 *  3. WAKE WORD & HARDWARE CONTROL (fixed single Armed/Paused badge, multiline wake phrases, sliders)
 *  4. PERMISSIONS & SAFETY (Android 13+ checklist, Bank Auto-Pause, Send/Delete/Pay confirmation toggles)
 *  5. MCP / CONNECT TO AGY (loopback server, masked token, Copy agy Config, audit log, External MCP test)
 */
@Composable
fun SettingsScreen(
    activeProvider: ProviderType,
    onProviderChanged: (ProviderType) -> Unit,
    onRequestMicPermission: () -> Unit,
    onEnterJarvisMode: () -> Unit,
    onClearAllStorage: () -> Unit
) {
    val context = LocalContext.current
    val prefs = OpenDeepXApp.instance.prefs
    val scope = rememberCoroutineScope()

    val visual by AgentVisualHub.state.collectAsState()
    val mcpRunning by AgentStateHub.mcpRunning.collectAsState()
    val mcpLogs by AgentStateHub.mcpLogs.collectAsState()
    val wakeRunning by AgentStateHub.wakeWordRunning.collectAsState()
    val pausedForBanking by AgentStateHub.pausedForBanking.collectAsState()
    val liveDiag by AgentStateHub.liveDiag.collectAsState()
    val liveConnected by AgentStateHub.liveConnected.collectAsState()

    var glassIntensity by remember { mutableFloatStateOf(prefs.glassIntensity) }
    var orbScale by remember { mutableFloatStateOf(prefs.orbScale) }
    var voiceSpeed by remember { mutableFloatStateOf(prefs.voiceSpeed) }
    var tokenBudget by remember { mutableIntStateOf(prefs.tokenBudgetChars) }
    var historyWindow by remember { mutableIntStateOf(prefs.historyWindow) }

    val audioMgr = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var mediaVolume by remember { mutableFloatStateOf(audioMgr.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat()) }
    val canWriteSettings = Settings.System.canWrite(context)
    var brightness by remember {
        val raw = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(140)
        mutableFloatStateOf((raw / 255f).coerceIn(0.05f, 1.0f))
    }
    var scrollDuration by remember { mutableFloatStateOf(prefs.scrollDurationMs.toFloat()) }
    var wakeCooldown by remember { mutableFloatStateOf(prefs.wakeCooldownMs.toFloat()) }
    var wakePhrases by remember { mutableStateOf(prefs.wakePhrasesCsv) }
    var wakeGreeting by remember { mutableStateOf(prefs.wakeGreeting) }

    var geminiKey by remember { mutableStateOf(prefs.geminiApiKey) }
    var geminiModelId by remember { mutableStateOf(prefs.geminiModelId) }
    var openRouterKey by remember { mutableStateOf(prefs.openRouterApiKey) }
    var liveModelId by remember { mutableStateOf(prefs.liveModelId) }
    var liveEndpoint by remember { mutableStateOf(prefs.liveEndpointUrl) }
    var voiceName by remember { mutableStateOf(prefs.voiceName) }
    var assistantName by remember { mutableStateOf(prefs.assistantName) }
    var honorific by remember { mutableStateOf(prefs.honorific) }
    var personaStyle by remember { mutableStateOf(prefs.personaStyle) }
    var sfxEnabled by remember { mutableStateOf(prefs.sfxEnabled) }
    var sfxVolume by remember { mutableFloatStateOf(prefs.sfxVolume) }
    var launchInJarvisMode by remember { mutableStateOf(prefs.launchInJarvisMode) }
    var showAgentCursor by remember { mutableStateOf(prefs.showAgentCursor) }
    var autonomousToolLoop by remember { mutableStateOf(prefs.autonomousToolLoop) }
    var maxAgentSteps by remember { mutableIntStateOf(prefs.maxAgentSteps) }
    var liveToolCallingEnabled by remember { mutableStateOf(prefs.liveToolCallingEnabled) }
    var languageProfile by remember { mutableStateOf(prefs.languageProfile) }

    var openAiKey by remember { mutableStateOf(prefs.openAiKey) }
    var anthropicKey by remember { mutableStateOf(prefs.anthropicKey) }
    var xaiKey by remember { mutableStateOf(prefs.xaiKey) }
    var customBaseUrl by remember { mutableStateOf(prefs.customBaseUrl) }
    var customApiKey by remember { mutableStateOf(prefs.customApiKey) }
    var customModelId by remember { mutableStateOf(prefs.customModelId) }
    var showKeys by remember { mutableStateOf(false) }
    var keyTestStatus by remember { mutableStateOf("") }
    var keyTestExpanded by remember { mutableStateOf(false) }
    var liveErrorExpanded by remember { mutableStateOf(false) }
    var offlineTtsStatus by remember { mutableStateOf("") }
    var offlineTtsReady by remember { mutableStateOf(false) }
    var fetchedModels by remember { mutableStateOf<List<String>>(emptyList()) }

    val offlineTts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                runCatching { instance?.language = Locale.US }
                offlineTtsReady = true
            }
        }
        instance
    }
    DisposableEffect(offlineTts) {
        onDispose {
            runCatching { offlineTts.stop(); offlineTts.shutdown() }
        }
    }

    var bankAutoPause by remember { mutableStateOf(prefs.bankAutoPauseEnabled) }
    var confirmSend by remember { mutableStateOf(prefs.confirmSend) }
    var confirmDelete by remember { mutableStateOf(prefs.confirmDelete) }
    var confirmPayment by remember { mutableStateOf(prefs.confirmPayment) }

    var mcpPortText by remember { mutableStateOf(prefs.mcpServerPort.toString()) }
    var mcpToken by remember { mutableStateOf(prefs.mcpBearerToken) }
    var showToken by remember { mutableStateOf(false) }
    var localMcpTestStatus by remember { mutableStateOf("") }
    var externalMcpUrl by remember { mutableStateOf(prefs.externalMcpUrl) }
    var externalMcpToken by remember { mutableStateOf(prefs.externalMcpToken) }
    var externalTestStatus by remember { mutableStateOf("") }

    var previewRunning by remember { mutableStateOf(false) }

    fun copyText(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    val micOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val overlayOk = Settings.canDrawOverlays(context)
    val accOk = OpenDeepXAccessibilityService.instance != null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OpenDeepXMark(size = 28.dp, tint = visual.palette.primary)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Cockpit Settings", style = MaterialTheme.typography.titleMedium)
                    Text("V6 Master  |  Pure Kotlin  |  Zero Emoji", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // 1. VISUALS & 3D HUD
        item {
            SettingsGroupCard("Visuals & 3D HUD", "Live Fireball, holographic figure, quality & toggles", glassIntensity) {
                // Live compact 3D preview stage right inside Settings
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(DeepXColors.BgMid)
                ) {
                    if (visual.heroStyle == HeroVisualStyle.FIREBALL) {
                        Fireball3D(telemetry = visual, size = 136.dp)
                    } else if (visual.heroStyle == HeroVisualStyle.HOLO_FIGURE) {
                        HoloFigure3D(telemetry = visual, size = 140.dp)
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Fireball3D(telemetry = visual, size = 114.dp)
                            HoloFigure3D(telemetry = visual, size = 120.dp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (previewRunning) return@Button
                        previewRunning = true
                        scope.launch {
                            listOf(
                                AgentVisualMode.IDLE to "idle",
                                AgentVisualMode.LISTENING to "mic",
                                AgentVisualMode.THINKING to "think",
                                AgentVisualMode.SPEAKING to "tts",
                                AgentVisualMode.ACTING to "screen_tap"
                            ).forEach { (m, t) ->
                                AgentVisualHub.setMode(m, t)
                                AgentVisualHub.setSpeechLevel(if (m == AgentVisualMode.SPEAKING) 0.85f else 0f)
                                AgentVisualHub.setMicLevel(if (m == AgentVisualMode.LISTENING) 0.78f else 0f)
                                delay(1300L)
                            }
                            AgentVisualHub.setSpeechLevel(0f)
                            AgentVisualHub.setMicLevel(0f)
                            AgentVisualHub.setMode(AgentVisualMode.IDLE)
                            previewRunning = false
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = visual.palette.primary, contentColor = Color(0xFF04101C)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (previewRunning) "Previewing: ${visual.mode.label}" else "Live Preview (All 5 States)", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }

                Spacer(Modifier.height(12.dp))
                Text("Hero Visual", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    HeroVisualStyle.entries.forEach { st ->
                        val sel = visual.heroStyle == st
                        SelectorPill(st.label, sel, visual.palette.primary, Modifier.weight(1f)) {
                            prefs.heroVisualStyle = st
                            AgentVisualHub.update { it.copy(heroStyle = st) }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("Accent Theme", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccentPalette.entries.forEach { pal ->
                        val sel = visual.palette == pal
                        SelectorPill(pal.label, sel, pal.primary) {
                            prefs.accentPalette = pal
                            AgentVisualHub.update { it.copy(palette = pal) }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text("Graphics Quality", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    GraphicsQuality.entries.forEach { q ->
                        val sel = visual.quality == q
                        SelectorPill(q.label, sel, visual.palette.primary, Modifier.weight(1f)) {
                            prefs.graphicsQuality = q
                            AgentVisualHub.update { it.copy(quality = q) }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                LiquidGlassSlider("Glass Glow & Frost", "${(glassIntensity * 100).roundToInt()}%", glassIntensity, 0.35f..1.0f, visual.palette.primary, glassIntensity, {
                    glassIntensity = it; prefs.glassIntensity = it; DeepXVisualState.setGlassIntensity(it)
                })
                Spacer(Modifier.height(10.dp))
                LiquidGlassSlider("Hero 3D Scale", "${"%.2f".format(orbScale)}x", orbScale, 0.75f..1.25f, visual.palette.secondary, glassIntensity, {
                    orbScale = it; prefs.orbScale = it; DeepXVisualState.setOrbScale(it)
                })

                Spacer(Modifier.height(10.dp))
                ToggleRow("Figure Blinking", visual.blinkingEnabled) { prefs.blinkingEnabled = it; AgentVisualHub.update { s -> s.copy(blinkingEnabled = it) } }
                ToggleRow("Figure Lip / Core Voice Sync", visual.lipSyncEnabled) { prefs.lipSyncEnabled = it; AgentVisualHub.update { s -> s.copy(lipSyncEnabled = it) } }
                ToggleRow("Show Floating Mini 3D Pill", visual.floatingMini3d) { prefs.floatingMini3d = it; AgentVisualHub.update { s -> s.copy(floatingMini3d = it) } }
                ToggleRow("Reduced Motion", visual.reducedMotion) { prefs.reducedMotion = it; AgentVisualHub.update { s -> s.copy(reducedMotion = it) } }
                ToggleRow("Compact Chat Bubbles", visual.compactBubbles) { prefs.compactBubbles = it; AgentVisualHub.update { s -> s.copy(compactBubbles = it) } }
                ToggleRow("Show Token Usage Badges", visual.showTokenBadges) { prefs.showTokenBadges = it; AgentVisualHub.update { s -> s.copy(showTokenBadges = it) } }
                ToggleRow("Show On-Screen Agent Cursor", showAgentCursor) { showAgentCursor = it; prefs.showAgentCursor = it }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        if (!Settings.canDrawOverlays(context)) {
                            Toast.makeText(context, "Grant Display Over Other Apps first", Toast.LENGTH_SHORT).show()
                        } else {
                            val dm = context.resources.displayMetrics
                            ActionCursorOverlay.showTap(context, dm.widthPixels * 0.5f, dm.heightPixels * 0.42f, "TARGET LOCK")
                            scope.launch {
                                delay(780L)
                                ActionCursorOverlay.showTrail(
                                    context,
                                    dm.widthPixels * 0.25f,
                                    dm.heightPixels * 0.65f,
                                    dm.widthPixels * 0.75f,
                                    dm.heightPixels * 0.35f,
                                    "SWIPE TEST"
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.75.dp, visual.palette.primary.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Test Cursor Tap & Swipe Overlay", color = visual.palette.primary, fontSize = 11.5.sp)
                }
                Spacer(Modifier.height(6.dp))
                ToggleRow("Strict Clean Mode", visual.strictCleanMode) { prefs.strictCleanMode = it; AgentVisualHub.update { s -> s.copy(strictCleanMode = it) } }
            }
        }

        // 2. AI PROVIDERS & TOKEN SAVER
        item {
            SettingsGroupCard("AI Providers & Token Saver", "Encrypted keys, Gemini 3.8 Flash & fallback chain", glassIntensity) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProviderType.entries.forEach { p ->
                        val active = p == activeProvider
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(RoundedCornerShape(16.dp), glassIntensity, active, if (active) 4.dp else 0.dp)
                                .clickable { onProviderChanged(p) }
                                .padding(horizontal = 13.dp, vertical = 10.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(providerDotColor(p)))
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(p.label, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            if (p == ProviderType.GEMINI) geminiModelId else if (p == ProviderType.CUSTOM) customModelId else p.defaultModel,
                                            color = DeepXColors.InkDim, fontFamily = FontFamily.Monospace, fontSize = 10.sp
                                        )
                                    }
                                }
                                Text(if (active) "Active" else "Select", color = if (active) visual.palette.primary else DeepXColors.InkDim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                ToggleRow("Token Saver Mode (2.5k-3.5k cap)", visual.tokenSaverMode) {
                    prefs.tokenSaverMode = it; AgentVisualHub.update { s -> s.copy(tokenSaverMode = it) }
                }
                ToggleRow("Auto Fallback Chain (404/429/503)", visual.fallbackChainEnabled) {
                    prefs.fallbackChainEnabled = it; AgentVisualHub.update { s -> s.copy(fallbackChainEnabled = it) }
                }
                ToggleRow("Autonomous Tool Loop (Phone Actions)", autonomousToolLoop) {
                    autonomousToolLoop = it; prefs.autonomousToolLoop = it
                }
                if (autonomousToolLoop) {
                    Spacer(Modifier.height(6.dp))
                    LiquidGlassSlider("Max Agent Steps", "$maxAgentSteps steps", maxAgentSteps.toFloat(), 1f..8f, visual.palette.primary, glassIntensity, {
                        val v = it.roundToInt(); maxAgentSteps = v; prefs.maxAgentSteps = v
                    })
                }
                Spacer(Modifier.height(8.dp))
                LiquidGlassSlider("History Window", "$historyWindow turns", historyWindow.toFloat(), 2f..24f, visual.palette.primary, glassIntensity, {
                    val v = it.roundToInt(); historyWindow = v; prefs.historyWindow = v; AgentVisualHub.update { s -> s.copy(historyWindow = v) }
                })
                Spacer(Modifier.height(8.dp))
                LiquidGlassSlider("Screen Token Budget", "$tokenBudget ch", tokenBudget.toFloat(), 1200f..6000f, DeepXColors.AmberShield, glassIntensity, {
                    val c = it.roundToInt(); tokenBudget = c; prefs.tokenBudgetChars = c
                })

                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Provider Keys", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                    TonalChip(if (showKeys) "Hide keys" else "Show keys") { showKeys = !showKeys }
                }
                Spacer(Modifier.height(6.dp))
                FieldBox("Gemini Model ID (editable)", geminiModelId, mono = true) { geminiModelId = it; prefs.geminiModelId = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Gemini API Key", geminiKey, secret = !showKeys) { geminiKey = it; prefs.geminiApiKey = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("OpenRouter API Key (:free fallback)", openRouterKey, secret = !showKeys) { openRouterKey = it; prefs.openRouterApiKey = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("OpenAI API Key", openAiKey, secret = !showKeys) { openAiKey = it; prefs.openAiKey = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Anthropic API Key", anthropicKey, secret = !showKeys) { anthropicKey = it; prefs.anthropicKey = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("xAI Grok API Key", xaiKey, secret = !showKeys) { xaiKey = it; prefs.xaiKey = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Custom Base URL (OpenRouter / Groq / Local)", customBaseUrl, mono = true) { customBaseUrl = it; prefs.customBaseUrl = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Custom Model ID", customModelId, mono = true) { customModelId = it; prefs.customModelId = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Custom API Key", customApiKey, secret = !showKeys) { customApiKey = it; prefs.customApiKey = it }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            keyTestStatus = "Testing Gemini ($geminiModelId)..."
                            keyTestExpanded = false
                            scope.launch {
                                val r = AiRouter.chat(prefs, "Reply with OK.", "[ping]", ProviderType.GEMINI, allowFallback = false)
                                keyTestStatus = if (r.ok) "Gemini OK (HTTP ${r.httpCode}): ${r.text}" else "Gemini Error (HTTP ${r.httpCode}): ${r.text}"
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = visual.palette.primary, contentColor = Color(0xFF04101C)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Test Gemini", fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            keyTestStatus = "Testing Custom / Groq ($customModelId)..."
                            keyTestExpanded = false
                            scope.launch {
                                val r = AiRouter.chat(prefs, "Reply with OK.", "[ping]", ProviderType.CUSTOM, allowFallback = false)
                                keyTestStatus = if (r.ok) "Custom OK (HTTP ${r.httpCode}): ${r.text}" else "Custom Error (HTTP ${r.httpCode}): ${r.text}"
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.75.dp, visual.palette.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Test Custom / Groq", color = visual.palette.primary, fontSize = 11.sp, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val list = AiRouter.fetchModels(prefs, activeProvider)
                            fetchedModels = list
                            keyTestStatus = if (list.isEmpty()) "No models returned for ${activeProvider.label} (check key / URL)." else "Fetched ${list.size} models for ${activeProvider.label}."
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.75.dp, DeepXColors.Hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Fetch Models (${activeProvider.label.substringBefore(" /")})", color = DeepXColors.InkSoft, fontSize = 11.5.sp)
                }
                if (keyTestStatus.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(DeepXColors.BgMid)
                            .clickable { keyTestExpanded = !keyTestExpanded }
                            .padding(10.dp)
                    ) {
                        Column {
                            Text(
                                text = keyTestStatus,
                                color = if (keyTestStatus.contains("Error")) DeepXColors.CoralStop else DeepXColors.InkSoft,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                maxLines = if (keyTestExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (keyTestExpanded) Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()) else Modifier
                            )
                            Spacer(Modifier.height(5.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    if (keyTestExpanded) "Collapse" else "Expand",
                                    color = visual.palette.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Copy",
                                    color = visual.palette.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { copyText("Provider Test Output", keyTestStatus) }
                                )
                            }
                        }
                    }
                }
                if (fetchedModels.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        fetchedModels.take(10).forEach { m ->
                            TonalChip(m.take(22)) {
                                when (activeProvider) {
                                    ProviderType.GEMINI -> { geminiModelId = m; prefs.geminiModelId = m }
                                    ProviderType.CUSTOM -> { customModelId = m; prefs.customModelId = m }
                                    else -> Unit
                                }
                                Toast.makeText(context, "Selected $m", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
        }

        // 2B. LIVE VOICE, DIAGNOSTICS & JARVIS PERSONA
        item {
            val diagColor = when (liveDiag.wsState) {
                "READY", "AUDIO_RX" -> DeepXColors.EmeraldLive
                "CONNECTING", "SETUP_SENT" -> DeepXColors.AmberShield
                "ERROR", "CLOSED" -> DeepXColors.CoralStop
                else -> DeepXColors.InkSoft
            }
            SettingsGroupCard("Live Voice, Diagnostics & Persona", "Real Gemini PCM stream, SFX & Movie-JARVIS HUD", glassIntensity) {
                // Live WebSocket Diagnostics box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DeepXColors.BgMid)
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(diagColor))
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = buildString {
                                        append(liveDiag.wsState)
                                        liveDiag.lastCloseCode?.let { append(" ($it)") }
                                    },
                                    color = diagColor,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = if (liveConnected) "LIVE LINK" else "STANDBY",
                                color = if (liveConnected) DeepXColors.EmeraldLive else DeepXColors.InkDim,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(liveDiag.detail, color = DeepXColors.InkSoft, fontSize = 11.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("PCM RX: ${liveDiag.pcmChunksRx}", color = DeepXColors.InkDim, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                            Text("MIC TX: ${liveDiag.micChunksTx}", color = DeepXColors.InkDim, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                            Text("${liveDiag.sampleRateHz} Hz", color = DeepXColors.InkDim, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Voice: ${liveDiag.activeVoice.ifBlank { voiceName }}", color = DeepXColors.InkSoft, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                            Text("Tools: ${liveDiag.toolCallsExecuted}${if (liveDiag.lastToolName.isNotBlank()) " (${liveDiag.lastToolName})" else ""}", color = DeepXColors.InkSoft, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        }
                        if (liveDiag.lastUserTranscript.isNotBlank()) {
                            Text(
                                "Heard: ${liveDiag.lastUserTranscript}",
                                color = DeepXColors.InkDim,
                                fontSize = 10.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Model: ${liveDiag.activeModel.ifBlank { liveModelId }.removePrefix("models/")}",
                            color = DeepXColors.InkDim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (liveDiag.lastErrorFull.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DeepXColors.DangerDim)
                                    .clickable { liveErrorExpanded = !liveErrorExpanded }
                                    .padding(9.dp)
                            ) {
                                Column {
                                    Text(
                                        text = liveDiag.lastErrorFull,
                                        color = DeepXColors.Ink,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        maxLines = if (liveErrorExpanded) Int.MAX_VALUE else 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = if (liveErrorExpanded) Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()) else Modifier
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(
                                            if (liveErrorExpanded) "Collapse" else "Tap to expand full error",
                                            color = visual.palette.primary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Copy Error",
                                            color = visual.palette.primary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable { copyText("Gemini Live Error", liveDiag.lastErrorFull) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            onRequestMicPermission()
                            offlineTtsStatus = ""
                            AgentVisualHub.setMode(AgentVisualMode.LISTENING, "live_test")
                            ContextCompat.startForegroundService(
                                context,
                                Intent(context, LiveVoiceService::class.java).setAction(LiveVoiceService.ACTION_TEST_GREETING)
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = visual.palette.primary, contentColor = Color(0xFF04101C)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Test Live Voice (Gemini)", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            if (offlineTtsReady) {
                                runCatching {
                                    offlineTts.setSpeechRate(prefs.voiceSpeed.coerceIn(0.75f, 1.4f))
                                    offlineTts.speak(prefs.wakeGreeting, TextToSpeech.QUEUE_FLUSH, null, "offline_test")
                                }
                                offlineTtsStatus = "Played offline Android TTS fallback (not Gemini Live)."
                            } else {
                                offlineTtsStatus = "Android TTS engine still initializing."
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.75.dp, DeepXColors.Hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Test Offline Greeting (Android TTS)", color = DeepXColors.InkSoft, fontSize = 11.5.sp)
                    }
                }
                if (offlineTtsStatus.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(offlineTtsStatus, color = DeepXColors.InkDim, fontSize = 10.sp)
                }

                Spacer(Modifier.height(10.dp))
                FieldBox("Live Model ID (editable)", liveModelId, mono = true) { liveModelId = it; prefs.liveModelId = it }
                Spacer(Modifier.height(3.dp))
                Text(
                    "Copy the active Live / native-audio model ID from Google AI Studio.",
                    color = DeepXColors.InkDim,
                    fontSize = 10.sp
                )
                Spacer(Modifier.height(6.dp))
                FieldBox("Live WebSocket Endpoint", liveEndpoint, mono = true) { liveEndpoint = it; prefs.liveEndpointUrl = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Voice Name (editable)", voiceName) { voiceName = it; prefs.voiceName = it }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Puck", "Charon", "Orus", "Kore", "Fenrir", "Aoede", "Zephyr", "Leda", "Umbriel", "Sulafat").forEach { v ->
                        SelectorPill(v, v.equals(voiceName, ignoreCase = true), visual.palette.primary) {
                            voiceName = v; prefs.voiceName = v
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AgentPrefs.LANGUAGE_PROFILES.forEach { lp ->
                        SelectorPill(lp, lp == languageProfile, DeepXColors.EmeraldLive) {
                            languageProfile = lp; prefs.languageProfile = lp
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Movie-JARVIS Persona & SFX", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        FieldBox("Assistant Name", assistantName) { assistantName = it; prefs.assistantName = it }
                    }
                    Box(modifier = Modifier.weight(0.8f)) {
                        FieldBox("Honorific", honorific) { honorific = it; prefs.honorific = it }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PersonaStyle.entries.forEach { ps ->
                        SelectorPill(ps.label, ps == personaStyle, visual.palette.primary) {
                            personaStyle = ps; prefs.personaStyle = ps
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(personaStyle.desc, color = DeepXColors.InkDim, fontSize = 10.sp)

                Spacer(Modifier.height(10.dp))
                ToggleRow("Live Voice Tool Calling (Gemini)", liveToolCallingEnabled) {
                    liveToolCallingEnabled = it; prefs.liveToolCallingEnabled = it
                }
                ToggleRow("Sci-Fi Micro-SFX (procedural)", sfxEnabled) { sfxEnabled = it; prefs.sfxEnabled = it }
                Spacer(Modifier.height(6.dp))
                LiquidGlassSlider("SFX Volume", "${(sfxVolume * 100).roundToInt()}%", sfxVolume, 0f..1f, visual.palette.primary, glassIntensity, {
                    sfxVolume = it; prefs.sfxVolume = it
                })
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalChip("Preview Wake Chime") { JarvisSfx.play(JarvisSfx.Effect.WAKE_CHIME) }
                    TonalChip("Preview Action Lock") { JarvisSfx.play(JarvisSfx.Effect.ACTION_LOCK) }
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow("Launch into Jarvis Mode", launchInJarvisMode) { launchInJarvisMode = it; prefs.launchInJarvisMode = it }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onEnterJarvisMode,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.75.dp, visual.palette.primary.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enter Jarvis Cinema HUD", color = visual.palette.primary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }
        }

        // 3. WAKE WORD & HARDWARE CONTROL (bug-fixed single badge + multiline phrases!)
        item {
            SettingsGroupCard("Wake Word & Hardware Control", "Background listener & live system sliders", glassIntensity) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    // Single clean status pill (fixes duplicate "Armed · Armed" bug)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (wakeRunning) DeepXColors.EmeraldDim else Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(if (wakeRunning) DeepXColors.EmeraldLive else DeepXColors.InkDim))
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = if (wakeRunning) "Armed" else "Paused",
                                color = if (wakeRunning) DeepXColors.EmeraldLive else DeepXColors.InkSoft,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Switch(
                        checked = wakeRunning,
                        onCheckedChange = { enable ->
                            prefs.wakeWordEnabled = enable
                            val svc = Intent(context, WakeWordService::class.java)
                            if (enable) {
                                onRequestMicPermission()
                                ContextCompat.startForegroundService(context, svc)
                            } else {
                                context.stopService(svc)
                            }
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = DeepXColors.BgTop, checkedTrackColor = DeepXColors.EmeraldLive)
                    )
                }

                Spacer(Modifier.height(10.dp))
                // Multiline wake phrases field so "wake up daddys home" NEVER clips!
                FieldBox("Wake Phrases (comma-separated)", wakePhrases, singleLine = false, maxLines = 3) {
                    wakePhrases = it; prefs.wakePhrasesCsv = it
                }
                Spacer(Modifier.height(8.dp))
                FieldBox("Spoken Greeting (TTS)", wakeGreeting) { wakeGreeting = it; prefs.wakeGreeting = it }
                Spacer(Modifier.height(10.dp))
                LiquidGlassSlider("Wake Restart Pace", "${"%.1f".format(wakeCooldown / 1000f)}s", wakeCooldown, 500f..3000f, visual.palette.primary, glassIntensity, {
                    wakeCooldown = it; prefs.wakeCooldownMs = it.toLong()
                })
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onRequestMicPermission()
                        ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java).setAction(WakeWordService.ACTION_SIMULATE))
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = visual.palette.primary, contentColor = Color(0xFF04101C)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Test Wake Word", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                }

                Spacer(Modifier.height(14.dp))
                LiquidGlassSlider("Live Voice Speed", "${"%.1f".format(voiceSpeed)}x", voiceSpeed, 0.7f..1.5f, DeepXColors.EmeraldLive, glassIntensity, {
                    voiceSpeed = it; prefs.voiceSpeed = it
                })
                Spacer(Modifier.height(10.dp))
                LiquidGlassSlider("Media Volume", "${(mediaVolume * 100).roundToInt()}%", mediaVolume, 0f..1f, DeepXColors.EmeraldLive, glassIntensity, { v ->
                    mediaVolume = v
                    runCatching { audioMgr.setStreamVolume(AudioManager.STREAM_MUSIC, (v * maxVol).roundToInt().coerceIn(0, maxVol), 0) }
                })
                Spacer(Modifier.height(10.dp))
                LiquidGlassSlider("Screen Brightness", "${(brightness * 100).roundToInt()}%", brightness, 0.05f..1f, DeepXColors.AmberShield, glassIntensity, { v ->
                    brightness = v
                    if (Settings.System.canWrite(context)) {
                        runCatching { Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (v * 255f).roundToInt().coerceIn(10, 255)) }
                    }
                })
                if (!canWriteSettings) {
                    Spacer(Modifier.height(6.dp))
                    TonalChip("Allow Brightness Control") {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")))
                    }
                }
                Spacer(Modifier.height(10.dp))
                LiquidGlassSlider("Scroll & Gesture Speed", "${scrollDuration.roundToInt()} ms", scrollDuration, 150f..650f, DeepXColors.ElectricBlue, glassIntensity, {
                    scrollDuration = it; prefs.scrollDurationMs = it.toLong()
                })
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MasterActionChip("Back", Modifier.weight(1f), visual.palette.primary) { ActionDispatcher.executeAction(context, "back", JSONObject()) }
                        MasterActionChip("Home", Modifier.weight(1f), visual.palette.primary) { ActionDispatcher.executeAction(context, "home", JSONObject()) }
                        MasterActionChip("Recents", Modifier.weight(1f), visual.palette.primary) { ActionDispatcher.executeAction(context, "recents", JSONObject()) }
                        MasterActionChip("Down", Modifier.weight(1f), visual.palette.primary) { ActionDispatcher.executeAction(context, "scroll", JSONObject().put("direction", "down")) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MasterActionChip("Up", Modifier.weight(1f), visual.palette.primary) { ActionDispatcher.executeAction(context, "scroll", JSONObject().put("direction", "up")) }
                        MasterActionChip(if (pausedForBanking) "Resume" else "Bank Pause", Modifier.weight(1.2f), DeepXColors.AmberShield) {
                            AgentStateHub.setPausedForBanking(!pausedForBanking)
                        }
                        MasterActionChip("STOP ALL", Modifier.weight(1.3f), DeepXColors.CoralStop) {
                            AgentStateHub.setStopKillSwitch(true)
                            AgentVisualHub.setMode(AgentVisualMode.IDLE)
                            context.stopService(Intent(context, LiveVoiceService::class.java))
                            context.stopService(Intent(context, WakeWordService::class.java))
                            context.stopService(Intent(context, McpServerService::class.java))
                            Toast.makeText(context, "All services stopped", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }

        // 4. PERMISSIONS & SAFETY
        item {
            SettingsGroupCard("Permissions & Safety", "Android 13+ checklist & confirmation guardrails", glassIntensity) {
                PermissionRow("Microphone", micOk) { onRequestMicPermission() }
                PermissionRow("Display Over Other Apps", overlayOk) {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                }
                PermissionRow("Allow Restricted Settings (App Info)", false, actionLabel = "Open") {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }
                PermissionRow("Accessibility Screen Control", accOk) {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow("Banking / UPI Auto-Pause", bankAutoPause) { bankAutoPause = it; prefs.bankAutoPauseEnabled = it }
                ToggleRow("Confirm Before Send", confirmSend) { confirmSend = it; prefs.confirmSend = it }
                ToggleRow("Confirm Before Delete", confirmDelete) { confirmDelete = it; prefs.confirmDelete = it }
                ToggleRow("Confirm Before Payment", confirmPayment) { confirmPayment = it; prefs.confirmPayment = it }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val bundle = LocalStore.buildDiagnosticsBundle(context, prefs)
                            copyText("Diagnostics JSON (redacted)", bundle)
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.75.dp, visual.palette.primary.copy(alpha = 0.55f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Export Diagnostics", color = visual.palette.primary, fontSize = 11.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            onClearAllStorage()
                            Toast.makeText(context, "Stored chat & history cleared", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.75.dp, DeepXColors.CoralStop.copy(alpha = 0.55f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Clear Chat Store", color = DeepXColors.CoralStop, fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }

        // 5. MCP / CONNECT TO AGY
        item {
            val port = mcpPortText.toIntOrNull()?.coerceIn(1024, 65535) ?: prefs.mcpServerPort
            val endpoint = "http://127.0.0.1:$port/mcp"
            val agyCmd = "agy mcp add --type http --header \"Authorization: Bearer $mcpToken\" open-deepx $endpoint"

            SettingsGroupCard("MCP / Connect to agy", "19 tools  |  3 resources  |  Bearer protected", glassIntensity) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (mcpRunning) DeepXColors.EmeraldDim else Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(if (mcpRunning) DeepXColors.EmeraldLive else DeepXColors.InkDim))
                            Spacer(Modifier.width(7.dp))
                            Text("127.0.0.1:$port", color = if (mcpRunning) DeepXColors.EmeraldLive else DeepXColors.InkSoft, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Switch(
                        checked = mcpRunning,
                        onCheckedChange = { enable ->
                            prefs.mcpServerPort = port
                            prefs.mcpServerEnabled = enable
                            val svc = Intent(context, McpServerService::class.java)
                            if (enable) ContextCompat.startForegroundService(context, svc) else context.stopService(svc)
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = DeepXColors.BgTop, checkedTrackColor = DeepXColors.EmeraldLive)
                    )
                }
                Spacer(Modifier.height(8.dp))
                FieldBox("Loopback Port", mcpPortText, mono = true) { v ->
                    mcpPortText = v.filter { it.isDigit() }.take(5)
                    mcpPortText.toIntOrNull()?.let { prefs.mcpServerPort = it }
                }
                Spacer(Modifier.height(6.dp))
                Text(endpoint, color = visual.palette.primary, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp)
                Spacer(Modifier.height(4.dp))
                Text("Token: ${if (showToken) mcpToken else "*".repeat(16)}", color = DeepXColors.InkSoft, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalChip(if (showToken) "Hide" else "Show") { showToken = !showToken }
                    TonalChip("Copy") { copyText("MCP Bearer Token", mcpToken) }
                    TonalChip("Regenerate") {
                        mcpToken = prefs.regenerateMcpToken()
                        Toast.makeText(context, "Token regenerated", Toast.LENGTH_SHORT).show()
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { copyText("agy MCP Config", agyCmd) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = visual.palette.primary, contentColor = Color(0xFF04101C)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Copy agy Config", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            localMcpTestStatus = "Testing local server..."
                            scope.launch {
                                localMcpTestStatus = McpClient.testConnection(endpoint, mcpToken).summary
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.75.dp, visual.palette.primary.copy(alpha = 0.5f))
                    ) {
                        Text("Test", color = visual.palette.primary, fontSize = 12.sp)
                    }
                }
                if (localMcpTestStatus.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text(localMcpTestStatus, color = DeepXColors.InkSoft, fontSize = 10.5.sp)
                }

                Spacer(Modifier.height(10.dp))
                Text("Live Tool-Call Audit Log", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                Spacer(Modifier.height(5.dp))
                if (mcpLogs.isEmpty()) {
                    Text("No tool calls recorded yet.", color = DeepXColors.InkDim, fontSize = 11.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        mcpLogs.take(6).forEach { entry ->
                            val c = when (entry.status) {
                                "Allowed" -> DeepXColors.EmeraldLive
                                "Blocked", "Error" -> DeepXColors.CoralStop
                                else -> DeepXColors.AmberShield
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(DeepXColors.BgMid).padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${entry.timestamp}  ${entry.tool}", color = DeepXColors.Ink, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                Text(entry.status, color = c, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("External MCP Client", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                Spacer(Modifier.height(5.dp))
                FieldBox("External MCP URL", externalMcpUrl, mono = true) { externalMcpUrl = it; prefs.externalMcpUrl = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Bearer Token (optional)", externalMcpToken, secret = !showKeys) { externalMcpToken = it; prefs.externalMcpToken = it }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        externalTestStatus = "Testing initialize + tools/list..."
                        scope.launch {
                            externalTestStatus = McpClient.testConnection(externalMcpUrl, externalMcpToken).summary
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.75.dp, visual.palette.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Test External MCP", color = visual.palette.primary, fontSize = 12.sp)
                }
                if (externalTestStatus.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text(externalTestStatus, color = DeepXColors.InkSoft, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(title: String, subtitle: String, glassIntensity: Float, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(24.dp), glassIntensity, false, 6.dp)
            .padding(16.dp)
    ) {
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SelectorPill(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.2f) else DeepXColors.BgMid)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) accent else DeepXColors.InkSoft,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = DeepXColors.BgTop, checkedTrackColor = DeepXColors.PrimaryCyan)
        )
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, actionLabel: String = "Grant", onClick: () -> Unit) {
    val tint by animateColorAsState(if (granted) DeepXColors.EmeraldLive else DeepXColors.InkDim, label = "pt")
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(22.dp).clip(CircleShape).background(if (granted) DeepXColors.EmeraldDim else DeepXColors.SurfaceElevated)
            ) {
                if (granted) {
                    Icon(DeepXIcons.Check, "Granted", tint = tint, modifier = Modifier.size(13.dp))
                } else {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(tint))
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp)
        }
        Spacer(Modifier.width(8.dp))
        TonalChip(if (granted && actionLabel == "Grant") "Ready" else actionLabel, onClick)
    }
}

@Composable
private fun MasterActionChip(label: String, modifier: Modifier = Modifier, tint: Color, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.14f))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 9.dp)
    ) {
        Text(label, color = tint, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun TonalChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(label, color = DeepXColors.PrimaryCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FieldBox(
    label: String,
    value: String,
    mono: Boolean = false,
    secret: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp, color = DeepXColors.InkSoft) },
        singleLine = singleLine,
        maxLines = maxLines,
        shape = RoundedCornerShape(14.dp),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        textStyle = androidx.compose.ui.text.TextStyle(
            color = DeepXColors.Ink,
            fontSize = 13.sp,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = DeepXColors.PrimaryCyan.copy(alpha = 0.65f),
            unfocusedBorderColor = DeepXColors.Hairline,
            focusedContainerColor = DeepXColors.BgMid,
            unfocusedContainerColor = DeepXColors.BgMid,
            focusedTextColor = DeepXColors.Ink,
            unfocusedTextColor = DeepXColors.Ink,
            cursorColor = DeepXColors.PrimaryCyan
        ),
        modifier = Modifier.fillMaxWidth()
    )
}
