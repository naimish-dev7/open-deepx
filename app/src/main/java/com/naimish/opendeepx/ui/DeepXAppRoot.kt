package com.naimish.opendeepx.ui

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeepXAppRoot(onRequestMicPermission: () -> Unit) {
    val context = LocalContext.current
    val prefs = OpenDeepXApp.instance.prefs
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(760L)
        showSplash = false
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var activeProvider by remember { mutableStateOf(prefs.activeProvider) }
    var modelSheetOpen by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }
    var lastErrorBanner by remember { mutableStateOf<String?>(null) }

    val pausedForBanking by AgentStateHub.pausedForBanking.collectAsState()
    val stopKillSwitch by AgentStateHub.stopKillSwitch.collectAsState()
    val mcpRunning by AgentStateHub.mcpRunning.collectAsState()
    val hudState by AgentStateHub.hudState.collectAsState()
    val pendingConfirm by AgentStateHub.pendingConfirm.collectAsState()

    // Empty initially so the centered ReactorOrb welcome hero shines!
    val messages = remember { mutableStateListOf<ChatMessage>() }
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
                title = "Auto Navigate",
                prompt = "Scroll this feed and summarize the key points cleanly.",
                tag = "NAV"
            ),
            SavedPrompt(
                id = "draft_reply",
                title = "Draft & Send",
                prompt = "Draft a polite short reply for the visible conversation. Ask me to confirm before tapping Send.",
                tag = "SAFE"
            )
        )
    }

    fun sendPrompt(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || isSending) return
        lastErrorBanner = null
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
                    if (snap == null) "Accessibility off" else "${snap.compactText.length} chars (${snap.packageName.ifBlank { "active" }})",
                    if (snap?.isBanking == true || snap?.hasPasswordField == true) "BLOCKED" else "OK"
                )
            )
            steps.add(AgentStep("Route to ${activeProvider.label}", activeProvider.defaultModel, "OK"))

            var reply = AiRouter.chat(prefs, clean, screenCtx, activeProvider)
            if (!reply.ok && (reply.httpCode == 429 || reply.httpCode == 503)) {
                lastErrorBanner = "HTTP ${reply.httpCode} on ${activeProvider.label} — rate limited or busy."
                if (activeProvider != ProviderType.CUSTOM && prefs.customBaseUrl.isNotBlank()) {
                    steps.add(AgentStep("HTTP ${reply.httpCode} fallback", "Switching to ${prefs.customBaseUrl}", "CONFIRM"))
                    reply = AiRouter.chat(prefs, clean, screenCtx, ProviderType.CUSTOM)
                    if (reply.ok) lastErrorBanner = null
                }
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

    fun toggleLiveVoice() {
        val active = hudState == VoiceHudState.LISTENING || hudState == VoiceHudState.SPEAKING
        if (active) {
            context.stopService(Intent(context, LiveVoiceService::class.java))
            AgentStateHub.setHud(VoiceHudState.IDLE, "Ready")
        } else {
            onRequestMicPermission()
            ContextCompat.startForegroundService(context, Intent(context, LiveVoiceService::class.java))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepXColors.BackgroundBrush)
    ) {
        // Main Obsidian Cockpit Layout
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // 1. Polished Top Cockpit Bar
            TopCockpitBar(
                activeProvider = activeProvider,
                pausedForBanking = pausedForBanking,
                hudState = hudState,
                modelSheetOpen = modelSheetOpen,
                onOpenModelPicker = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    modelSheetOpen = true
                },
                onToggleBank = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    AgentStateHub.setPausedForBanking(!pausedForBanking)
                },
                onToggleLive = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    toggleLiveVoice()
                }
            )

            // Persistent Coral STOP kill-switch strip when MCP / voice / STOP is active
            AnimatedVisibility(visible = mcpRunning || stopKillSwitch || hudState != VoiceHudState.IDLE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (stopKillSwitch) DeepXColors.DangerDim else DeepXColors.SurfaceCard)
                        .border(
                            width = 0.75.dp,
                            color = if (stopKillSwitch) DeepXColors.CoralStop.copy(alpha = 0.45f) else DeepXColors.Hairline,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = when {
                            stopKillSwitch -> "Kill-switch engaged · Automation halted"
                            mcpRunning -> "MCP 127.0.0.1:${prefs.mcpServerPort} online"
                            else -> "Live voice · ${hudState.label}"
                        },
                        color = if (stopKillSwitch) DeepXColors.CoralStop else DeepXColors.EmeraldLive,
                        fontFamily = if (mcpRunning && !stopKillSwitch) FontFamily.Monospace else FontFamily.SansSerif,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (stopKillSwitch) "Resume" else "Stop",
                        color = if (stopKillSwitch) DeepXColors.EmeraldLive else DeepXColors.CoralStop,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                if (stopKillSwitch) {
                                    AgentStateHub.setStopKillSwitch(false)
                                } else {
                                    AgentStateHub.setStopKillSwitch(true)
                                    context.stopService(Intent(context, LiveVoiceService::class.java))
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            // 2. Active Tab Content with smooth slide + fade transition
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (fadeIn(tween(210)) + slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 10 * dir }) togetherWith
                            (fadeOut(tween(150)) + slideOutHorizontally(tween(200)) { -it / 12 * dir })
                    },
                    label = "tabTransition"
                ) { tab ->
                    when (tab) {
                        0 -> ChatScreen(
                            assistantName = prefs.assistantName,
                            providerLabel = activeProvider.label.substringBefore(" /"),
                            mcpRunning = mcpRunning,
                            hudState = hudState,
                            messages = messages,
                            savedPresets = savedPrompts,
                            isSending = isSending,
                            errorBanner = lastErrorBanner,
                            onDismissError = { lastErrorBanner = null },
                            onSwitchModel = { modelSheetOpen = true },
                            onSend = ::sendPrompt,
                            onToggleLive = ::toggleLiveVoice,
                            onOpenPresets = { selectedTab = 2 }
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

            // 3. Elevated Floating-Style Rounded Bottom Navigation Bar
            FloatingBottomNavBar(
                selectedTab = selectedTab,
                onSelect = { idx ->
                    if (idx != selectedTab) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = idx
                    }
                }
            )
        }

        // Single-pass ~760ms Animated Reactor Splash Reveal (zero double-splash flicker)
        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(tween(320, easing = FastOutSlowInEasing))
        ) {
            LaunchSplashOverlay()
        }
    }

    // Smooth ModalBottomSheet Model Picker
    if (modelSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { modelSheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = DeepXColors.SurfaceCard,
            contentColor = DeepXColors.Ink,
            scrimColor = Color.Black.copy(alpha = 0.62f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OpenDeepXMark(size = 22.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Switch AI Engine", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Changes apply instantly to chat and HTTP 429/503 fallback.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(14.dp))
                ProviderType.entries.forEach { provider ->
                    val selected = provider == activeProvider
                    val dotColor = providerDotColor(provider)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) DeepXColors.SurfaceElevated else Color.Transparent,
                        border = BorderStroke(
                            width = if (selected) 1.dp else 0.75.dp,
                            color = if (selected) DeepXColors.HairlineActive else DeepXColors.Hairline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable {
                                activeProvider = provider
                                prefs.activeProvider = provider
                                lastErrorBanner = null
                                modelSheetOpen = false
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(provider.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        provider.defaultModel,
                                        color = DeepXColors.InkDim,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            if (selected) {
                                Icon(
                                    imageVector = DeepXIcons.Check,
                                    contentDescription = "Active",
                                    tint = DeepXColors.PrimaryCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Confirmation gate modal for send / delete / payment actions
    pendingConfirm?.let { req ->
        AlertDialog(
            onDismissRequest = { req.onDeny() },
            containerColor = DeepXColors.SurfaceElevated,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    "Confirm Sensitive Action",
                    color = DeepXColors.AmberShield,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Text(req.summary, style = MaterialTheme.typography.bodyMedium)
            },
            confirmButton = {
                Button(
                    onClick = { req.onApprove() },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeepXColors.AmberShield,
                        contentColor = Color(0xFF050811)
                    )
                ) {
                    Text("Approve", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { req.onDeny() }) {
                    Text("Block", color = DeepXColors.CoralStop, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun LaunchSplashOverlay() {
    var launched by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { launched = true }
    val scale by animateFloatAsState(
        targetValue = if (launched) 1f else 0.72f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
        label = "splashScale"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(DeepXColors.BackgroundBrush)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
        ) {
            ReactorOrb(state = VoiceHudState.THINKING, size = 156.dp)
            Spacer(Modifier.height(18.dp))
            Text(
                text = "OpenDeepX",
                style = MaterialTheme.typography.headlineSmall,
                color = DeepXColors.Ink
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Obsidian Cockpit · Pure Kotlin",
                style = MaterialTheme.typography.labelSmall,
                color = DeepXColors.InkSoft
            )
        }
    }
}

@Composable
private fun TopCockpitBar(
    activeProvider: ProviderType,
    pausedForBanking: Boolean,
    hudState: VoiceHudState,
    modelSheetOpen: Boolean,
    onOpenModelPicker: () -> Unit,
    onToggleBank: () -> Unit,
    onToggleLive: () -> Unit
) {
    val liveActive = hudState == VoiceHudState.LISTENING || hudState == VoiceHudState.SPEAKING
    val chevronRot by animateFloatAsState(
        targetValue = if (modelSheetOpen) 180f else 0f,
        animationSpec = tween(220),
        label = "chevRot"
    )
    val bankBg by animateColorAsState(
        targetValue = if (pausedForBanking) DeepXColors.AmberDim else DeepXColors.SurfaceLow,
        label = "bankBg"
    )
    val bankBorder by animateColorAsState(
        targetValue = if (pausedForBanking) DeepXColors.AmberShield.copy(alpha = 0.55f) else DeepXColors.Hairline,
        label = "bankBorder"
    )
    val infinite = rememberInfiniteTransition(label = "liveDot")
    val dotPulse by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "liveDotPulse"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Frosted Model Picker Pill with brand mark
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = DeepXColors.SurfaceLow,
            border = BorderStroke(0.75.dp, if (modelSheetOpen) DeepXColors.HairlineActive else DeepXColors.Hairline),
            modifier = Modifier.clickable { onOpenModelPicker() }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                OpenDeepXMark(size = 20.dp)
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(providerDotColor(activeProvider))
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = activeProvider.label.substringBefore(" /"),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = DeepXIcons.ChevronDown,
                    contentDescription = "Choose model",
                    tint = DeepXColors.InkSoft,
                    modifier = Modifier
                        .size(14.dp)
                        .rotate(chevronRot)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // Compact Bank Shield Pill
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = bankBg,
                border = BorderStroke(0.75.dp, bankBorder),
                modifier = Modifier.clickable { onToggleBank() }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = DeepXIcons.Shield,
                        contentDescription = "Banking shield",
                        tint = if (pausedForBanking) DeepXColors.AmberShield else DeepXColors.InkSoft,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (pausedForBanking) "Paused" else "Bank",
                        color = if (pausedForBanking) DeepXColors.AmberShield else DeepXColors.InkSoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Compact Live Pill with pulsing dot
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (liveActive) DeepXColors.EmeraldDim else DeepXColors.SurfaceLow,
                border = BorderStroke(
                    0.75.dp,
                    if (liveActive) DeepXColors.EmeraldLive.copy(alpha = 0.55f) else DeepXColors.HairlineActive
                ),
                modifier = Modifier.clickable { onToggleLive() }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .graphicsLayer { alpha = if (liveActive) dotPulse else 0.9f }
                            .clip(CircleShape)
                            .background(if (liveActive) DeepXColors.EmeraldLive else DeepXColors.PrimaryCyan)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Live",
                        color = if (liveActive) DeepXColors.EmeraldLive else DeepXColors.PrimaryCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private data class NavTabItem(val label: String, val icon: ImageVector)

@Composable
private fun FloatingBottomNavBar(
    selectedTab: Int,
    onSelect: (Int) -> Unit
) {
    val tabs = remember {
        listOf(
            NavTabItem("Chat", DeepXIcons.Chat),
            NavTabItem("History", DeepXIcons.History),
            NavTabItem("Saved", DeepXIcons.Saved),
            NavTabItem("Settings", DeepXIcons.Settings)
        )
    }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = DeepXColors.SurfaceLow,
        border = BorderStroke(0.75.dp, DeepXColors.Hairline),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(top = 4.dp, bottom = 10.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val tabWidth = maxWidth / tabs.size
            val pillOffset by animateDpAsState(
                targetValue = tabWidth * selectedTab,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                label = "navPillOffset"
            )

            // Smooth sliding pill indicator
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                DeepXColors.PrimaryCyan.copy(alpha = 0.16f),
                                DeepXColors.ElectricBlue.copy(alpha = 0.16f)
                            )
                        )
                    )
                    .border(
                        width = 0.75.dp,
                        color = DeepXColors.HairlineActive,
                        shape = RoundedCornerShape(20.dp)
                    )
            )

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEachIndexed { idx, item ->
                    val active = idx == selectedTab
                    val tint by animateColorAsState(
                        targetValue = if (active) DeepXColors.PrimaryCyan else DeepXColors.InkSoft,
                        animationSpec = tween(200),
                        label = "navTint"
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (active) 1.08f else 0.96f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
                        label = "navScale"
                    )
                    val src = remember { MutableInteractionSource() }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(interactionSource = src, indication = null) { onSelect(idx) }
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier
                                .size(19.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            color = tint,
                            fontSize = 10.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

fun providerDotColor(provider: ProviderType): Color = when (provider) {
    ProviderType.OPENAI -> DeepXColors.DotOpenAi
    ProviderType.ANTHROPIC -> DeepXColors.DotAnthropic
    ProviderType.GEMINI -> DeepXColors.DotGemini
    ProviderType.XAI -> DeepXColors.DotXai
    ProviderType.CUSTOM -> DeepXColors.DotCustom
}
