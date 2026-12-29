package com.naimish.opendeepx.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.accessibility.OpenDeepXAccessibilityService
import com.naimish.opendeepx.data.AgentPrefs
import com.naimish.opendeepx.mcp.McpClient
import com.naimish.opendeepx.mcp.McpServerService
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.ProviderType
import kotlinx.coroutines.launch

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

    var mcpPortText by remember { mutableStateOf(prefs.mcpServerPort.toString()) }
    var mcpToken by remember { mutableStateOf(prefs.mcpBearerToken) }
    var showToken by remember { mutableStateOf(false) }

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
        // 1. Header identity badge
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OpenDeepXMark(size = 28.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Cockpit Settings", style = MaterialTheme.typography.titleMedium)
                    Text("Pure Kotlin · Side-by-side safe", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // 2. Permissions Checklist (Android 13+ sideload flow)
        item {
            SettingsGroupCard(title = "Permissions", subtitle = "Required for live voice and screen control") {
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

        // 3. MCP / Connect to agy card
        item {
            val port = mcpPortText.toIntOrNull()?.coerceIn(1024, 65535) ?: prefs.mcpServerPort
            val endpoint = "http://127.0.0.1:$port/mcp"
            val agyCmd = "agy mcp add --type http --header \"Authorization: Bearer $mcpToken\" open-deepx $endpoint"

            SettingsGroupCard(title = "MCP / Connect to agy", subtitle = "Loopback-only HTTP/SSE · Bearer protected") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (mcpRunning) DeepXColors.EmeraldDim else DeepXColors.SurfaceElevated,
                        border = BorderStroke(
                            0.75.dp,
                            if (mcpRunning) DeepXColors.EmeraldLive.copy(alpha = 0.5f) else DeepXColors.Hairline
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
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
                            if (enable) {
                                ContextCompat.startForegroundService(context, svc)
                            } else {
                                context.stopService(svc)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = DeepXColors.BgTop,
                            checkedTrackColor = DeepXColors.EmeraldLive
                        )
                    )
                }

                Spacer(Modifier.height(10.dp))
                FieldBox("Loopback Port", mcpPortText, mono = true) { v ->
                    mcpPortText = v.filter { it.isDigit() }.take(5)
                    mcpPortText.toIntOrNull()?.let { prefs.mcpServerPort = it }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = endpoint,
                    color = DeepXColors.PrimaryCyan,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Token: ${if (showToken) mcpToken else "•".repeat(18)}",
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
                Button(
                    onClick = { copyText("agy MCP Config", agyCmd) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeepXColors.PrimaryCyan,
                        contentColor = Color(0xFF04101C)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Copy agy Config", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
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
                                Text(
                                    "${entry.timestamp}  ${entry.tool}",
                                    color = DeepXColors.Ink,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                                Text(
                                    entry.status,
                                    color = c,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("External MCP Client", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                Spacer(Modifier.height(6.dp))
                FieldBox("External MCP URL", externalMcpUrl, mono = true) {
                    externalMcpUrl = it
                    prefs.externalMcpUrl = it
                }
                Spacer(Modifier.height(8.dp))
                FieldBox("Bearer Token (optional)", externalMcpToken) {
                    externalMcpToken = it
                    prefs.externalMcpToken = it
                }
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
                    Text("Test Connection", color = DeepXColors.PrimaryCyan, fontSize = 12.5.sp)
                }
                if (externalTestStatus.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text(externalTestStatus, color = DeepXColors.InkSoft, fontSize = 11.sp)
                }
            }
        }

        // 4. Connect an AI (5 crisp provider cards with colored status dots)
        item {
            SettingsGroupCard(title = "Connect an AI", subtitle = "Choose your primary model or local server") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProviderType.entries.forEach { p ->
                        val active = p == activeProvider
                        val dot = providerDotColor(p)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) DeepXColors.SurfaceElevated else DeepXColors.BgMid,
                            border = BorderStroke(
                                width = if (active) 1.dp else 0.75.dp,
                                color = if (active) DeepXColors.HairlineActive else DeepXColors.Hairline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onProviderChanged(p) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(dot)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(p.label, style = MaterialTheme.typography.titleSmall)
                                        Text(p.subtitle, style = MaterialTheme.typography.bodySmall, fontSize = 11.sp)
                                    }
                                }
                                Text(
                                    if (active) "Active" else "Select",
                                    color = if (active) DeepXColors.PrimaryCyan else DeepXColors.InkDim,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                FieldBox("Gemini API Key", geminiKey) { geminiKey = it; prefs.geminiApiKey = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("OpenAI API Key", openAiKey) { openAiKey = it; prefs.openAiKey = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Anthropic API Key", anthropicKey) { anthropicKey = it; prefs.anthropicKey = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("xAI Grok API Key", xaiKey) { xaiKey = it; prefs.xaiKey = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Custom Base URL (OpenRouter / Groq / Local)", customBaseUrl, mono = true) { customBaseUrl = it; prefs.customBaseUrl = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Custom Model ID", customModelId, mono = true) { customModelId = it; prefs.customModelId = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Custom API Key", customApiKey) { customApiKey = it; prefs.customApiKey = it }
            }
        }

        // 5. Voice & Persona
        item {
            SettingsGroupCard(title = "Voice & Persona", subtitle = "30 Gemini voices & dynamic language switching") {
                FieldBox("Assistant Nickname", assistantName) { assistantName = it; prefs.assistantName = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Live Model ID", liveModelId, mono = true) { liveModelId = it; prefs.liveModelId = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Live WebSocket Endpoint", liveEndpoint, mono = true) { liveEndpoint = it; prefs.liveEndpointUrl = it }
                Spacer(Modifier.height(8.dp))
                FieldBox("Voice Slot", voiceName) { voiceName = it; prefs.voiceName = it }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AgentPrefs.GEMINI_VOICES.forEach { v ->
                        val sel = v.equals(voiceName, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (sel) DeepXColors.CyanDim else DeepXColors.BgMid,
                            border = BorderStroke(0.75.dp, if (sel) DeepXColors.HairlineActive else DeepXColors.Hairline),
                            modifier = Modifier.clickable {
                                voiceName = v
                                prefs.voiceName = v
                            }
                        ) {
                            Text(
                                v,
                                color = if (sel) DeepXColors.PrimaryCyan else DeepXColors.InkSoft,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Language Profile", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AgentPrefs.LANGUAGE_PROFILES.forEach { lp ->
                        val sel = lp == languageProfile
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (sel) DeepXColors.EmeraldDim else DeepXColors.BgMid,
                            border = BorderStroke(0.75.dp, if (sel) DeepXColors.EmeraldLive.copy(alpha = 0.5f) else DeepXColors.Hairline),
                            modifier = Modifier.clickable {
                                languageProfile = lp
                                prefs.languageProfile = lp
                            }
                        ) {
                            Text(
                                lp,
                                color = if (sel) DeepXColors.EmeraldLive else DeepXColors.InkSoft,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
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
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = DeepXColors.SurfaceCard,
        border = BorderStroke(0.75.dp, DeepXColors.Hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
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
                    Icon(
                        imageVector = DeepXIcons.Check,
                        contentDescription = "Granted",
                        tint = tint,
                        modifier = Modifier.size(13.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(tint)
                    )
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
private fun TonalChip(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DeepXColors.SurfaceElevated,
        border = BorderStroke(0.75.dp, DeepXColors.Hairline),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            label,
            color = DeepXColors.PrimaryCyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun FieldBox(
    label: String,
    value: String,
    mono: Boolean = false,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp, color = DeepXColors.InkSoft) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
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
