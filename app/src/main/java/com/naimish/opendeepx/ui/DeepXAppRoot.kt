package com.naimish.opendeepx.ui

import android.content.Intent
import android.speech.tts.TextToSpeech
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.naimish.opendeepx.ai.AgentExecutor
import com.naimish.opendeepx.ai.AiRouter
import com.naimish.opendeepx.ai.LocalCommandEngine
import com.naimish.opendeepx.data.LocalStore
import com.naimish.opendeepx.mcp.McpServerService
import com.naimish.opendeepx.model.AgentStateHub
import com.naimish.opendeepx.model.AgentStep
import com.naimish.opendeepx.model.ChatMessage
import com.naimish.opendeepx.model.HistoryEntry
import com.naimish.opendeepx.model.ProviderType
import com.naimish.opendeepx.model.SavedPrompt
import com.naimish.opendeepx.model.VoiceHudState
import com.naimish.opendeepx.ui.audio.JarvisSfx
import com.naimish.opendeepx.ui.visual.AgentVisualHub
import com.naimish.opendeepx.ui.visual.AgentVisualMode
import com.naimish.opendeepx.ui.visual.Fireball3D
import com.naimish.opendeepx.ui.visual.HeroVisualStyle
import com.naimish.opendeepx.ui.visual.HoloFigure3D
import com.naimish.opendeepx.voice.LiveVoiceService
import com.naimish.opendeepx.voice.WakeWordService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeepXAppRoot(onRequestMicPermission: () -> Unit) {
    val context = LocalContext.current
    val prefs = OpenDeepXApp.instance.prefs
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    // Hydrate visual state from encrypted prefs once at launch
    LaunchedEffect(Unit) {
        DeepXVisualState.load(prefs.glassIntensity, prefs.orbScale)
        AgentVisualHub.update {
            it.copy(
                heroStyle = prefs.heroVisualStyle,
                palette = prefs.accentPalette,
                quality = prefs.graphicsQuality,
                blinkingEnabled = prefs.blinkingEnabled,
                lipSyncEnabled = prefs.lipSyncEnabled,
                floatingMini3d = prefs.floatingMini3d,
                reducedMotion = prefs.reducedMotion,
                compactBubbles = prefs.compactBubbles,
                showTokenBadges = prefs.showTokenBadges,
                strictCleanMode = prefs.strictCleanMode,
                tokenSaverMode = prefs.tokenSaverMode,
                historyWindow = prefs.historyWindow,
                fallbackChainEnabled = prefs.fallbackChainEnabled
            )
        }
    }

    val glassIntensity by DeepXVisualState.glassIntensity.collectAsState()
    val orbScale by DeepXVisualState.orbScale.collectAsState()
    val visual by AgentVisualHub.state.collectAsState()

    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(700L)
        showSplash = false
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var activeProvider by remember { mutableStateOf(prefs.activeProvider) }
    var modelSheetOpen by remember { mutableStateOf(false) }
    var isSending by remember { mutableStateOf(false) }
    var progressLabel by remember { mutableStateOf("") }
    var activeChatJob by remember { mutableStateOf<Job?>(null) }
    var lastErrorBanner by remember { mutableStateOf<String?>(null) }
    var jarvisMode by remember { mutableStateOf(prefs.launchInJarvisMode) }
    var ttsReady by remember { mutableStateOf(false) }

    val replyTts = remember {
        var inst: TextToSpeech? = null
        inst = TextToSpeech(context.applicationContext) { st ->
            if (st == TextToSpeech.SUCCESS) {
                runCatching { inst?.language = Locale.US }
                ttsReady = true
            }
        }
        inst
    }
    DisposableEffect(replyTts) {
        onDispose { runCatching { replyTts.stop(); replyTts.shutdown() } }
    }

    val pausedForBanking by AgentStateHub.pausedForBanking.collectAsState()
    val stopKillSwitch by AgentStateHub.stopKillSwitch.collectAsState()
    val mcpRunning by AgentStateHub.mcpRunning.collectAsState()
    val wakeRunning by AgentStateHub.wakeWordRunning.collectAsState()
    val hudState by AgentStateHub.hudState.collectAsState()
    val liveDiag by AgentStateHub.liveDiag.collectAsState()
    val pendingConfirm by AgentStateHub.pendingConfirm.collectAsState()

    // Sync Banking Pause into 3D visual mode automatically
    LaunchedEffect(pausedForBanking) {
        if (pausedForBanking) {
            AgentVisualHub.setMode(AgentVisualMode.PAUSED_BANKING, "bank_shield")
        } else if (visual.mode == AgentVisualMode.PAUSED_BANKING) {
            AgentVisualHub.setMode(AgentVisualMode.IDLE)
        }
    }

    val persisted = remember { LocalStore.load(context) }
    val messages = remember { mutableStateListOf<ChatMessage>().apply { addAll(persisted.messages) } }
    val history = remember { mutableStateListOf<HistoryEntry>().apply { addAll(persisted.history) } }
    val savedPrompts = remember { mutableStateListOf<SavedPrompt>().apply { addAll(persisted.savedPrompts) } }

    fun persistStore() {
        val msgCopy = messages.toList()
        val histCopy = history.toList()
        val savedCopy = savedPrompts.toList()
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            LocalStore.save(context.applicationContext, msgCopy, histCopy, savedCopy)
        }
    }

    fun speakReply(rawText: String) {
        val clean = AiRouter.cleanForSpeech(rawText).take(420)
        if (clean.isBlank()) return
        if (AgentStateHub.liveConnected.value) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, LiveVoiceService::class.java)
                    .setAction(LiveVoiceService.ACTION_SEND_TEXT)
                    .putExtra(LiveVoiceService.EXTRA_MESSAGE, "Read this aloud briefly and calmly: $clean")
            )
        } else if (ttsReady) {
            runCatching {
                replyTts.setSpeechRate(prefs.voiceSpeed.coerceIn(0.75f, 1.4f))
                replyTts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "reply_speak")
            }
        }
    }

    fun stopGeneration() {
        activeChatJob?.cancel()
        activeChatJob = null
        isSending = false
        progressLabel = ""
        AgentStateHub.setStopKillSwitch(true)
        AgentStateHub.setHud(VoiceHudState.IDLE, "Stopped")
        AgentVisualHub.setMode(AgentVisualMode.IDLE)
    }

    fun normalizeWake(s: String): String =
        s.lowercase(Locale.US)
            .replace("'", "")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun sendPrompt(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || isSending) return
        lastErrorBanner = null
        AgentStateHub.setStopKillSwitch(false)
        val priorTurns = AiRouter.turnsFromMessages(messages.toList(), prefs.historyWindow)
        messages.add(ChatMessage(isUser = true, text = clean))
        persistStore()
        selectedTab = 0

        // 1. Local Wake Intercept (0 API tokens!)
        val normInput = normalizeWake(clean)
        val phrases = prefs.wakePhrasesCsv.split(",").map { normalizeWake(it) }.filter { it.isNotBlank() }
        val wakeMatched = phrases.firstOrNull { normInput == it || (normInput.startsWith(it) && normInput.length <= it.length + 14) }
        if (wakeMatched != null) {
            JarvisSfx.play(JarvisSfx.Effect.WAKE_CHIME)
            AgentVisualHub.setMode(AgentVisualMode.SPEAKING, "local_wake")
            AgentVisualHub.setSpeechLevel(0.85f)
            AgentStateHub.setHud(VoiceHudState.SPEAKING, prefs.wakeGreeting)
            messages.add(
                ChatMessage(
                    isUser = false,
                    text = prefs.wakeGreeting,
                    steps = listOf(AgentStep("Local Wake Intercept", "Matched \"$wakeMatched\" (0 API tokens)", "OK")),
                    estimatedTokens = 0
                )
            )
            persistStore()
            scope.launch {
                delay(2400L)
                AgentVisualHub.setSpeechLevel(0f)
                AgentVisualHub.setMode(AgentVisualMode.IDLE)
                AgentStateHub.setHud(VoiceHudState.IDLE, "Ready")
            }
            return
        }

        // 2. Offline Instant Command Engine (0 API tokens, zero latency!)
        val localHit = LocalCommandEngine.tryExecute(context, prefs, clean)
        if (localHit != null) {
            JarvisSfx.play(JarvisSfx.Effect.LISTEN_TICK)
            messages.add(
                ChatMessage(
                    isUser = false,
                    text = localHit.reply,
                    steps = localHit.steps,
                    estimatedTokens = 0
                )
            )
            history.add(0, HistoryEntry(title = clean.take(48), provider = "Local (0 tok)", stepCount = localHit.steps.size))
            persistStore()
            localHit.enterJarvisMode?.let { jarvisMode = it }
            if (localHit.stopAllServices) {
                context.stopService(Intent(context, LiveVoiceService::class.java))
                context.stopService(Intent(context, WakeWordService::class.java))
                context.stopService(Intent(context, McpServerService::class.java))
            }
            return
        }

        // 3. Autonomous Multi-Step Agent Tool Loop across all 5 providers
        isSending = true
        progressLabel = "Thinking..."
        AgentStateHub.setHud(VoiceHudState.THINKING, "Thinking...")
        AgentVisualHub.setMode(AgentVisualMode.THINKING, activeProvider.label)

        activeChatJob = scope.launch {
            val result = AgentExecutor.run(
                context = context,
                prefs = prefs,
                userMessage = clean,
                history = priorTurns,
                provider = activeProvider,
                onStep = { /* streamed inside result */ },
                onProgress = { label -> progressLabel = label }
            )
            if (!result.ok) {
                lastErrorBanner = "HTTP ${result.httpCode} on ${activeProvider.label}: ${result.finalText}"
                JarvisSfx.play(JarvisSfx.Effect.ALERT_SOFT)
                AgentVisualHub.setMode(AgentVisualMode.ERROR, "http_${result.httpCode}")
            } else {
                AgentVisualHub.setMode(AgentVisualMode.SPEAKING, "reply")
                AgentVisualHub.setSpeechLevel(0.7f)
            }
            messages.add(
                ChatMessage(
                    isUser = false,
                    text = result.finalText,
                    steps = result.steps,
                    estimatedTokens = result.totalTokens
                )
            )
            history.add(0, HistoryEntry(title = clean.take(48), provider = activeProvider.label, stepCount = result.steps.size))
            persistStore()
            AgentStateHub.setHud(VoiceHudState.IDLE, if (result.ok) "Ready" else "Error")
            isSending = false
            progressLabel = ""
            activeChatJob = null
            delay(1600L)
            AgentVisualHub.setSpeechLevel(0f)
            if (!pausedForBanking) AgentVisualHub.setMode(AgentVisualMode.IDLE)
        }
    }

    fun toggleLiveVoice() {
        val active = hudState == VoiceHudState.LISTENING || hudState == VoiceHudState.SPEAKING || hudState == VoiceHudState.ERROR
        if (active) {
            context.stopService(Intent(context, LiveVoiceService::class.java))
            AgentStateHub.setHud(VoiceHudState.IDLE, "Ready")
            AgentVisualHub.setMode(AgentVisualMode.IDLE)
        } else {
            onRequestMicPermission()
            AgentVisualHub.setMode(AgentVisualMode.LISTENING, "live_voice")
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
        AmbientAuroraLayer(glassIntensity = glassIntensity, accent = visual.palette.primary, secondary = visual.palette.secondary)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            TopCockpitBar(
                activeProvider = activeProvider,
                modelLabel = if (activeProvider == ProviderType.GEMINI) prefs.geminiModelId else activeProvider.label.substringBefore(" /"),
                pausedForBanking = pausedForBanking,
                wakeRunning = wakeRunning,
                hudState = hudState,
                glassIntensity = glassIntensity,
                palettePrimary = visual.palette.primary,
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
                },
                onEnterJarvis = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    jarvisMode = true
                },
                onOpenSettings = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 3
                }
            )

            AnimatedVisibility(visible = mcpRunning || stopKillSwitch || hudState != VoiceHudState.IDLE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp)
                        .liquidGlass(RoundedCornerShape(14.dp), glassIntensity, stopKillSwitch, 4.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = when {
                            stopKillSwitch -> "Kill-switch engaged"
                            mcpRunning -> "MCP 127.0.0.1:${prefs.mcpServerPort} online"
                            else -> "Voice: ${hudState.label}"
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
                                    AgentVisualHub.setMode(AgentVisualMode.IDLE)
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
                        (fadeIn(tween(190)) + slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 10 * dir }) togetherWith
                            (fadeOut(tween(130)) + slideOutHorizontally(tween(180)) { -it / 12 * dir })
                    },
                    label = "tabTransition"
                ) { tab ->
                    when (tab) {
                        0 -> ChatScreen(
                            assistantName = prefs.assistantName,
                            providerLabel = activeProvider.label.substringBefore(" /"),
                            mcpRunning = mcpRunning,
                            hudState = hudState,
                            visual = visual,
                            glassIntensity = glassIntensity,
                            orbScale = orbScale,
                            messages = messages,
                            savedPresets = savedPrompts,
                            isSending = isSending,
                            progressLabel = progressLabel,
                            errorBanner = lastErrorBanner,
                            onDismissError = { lastErrorBanner = null },
                            onSwitchModel = { modelSheetOpen = true },
                            onClearChat = { messages.clear(); lastErrorBanner = null; persistStore() },
                            onSend = ::sendPrompt,
                            onStopGeneration = ::stopGeneration,
                            onSpeakReply = ::speakReply,
                            onToggleLive = ::toggleLiveVoice,
                            onSelectDualTab = { tabStyle ->
                                AgentVisualHub.update { it.copy(activeDualTab = tabStyle) }
                            }
                        )
                        1 -> HistoryScreen(
                            history = history,
                            glassIntensity = glassIntensity,
                            onRerun = ::sendPrompt,
                            onDelete = { history.remove(it); persistStore() },
                            onClearAll = { history.clear(); persistStore() }
                        )
                        2 -> SavedScreen(
                            saved = savedPrompts,
                            glassIntensity = glassIntensity,
                            onRun = ::sendPrompt,
                            onAddCustom = { title, prompt ->
                                savedPrompts.add(0, SavedPrompt("custom_${System.nanoTime()}", title.trim(), prompt.trim(), "CUSTOM"))
                                persistStore()
                            }
                        )
                        3 -> SettingsScreen(
                            activeProvider = activeProvider,
                            onProviderChanged = {
                                activeProvider = it
                                prefs.activeProvider = it
                            },
                            onRequestMicPermission = onRequestMicPermission,
                            onEnterJarvisMode = { jarvisMode = true },
                            onClearAllStorage = {
                                messages.clear()
                                history.clear()
                                LocalStore.clearAll(context)
                                lastErrorBanner = null
                            }
                        )
                    }
                }
            }

            if (!visual.strictCleanMode || selectedTab != 0 || messages.isEmpty()) {
                LiquidGlassTabSlider(
                    items = navItems,
                    selectedIndex = selectedTab,
                    glassIntensity = glassIntensity,
                    onSelect = { selectedTab = it }
                )
            }
        }

        AnimatedVisibility(
            visible = jarvisMode && !showSplash,
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(220))
        ) {
            JarvisCinemaHud(
                visual = visual,
                hudState = hudState,
                liveDiag = liveDiag,
                pausedForBanking = pausedForBanking,
                orbScale = orbScale,
                onToggleBanking = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    AgentStateHub.setPausedForBanking(!pausedForBanking)
                },
                onSwapHero = {
                    val cur = when (visual.heroStyle) {
                        HeroVisualStyle.FIREBALL -> HeroVisualStyle.FIREBALL
                        HeroVisualStyle.HOLO_FIGURE -> HeroVisualStyle.HOLO_FIGURE
                        HeroVisualStyle.DUAL_SWITCH -> visual.activeDualTab
                    }
                    val next = if (cur == HeroVisualStyle.FIREBALL) HeroVisualStyle.HOLO_FIGURE else HeroVisualStyle.FIREBALL
                    AgentVisualHub.update { it.copy(heroStyle = HeroVisualStyle.DUAL_SWITCH, activeDualTab = next) }
                    prefs.heroVisualStyle = HeroVisualStyle.DUAL_SWITCH
                },
                onToggleLive = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    toggleLiveVoice()
                },
                onStopLive = {
                    JarvisSfx.play(JarvisSfx.Effect.STANDBY_DOWN)
                    context.stopService(Intent(context, LiveVoiceService::class.java))
                    AgentStateHub.setHud(VoiceHudState.IDLE, "Standing by")
                    AgentVisualHub.setMode(AgentVisualMode.IDLE)
                },
                onExit = { jarvisMode = false }
            )
        }

        AnimatedVisibility(visible = showSplash, exit = fadeOut(tween(280, easing = FastOutSlowInEasing))) {
            LaunchSplashOverlay(visual = visual)
        }
    }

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
                    OpenDeepXMark(size = 22.dp, tint = visual.palette.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Switch AI Engine", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text("Fallback chain: Gemini -> OpenRouter :free -> Groq", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(14.dp))
                ProviderType.entries.forEach { provider ->
                    val selected = provider == activeProvider
                    val modelText = when (provider) {
                        ProviderType.GEMINI -> prefs.geminiModelId
                        ProviderType.CUSTOM -> prefs.customModelId
                        else -> provider.defaultModel
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .liquidGlass(RoundedCornerShape(18.dp), glassIntensity, selected, if (selected) 5.dp else 0.dp)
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
                                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(providerDotColor(provider)))
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(provider.label, style = MaterialTheme.typography.titleSmall)
                                    Text(modelText, color = DeepXColors.InkDim, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                }
                            }
                            if (selected) {
                                Icon(DeepXIcons.Check, contentDescription = "Active", tint = visual.palette.primary, modifier = Modifier.size(18.dp))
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
            shape = RoundedCornerShape(24.dp),
            title = { Text("Confirm Sensitive Action", color = DeepXColors.AmberShield, style = MaterialTheme.typography.titleMedium) },
            text = { Text(req.summary, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(
                    onClick = { req.onApprove() },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepXColors.AmberShield, contentColor = Color(0xFF050811))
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
private fun AmbientAuroraLayer(glassIntensity: Float, accent: Color, secondary: Color) {
    val infinite = rememberInfiniteTransition(label = "aurora")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "auroraDrift"
    )
    val a = 0.08f + glassIntensity * 0.13f
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(listOf(accent.copy(alpha = a), Color.Transparent), Offset(w * (0.2f + drift * 0.2f), h * 0.24f), w * 0.7f),
            radius = w * 0.7f,
            center = Offset(w * (0.2f + drift * 0.2f), h * 0.24f)
        )
        drawCircle(
            brush = Brush.radialGradient(listOf(secondary.copy(alpha = a * 0.85f), Color.Transparent), Offset(w * (0.82f - drift * 0.18f), h * 0.68f), w * 0.66f),
            radius = w * 0.66f,
            center = Offset(w * (0.82f - drift * 0.18f), h * 0.68f)
        )
    }
}

@Composable
private fun LaunchSplashOverlay(visual: com.naimish.opendeepx.ui.visual.AgentVisualTelemetry) {
    var launched by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { launched = true }
    val scale by animateFloatAsState(
        targetValue = if (launched) 1f else 0.74f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
        label = "splashScale"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().background(DeepXColors.BackgroundBrush)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
        ) {
            if (visual.heroStyle == HeroVisualStyle.FIREBALL) {
                Fireball3D(telemetry = visual.copy(mode = AgentVisualMode.THINKING), size = 160.dp)
            } else {
                HoloFigure3D(telemetry = visual.copy(mode = AgentVisualMode.THINKING), size = 168.dp)
            }
            Spacer(Modifier.height(16.dp))
            Text("OpenDeepX", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text("V6 Master  |  Pure Kotlin", style = MaterialTheme.typography.labelSmall, color = DeepXColors.InkSoft)
        }
    }
}

@Composable
private fun TopCockpitBar(
    activeProvider: ProviderType,
    modelLabel: String,
    pausedForBanking: Boolean,
    wakeRunning: Boolean,
    hudState: VoiceHudState,
    glassIntensity: Float,
    palettePrimary: Color,
    modelSheetOpen: Boolean,
    onOpenModelPicker: () -> Unit,
    onToggleBank: () -> Unit,
    onToggleWake: () -> Unit,
    onToggleLive: () -> Unit,
    onEnterJarvis: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val liveActive = hudState == VoiceHudState.LISTENING || hudState == VoiceHudState.SPEAKING
    val chevronRot by animateFloatAsState(if (modelSheetOpen) 180f else 0f, tween(220), label = "chevRot")
    val infinite = rememberInfiniteTransition(label = "liveDot")
    val dotPulse by infinite.animateFloat(0.45f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "dp")
    val shieldTint by animateColorAsState(
        if (pausedForBanking) DeepXColors.AmberShield else palettePrimary.copy(alpha = 0.85f),
        label = "shieldTint"
    )

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Model Pill Dropdown
        Box(
            modifier = Modifier
                .liquidGlass(RoundedCornerShape(22.dp), glassIntensity, modelSheetOpen, 6.dp)
                .clickable { onOpenModelPicker() }
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OpenDeepXMark(size = 16.dp, tint = palettePrimary)
                Spacer(Modifier.width(5.dp))
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(providerDotColor(activeProvider)))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = modelLabel.take(9),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(2.dp))
                Icon(DeepXIcons.ChevronDown, "Choose model", tint = DeepXColors.InkSoft, modifier = Modifier.size(12.dp).rotate(chevronRot))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            // Wake pill
            Box(
                modifier = Modifier
                    .liquidGlass(RoundedCornerShape(20.dp), glassIntensity, wakeRunning, 4.dp)
                    .clickable { onToggleWake() }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .graphicsLayer { alpha = if (wakeRunning) dotPulse else 0.45f }
                            .clip(CircleShape)
                            .background(if (wakeRunning) DeepXColors.EmeraldLive else DeepXColors.InkDim)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Wake", color = if (wakeRunning) DeepXColors.EmeraldLive else DeepXColors.InkSoft, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                }
            }

            // Crisp geometric Shield icon (amber when paused, subtle cyan when armed)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .liquidGlass(CircleShape, glassIntensity, pausedForBanking, 4.dp)
                    .clickable { onToggleBank() }
            ) {
                Icon(
                    imageVector = DeepXIcons.Shield,
                    contentDescription = if (pausedForBanking) "Banking Paused" else "Banking Shield Armed",
                    tint = shieldTint,
                    modifier = Modifier.size(14.dp)
                )
            }

            // Live pill
            Box(
                modifier = Modifier
                    .liquidGlass(RoundedCornerShape(20.dp), glassIntensity, liveActive, 4.dp)
                    .clickable { onToggleLive() }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .graphicsLayer { alpha = if (liveActive) dotPulse else 0.9f }
                            .clip(CircleShape)
                            .background(if (liveActive) DeepXColors.EmeraldLive else palettePrimary)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Live", color = if (liveActive) DeepXColors.EmeraldLive else palettePrimary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Full-screen Jarvis Cinema HUD button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .liquidGlass(CircleShape, glassIntensity, false, 4.dp)
                    .clickable { onEnterJarvis() }
            ) {
                Icon(CinemaIcons.HudFrame, "Jarvis Mode HUD", tint = palettePrimary.copy(alpha = 0.9f), modifier = Modifier.size(14.dp))
            }

            // Direct Gear Settings icon button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .liquidGlass(CircleShape, glassIntensity, false, 4.dp)
                    .clickable { onOpenSettings() }
            ) {
                Icon(DeepXIcons.Settings, "Open Settings", tint = DeepXColors.InkSoft, modifier = Modifier.size(14.dp))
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
