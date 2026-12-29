package com.naimish.opendeepx.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naimish.opendeepx.model.AgentStep
import com.naimish.opendeepx.model.ChatMessage
import com.naimish.opendeepx.model.SavedPrompt

@Composable
fun ChatScreen(
    messages: List<ChatMessage>,
    savedPresets: List<SavedPrompt>,
    isSending: Boolean,
    onSend: (String) -> Unit,
    onLaunchLive: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var draft by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        // Deepx Quick Preset Chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            savedPresets.forEach { preset ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = DeepXColors.Surface,
                    border = BorderStroke(1.dp, DeepXColors.Hairline),
                    modifier = Modifier.clickable { onSend(preset.prompt) }
                ) {
                    Text(
                        text = preset.title,
                        color = DeepXColors.Ink,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // Chat transcript with collapsible step accordions ("N steps v")
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            items(messages, key = { it.id }) { msg ->
                ChatBubbleCard(msg = msg)
            }
            if (isSending) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DeepXColors.Surface,
                        border = BorderStroke(1.dp, DeepXColors.Hairline)
                    ) {
                        Text(
                            "Thinking & trimming context...",
                            color = DeepXColors.Cyan,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(6.dp)) }
        }

        // Bottom composer with "+" button, input field, Mic button, and Send arrow
        Surface(
            color = DeepXColors.Surface,
            border = BorderStroke(1.dp, DeepXColors.Hairline),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            shape = RoundedCornerShape(22.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                // "+" button opens quick settings / connect AI
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(DeepXColors.SurfaceAlt)
                        .clickable { onOpenSettings() }
                ) {
                    Text("+", color = DeepXColors.Ink, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }

                Spacer(Modifier.width(6.dp))

                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = {
                        Text("Ask Jarvis or type command...", color = DeepXColors.InkDim, fontSize = 12.sp)
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = DeepXColors.Hairline,
                        unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                        focusedTextColor = DeepXColors.Ink,
                        unfocusedTextColor = DeepXColors.Ink,
                        cursorColor = DeepXColors.Cyan
                    ),
                    modifier = Modifier.weight(1f)
                )

                Spacer(Modifier.width(6.dp))

                // Mic button -> launches LiveVoiceService
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(DeepXColors.SurfaceAlt)
                        .clickable { onLaunchLive() }
                ) {
                    Text("MIC", color = DeepXColors.Cyan, fontSize = 8.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }

                Spacer(Modifier.width(6.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(DeepXColors.Cyan)
                        .clickable {
                            if (draft.isNotBlank()) {
                                val t = draft
                                draft = ""
                                onSend(t)
                            }
                        }
                ) {
                    Text("↑", color = DeepXColors.Bg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleCard(msg: ChatMessage) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
    ) {
        if (!msg.isUser && msg.steps.isNotEmpty()) {
            // OpenPhoneUse-style collapsible step accordion ("N steps v")
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = DeepXColors.SurfaceAlt,
                border = BorderStroke(1.dp, DeepXColors.Hairline),
                modifier = Modifier
                    .padding(bottom = 5.dp)
                    .clickable { expanded = !expanded }
            ) {
                Text(
                    text = "${msg.steps.size} steps ${if (expanded) "▴" else "▾"}",
                    color = DeepXColors.Cyan,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .padding(bottom = 6.dp)
                ) {
                    msg.steps.forEach { step ->
                        StepAccordionRow(step)
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (msg.isUser) DeepXColors.CyanDim else DeepXColors.Surface,
            border = BorderStroke(1.dp, if (msg.isUser) DeepXColors.HairlineBright else DeepXColors.Hairline),
            modifier = Modifier.fillMaxWidth(0.9f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = msg.text,
                    color = DeepXColors.Ink,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = msg.timestamp,
                    color = DeepXColors.InkDim,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun StepAccordionRow(step: AgentStep) {
    val badgeColor = when (step.status) {
        "OK" -> DeepXColors.Emerald
        "BLOCKED", "ERR" -> DeepXColors.Danger
        else -> DeepXColors.Amber
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(DeepXColors.Surface)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(step.title, color = DeepXColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Text(step.detail, color = DeepXColors.InkSoft, fontSize = 10.sp)
        }
        Text(
            text = step.status,
            color = badgeColor,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}
