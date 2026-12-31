package com.naimish.opendeepx.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naimish.opendeepx.model.AgentStep
import com.naimish.opendeepx.model.ChatMessage
import com.naimish.opendeepx.model.SavedPrompt
import com.naimish.opendeepx.model.VoiceHudState
import com.naimish.opendeepx.ui.visual.AgentVisualTelemetry
import com.naimish.opendeepx.ui.visual.Fireball3D
import com.naimish.opendeepx.ui.visual.HeroVisualStyle
import com.naimish.opendeepx.ui.visual.HoloFigure3D

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    assistantName: String,
    providerLabel: String,
    mcpRunning: Boolean,
    hudState: VoiceHudState,
    visual: AgentVisualTelemetry,
    glassIntensity: Float,
    orbScale: Float,
    messages: List<ChatMessage>,
    savedPresets: List<SavedPrompt>,
    isSending: Boolean,
    progressLabel: String,
    errorBanner: String?,
    onDismissError: () -> Unit,
    onSwitchModel: () -> Unit,
    onClearChat: () -> Unit,
    onSend: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onSpeakReply: (String) -> Unit,
    onToggleLive: () -> Unit,
    onSelectDualTab: (HeroVisualStyle) -> Unit
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    var presetSheetOpen by remember { mutableStateOf(false) }
    val showWelcome = messages.isEmpty() && !isSending

    val effectiveHero = when (visual.heroStyle) {
        HeroVisualStyle.FIREBALL -> HeroVisualStyle.FIREBALL
        HeroVisualStyle.HOLO_FIGURE -> HeroVisualStyle.HOLO_FIGURE
        HeroVisualStyle.DUAL_SWITCH -> visual.activeDualTab
    }

    fun copyMessage(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("OpenDeepX Message", text))
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = errorBanner != null) {
            errorBanner?.let { msg ->
                var errorExpanded by remember(msg) { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DeepXColors.DangerDim,
                    border = BorderStroke(0.75.dp, DeepXColors.CoralStop.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable { errorExpanded = !errorExpanded }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = msg,
                                color = DeepXColors.Ink,
                                fontSize = 11.5.sp,
                                maxLines = if (errorExpanded) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .then(
                                        if (errorExpanded) {
                                            Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())
                                        } else {
                                            Modifier
                                        }
                                    )
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Switch Model",
                                color = visual.palette.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { onDismissError(); onSwitchModel() }.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                        if (errorExpanded) {
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    "Copy Full Error",
                                    color = visual.palette.primary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { copyMessage(msg) }
                                )
                                Text(
                                    "Dismiss",
                                    color = DeepXColors.InkSoft,
                                    fontSize = 10.5.sp,
                                    modifier = Modifier.clickable { onDismissError() }
                                )
                            }
                        } else if (msg.length > 72) {
                            Spacer(Modifier.height(3.dp))
                            Text("Tap to expand full error", color = DeepXColors.InkSoft, fontSize = 9.5.sp)
                        }
                    }
                }
            }
        }

        if (showWelcome) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // 3D Hero Stage: Fireball3D or HoloFigure3D
                AnimatedContent(
                    targetState = effectiveHero,
                    transitionSpec = { (fadeIn(tween(240)) + scaleIn(tween(240), 0.9f)) togetherWith (fadeOut(tween(180)) + scaleOut(tween(180), 0.9f)) },
                    label = "heroSwap"
                ) { hero ->
                    if (hero == HeroVisualStyle.FIREBALL) {
                        Fireball3D(telemetry = visual, size = (192f * orbScale).dp, onTap = onToggleLive)
                    } else {
                        HoloFigure3D(telemetry = visual, size = (198f * orbScale).dp, onTap = onToggleLive)
                    }
                }

                // Segmented Fireball | Figure switcher when DUAL_SWITCH is active
                if (visual.heroStyle == HeroVisualStyle.DUAL_SWITCH) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .liquidGlass(RoundedCornerShape(18.dp), glassIntensity, false, 3.dp)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        listOf(HeroVisualStyle.FIREBALL to "Fireball", HeroVisualStyle.HOLO_FIGURE to "Figure").forEach { (style, label) ->
                            val sel = effectiveHero == style
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (sel) visual.palette.primary.copy(alpha = 0.2f) else Color.Transparent)
                                    .clickable { onSelectDualTab(style) }
                                    .padding(horizontal = 14.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    label,
                                    color = if (sel) visual.palette.primary else DeepXColors.InkSoft,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("$assistantName online", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .liquidGlass(RoundedCornerShape(16.dp), glassIntensity, false, 3.dp)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (mcpRunning) DeepXColors.EmeraldLive else visual.palette.primary)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = if (mcpRunning) "$providerLabel Ready  |  MCP Online" else "$providerLabel Ready  |  ${if (visual.tokenSaverMode) "Saver Mode" else "Deep Mode"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepXColors.InkSoft
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Tight 2x2 Action Grid with clean vector icons (zero emojis)
                val actions = listOf(
                    ActionTileData("Read Screen", "Line-by-line narration", DeepXIcons.Doc, visual.palette.primary, savedPresets.getOrNull(0)?.prompt.orEmpty()),
                    ActionTileData("Voice Chat", "Hindi / Urdu / EN live", DeepXIcons.Waveform, DeepXColors.EmeraldLive, savedPresets.getOrNull(1)?.prompt.orEmpty()),
                    ActionTileData("Auto Navigate", "Scroll & summarize", DeepXIcons.Compass, DeepXColors.ElectricBlue, savedPresets.getOrNull(2)?.prompt.orEmpty()),
                    ActionTileData("Draft Reply", "Confirm before send", DeepXIcons.Reply, DeepXColors.AmberShield, savedPresets.getOrNull(3)?.prompt.orEmpty())
                )
                Column(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionGridCard(actions[0], glassIntensity, Modifier.weight(1f)) { onSend(actions[0].prompt) }
                        ActionGridCard(actions[1], glassIntensity, Modifier.weight(1f)) { onSend(actions[1].prompt) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionGridCard(actions[2], glassIntensity, Modifier.weight(1f)) { onSend(actions[2].prompt) }
                        ActionGridCard(actions[3], glassIntensity, Modifier.weight(1f)) { onSend(actions[3].prompt) }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        } else {
            // Active Chat: compact mini 3D hero badge + padded chip strip with soft edge fade
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(44.dp)) {
                    if (effectiveHero == HeroVisualStyle.FIREBALL) {
                        Fireball3D(telemetry = visual, size = 44.dp, onTap = onToggleLive)
                    } else {
                        HoloFigure3D(telemetry = visual, size = 44.dp, onTap = onToggleLive)
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(savedPresets, key = { it.id }) { preset ->
                            Box(
                                modifier = Modifier
                                    .liquidGlass(RoundedCornerShape(18.dp), glassIntensity, false, 2.dp)
                                    .clickable { onSend(preset.prompt) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(preset.title, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                        item {
                            Box(
                                modifier = Modifier
                                    .liquidGlass(RoundedCornerShape(18.dp), glassIntensity, false, 2.dp)
                                    .clickable { onClearChat() }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text("Clear", color = DeepXColors.CoralStop, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    // Soft right edge fade so no chip ever clips harshly
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(24.dp)
                            .height(38.dp)
                            .background(Brush.horizontalGradient(listOf(Color.Transparent, DeepXColors.BgTop.copy(alpha = 0.9f))))
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (visual.compactBubbles) 7.dp else 11.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    ChatBubbleCard(
                        msg = msg,
                        visual = visual,
                        glassIntensity = glassIntensity,
                        onCopy = { copyMessage(msg.text) },
                        onSpeak = { onSpeakReply(msg.text) }
                    )
                }
                if (isSending) {
                    item { ThinkingDotsBubble(glassIntensity, visual.palette.primary, progressLabel) }
                }
            }
        }

        MorphingGlassInputDock(
            draft = draft,
            assistantName = assistantName,
            listening = hudState == VoiceHudState.LISTENING,
            isSending = isSending,
            accent = visual.palette.primary,
            glassIntensity = glassIntensity,
            onDraftChange = { draft = it },
            onOpenPresets = { presetSheetOpen = true },
            onToggleLive = onToggleLive,
            onStopGeneration = onStopGeneration,
            onSend = {
                if (draft.isNotBlank()) {
                    val text = draft
                    draft = ""
                    onSend(text)
                }
            }
        )
    }

    if (presetSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { presetSheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = DeepXColors.SurfaceCard,
            contentColor = DeepXColors.Ink,
            scrimColor = Color.Black.copy(alpha = 0.58f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Quick Modes & Presets", style = MaterialTheme.typography.titleMedium)
                Text("Tap any routine to execute immediately.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(4.dp))
                savedPresets.forEach { preset ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(RoundedCornerShape(18.dp), glassIntensity, false, 3.dp)
                            .clickable { presetSheetOpen = false; onSend(preset.prompt) }
                            .padding(14.dp)
                    ) {
                        Column {
                            Text(preset.title, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(2.dp))
                            Text(preset.prompt, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

private data class ActionTileData(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val prompt: String
)

@Composable
private fun ActionGridCard(
    data: ActionTileData,
    glassIntensity: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium), label = "ts")
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .liquidGlass(RoundedCornerShape(20.dp), glassIntensity, pressed, if (pressed) 9.dp else 4.dp)
            .clickable(interactionSource = interaction, indication = null) { onClick() }
            .padding(13.dp)
    ) {
        Column {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(data.accent.copy(alpha = 0.16f))
            ) {
                Icon(data.icon, data.title, tint = data.accent, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.height(9.dp))
            Text(data.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(data.subtitle, style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, color = DeepXColors.InkDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun formatCleanMarkdown(raw: String, accent: Color): AnnotatedString =
    buildAnnotatedString {
        var i = 0
        while (i < raw.length) {
            when {
                raw.startsWith("**", i) -> {
                    val end = raw.indexOf("**", i + 2)
                    if (end > i + 2) {
                        val inner = raw.substring(i + 2, end)
                        val startIdx = length
                        append(inner)
                        addStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = DeepXColors.Ink), startIdx, length)
                        i = end + 2
                    } else {
                        append(raw[i]); i++
                    }
                }
                raw[i] == '`' -> {
                    val end = raw.indexOf('`', i + 1)
                    if (end > i + 1) {
                        val inner = raw.substring(i + 1, end)
                        val startIdx = length
                        append(inner)
                        addStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                color = accent,
                                background = Color.White.copy(alpha = 0.08f)
                            ),
                            startIdx,
                            length
                        )
                        i = end + 1
                    } else {
                        append(raw[i]); i++
                    }
                }
                else -> {
                    append(raw[i]); i++
                }
            }
        }
    }

@Composable
private fun ChatBubbleCard(
    msg: ChatMessage,
    visual: AgentVisualTelemetry,
    glassIntensity: Float,
    onCopy: () -> Unit,
    onSpeak: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val padV = if (visual.compactBubbles) 8.dp else 11.dp
    val chevronRot by animateFloatAsState(if (expanded) 180f else 0f, tween(220), label = "stepChev")

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 6 }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
        ) {
            if (!msg.isUser && msg.steps.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 5.dp)
                        .liquidGlass(RoundedCornerShape(14.dp), glassIntensity, expanded, 2.dp)
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(DeepXColors.EmeraldLive))
                        Spacer(Modifier.width(6.dp))
                        Text("${msg.steps.size} steps", style = MaterialTheme.typography.labelSmall, color = DeepXColors.Ink)
                        Spacer(Modifier.width(4.dp))
                        Icon(DeepXIcons.ChevronDown, "Expand steps", tint = DeepXColors.InkSoft, modifier = Modifier.size(13.dp).rotate(chevronRot))
                    }
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                ) {
                    Column(modifier = Modifier.fillMaxWidth(0.92f).padding(start = 6.dp, bottom = 7.dp)) {
                        msg.steps.forEachIndexed { idx, step ->
                            StepTimelineRow(step = step, isLast = idx == msg.steps.lastIndex)
                        }
                    }
                }
            }

            if (msg.isUser) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                        .background(DeepXColors.UserBubbleBrush)
                        .border(0.75.dp, visual.palette.primary.copy(alpha = 0.35f), RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                        .clickable { onCopy() }
                        .padding(horizontal = 14.dp, vertical = padV)
                ) {
                    Column {
                        Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(3.dp))
                        Text(msg.timestamp, color = DeepXColors.InkSoft.copy(alpha = 0.7f), fontFamily = FontFamily.Monospace, fontSize = 9.5.sp)
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth(0.93f)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(top = 2.dp, end = 8.dp).size(26.dp).clip(CircleShape).background(DeepXColors.SurfaceElevated)
                    ) {
                        OpenDeepXMark(size = 17.dp, tint = visual.palette.primary)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .liquidGlass(RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp), glassIntensity, false, 3.dp)
                            .clickable { onCopy() }
                            .padding(horizontal = 14.dp, vertical = padV)
                    ) {
                        Column {
                            Text(formatCleanMarkdown(msg.text, visual.palette.primary), style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(5.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(msg.timestamp, color = DeepXColors.InkDim, fontFamily = FontFamily.Monospace, fontSize = 9.5.sp)
                                    Text(
                                        "Speak",
                                        color = visual.palette.primary.copy(alpha = 0.85f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.clickable { onSpeak() }
                                    )
                                    Text(
                                        "Copy",
                                        color = DeepXColors.InkSoft,
                                        fontSize = 10.sp,
                                        modifier = Modifier.clickable { onCopy() }
                                    )
                                }
                                if (visual.showTokenBadges) {
                                    Text(
                                        text = if (msg.estimatedTokens == 0) "0 tok (local)" else "~${msg.estimatedTokens} tok",
                                        color = visual.palette.primary.copy(alpha = 0.8f),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepTimelineRow(step: AgentStep, isLast: Boolean) {
    val dotColor = when (step.status) {
        "OK" -> DeepXColors.EmeraldLive
        "BLOCKED", "ERR" -> DeepXColors.CoralStop
        else -> DeepXColors.AmberShield
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(18.dp)) {
            Spacer(Modifier.height(5.dp))
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
            if (!isLast) Box(modifier = Modifier.width(1.dp).height(26.dp).background(DeepXColors.Hairline))
        }
        Column(modifier = Modifier.weight(1f).padding(start = 6.dp, bottom = if (isLast) 0.dp else 5.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(step.title, color = DeepXColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(step.status, color = dotColor, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
            }
            Text(step.detail, color = DeepXColors.InkDim, fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun ThinkingDotsBubble(glassIntensity: Float, accent: Color, progressLabel: String) {
    val infinite = rememberInfiniteTransition(label = "dots")
    val phase by infinite.animateFloat(0f, 3f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "dp")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(end = 8.dp).size(26.dp).clip(CircleShape).background(DeepXColors.SurfaceElevated)
        ) {
            OpenDeepXMark(size = 17.dp, tint = accent)
        }
        Box(
            modifier = Modifier
                .liquidGlass(RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp), glassIntensity, false, 3.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (i in 0..2) {
                        val dist = kotlin.math.abs(phase - i)
                        val a = 1f - dist.coerceAtMost(1f) * 0.65f
                        Box(modifier = Modifier.size(6.dp).graphicsLayer { alpha = a }.clip(CircleShape).background(accent))
                    }
                }
                if (progressLabel.isNotBlank()) {
                    Text(
                        text = progressLabel,
                        color = DeepXColors.InkSoft,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MorphingGlassInputDock(
    draft: String,
    assistantName: String,
    listening: Boolean,
    isSending: Boolean,
    accent: Color,
    glassIntensity: Float,
    onDraftChange: (String) -> Unit,
    onOpenPresets: () -> Unit,
    onToggleLive: () -> Unit,
    onStopGeneration: () -> Unit,
    onSend: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "micPulse")
    val pulse by infinite.animateFloat(0.88f, 1.24f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse), label = "ms")
    val hasText = draft.isNotBlank()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .liquidGlass(RoundedCornerShape(30.dp), glassIntensity, hasText || listening, 10.dp)
            .padding(horizontal = 7.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable { onOpenPresets() }
            ) {
                Icon(DeepXIcons.Plus, "Presets", tint = DeepXColors.Ink, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(10.dp))
            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.weight(1f)) {
                if (draft.isEmpty()) {
                    Text("Ask $assistantName or command...", color = DeepXColors.InkDim, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    singleLine = true,
                    textStyle = TextStyle(color = DeepXColors.Ink, fontSize = 14.sp, fontFamily = FontFamily.SansSerif),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                if (listening) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .graphicsLayer { scaleX = pulse; scaleY = pulse; alpha = 0.45f }
                            .clip(CircleShape)
                            .background(DeepXColors.EmeraldLive.copy(alpha = 0.35f))
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (listening) DeepXColors.EmeraldDim else Color.White.copy(alpha = 0.07f))
                        .clickable { onToggleLive() }
                ) {
                    Icon(DeepXIcons.Mic, "Voice", tint = if (listening) DeepXColors.EmeraldLive else DeepXColors.InkSoft, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSending) Brush.linearGradient(listOf(DeepXColors.CoralStop, Color(0xFFE11D48)))
                        else Brush.linearGradient(listOf(accent, DeepXColors.ElectricBlue))
                    )
                    .clickable {
                        when {
                            isSending -> onStopGeneration()
                            hasText -> onSend()
                            else -> onToggleLive()
                        }
                    }
            ) {
                if (isSending) {
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF0A0609))
                    )
                } else {
                    AnimatedContent(
                        targetState = hasText,
                        transitionSpec = { (scaleIn(spring(dampingRatio = 0.65f)) + fadeIn(tween(140))) togetherWith (scaleOut(tween(100)) + fadeOut(tween(100))) },
                        label = "ctaMorph"
                    ) { typing ->
                        Icon(
                            imageVector = if (typing) DeepXIcons.Send else DeepXIcons.Waveform,
                            contentDescription = if (typing) "Send" else "Live voice",
                            tint = Color(0xFF04101C),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
