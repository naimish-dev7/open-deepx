package com.naimish.opendeepx.ui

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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naimish.opendeepx.model.AgentStep
import com.naimish.opendeepx.model.ChatMessage
import com.naimish.opendeepx.model.SavedPrompt
import com.naimish.opendeepx.model.VoiceHudState

@Composable
fun ChatScreen(
    assistantName: String,
    providerLabel: String,
    mcpRunning: Boolean,
    hudState: VoiceHudState,
    messages: List<ChatMessage>,
    savedPresets: List<SavedPrompt>,
    isSending: Boolean,
    errorBanner: String?,
    onDismissError: () -> Unit,
    onSwitchModel: () -> Unit,
    onSend: (String) -> Unit,
    onToggleLive: () -> Unit,
    onOpenPresets: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    val showWelcome = messages.isEmpty() && !isSending

    Column(modifier = Modifier.fillMaxSize()) {
        // Inline HTTP 429/503 error banner with one-tap "Switch Model"
        AnimatedVisibility(visible = errorBanner != null) {
            errorBanner?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DeepXColors.DangerDim,
                    border = BorderStroke(0.75.dp, DeepXColors.CoralStop.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            color = DeepXColors.Ink,
                            fontSize = 11.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Switch Model",
                            color = DeepXColors.PrimaryCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable {
                                    onDismissError()
                                    onSwitchModel()
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        if (showWelcome) {
            // Hero Welcome State: Animated ReactorOrb + Greeting + 2x2 Action Grid
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                ReactorOrb(
                    state = hudState,
                    size = 188.dp,
                    onClick = onToggleLive
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Hey, I'm $assistantName",
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DeepXColors.SurfaceCard,
                    border = BorderStroke(0.75.dp, DeepXColors.Hairline)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (mcpRunning) DeepXColors.EmeraldLive else DeepXColors.PrimaryCyan)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = if (mcpRunning) "$providerLabel Ready · MCP Online" else "$providerLabel Ready · MCP Local",
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepXColors.InkSoft
                        )
                    }
                }
                Spacer(Modifier.height(26.dp))

                // Balanced 2x2 Interactive Action Grid (zero clipping on 360px/1080px!)
                val actions = listOf(
                    ActionTileData("Read Screen / PDF", "Line-by-line narration", DeepXIcons.Doc, DeepXColors.PrimaryCyan, savedPresets.getOrNull(0)?.prompt.orEmpty()),
                    ActionTileData("Voice Companion", "Hindi · Urdu · EN live", DeepXIcons.Waveform, DeepXColors.EmeraldLive, savedPresets.getOrNull(1)?.prompt.orEmpty()),
                    ActionTileData("Auto Navigate", "Scroll & summarize", DeepXIcons.Compass, DeepXColors.ElectricBlue, savedPresets.getOrNull(2)?.prompt.orEmpty()),
                    ActionTileData("Draft & Send", "Confirms before send", DeepXIcons.Reply, DeepXColors.AmberShield, savedPresets.getOrNull(3)?.prompt.orEmpty())
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionGridCard(actions[0], Modifier.weight(1f)) { onSend(actions[0].prompt) }
                        ActionGridCard(actions[1], Modifier.weight(1f)) { onSend(actions[1].prompt) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionGridCard(actions[2], Modifier.weight(1f)) { onSend(actions[2].prompt) }
                        ActionGridCard(actions[3], Modifier.weight(1f)) { onSend(actions[3].prompt) }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        } else {
            // Active Conversation: padded LazyRow chip strip with soft edge fade
            Box(modifier = Modifier.fillMaxWidth()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(savedPresets, key = { it.id }) { preset ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = DeepXColors.SurfaceCard,
                            border = BorderStroke(0.75.dp, DeepXColors.Hairline),
                            modifier = Modifier.clickable { onSend(preset.prompt) }
                        ) {
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
                // Subtle right edge fade so chips never look harshly cut off
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(24.dp)
                        .height(38.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, DeepXColors.BgTop.copy(alpha = 0.85f))
                            )
                        )
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    ChatBubbleCard(msg = msg)
                }
                if (isSending) {
                    item { ThinkingDotsBubble() }
                }
            }
        }

        // Morphing Glass Input Dock (fixes ugly "MIC" text + blue circle)
        MorphingGlassInputDock(
            draft = draft,
            assistantName = assistantName,
            listening = hudState == VoiceHudState.LISTENING,
            onDraftChange = { draft = it },
            onOpenPresets = onOpenPresets,
            onToggleLive = onToggleLive,
            onSend = {
                if (draft.isNotBlank()) {
                    val text = draft
                    draft = ""
                    onSend(text)
                }
            }
        )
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "tileScale"
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = DeepXColors.SurfaceCard,
        border = BorderStroke(0.75.dp, if (pressed) data.accent.copy(alpha = 0.45f) else DeepXColors.Hairline),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(interactionSource = interaction, indication = null) { onClick() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(data.accent.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = data.icon,
                    contentDescription = data.title,
                    tint = data.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = data.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = data.subtitle,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 11.sp,
                color = DeepXColors.InkDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChatBubbleCard(msg: ChatMessage) {
    var visible by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(220),
        label = "stepChev"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 6 }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
        ) {
            if (!msg.isUser && msg.steps.isNotEmpty()) {
                // Sleek expandable Step Accordion with rotating chevron + timeline dots
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DeepXColors.SurfaceElevated.copy(alpha = 0.85f),
                    border = BorderStroke(0.75.dp, if (expanded) DeepXColors.HairlineActive else DeepXColors.Hairline),
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .clickable { expanded = !expanded }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(DeepXColors.EmeraldLive)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "${msg.steps.size} steps",
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepXColors.Ink
                        )
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            imageVector = DeepXIcons.ChevronDown,
                            contentDescription = "Expand steps",
                            tint = DeepXColors.InkSoft,
                            modifier = Modifier
                                .size(13.dp)
                                .rotate(chevronRot)
                        )
                    }
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .padding(start = 6.dp, bottom = 8.dp)
                    ) {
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
                        .border(0.75.dp, DeepXColors.HairlineActive, RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Column {
                        Text(text = msg.text, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = msg.timestamp,
                            color = DeepXColors.InkSoft.copy(alpha = 0.7f),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp
                        )
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth(0.92f)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .padding(top = 2.dp, end = 8.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(DeepXColors.SurfaceElevated)
                    ) {
                        OpenDeepXMark(size = 18.dp)
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp),
                        color = DeepXColors.SurfaceCard,
                        border = BorderStroke(0.75.dp, DeepXColors.Hairline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                            Text(text = msg.text, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = msg.timestamp,
                                color = DeepXColors.InkDim,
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
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(DeepXColors.Hairline)
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 6.dp, bottom = if (isLast) 0.dp else 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(step.title, color = DeepXColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(
                    step.status,
                    color = dotColor,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(step.detail, color = DeepXColors.InkDim, fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun ThinkingDotsBubble() {
    val infinite = rememberInfiniteTransition(label = "dots")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "dotPhase"
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(end = 8.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(DeepXColors.SurfaceElevated)
        ) {
            OpenDeepXMark(size = 18.dp)
        }
        Surface(
            shape = RoundedCornerShape(6.dp, 18.dp, 18.dp, 18.dp),
            color = DeepXColors.SurfaceCard,
            border = BorderStroke(0.75.dp, DeepXColors.Hairline)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)
            ) {
                for (i in 0..2) {
                    val dist = kotlin.math.abs(phase - i)
                    val a = (1f - (dist.coerceAtMost(1f) * 0.65f))
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .graphicsLayer { alpha = a }
                            .clip(CircleShape)
                            .background(DeepXColors.PrimaryCyan)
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
    onDraftChange: (String) -> Unit,
    onOpenPresets: () -> Unit,
    onToggleLive: () -> Unit,
    onSend: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "micPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse),
        label = "micScale"
    )
    val hasText = draft.isNotBlank()

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = DeepXColors.SurfaceElevated.copy(alpha = 0.94f),
        border = BorderStroke(0.75.dp, if (hasText || listening) DeepXColors.HairlineActive else DeepXColors.Hairline),
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 7.dp, vertical = 6.dp)
        ) {
            // Left: clean rounded "+" button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(DeepXColors.SurfaceCard)
                    .clickable { onOpenPresets() }
            ) {
                Icon(
                    imageVector = DeepXIcons.Plus,
                    contentDescription = "Presets",
                    tint = DeepXColors.Ink,
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(Modifier.width(10.dp))

            // Center: sleek BasicTextField
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.weight(1f)
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = "Ask $assistantName or command...",
                        color = DeepXColors.InkDim,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = DeepXColors.Ink,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.SansSerif
                    ),
                    cursorBrush = SolidColor(DeepXColors.PrimaryCyan),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.width(6.dp))

            // Right: circular Mic button with pulsing ring when listening
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                if (listening) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .graphicsLayer {
                                scaleX = pulse
                                scaleY = pulse
                                alpha = 0.45f
                            }
                            .clip(CircleShape)
                            .background(DeepXColors.EmeraldLive.copy(alpha = 0.35f))
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (listening) DeepXColors.EmeraldDim else DeepXColors.SurfaceCard)
                        .clickable { onToggleLive() }
                ) {
                    Icon(
                        imageVector = DeepXIcons.Mic,
                        contentDescription = "Voice",
                        tint = if (listening) DeepXColors.EmeraldLive else DeepXColors.InkSoft,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.width(6.dp))

            // Morphing primary gradient CTA (Send arrow when typing, Live Waveform when empty)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(DeepXColors.PrimaryGradient)
                    .clickable {
                        if (hasText) onSend() else onToggleLive()
                    }
            ) {
                AnimatedContent(
                    targetState = hasText,
                    transitionSpec = {
                        (scaleIn(spring(dampingRatio = 0.65f)) + fadeIn(tween(140))) togetherWith
                            (scaleOut(tween(100)) + fadeOut(tween(100)))
                    },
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
