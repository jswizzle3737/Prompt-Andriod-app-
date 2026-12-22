package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.domain.DiffViewMode
import com.example.domain.ScorerAndDiff
import com.example.model.AppSettings
import com.example.model.HistoryEntry
import com.example.ui.components.FullScreenDiffDialog
import com.example.ui.theme.LocalSpacing
import com.example.ui.theme.PromptOptimizerTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Past optimizations, shown as the History tab inside Library. */
@Composable
fun HistoryList(
    history: List<HistoryEntry>,
    onReuse: (String) -> Unit,
    onCopy: (String) -> Unit,
    onClear: () -> Unit
) {
    val spacing = LocalSpacing.current
    val formatter = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    var comparingEntry by remember { mutableStateOf<HistoryEntry?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    if (history.isEmpty()) {
        EmptyState(
            icon = Icons.Outlined.History,
            title = "No history yet",
            body = "Every prompt you optimize shows up here. Passwords and personal details are hidden before saving."
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screen, vertical = spacing.gap),
        verticalArrangement = Arrangement.spacedBy(spacing.gap)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${history.size} ${if (history.size == 1) "prompt" else "prompts"}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { confirmClear = true }, modifier = Modifier.testTag("history_clear_button")) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear all")
                }
            }
        }
        items(history, key = { it.id }) { item ->
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(start = spacing.card, end = 4.dp, top = spacing.card, bottom = 4.dp)) {
                    Text(
                        text = formatter.format(Date(item.createdAt)) + " · " + item.frameworkName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = spacing.card)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.optimized,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(end = spacing.card)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(
                            onClick = { comparingEntry = item },
                            modifier = Modifier.testTag("history_compare_button_${item.id}")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.CompareArrows, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Compare")
                        }
                        TextButton(onClick = { onCopy(item.optimized) }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy")
                        }
                        TextButton(onClick = { onReuse(item.original) }) {
                            Icon(Icons.Outlined.NorthEast, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reuse")
                        }
                    }
                }
            }
        }
    }

    comparingEntry?.let { entry ->
        val origScore = remember(entry.id) { ScorerAndDiff.scorePrompt(entry.original, entry.frameworkId).score }
        val optScore = remember(entry.id) { ScorerAndDiff.scorePrompt(entry.optimized, entry.frameworkId).score }
        FullScreenDiffDialog(
            originalText = entry.original,
            optimizedText = entry.optimized,
            subtitle = "${entry.frameworkName} · ${entry.engineId}",
            initialMode = DiffViewMode.SIDE_BY_SIDE,
            originalScore = origScore,
            optimizedScore = optScore,
            onCopyOriginal = { onCopy(entry.original) },
            onCopyOptimized = { onCopy(entry.optimized) },
            onDismiss = { comparingEntry = null }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all history?") },
            text = { Text("This deletes all ${history.size} items. Saved prompts and memory notes stay.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClear = false
                        onClear()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Clear all") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}

/** Shared empty-screen layout: icon, short title, one plain sentence, optional action. */
@Composable
fun EmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 720, name = "HistoryList Light")
@Composable
private fun HistoryListLightPreview() {
    PromptOptimizerTheme(settings = AppSettings(colorMode = "light")) {
        HistoryList(
            history = listOf(
                HistoryEntry(
                    id = "hist-1",
                    original = "Write a test plan for offline sync.",
                    optimized = "Role: QA Lead.\nTask: Draft an offline sync test matrix covering conflict resolution, retry backoff, and cold-start recovery.",
                    frameworkId = "crispe",
                    frameworkName = "CRISPE",
                    engineId = "offline",
                    score = 91
                ),
                HistoryEntry(
                    id = "hist-2",
                    original = "Explain Kotlin StateFlow vs SharedFlow.",
                    optimized = "Compare StateFlow and SharedFlow in Kotlin Coroutines with a concise table and Compose lifecycle collection guidance.",
                    frameworkId = "concise",
                    frameworkName = "Concise",
                    engineId = "offline",
                    score = 86
                )
            ),
            onReuse = {},
            onCopy = {},
            onClear = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 720, name = "HistoryList Dark Empty")
@Composable
private fun HistoryListDarkEmptyPreview() {
    PromptOptimizerTheme(settings = AppSettings(colorMode = "dark")) {
        HistoryList(
            history = emptyList(),
            onReuse = {},
            onCopy = {},
            onClear = {}
        )
    }
}
