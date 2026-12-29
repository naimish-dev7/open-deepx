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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    assistantName: String,
    providerLabel: String,
    mcpRunning: Boolean,
    hudState: VoiceHudState,
    glassIntensity: Float,
    orbScale: Float,
    messages: List<ChatMessage>,
    savedPresets: List<SavedPrompt>,
    isSending: Boolean,
    errorBanner: String?,
    onDismissError: () -> Unit,
    onSwitchModel: () -> Unit,
    onClearChat: () -> Unit,
    onSend: (String) -> Unit,
    onToggleLive: () -> Unit
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    var presetSheetOpen by remember { mutableStateOf(false) }
    val showWelcome = messages.isEmpty() && !isSending

    fun copyMessage(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("OpenDeepX Message", text))
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = errorBanner != null) {
            errorBanner?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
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
                        Text(msg, color = DeepXColors.Ink, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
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
                    size = (182f * orbScale).dp,
                    onClick = onToggleLive
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Hey, I'm $assistantName",
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .liquidGlass(
                            shape = RoundedCornerShape(18.dp),
                            intensity = glassIntensity,
                            elevation = 4.dp
                        )
                        .padding(horizontal = 13.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (mcpRunning) DeepXColors.EmeraldLive else DeepXColors.PrimaryCyan)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = if (mcpRunning) "$providerLabel Ready · MCP Online" else "$providerLabel Ready · Tap Orb for Live",
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepXColors.InkSoft
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))

                val actions = listOf(
                    ActionTileData("Read Screen / PDF", "Line-by-line narration", DeepXIcons.Doc, DeepXColors.PrimaryCyan, savedPresets.getOrNull(0)?.prompt.orEmpty()),
                    ActionTileData("Voice Companion", "Hindi · Urdu · EN live", DeepXIcons.Waveform, DeepXColors.EmeraldLive, savedPresets.getOrNull(1)?.prompt.orEmpty()),
                    ActionTileData("Auto Navigate", "Scroll & summarize", DeepXIcons.Compass, DeepXColors.ElectricBlue, savedPresets.getOrNull(2)?.prompt.orEmpty()),
                    ActionTileData("Draft & Send", "Confirms before send", DeepXIcons.Reply, DeepXColors.AmberShield, savedPresets.getOrNull(3)?.prompt.orEmpty())
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionGridCard(actions[0], glassIntensity, Modifier.weight(1f)) { onSend(actions[0].prompt) }
                        ActionGridCard(actions[1], glassIntensity, Modifier.weight(1f)) { onSend(actions[1].prompt) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        ActionGridCard(actions[2], glassIntensity, Modifier.weight(1f)) { onSend(actions[2].prompt) }
                        ActionGridCard(actions[3], glassIntensity, Modifier.weight(1f)) { onSend(actions[3].prompt) }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(savedPresets, key = { it.id }) { preset ->
                        Box(
                            modifier = Modifier
                                .liquidGlass(shape = RoundedCornerShape(18.dp), intensity = glassIntensity, elevation = 3.dp)
                                .clickable { onSend(preset.prompt) }
                                .padding(horizontal = 13.dp, vertical = 7.dp)
                        ) {
                            Text(preset.title, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                    item {
                        Box(
                            modifier = Modifier
                                .liquidGlass(shape = RoundedCornerShape(18.dp), intensity = glassIntensity, elevation = 2.dp)
                                .clickable { onClearChat() }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text("Clear", color = DeepXColors.CoralStop, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(24.dp)
                        .height(38.dp)
                        .background(
                            Brush.horizontalGradient(listOf(Color.Transparent, DeepXColors.BgTop.copy(alpha = 0.85f)))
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
                    ChatBubbleCard(msg = msg, glassIntensity = glassIntensity, onCopy = { copyMessage(msg.text) })
                }
                if (isSending) {
                    item { ThinkingDotsBubble(glassIntensity) }
                }
            }
        }

        MorphingGlassInputDock(
            draft = draft,
            assistantName = assistantName,
            listening = hudState == VoiceHudState.LISTENING,
            glassIntensity = glassIntensity,
            onDraftChange = { draft = it },
            onOpenPresets = { presetSheetOpen = true },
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

    // In-place "+" Quick Presets & Actions Bottom Sheet (stays inside Chat!)
    if (presetSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { presetSheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = DeepXColors.SurfaceCard,
            contentColor = DeepXColors.Ink,
            scrimColor = Color.Black.copy(alpha = 0.58f),
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Quick Modes & Presets", style = MaterialTheme.typography.titleMedium)
                Text("Tap any routine to execute immediately in Chat.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(4.dp))
                savedPresets.forEach { preset ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = RoundedCornerShape(18.dp), intensity = glassIntensity, elevation = 3.dp)
                            .clickable {
                                presetSheetOpen = false
                                onSend(preset.prompt)
                            }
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
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium),
        label = "tileScale"
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidGlass(
                shape = RoundedCornerShape(22.dp),
                intensity = glassIntensity,
                active = pressed,
                elevation = if (pressed) 10.dp else 5.dp
            )
            .clickable(interactionSource = interaction, indication = null) { onClick() }
            .padding(14.dp)
    ) {
        Column {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(data.accent.copy(alpha = 0.16f))
            ) {
                Icon(
                    imageVector = data.icon,
                    contentDescription = data.title,
                    tint = data.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(data.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(data.subtitle, style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, color = DeepXColors.InkDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ChatBubbleCard(
    msg: ChatMessage,
    glassIntensity: Float,
    onCopy: () -> Unit
) {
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
                Box(
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .liquidGlass(
                            shape = RoundedCornerShape(14.dp),
                            intensity = glassIntensity,
                            active = expanded,
                            elevation = 3.dp
                        )
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(DeepXColors.EmeraldLive)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text("${msg.steps.size} steps", style = MaterialTheme.typography.labelSmall, color = DeepXColors.Ink)
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            imageVector = DeepXIcons.ChevronDown,
                            contentDescription = "Expand steps",
                            tint = DeepXColors.InkSoft,
                            modifier = Modifier.size(13.dp).rotate(chevronRot)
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
                        .clip(RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp))
                        .background(DeepXColors.UserBubbleBrush)
                        .border(0.75.dp, DeepXColors.HairlineActive, RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp))
                        .clickable { onCopy() }
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Column {
                        Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(msg.timestamp, color = DeepXColors.InkSoft.copy(alpha = 0.7f), fontFamily = FontFamily.Monospace, fontSize = 9.5.sp)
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
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .liquidGlass(shape = RoundedCornerShape(6.dp, 22.dp, 22.dp, 22.dp), intensity = glassIntensity, elevation = 4.dp)
                            .clickable { onCopy() }
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        Column {
                            Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(5.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(msg.timestamp, color = DeepXColors.InkDim, fontFamily = FontFamily.Monospace, fontSize = 9.5.sp)
                                Text("Tap to copy", color = DeepXColors.InkDim, fontSize = 9.5.sp)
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
            if (!isLast) Box(modifier = Modifier.width(1.dp).height(28.dp).background(DeepXColors.Hairline))
        }
        Column(modifier = Modifier.weight(1f).padding(start = 6.dp, bottom = if (isLast) 0.dp else 6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(step.title, color = DeepXColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(step.status, color = dotColor, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
            }
            Text(step.detail, color = DeepXColors.InkDim, fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun ThinkingDotsBubble(glassIntensity: Float) {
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
            modifier = Modifier.padding(end = 8.dp).size(28.dp).clip(CircleShape).background(DeepXColors.SurfaceElevated)
        ) {
            OpenDeepXMark(size = 18.dp)
        }
        Box(
            modifier = Modifier
                .liquidGlass(shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp), intensity = glassIntensity, elevation = 3.dp)
                .padding(horizontal = 16.dp, vertical = 13.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                for (i in 0..2) {
                    val dist = kotlin.math.abs(phase - i)
                    val a = (1f - (dist.coerceAtMost(1f) * 0.65f))
                    Box(modifier = Modifier.size(7.dp).graphicsLayer { alpha = a }.clip(CircleShape).background(DeepXColors.PrimaryCyan))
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
    glassIntensity: Float,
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

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .liquidGlass(
                shape = RoundedCornerShape(30.dp),
                intensity = glassIntensity,
                active = hasText || listening,
                elevation = 10.dp
            )
            .padding(horizontal = 7.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable { onOpenPresets() }
            ) {
                Icon(DeepXIcons.Plus, contentDescription = "Presets", tint = DeepXColors.Ink, modifier = Modifier.size(19.dp))
            }

            Spacer(Modifier.width(10.dp))

            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.weight(1f)) {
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
                    textStyle = TextStyle(color = DeepXColors.Ink, fontSize = 14.sp, fontFamily = FontFamily.SansSerif),
                    cursorBrush = SolidColor(DeepXColors.PrimaryCyan),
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
                    Icon(
                        imageVector = DeepXIcons.Mic,
                        contentDescription = "Voice",
                        tint = if (listening) DeepXColors.EmeraldLive else DeepXColors.InkSoft,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.width(6.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(DeepXColors.PrimaryGradient)
                    .clickable { if (hasText) onSend() else onToggleLive() }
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
