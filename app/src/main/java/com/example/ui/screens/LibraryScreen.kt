package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PromptEngine
import com.example.model.LibraryEntry
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.LocalExtendedColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    entries: List<LibraryEntry>,
    onAddPrompt: (title: String, text: String, labels: String) -> Unit,
    onUpdatePrompt: (id: String, title: String, text: String, labels: String) -> Unit,
    onToggleFavorite: (id: String) -> Unit,
    onDeletePrompt: (id: String) -> Unit,
    onLoadInStudio: (String) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalExtendedColors.current
    var query by remember { mutableStateOf("") }
    var activeLabel by remember { mutableStateOf("") }
    var editingEntry by remember { mutableStateOf<LibraryEntry?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var fillingTemplateEntry by remember { mutableStateOf<LibraryEntry?>(null) }

    val allLabels = remember(entries) {
        entries.flatMap { it.labels }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
            .map { it.key }
    }

    val filtered = remember(entries, query, activeLabel) {
        val q = query.trim().lowercase()
        val l = activeLabel.trim().lowercase()
        entries.filter { e ->
            val matchLabel = l.isEmpty() || e.labels.any { it.lowercase() == l }
            val matchQuery = q.isEmpty() ||
                e.title.lowercase().contains(q) ||
                e.text.lowercase().contains(q) ||
                e.labels.any { it.lowercase().contains(q) }
            matchLabel && matchQuery
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = { Text("Search saved prompts, labels, {{variables}}…") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )

            if (allLabels.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeLabel.isEmpty(),
                        onClick = { activeLabel = "" },
                        label = { Text("All (${entries.size})") }
                    )
                    allLabels.forEach { label ->
                        FilterChip(
                            selected = activeLabel.equals(label, ignoreCase = true),
                            onClick = { activeLabel = if (activeLabel.equals(label, ignoreCase = true)) "" else label },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = if (entries.isEmpty()) stringResource(R.string.library_empty_title) else "No matching prompts",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (entries.isEmpty()) stringResource(R.string.library_empty_body)
                            else "Try clearing your search or label filter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(filtered, key = { it.id }) { entry ->
                        val vars = remember(entry.text) { PromptEngine.extractVariables(entry.text) }
                        val isFav = entry.labels.any { it.equals("Favorite", ignoreCase = true) }

                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onToggleFavorite(entry.id) }) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Default.Star else Icons.Outlined.StarBorder,
                                            contentDescription = if (isFav) "Remove favorite" else "Mark favorite",
                                            tint = if (isFav) ext.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = entry.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (entry.labels.isNotEmpty() || vars.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (vars.isNotEmpty()) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = ext.accentSoft
                                            ) {
                                                Text(
                                                    text = "${vars.size} template var${if (vars.size == 1) "" else "s"}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ext.accentFg,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        entry.labels.forEach { lbl ->
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = lbl,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (vars.isNotEmpty()) {
                                            TextButton(
                                                onClick = { fillingTemplateEntry = entry },
                                                modifier = Modifier.testTag("fill_template_${entry.id}")
                                            ) {
                                                Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Fill")
                                            }
                                        }
                                        TextButton(onClick = { onLoadInStudio(entry.text) }) {
                                            Icon(Icons.Outlined.NorthEast, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Use")
                                        }
                                        TextButton(onClick = {
                                            copyToClipboard(context, entry.title, entry.text)
                                            onToast("Copied prompt")
                                        }) {
                                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy")
                                        }
                                    }

                                    Row {
                                        IconButton(onClick = { editingEntry = entry }) {
                                            Icon(
                                                Icons.Outlined.Edit,
                                                contentDescription = "Edit prompt",
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(onClick = { onDeletePrompt(entry.id) }) {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = "Delete prompt",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(19.dp)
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

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_library_prompt_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add new saved prompt")
        }
    }

    if (showCreateDialog || editingEntry != null) {
        PromptEditorDialog(
            existing = editingEntry,
            onSave = { title, text, labels ->
                val current = editingEntry
                if (current == null) onAddPrompt(title, text, labels)
                else onUpdatePrompt(current.id, title, text, labels)
                showCreateDialog = false
                editingEntry = null
            },
            onDismiss = {
                showCreateDialog = false
                editingEntry = null
            }
        )
    }

    fillingTemplateEntry?.let { entry ->
        TemplateFillDialog(
            entry = entry,
            onCopyFilled = { filled ->
                copyToClipboard(context, entry.title, filled)
                onToast("Copied filled template")
                fillingTemplateEntry = null
            },
            onLoadFilled = { filled ->
                onLoadInStudio(filled)
                fillingTemplateEntry = null
            },
            onDismiss = { fillingTemplateEntry = null }
        )
    }
}

@Composable
private fun PromptEditorDialog(
    existing: LibraryEntry?,
    onSave: (title: String, text: String, labels: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var text by remember(existing) { mutableStateOf(existing?.text.orEmpty()) }
    var labels by remember(existing) { mutableStateOf(existing?.labels?.joinToString(", ").orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Prompt Template" else "Edit Saved Prompt") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Prompt text") },
                    placeholder = { Text("Review {{document}} for {{audience}}…") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = labels,
                    onValueChange = { labels = it },
                    label = { Text("Labels (comma-separated)") },
                    placeholder = { Text("Favorite, review, engineering") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, text, labels) },
                enabled = text.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun TemplateFillDialog(
    entry: LibraryEntry,
    onCopyFilled: (String) -> Unit,
    onLoadFilled: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val variables = remember(entry.text) { PromptEngine.extractVariables(entry.text) }
    val values = remember(entry.id) { mutableStateMapOf<String, String>() }
    val preview = PromptEngine.fillTemplate(entry.text, values)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fill Template: ${entry.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                variables.forEach { name ->
                    OutlinedTextField(
                        value = values[name].orEmpty(),
                        onValueChange = { values[name] = it },
                        label = { Text("{{$name}}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("Preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { onLoadFilled(preview) }) { Text("Studio") }
                Button(onClick = { onCopyFilled(preview) }) { Text("Copy") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
