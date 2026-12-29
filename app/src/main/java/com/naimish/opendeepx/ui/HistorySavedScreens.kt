package com.naimish.opendeepx.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naimish.opendeepx.model.HistoryEntry
import com.naimish.opendeepx.model.SavedPrompt

@Composable
fun HistoryScreen(history: List<HistoryEntry>, onRerun: (String) -> Unit) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("SESSION HISTORY", color = DeepXColors.Cyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
        }
        if (history.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DeepXColors.Surface,
                    border = BorderStroke(1.dp, DeepXColors.Hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "No runs yet. Send a chat prompt or tap a preset chip to record steps here.",
                        color = DeepXColors.InkSoft,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(history, key = { it.id }) { item ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DeepXColors.Surface,
                    border = BorderStroke(1.dp, DeepXColors.Hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onRerun(item.title) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, color = DeepXColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(2.dp))
                            Text("${item.provider} · ${item.stepCount} steps", color = DeepXColors.InkSoft, fontSize = 10.sp)
                        }
                        Text(item.timestamp, color = DeepXColors.InkDim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
fun SavedScreen(saved: List<SavedPrompt>, onRun: (String) -> Unit) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("SAVED DEEPX PRESETS", color = DeepXColors.Cyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
        }
        items(saved, key = { it.id }) { item ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DeepXColors.Surface,
                border = BorderStroke(1.dp, DeepXColors.Hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onRun(item.prompt) }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.title, color = DeepXColors.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = DeepXColors.CyanDim,
                            border = BorderStroke(1.dp, DeepXColors.HairlineBright)
                        ) {
                            Text(
                                item.tag,
                                color = DeepXColors.Cyan,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(item.prompt, color = DeepXColors.InkSoft, fontSize = 12.sp, lineHeight = 17.sp)
                }
            }
        }
    }
}
