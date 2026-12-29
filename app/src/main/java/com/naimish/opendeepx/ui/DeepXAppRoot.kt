package com.naimish.opendeepx.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.accessibility.OpenDeepXAccessibilityService
import com.naimish.opendeepx.ai.AiRouter
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.AgentStep
import com.naimish.opendeepx.model.ChatMessage
import com.naimish.opendeepx.model.HistoryEntry
import com.naimish.opendeepx.model.ProviderType
import com.naimish.opendeepx.model.SavedPrompt
import com.naimish.opendeepx.model.VoiceHudState
import com.naimish.opendeepx.voice.LiveVoiceService
import kotlinx.coroutines.launch

@Composable
fun DeepXAppRoot(onRequestMicPermission: () -> Unit) {
    val context = LocalContext.current
    val prefs = OpenDeepXApp.instance.prefs
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    var activeProvider by remember { mutableStateOf(prefs.activeProvider) }
    var modelMenuOpen by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }

    val pausedForBanking by AgentStateHub.pausedForBanking.collectAsState()
    val stopKillSwitch by AgentStateHub.stopKillSwitch.collectAsState()
    val mcpRunning by AgentStateHub.mcpRunning.collectAsState()
    val hudState by AgentStateHub.hudState.collectAsState()
    val pendingConfirm by AgentStateHub.pendingConfirm.collectAsState()

    val messages = remember {
        mutableStateListOf(
            ChatMessage(
                isUser = false,
                text = "OpenDeepX cockpit online. Pick a preset chip, connect your AI key in Settings, or toggle the local MCP server to drive this phone from agy.",
                steps = listOf(
                    AgentStep("Pure Kotlin engine", "Zero .java / Python / JS runtime", "OK"),
                    AgentStep("Safety guardrails", "UPI auto-pause + STOP kill-switch armed", "OK")
                )
            )
        )
    }

    val history = remember { mutableStateListOf<HistoryEntry>() }
    val savedPrompts = remember {
        mutableStateListOf(
            SavedPrompt(
                id = "read_screen",
                title = "Read Screen / PDF",
                prompt = "Read the current screen or PDF line by line and explain it clearly in my active language.",
                tag = "READ"
            ),
            SavedPrompt(
                id = "voice_comp",
                title = "Voice Companion",
                prompt = "Let's chat naturally — switch seamlessly between Hindi/Hinglish, Urdu, Bangla, Nepali, or English.",
                tag = "VOICE"
            ),
            SavedPrompt(
                id = "auto_nav",
                title = "Auto Navigate / Scroll",
                prompt = "Scroll this feed and summarize the key points cleanly.",
                tag = "NAV"
            ),
            SavedPrompt(
                id = "draft_reply",
                title = "Draft & Send Reply",
                prompt = "Draft a polite short reply for the visible conversation. Ask me to confirm before tapping Send.",
                tag = "SAFE"
            )
        )
    }

    fun sendPrompt(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || isSending) return
        AgentStateHub.setStopKillSwitch(false)
        messages.add(ChatMessage(isUser = true, text = clean))
        selectedTab = 0
        isSending = true
        AgentStateHub.setHud(VoiceHudState.THINKING, "Thinking...")

        scope.launch {
            val steps = mutableListOf<AgentStep>()
            val snap = OpenDeepXAccessibilityService.instance?.captureCompactSnapshot()
            val screenCtx = when {
                snap == null -> "[Accessibility service off — replying without screen context]"
                snap.isBanking -> "[REDACTED: Banking/UPI app]"
                snap.hasPasswordField -> "[REDACTED: Password field detected]"
                else -> "pkg=${snap.packageName}\n${snap.compactText}"
            }
            steps.add(
                AgentStep(
                    "Capture trimmed screen",
                    if (snap == null) "Accessibility off" else "${snap.compactText.length} chars (${snap.packageName.ifBlank { "unknown" }})",
                    if (snap?.isBanking == true || snap?.hasPasswordField == true) "BLOCKED" else "OK"
                )
            )
            steps.add(AgentStep("Route to ${activeProvider.label}", activeProvider.defaultModel, "OK"))

            var reply = AiRouter.chat(prefs, clean, screenCtx, activeProvider)
            // Fallback on HTTP 429/503 if custom server key exists
            if (!reply.ok && (reply.httpCode == 429 || reply.httpCode == 503) && activeProvider != ProviderType.CUSTOM && prefs.customBaseUrl.isNotBlank()) {
                steps.add(AgentStep("HTTP ${reply.httpCode} fallback", "Switching to ${prefs.customBaseUrl}", "CONFIRM"))
                reply = AiRouter.chat(prefs, clean, screenCtx, ProviderType.CUSTOM)
            }
            steps.add(
                AgentStep(
                    "Response received",
                    "${reply.providerUsed} (HTTP ${reply.httpCode})",
                    if (reply.ok) "OK" else "ERR"
                )
            )
            messages.add(ChatMessage(isUser = false, text = reply.text, steps = steps))
            history.add(
                0,
                HistoryEntry(
                    title = clean.take(48),
                    provider = activeProvider.label,
                    stepCount = steps.size
                )
            )
            AgentStateHub.setHud(VoiceHudState.IDLE, if (reply.ok) "Ready" else "Error")
            isSending = false
        }
    }

    fun launchLiveVoice() {
        onRequestMicPermission()
        val intent = Intent(context, LiveVoiceService::class.java)
        ContextCompat.startForegroundService(context, intent)
    }

    Scaffold(
        containerColor = DeepXColors.Bg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DeepXColors.Bg)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Model-picker pill dropdown (OpenPhoneUse flow + OpenUltron cockpit border)
                    Box {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = DeepXColors.Surface,
                            border = BorderStroke(1.dp, DeepXColors.HairlineBright),
                            modifier = Modifier.clickable { modelMenuOpen = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (pausedForBanking) DeepXColors.Amber else DeepXColors.Cyan)
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = activeProvider.label.substringBefore(" /"),
                                    color = DeepXColors.Ink,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(5.dp))
                                Text("▾", color = DeepXColors.Cyan, fontSize = 11.sp)
                            }
                        }
                        DropdownMenu(
                            expanded = modelMenuOpen,
                            onDismissRequest = { modelMenuOpen = false },
                            modifier = Modifier.background(DeepXColors.SurfaceAlt)
                        ) {
                            ProviderType.entries.forEach { p ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(p.label, color = DeepXColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            Text(p.subtitle, color = DeepXColors.InkSoft, fontSize = 10.sp)
                                        }
                                    },
                                    onClick = {
                                        activeProvider = p
                                        prefs.activeProvider = p
                                        modelMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Bank-Safe pause quick pill
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (pausedForBanking) DeepXColors.AmberDim else DeepXColors.Surface,
                            border = BorderStroke(1.dp, if (pausedForBanking) DeepXColors.Amber else DeepXColors.Hairline),
                            modifier = Modifier.clickable { AgentStateHub.setPausedForBanking(!pausedForBanking) }
                        ) {
                            Text(
                                text = if (pausedForBanking) "BANK ON" else "BANK",
                                color = if (pausedForBanking) DeepXColors.Amber else DeepXColors.InkSoft,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                            )
                        }

                        // Live / Skydive launcher pill
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (hudState == VoiceHudState.LISTENING || hudState == VoiceHudState.SPEAKING) {
                                DeepXColors.EmeraldDim
                            } else {
                                DeepXColors.CyanDim
                            },
                            border = BorderStroke(
                                1.dp,
                                if (hudState == VoiceHudState.LISTENING || hudState == VoiceHudState.SPEAKING) {
                                    DeepXColors.Emerald
                                } else {
                                    DeepXColors.Cyan
                                }
                            ),
                            modifier = Modifier.clickable { launchLiveVoice() }
                        ) {
                            Text(
                                text = "● LIVE",
                                color = if (hudState == VoiceHudState.LISTENING || hudState == VoiceHudState.SPEAKING) {
                                    DeepXColors.Emerald
                                } else {
                                    DeepXColors.Cyan
                                },
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Persistent STOP kill-switch strip whenever automation/MCP/voice is active
                if (mcpRunning || stopKillSwitch || hudState != VoiceHudState.IDLE) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (stopKillSwitch) DeepXColors.DangerDim else DeepXColors.Surface)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when {
                                stopKillSwitch -> "STOP KILL-SWITCH ACTIVE"
                                mcpRunning -> "MCP 127.0.0.1:${prefs.mcpServerPort} LIVE"
                                else -> "HUD: ${hudState.label.uppercase()}"
                            },
                            color = if (stopKillSwitch) DeepXColors.Danger else DeepXColors.Emerald,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                        Text(
                            text = if (stopKillSwitch) "RESUME" else "STOP",
                            color = if (stopKillSwitch) DeepXColors.Emerald else DeepXColors.Danger,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .clickable {
                                    if (stopKillSwitch) {
                                        AgentStateHub.setStopKillSwitch(false)
                                    } else {
                                        AgentStateHub.setStopKillSwitch(true)
                                        context.stopService(Intent(context, LiveVoiceService::class.java))
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            // 4-tab cockpit bottom bar (Chat / History / Saved / Settings)
            Surface(
                color = DeepXColors.Surface,
                border = BorderStroke(1.dp, DeepXColors.Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val tabs = listOf("CHAT", "HISTORY", "SAVED", "SETTINGS")
                    tabs.forEachIndexed { idx, label ->
                        val active = selectedTab == idx
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) DeepXColors.CyanDim else Color.Transparent)
                                .clickable { selectedTab = idx }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(18.dp)
                                    .height(2.dp)
                                    .background(if (active) DeepXColors.Cyan else Color.Transparent)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = label,
                                color = if (active) DeepXColors.Cyan else DeepXColors.InkSoft,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> ChatScreen(
                    messages = messages,
                    savedPresets = savedPrompts,
                    isSending = isSending,
                    onSend = ::sendPrompt,
                    onLaunchLive = ::launchLiveVoice,
                    onOpenSettings = { selectedTab = 3 }
                )
                1 -> HistoryScreen(history = history, onRerun = ::sendPrompt)
                2 -> SavedScreen(saved = savedPrompts, onRun = ::sendPrompt)
                3 -> SettingsScreen(
                    activeProvider = activeProvider,
                    onProviderChanged = {
                        activeProvider = it
                        prefs.activeProvider = it
                    },
                    onRequestMicPermission = onRequestMicPermission
                )
            }
        }
    }

    // Confirmation gate modal for send / delete / payment actions
    pendingConfirm?.let { req ->
        AlertDialog(
            onDismissRequest = { req.onDeny() },
            containerColor = DeepXColors.SurfaceAlt,
            title = {
                Text(
                    "Confirm Sensitive Action",
                    color = DeepXColors.Amber,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Text(req.summary, color = DeepXColors.Ink, fontSize = 13.sp)
            },
            confirmButton = {
                Button(
                    onClick = { req.onApprove() },
                    colors = ButtonDefaults.buttonColors(containerColor = DeepXColors.Amber, contentColor = Color.Black)
                ) {
                    Text("Approve", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { req.onDeny() }) {
                    Text("Block", color = DeepXColors.Danger)
                }
            }
        )
    }
}
