package com.naimish.opendeepx.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naimish.opendeepx.model.HistoryEntry
import com.naimish.opendeepx.model.SavedPrompt

@Composable
fun HistoryScreen(
    history: List<HistoryEntry>,
    glassIntensity: Float,
    onRerun: (String) -> Unit,
    onDelete: (HistoryEntry) -> Unit,
    onClearAll: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Session History", style = MaterialTheme.typography.titleMedium)
                    Text("Tap any past run to resume in Chat.", style = MaterialTheme.typography.bodySmall)
                }
                if (history.isNotEmpty()) {
                    Text(
                        text = "Clear all",
                        color = DeepXColors.CoralStop,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onClearAll() }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        if (history.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(shape = RoundedCornerShape(22.dp), intensity = glassIntensity, elevation = 4.dp)
                        .padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        OpenDeepXMark(size = 34.dp, tint = DeepXColors.PrimaryCyan.copy(alpha = 0.72f))
                        Spacer(Modifier.height(10.dp))
                        Text("No sessions yet", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text("Send a command or tap a quick action to track steps here.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else {
            items(history, key = { it.id }) { item ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(shape = RoundedCornerShape(20.dp), intensity = glassIntensity, elevation = 4.dp)
                        .clickable { onRerun(item.title) }
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(DeepXColors.CyanDim)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text("${item.stepCount} steps", color = DeepXColors.PrimaryCyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Text(item.provider, color = DeepXColors.InkDim, fontSize = 11.sp)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(item.timestamp, color = DeepXColors.InkDim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Remove",
                                color = DeepXColors.CoralStop.copy(alpha = 0.85f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clickable { onDelete(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SavedScreen(
    saved: List<SavedPrompt>,
    glassIntensity: Float,
    onRun: (String) -> Unit,
    onAddCustom: (title: String, prompt: String) -> Unit
) {
    var addDialogOpen by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newPrompt by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Saved Routines", style = MaterialTheme.typography.titleMedium)
                    Text("One-tap Deepx presets for voice & screen tasks.", style = MaterialTheme.typography.bodySmall)
                }
                Box(
                    modifier = Modifier
                        .liquidGlass(shape = RoundedCornerShape(14.dp), intensity = glassIntensity, active = true, elevation = 4.dp)
                        .clickable { addDialogOpen = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text("+ New", color = DeepXColors.PrimaryCyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        items(saved, key = { it.id }) { item ->
            val dotColor = when (item.tag) {
                "READ" -> DeepXColors.PrimaryCyan
                "VOICE" -> DeepXColors.EmeraldLive
                "NAV" -> DeepXColors.ElectricBlue
                "CUSTOM" -> DeepXColors.DotCustom
                else -> DeepXColors.AmberShield
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(shape = RoundedCornerShape(22.dp), intensity = glassIntensity, elevation = 5.dp)
                    .clickable { onRun(item.prompt) }
                    .padding(15.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                            Spacer(Modifier.width(8.dp))
                            Text(item.title, style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(item.prompt, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(dotColor.copy(alpha = 0.16f))
                            .clickable { onRun(item.prompt) }
                    ) {
                        Icon(DeepXIcons.Play, contentDescription = "Run preset", tint = dotColor, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }

    if (addDialogOpen) {
        AlertDialog(
            onDismissRequest = { addDialogOpen = false },
            containerColor = DeepXColors.SurfaceElevated,
            shape = RoundedCornerShape(26.dp),
            title = { Text("New Custom Routine", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Title", fontSize = 11.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = DeepXColors.PrimaryCyan,
                            unfocusedBorderColor = DeepXColors.Hairline,
                            focusedTextColor = DeepXColors.Ink,
                            unfocusedTextColor = DeepXColors.Ink
                        )
                    )
                    OutlinedTextField(
                        value = newPrompt,
                        onValueChange = { newPrompt = it },
                        label = { Text("Prompt", fontSize = 11.sp) },
                        minLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = DeepXColors.PrimaryCyan,
                            unfocusedBorderColor = DeepXColors.Hairline,
                            focusedTextColor = DeepXColors.Ink,
                            unfocusedTextColor = DeepXColors.Ink
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newTitle.isNotBlank() && newPrompt.isNotBlank()) {
                            onAddCustom(newTitle, newPrompt)
                            newTitle = ""
                            newPrompt = ""
                            addDialogOpen = false
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepXColors.PrimaryCyan, contentColor = Color(0xFF04101C))
                ) {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { addDialogOpen = false }) {
                    Text("Cancel", color = DeepXColors.InkSoft)
                }
            }
        )
    }
}
