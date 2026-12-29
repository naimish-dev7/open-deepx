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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.accessibility.ActionDispatcher
import com.naimish.opendeepx.accessibility.OpenDeepXAccessibilityService
import com.naimish.opendeepx.ai.AiRouter
import com.naimish.opendeepx.data.AgentPrefs
import com.naimish.opendeepx.mcp.McpClient
import com.naimish.opendeepx.mcp.McpServerService
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.ProviderType
import com.naimish.opendeepx.voice.LiveVoiceService
import com.naimish.opendeepx.voice.WakeWordService
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    activeProvider: ProviderType,
    onProviderChanged: (ProviderType) -> Unit,
    onRequestMicPermission: () -> Unit
) {
    val context = LocalContext.current
    val prefs = OpenDeepXApp.instance.prefs
    val scope = rememberCoroutineScope()

    val mcpRunning by AgentStateHub.mcpRunning.collectAsState()
    val mcpLogs by AgentStateHub.mcpLogs.collectAsState()
    val wakeRunning by AgentStateHub.wakeWordRunning.collectAsState()
    val lastWakeEvent by AgentStateHub.lastWakeEvent.collectAsState()
    val pausedForBanking by AgentStateHub.pausedForBanking.collectAsState()

    val audioMgr = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var mediaVolume by remember {
        mutableFloatStateOf(audioMgr.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat())
    }
    val canWriteSettings = Settings.System.canWrite(context)
    var brightness by remember {
        val raw = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(140)
        mutableFloatStateOf((raw / 255f).coerceIn(0.05f, 1.0f))
    }
    var scrollDuration by remember { mutableFloatStateOf(prefs.scrollDurationMs.toFloat()) }
    var wakeCooldown by remember { mutableFloatStateOf(prefs.wakeCooldownMs.toFloat()) }
    var wakePhrases by remember { mutableStateOf(prefs.wakePhrasesCsv) }
    var wakeGreeting by remember { mutableStateOf(prefs.wakeGreeting) }

    // Live Liquid Glass Sliders state
    var glassIntensity by remember { mutableFloatStateOf(prefs.glassIntensity) }
    var orbScale by remember { mutableFloatStateOf(prefs.orbScale) }
    var voiceSpeed by remember { mutableFloatStateOf(prefs.voiceSpeed) }
    var tokenBudget by remember { mutableIntStateOf(prefs.tokenBudgetChars) }

    var geminiKey by remember { mutableStateOf(prefs.geminiApiKey) }
    var liveModelId by remember { mutableStateOf(prefs.liveModelId) }
    var liveEndpoint by remember { mutableStateOf(prefs.liveEndpointUrl) }
    var voiceName by remember { mutableStateOf(prefs.voiceName) }
    var assistantName by remember { mutableStateOf(prefs.assistantName) }
    var languageProfile by remember { mutableStateOf(prefs.languageProfile) }

    var openAiKey by remember { mutableStateOf(prefs.openAiKey) }
    var anthropicKey by remember { mutableStateOf(prefs.anthropicKey) }
    var xaiKey by remember { mutableStateOf(prefs.xaiKey) }
    var customBaseUrl by remember { mutableStateOf(prefs.customBaseUrl) }
    var customApiKey by remember { mutableStateOf(prefs.customApiKey) }
    var customModelId by remember { mutableStateOf(prefs.customModelId) }
    var showKeys by remember { mutableStateOf(false) }
    var keyTestStatus by remember { mutableStateOf("") }

    var mcpPortText by remember { mutableStateOf(prefs.mcpServerPort.toString()) }
    var mcpToken by remember { mutableStateOf(prefs.mcpBearerToken) }
    var showToken by remember { mutableStateOf(false) }
    var localMcpTestStatus by remember { mutableStateOf("") }

    var externalMcpUrl by remember { mutableStateOf(prefs.externalMcpUrl) }
    var externalMcpToken by remember { mutableStateOf(prefs.externalMcpToken) }
    var externalTestStatus by remember { mutableStateOf("") }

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
                OpenDeepXMark(size = 28.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Cockpit Settings", style = MaterialTheme.typography.titleMedium)
                    Text("iOS Liquid Glass · 100% Pure Kotlin", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // 0. JARVIS ALWAYS-ON WAKE WORD (WORKS ACROSS OTHER APPS)
        item {
            SettingsGroupCard(
                title = "Jarvis Wake Word",
                subtitle = "Works across other apps · Auto-pauses on Banking/UPI",
                glassIntensity = glassIntensity
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (wakeRunning) DeepXColors.EmeraldDim else Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (wakeRunning) DeepXColors.EmeraldLive else DeepXColors.InkDim)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = if (wakeRunning) "Armed · ${lastWakeEvent.ifBlank { "Listening" }}" else "Disarmed",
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
                FieldBox("Wake Phrases (comma-separated)", wakePhrases) {
                    wakePhrases = it
                    prefs.wakePhrasesCsv = it
                }
                Spacer(Modifier.height(8.dp))
                FieldBox("Spoken Greeting (TTS)", wakeGreeting) {
                    wakeGreeting = it
                    prefs.wakeGreeting = it
                }
                Spacer(Modifier.height(12.dp))
                LiquidGlassSlider(
                    label = "Wake Listen Restart Pace",
                    valueText = "${"%.1f".format(wakeCooldown / 1000f)}s",
                    value = wakeCooldown,
                    valueRange = 500f..3000f,
                    accent = DeepXColors.PrimaryCyan,
                    glassIntensity = glassIntensity,
                    onValueChange = { v ->
                        wakeCooldown = v
                        prefs.wakeCooldownMs = v.toLong()
                    }
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onRequestMicPermission()
                        val i = Intent(context, WakeWordService::class.java).setAction(WakeWordService.ACTION_SIMULATE)
                        ContextCompat.startForegroundService(context, i)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepXColors.PrimaryCyan, contentColor = Color(0xFF04101C)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Test \"Wake Up Daddy's Home\"", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                }
            }
        }

        // 0.5 MASTER PHONE CONTROL — LIQUID GLASS DECK
        item {
            SettingsGroupCard(
                title = "Master Phone Control",
                subtitle = "Live hardware sliders & instant system commands",
                glassIntensity = glassIntensity
            ) {
                LiquidGlassSlider(
                    label = "Media Volume",
                    valueText = "${(mediaVolume * 100).roundToInt()}%",
                    value = mediaVolume,
                    valueRange = 0f..1f,
                    accent = DeepXColors.EmeraldLive,
                    glassIntensity = glassIntensity,
                    onValueChange = { v ->
                        mediaVolume = v
                        val idx = (v * maxVol).roundToInt().coerceIn(0, maxVol)
                        runCatching { audioMgr.setStreamVolume(AudioManager.STREAM_MUSIC, idx, 0) }
                    }
                )
                Spacer(Modifier.height(14.dp))
                LiquidGlassSlider(
                    label = "Screen Brightness",
                    valueText = "${(brightness * 100).roundToInt()}%",
                    value = brightness,
                    valueRange = 0.05f..1f,
                    accent = DeepXColors.AmberShield,
                    glassIntensity = glassIntensity,
                    onValueChange = { v ->
                        brightness = v
                        if (Settings.System.canWrite(context)) {
                            runCatching {
                                Settings.System.putInt(
                                    context.contentResolver,
                                    Settings.System.SCREEN_BRIGHTNESS,
                                    (v * 255f).roundToInt().coerceIn(10, 255)
                                )
                            }
                        }
                    }
                )
                if (!canWriteSettings) {
                    Spacer(Modifier.height(6.dp))
                    TonalChip("Allow Brightness Control") {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                LiquidGlassSlider(
                    label = "Scroll & Gesture Speed",
                    valueText = "${scrollDuration.roundToInt()} ms",
                    value = scrollDuration,
                    valueRange = 150f..650f,
                    accent = DeepXColors.ElectricBlue,
                    glassIntensity = glassIntensity,
                    onValueChange = { v ->
                        scrollDuration = v
                        prefs.scrollDurationMs = v.toLong()
                    }
                )
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MasterActionChip("Back", Modifier.weight(1f)) {
                            ActionDispatcher.executeAction(context, "back", JSONObject())
                        }
                        MasterActionChip("Home", Modifier.weight(1f)) {
                            ActionDispatcher.executeAction(context, "home", JSONObject())
                        }
                        MasterActionChip("Recents", Modifier.weight(1f)) {
                            ActionDispatcher.executeAction(context, "recents", JSONObject())
                        }
                        MasterActionChip("Scroll ↓", Modifier.weight(1f)) {
                            ActionDispatcher.executeAction(context, "scroll", JSONObject().put("direction", "down"))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MasterActionChip("Scroll ↑", Modifier.weight(1f)) {
                            ActionDispatcher.executeAction(context, "scroll", JSONObject().put("direction", "up"))
                        }
                        MasterActionChip(if (pausedForBanking) "Resume" else "Bank Pause", Modifier.weight(1f), tint = DeepXColors.AmberShield) {
                            AgentStateHub.setPausedForBanking(!pausedForBanking)
                        }
                        MasterActionChip("STOP ALL", Modifier.weight(1.4f), tint = DeepXColors.CoralStop) {
                            AgentStateHub.setStopKillSwitch(true)
                            context.stopService(Intent(context, LiveVoiceService::class.java))
                            context.stopService(Intent(context, WakeWordService::class.java))
                            context.stopService(Intent(context, McpServerService::class.java))
                            Toast.makeText(context, "All services stopped", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }

        // 1. LIVE LIQUID GLASS SLIDERS CARD
        item {
            SettingsGroupCard(
                title = "Liquid Glass & Tuning",
                subtitle = "Drag sliders to tune refraction, orb size, pace & token limit live",
                glassIntensity = glassIntensity
            ) {
                LiquidGlassSlider(
                    label = "Glass Glow & Frost",
                    valueText = "${(glassIntensity * 100).roundToInt()}%",
                    value = glassIntensity,
                    valueRange = 0.35f..1.0f,
                    accent = DeepXColors.PrimaryCyan,
                    glassIntensity = glassIntensity,
                    onValueChange = { v ->
                        glassIntensity = v
                        prefs.glassIntensity = v
                        DeepXVisualState.setGlassIntensity(v)
                    }
                )
                Spacer(Modifier.height(14.dp))
                LiquidGlassSlider(
                    label = "Reactor Orb Scale",
                    valueText = "${"%.2f".format(orbScale)}×",
                    value = orbScale,
                    valueRange = 0.75f..1.25f,
                    accent = DeepXColors.ElectricBlue,
                    glassIntensity = glassIntensity,
                    onValueChange = { v ->
                        orbScale = v
                        prefs.orbScale = v
                        DeepXVisualState.setOrbScale(v)
                    }
                )
                Spacer(Modifier.height(14.dp))
                LiquidGlassSlider(
                    label = "Live Voice Speed",
                    valueText = "${"%.1f".format(voiceSpeed)}×",
                    value = voiceSpeed,
                    valueRange = 0.7f..1.5f,
                    accent = DeepXColors.EmeraldLive,
                    glassIntensity = glassIntensity,
                    onValueChange = { v ->
                        voiceSpeed = v
                        prefs.voiceSpeed = v
                    }
                )
                Spacer(Modifier.height(14.dp))
                LiquidGlassSlider(
                    label = "Screen Token Budget",
                    valueText = "$tokenBudget ch",
                    value = tokenBudget.toFloat(),
                    valueRange = 1200f..6000f,
                    accent = DeepXColors.AmberShield,
                    glassIntensity = glassIntensity,
                    onValueChange = { v ->
                        val c = v.roundToInt()
                        tokenBudget = c
                        prefs.tokenBudgetChars = c
                    }
                )
            }
        }

        // 2. Permissions Checklist
        item {
            SettingsGroupCard(
                title = "Permissions",
                subtitle = "Android 13+ sideload checklist",
                glassIntensity = glassIntensity
            ) {
                PermissionRow("Microphone", micOk) { onRequestMicPermission() }
                PermissionRow("Display over other apps", overlayOk) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    )
                }
                PermissionRow("Allow restricted settings (App Info)", false, actionLabel = "Open") {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    )
                }
                PermissionRow("Accessibility Screen Control", accOk) {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
        }

        // 3. MCP / Connect to agy
        item {
            val port = mcpPortText.toIntOrNull()?.coerceIn(1024, 65535) ?: prefs.mcpServerPort
            val endpoint = "http://127.0.0.1:$port/mcp"
            val agyCmd = "agy mcp add --type http --header \"Authorization: Bearer $mcpToken\" open-deepx $endpoint"

            SettingsGroupCard(
                title = "MCP / Connect to agy",
                subtitle = "Loopback-only HTTP/SSE · Bearer protected",
                glassIntensity = glassIntensity
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (mcpRunning) DeepXColors.EmeraldDim else Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (mcpRunning) DeepXColors.EmeraldLive else DeepXColors.InkDim)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = "127.0.0.1:$port",
                                color = if (mcpRunning) DeepXColors.EmeraldLive else DeepXColors.InkSoft,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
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

                Spacer(Modifier.height(10.dp))
                FieldBox("Loopback Port", mcpPortText, mono = true) { v ->
                    mcpPortText = v.filter { it.isDigit() }.take(5)
                    mcpPortText.toIntOrNull()?.let { prefs.mcpServerPort = it }
                }
                Spacer(Modifier.height(8.dp))
                Text(endpoint, color = DeepXColors.PrimaryCyan, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Token: ${if (showToken) mcpToken else "•".repeat(18)}",
                    color = DeepXColors.InkSoft,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp
                )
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
                        colors = ButtonDefaults.buttonColors(containerColor = DeepXColors.PrimaryCyan, contentColor = Color(0xFF04101C)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Copy agy Config", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            localMcpTestStatus = "Checking local server..."
                            scope.launch {
                                val r = McpClient.testConnection(endpoint, mcpToken)
                                localMcpTestStatus = r.summary
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.75.dp, DeepXColors.HairlineActive)
                    ) {
                        Text("Test", color = DeepXColors.PrimaryCyan, fontSize = 12.sp)
                    }
                }
                if (localMcpTestStatus.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text(localMcpTestStatus, color = DeepXColors.InkSoft, fontSize = 10.5.sp)
                }

                Spacer(Modifier.height(12.dp))
                Text("Live Activity", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                Spacer(Modifier.height(6.dp))
                if (mcpLogs.isEmpty()) {
                    Text("No MCP tool calls yet.", color = DeepXColors.InkDim, fontSize = 11.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        mcpLogs.take(6).forEach { entry ->
                            val c = when (entry.status) {
                                "Allowed" -> DeepXColors.EmeraldLive
                                "Blocked", "Error" -> DeepXColors.CoralStop
                                else -> DeepXColors.AmberShield
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DeepXColors.BgMid)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${entry.timestamp}  ${entry.tool}", color = DeepXColors.Ink, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                Text(entry.status, color = c, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("External MCP Client", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                Spacer(Modifier.height(6.dp))
                FieldBox("External MCP URL", externalMcpUrl, mono = true) { externalMcpUrl = it; prefs.externalMcpUrl = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Bearer Token (optional)", externalMcpToken, secret = !showKeys) { externalMcpToken = it; prefs.externalMcpToken = it }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        externalTestStatus = "Testing initialize + tools/list..."
                        scope.launch {
                            val r = McpClient.testConnection(externalMcpUrl, externalMcpToken)
                            externalTestStatus = r.summary
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(0.75.dp, DeepXColors.HairlineActive),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Test External MCP", color = DeepXColors.PrimaryCyan, fontSize = 12.5.sp)
                }
                if (externalTestStatus.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text(externalTestStatus, color = DeepXColors.InkSoft, fontSize = 11.sp)
                }
            }
        }

        // 4. Connect an AI (5 providers + masked keys + live Test Active Key)
        item {
            SettingsGroupCard(
                title = "Connect an AI",
                subtitle = "Keys stored encrypted in Android Keystore",
                glassIntensity = glassIntensity
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProviderType.entries.forEach { p ->
                        val active = p == activeProvider
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(shape = RoundedCornerShape(16.dp), intensity = glassIntensity, active = active, elevation = if (active) 5.dp else 0.dp)
                                .clickable { onProviderChanged(p) }
                                .padding(horizontal = 13.dp, vertical = 11.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(providerDotColor(p)))
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(p.label, style = MaterialTheme.typography.titleSmall)
                                        Text(p.subtitle, style = MaterialTheme.typography.bodySmall, fontSize = 11.sp)
                                    }
                                }
                                Text(if (active) "Active" else "Select", color = if (active) DeepXColors.PrimaryCyan else DeepXColors.InkDim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("API Keys", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                    TonalChip(if (showKeys) "Hide keys" else "Show keys") { showKeys = !showKeys }
                }
                Spacer(Modifier.height(6.dp))
                FieldBox("Gemini API Key", geminiKey, secret = !showKeys) { geminiKey = it; prefs.geminiApiKey = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("OpenAI API Key", openAiKey, secret = !showKeys) { openAiKey = it; prefs.openAiKey = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Anthropic API Key", anthropicKey, secret = !showKeys) { anthropicKey = it; prefs.anthropicKey = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("xAI Grok API Key", xaiKey, secret = !showKeys) { xaiKey = it; prefs.xaiKey = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Custom Base URL (OpenRouter / Groq / Local)", customBaseUrl, mono = true) { customBaseUrl = it; prefs.customBaseUrl = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Custom Model ID", customModelId, mono = true) { customModelId = it; prefs.customModelId = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Custom API Key", customApiKey, secret = !showKeys) { customApiKey = it; prefs.customApiKey = it }

                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        keyTestStatus = "Pinging ${activeProvider.label}..."
                        scope.launch {
                            val r = AiRouter.chat(prefs, "Reply with OK in one word.", "[ping test]", activeProvider)
                            keyTestStatus = if (r.ok) "● Connected (HTTP ${r.httpCode}): ${r.text.take(40)}" else "✕ Failed (HTTP ${r.httpCode}): ${r.text.take(80)}"
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepXColors.PrimaryCyan, contentColor = Color(0xFF04101C)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Test Active Key", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                }
                if (keyTestStatus.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        keyTestStatus,
                        color = if (keyTestStatus.startsWith("●")) DeepXColors.EmeraldLive else DeepXColors.CoralStop,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // 5. Voice & Persona
        item {
            SettingsGroupCard(
                title = "Voice & Persona",
                subtitle = "30 Gemini voices & dynamic language switching",
                glassIntensity = glassIntensity
            ) {
                FieldBox("Assistant Nickname", assistantName) { assistantName = it; prefs.assistantName = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Live Model ID", liveModelId, mono = true) { liveModelId = it; prefs.liveModelId = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Live WebSocket Endpoint", liveEndpoint, mono = true) { liveEndpoint = it; prefs.liveEndpointUrl = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Voice Slot", voiceName) { voiceName = it; prefs.voiceName = it }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AgentPrefs.GEMINI_VOICES.forEach { v ->
                        val sel = v.equals(voiceName, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (sel) DeepXColors.CyanDim else DeepXColors.BgMid)
                                .clickable { voiceName = v; prefs.voiceName = v }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(v, color = if (sel) DeepXColors.PrimaryCyan else DeepXColors.InkSoft, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Language Profile", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AgentPrefs.LANGUAGE_PROFILES.forEach { lp ->
                        val sel = lp == languageProfile
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (sel) DeepXColors.EmeraldDim else DeepXColors.BgMid)
                                .clickable { languageProfile = lp; prefs.languageProfile = lp }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(lp, color = if (sel) DeepXColors.EmeraldLive else DeepXColors.InkSoft, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    subtitle: String,
    glassIntensity: Float,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(shape = RoundedCornerShape(24.dp), intensity = glassIntensity, elevation = 6.dp)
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
private fun PermissionRow(
    label: String,
    granted: Boolean,
    actionLabel: String = "Grant",
    onClick: () -> Unit
) {
    val tint by animateColorAsState(
        targetValue = if (granted) DeepXColors.EmeraldLive else DeepXColors.InkDim,
        label = "permTint"
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (granted) DeepXColors.EmeraldDim else DeepXColors.SurfaceElevated)
            ) {
                if (granted) {
                    Icon(DeepXIcons.Check, contentDescription = "Granted", tint = tint, modifier = Modifier.size(13.dp))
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
private fun MasterActionChip(
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = DeepXColors.PrimaryCyan,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.14f))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            color = tint,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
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
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp, color = DeepXColors.InkSoft) },
        singleLine = true,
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
