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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        // 1. ANDROID 13+ SIDELOAD PERMISSION SETUP CHECKLIST
        item {
            SectionCard(title = "PERMISSION SETUP (ANDROID 13+)") {
                PermissionRow("1. Microphone", micOk) { onRequestMicPermission() }
                PermissionRow("2. Display over other apps", overlayOk) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    )
                }
                PermissionRow("3. Allow restricted settings (App Info)", true, actionLabel = "OPEN") {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    )
                }
                PermissionRow("4. Accessibility Screen Control", accOk) {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
        }

        // 2. MCP / CONNECT TO AGY CARD (PURE KOTLIN LOOPBACK SERVER + CLIENT)
        item {
            val port = mcpPortText.toIntOrNull()?.coerceIn(1024, 65535) ?: prefs.mcpServerPort
            val endpoint = "http://127.0.0.1:$port/mcp"
            val agyCmd = "agy mcp add --type http --header \"Authorization: Bearer $mcpToken\" open-deepx $endpoint"

            SectionCard(title = "MCP / CONNECT TO AGY") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (mcpRunning) "● SERVER ONLINE (127.0.0.1:$port)" else "○ SERVER STOPPED",
                            color = if (mcpRunning) DeepXColors.Emerald else DeepXColors.InkSoft,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Loopback-only HTTP/SSE · Bearer required",
                            color = DeepXColors.InkDim,
                            fontSize = 10.sp
                        )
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
                            checkedThumbColor = DeepXColors.Bg,
                            checkedTrackColor = DeepXColors.Emerald
                        )
                    )
                }

                Spacer(Modifier.height(8.dp))
                FieldBox("Loopback Port", mcpPortText) { v ->
                    mcpPortText = v.filter { it.isDigit() }.take(5)
                    mcpPortText.toIntOrNull()?.let { prefs.mcpServerPort = it }
                }

                Spacer(Modifier.height(6.dp))
                Text("Endpoint: $endpoint", color = DeepXColors.Cyan, fontFamily = FontFamily.Monospace, fontSize = 10.sp)

                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Bearer Token: ${if (showToken) mcpToken else "•".repeat(20)}",
                    color = DeepXColors.Ink,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallChipButton(if (showToken) "HIDE" else "SHOW") { showToken = !showToken }
                    SmallChipButton("COPY TOKEN") { copyText("MCP Bearer Token", mcpToken) }
                    SmallChipButton("REGEN") {
                        mcpToken = prefs.regenerateMcpToken()
                        Toast.makeText(context, "Token regenerated", Toast.LENGTH_SHORT).show()
                    }
                }

                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { copyText("agy MCP Command", agyCmd) },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepXColors.Cyan, contentColor = DeepXColors.Bg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("COPY AGY MCP CONFIG", fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }

                // Live activity log (tool name, timestamp, Allowed/Blocked/Needs Confirm)
                Spacer(Modifier.height(10.dp))
                Text("LIVE MCP ACTIVITY", color = DeepXColors.InkSoft, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                Spacer(Modifier.height(4.dp))
                if (mcpLogs.isEmpty()) {
                    Text("No tool calls yet.", color = DeepXColors.InkDim, fontSize = 10.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        mcpLogs.take(6).forEach { entry ->
                            val c = when (entry.status) {
                                "Allowed" -> DeepXColors.Emerald
                                "Blocked", "Error" -> DeepXColors.Danger
                                else -> DeepXColors.Amber
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(DeepXColors.Bg, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${entry.timestamp} ${entry.tool}", color = DeepXColors.Ink, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                                Text(entry.status, color = c, fontFamily = FontFamily.Monospace, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Outbound External MCP Client
                Spacer(Modifier.height(12.dp))
                Text("EXTERNAL MCP CLIENT (OUTBOUND)", color = DeepXColors.InkSoft, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                Spacer(Modifier.height(4.dp))
                FieldBox("External MCP URL (http://...)", externalMcpUrl) {
                    externalMcpUrl = it
                    prefs.externalMcpUrl = it
                }
                Spacer(Modifier.height(6.dp))
                FieldBox("External Bearer Token (optional)", externalMcpToken) {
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
                    border = BorderStroke(1.dp, DeepXColors.HairlineBright),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("TEST CONNECTION", color = DeepXColors.Cyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                if (externalTestStatus.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(externalTestStatus, color = DeepXColors.InkSoft, fontSize = 10.sp)
                }
            }
        }

        // 3. 5-OPTION "CONNECT AN AI" SCREEN (OpenPhoneUse style)
        item {
            SectionCard(title = "CONNECT AN AI (5 PROVIDERS)") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProviderType.entries.forEach { p ->
                        val active = p == activeProvider
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) DeepXColors.CyanDim else DeepXColors.Bg,
                            border = BorderStroke(1.dp, if (active) DeepXColors.Cyan else DeepXColors.Hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onProviderChanged(p) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(p.label, color = DeepXColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text(p.subtitle, color = DeepXColors.InkSoft, fontSize = 10.sp)
                                }
                                Text(
                                    if (active) "ACTIVE" else "USE",
                                    color = if (active) DeepXColors.Cyan else DeepXColors.InkDim,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                FieldBox("Gemini API Key (blank by default)", geminiKey) { geminiKey = it; prefs.geminiApiKey = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("OpenAI API Key", openAiKey) { openAiKey = it; prefs.openAiKey = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Anthropic API Key", anthropicKey) { anthropicKey = it; prefs.anthropicKey = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("xAI Grok API Key", xaiKey) { xaiKey = it; prefs.xaiKey = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Custom Base URL (OpenRouter/Groq/Local)", customBaseUrl) { customBaseUrl = it; prefs.customBaseUrl = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Custom Model ID", customModelId) { customModelId = it; prefs.customModelId = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Custom API Key", customApiKey) { customApiKey = it; prefs.customApiKey = it }
            }
        }

        // 4. DEEPX LIVE VOICE SETTINGS (editable model/endpoint, 30 voice slots, languages)
        item {
            SectionCard(title = "DEEPX LIVE VOICE & LANGUAGE") {
                FieldBox("Assistant Nickname", assistantName) { assistantName = it; prefs.assistantName = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Live Model ID (editable)", liveModelId) { liveModelId = it; prefs.liveModelId = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Live WebSocket Endpoint URL", liveEndpoint) { liveEndpoint = it; prefs.liveEndpointUrl = it }
                Spacer(Modifier.height(6.dp))
                FieldBox("Voice Name (30 Gemini slots)", voiceName) { voiceName = it; prefs.voiceName = it }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AgentPrefs.GEMINI_VOICES.forEach { v ->
                        val sel = v.equals(voiceName, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (sel) DeepXColors.CyanDim else DeepXColors.Bg,
                            border = BorderStroke(1.dp, if (sel) DeepXColors.Cyan else DeepXColors.Hairline),
                            modifier = Modifier.clickable {
                                voiceName = v
                                prefs.voiceName = v
                            }
                        ) {
                            Text(v, color = if (sel) DeepXColors.Cyan else DeepXColors.InkSoft, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("LANGUAGE PROFILE", color = DeepXColors.InkSoft, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AgentPrefs.LANGUAGE_PROFILES.forEach { lp ->
                        val sel = lp == languageProfile
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (sel) DeepXColors.EmeraldDim else DeepXColors.Bg,
                            border = BorderStroke(1.dp, if (sel) DeepXColors.Emerald else DeepXColors.Hairline),
                            modifier = Modifier.clickable {
                                languageProfile = lp
                                prefs.languageProfile = lp
                            }
                        ) {
                            Text(lp, color = if (sel) DeepXColors.Emerald else DeepXColors.InkSoft, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = DeepXColors.Surface,
        border = BorderStroke(1.dp, DeepXColors.Hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                title,
                color = DeepXColors.Cyan,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, actionLabel: String = "GRANT", onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${if (granted) "●" else "○"} $label",
            color = if (granted) DeepXColors.Emerald else DeepXColors.Ink,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        SmallChipButton(if (granted && actionLabel == "GRANT") "OK" else actionLabel, onClick)
    }
}

@Composable
private fun SmallChipButton(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = DeepXColors.SurfaceAlt,
        border = BorderStroke(1.dp, DeepXColors.HairlineBright),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            label,
            color = DeepXColors.Cyan,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun FieldBox(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 10.sp, color = DeepXColors.InkSoft) },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = DeepXColors.Cyan,
            unfocusedBorderColor = DeepXColors.Hairline,
            focusedTextColor = DeepXColors.Ink,
            unfocusedTextColor = DeepXColors.Ink,
            cursorColor = DeepXColors.Cyan
        ),
        modifier = Modifier.fillMaxWidth()
    )
}
