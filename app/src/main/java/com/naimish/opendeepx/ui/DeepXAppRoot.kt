package com.naimish.opendeepx.ui

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.naimish.opendeepx.voice.WakeWordService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeepXAppRoot(onRequestMicPermission: () -> Unit) {
    val context = LocalContext.current
    val prefs = OpenDeepXApp.instance.prefs
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(Unit) {
        DeepXVisualState.load(prefs.glassIntensity, prefs.orbScale)
    }

    val glassIntensity by DeepXVisualState.glassIntensity.collectAsState()
    val orbScale by DeepXVisualState.orbScale.collectAsState()

    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(740L)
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
    val wakeRunning by AgentStateHub.wakeWordRunning.collectAsState()
    val hudState by AgentStateHub.hudState.collectAsState()
    val pendingConfirm by AgentStateHub.pendingConfirm.collectAsState()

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
        val active = hudState == VoiceHudState.LISTENING || hudState == VoiceHudState.SPEAKING || hudState == VoiceHudState.ERROR
        if (active) {
            context.stopService(Intent(context, LiveVoiceService::class.java))
            AgentStateHub.setHud(VoiceHudState.IDLE, "Ready")
        } else {
            onRequestMicPermission()
            ContextCompat.startForegroundService(context, Intent(context, LiveVoiceService::class.java))
        }
    }

    fun toggleWakeWord() {
        if (wakeRunning) {
            prefs.wakeWordEnabled = false
            context.stopService(Intent(context, WakeWordService::class.java))
        } else {
            onRequestMicPermission()
            prefs.wakeWordEnabled = true
            ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))
        }
    }

    val navItems = remember {
        listOf(
            LiquidNavItem("Chat", DeepXIcons.Chat),
            LiquidNavItem("History", DeepXIcons.History),
            LiquidNavItem("Saved", DeepXIcons.Saved),
            LiquidNavItem("Settings", DeepXIcons.Settings)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepXColors.BackgroundBrush)
    ) {
        // Subtle ambient aurora light pools behind glass surfaces (gives true iOS Liquid Glass depth)
        AmbientAuroraLayer(glassIntensity = glassIntensity)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            TopCockpitBar(
                activeProvider = activeProvider,
                pausedForBanking = pausedForBanking,
                wakeRunning = wakeRunning,
                hudState = hudState,
                glassIntensity = glassIntensity,
                modelSheetOpen = modelSheetOpen,
                onOpenModelPicker = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    modelSheetOpen = true
                },
                onToggleBank = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    AgentStateHub.setPausedForBanking(!pausedForBanking)
                },
                onToggleWake = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    toggleWakeWord()
                },
                onToggleLive = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    toggleLiveVoice()
                }
            )

            AnimatedVisibility(visible = mcpRunning || stopKillSwitch || hudState != VoiceHudState.IDLE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp)
                        .liquidGlass(
                            shape = RoundedCornerShape(14.dp),
                            intensity = glassIntensity,
                            active = stopKillSwitch,
                            elevation = 4.dp
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp),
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

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (fadeIn(tween(200)) + slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 10 * dir }) togetherWith
                            (fadeOut(tween(140)) + slideOutHorizontally(tween(190)) { -it / 12 * dir })
                    },
                    label = "tabTransition"
                ) { tab ->
                    when (tab) {
                        0 -> ChatScreen(
                            assistantName = prefs.assistantName,
                            providerLabel = activeProvider.label.substringBefore(" /"),
                            mcpRunning = mcpRunning,
                            hudState = hudState,
                            glassIntensity = glassIntensity,
                            orbScale = orbScale,
                            messages = messages,
                            savedPresets = savedPrompts,
                            isSending = isSending,
                            errorBanner = lastErrorBanner,
                            onDismissError = { lastErrorBanner = null },
                            onSwitchModel = { modelSheetOpen = true },
                            onClearChat = { messages.clear(); lastErrorBanner = null },
                            onSend = ::sendPrompt,
                            onToggleLive = ::toggleLiveVoice
                        )
                        1 -> HistoryScreen(
                            history = history,
                            glassIntensity = glassIntensity,
                            onRerun = ::sendPrompt,
                            onDelete = { entry -> history.remove(entry) },
                            onClearAll = { history.clear() }
                        )
                        2 -> SavedScreen(
                            saved = savedPrompts,
                            glassIntensity = glassIntensity,
                            onRun = ::sendPrompt,
                            onAddCustom = { title, prompt ->
                                savedPrompts.add(
                                    0,
                                    SavedPrompt(
                                        id = "custom_${System.nanoTime()}",
                                        title = title.trim(),
                                        prompt = prompt.trim(),
                                        tag = "CUSTOM"
                                    )
                                )
                            }
                        )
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

            // Draggable iOS 26 Liquid Glass Bottom Tab Slider
            LiquidGlassTabSlider(
                items = navItems,
                selectedIndex = selectedTab,
                glassIntensity = glassIntensity,
                onSelect = { selectedTab = it }
            )
        }

        // Single-pass ~740ms Animated Reactor Splash Reveal
        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(tween(300, easing = FastOutSlowInEasing))
        ) {
            LaunchSplashOverlay()
        }
    }

    // Smooth iOS-style Model Picker ModalBottomSheet
    if (modelSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { modelSheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = DeepXColors.SurfaceCard,
            contentColor = DeepXColors.Ink,
            scrimColor = Color.Black.copy(alpha = 0.60f),
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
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
                    "Instant switch for chat & HTTP 429/503 automatic fallback.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(14.dp))
                ProviderType.entries.forEach { provider ->
                    val selected = provider == activeProvider
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .liquidGlass(
                                shape = RoundedCornerShape(18.dp),
                                intensity = glassIntensity,
                                active = selected,
                                elevation = if (selected) 6.dp else 0.dp
                            )
                            .clickable {
                                activeProvider = provider
                                prefs.activeProvider = provider
                                lastErrorBanner = null
                                modelSheetOpen = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(providerDotColor(provider))
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(provider.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        if (provider == ProviderType.CUSTOM) prefs.customModelId else provider.defaultModel,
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

    pendingConfirm?.let { req ->
        AlertDialog(
            onDismissRequest = { req.onDeny() },
            containerColor = DeepXColors.SurfaceElevated,
            shape = RoundedCornerShape(26.dp),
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
private fun AmbientAuroraLayer(glassIntensity: Float) {
    val infinite = rememberInfiniteTransition(label = "aurora")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "auroraDrift"
    )
    val a = (0.08f + glassIntensity * 0.14f)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(DeepXColors.PrimaryCyan.copy(alpha = a), Color.Transparent),
                center = Offset(w * (0.22f + drift * 0.2f), h * 0.24f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(w * (0.22f + drift * 0.2f), h * 0.24f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(DeepXColors.ElectricBlue.copy(alpha = a * 0.9f), Color.Transparent),
                center = Offset(w * (0.82f - drift * 0.18f), h * 0.68f),
                radius = w * 0.68f
            ),
            radius = w * 0.68f,
            center = Offset(w * (0.82f - drift * 0.18f), h * 0.68f)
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
            Text("OpenDeepX", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "Liquid Glass · Pure Kotlin",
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
    wakeRunning: Boolean,
    hudState: VoiceHudState,
    glassIntensity: Float,
    modelSheetOpen: Boolean,
    onOpenModelPicker: () -> Unit,
    onToggleBank: () -> Unit,
    onToggleWake: () -> Unit,
    onToggleLive: () -> Unit
) {
    val liveActive = hudState == VoiceHudState.LISTENING || hudState == VoiceHudState.SPEAKING
    val chevronRot by animateFloatAsState(
        targetValue = if (modelSheetOpen) 180f else 0f,
        animationSpec = tween(220),
        label = "chevRot"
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
        Box(
            modifier = Modifier
                .liquidGlass(
                    shape = RoundedCornerShape(24.dp),
                    intensity = glassIntensity,
                    active = modelSheetOpen,
                    elevation = 8.dp
                )
                .clickable { onOpenModelPicker() }
                .padding(horizontal = 11.dp, vertical = 7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            // One-tap Jarvis Wake-Word Pill
            Box(
                modifier = Modifier
                    .liquidGlass(
                        shape = RoundedCornerShape(22.dp),
                        intensity = glassIntensity,
                        active = wakeRunning,
                        elevation = 6.dp
                    )
                    .clickable { onToggleWake() }
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .graphicsLayer { alpha = if (wakeRunning) dotPulse else 0.45f }
                            .clip(CircleShape)
                            .background(if (wakeRunning) DeepXColors.EmeraldLive else DeepXColors.InkDim)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Wake",
                        color = if (wakeRunning) DeepXColors.EmeraldLive else DeepXColors.InkSoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            val bankTint by animateColorAsState(
                targetValue = if (pausedForBanking) DeepXColors.AmberShield else DeepXColors.InkSoft,
                label = "bankTint"
            )
            Box(
                modifier = Modifier
                    .liquidGlass(
                        shape = RoundedCornerShape(22.dp),
                        intensity = glassIntensity,
                        active = pausedForBanking,
                        elevation = 6.dp
                    )
                    .clickable { onToggleBank() }
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = DeepXIcons.Shield,
                    contentDescription = if (pausedForBanking) "Bank Paused" else "Bank Shield",
                    tint = bankTint,
                    modifier = Modifier.size(14.dp)
                )
            }

            Box(
                modifier = Modifier
                    .liquidGlass(
                        shape = RoundedCornerShape(22.dp),
                        intensity = glassIntensity,
                        active = liveActive,
                        elevation = 6.dp
                    )
                    .clickable { onToggleLive() }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .graphicsLayer { alpha = if (liveActive) dotPulse else 0.95f }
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

fun providerDotColor(provider: ProviderType): Color = when (provider) {
    ProviderType.OPENAI -> DeepXColors.DotOpenAi
    ProviderType.ANTHROPIC -> DeepXColors.DotAnthropic
    ProviderType.GEMINI -> DeepXColors.DotGemini
    ProviderType.XAI -> DeepXColors.DotXai
    ProviderType.CUSTOM -> DeepXColors.DotCustom
}
