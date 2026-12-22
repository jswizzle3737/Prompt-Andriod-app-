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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.outlined.LibraryAdd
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PromptEngine
import com.example.domain.SecretsGuard
import com.example.model.AppSettings
import com.example.model.LibraryEntry
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalSpacing
import com.example.ui.theme.PromptOptimizerTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    allEntries: List<LibraryEntry>,
    filteredEntries: List<LibraryEntry>,
    searchQuery: String,
    activeLabel: String,
    templateVarDrafts: Map<String, Map<String, String>>,
    onSearchChange: (String) -> Unit,
    onLabelFilterChange: (String) -> Unit,
    onUpdateTemplateVar: (entryId: String, varName: String, value: String) -> Unit,
    onClearTemplateVars: (entryId: String) -> Unit,
    onAddPrompt: (title: String, text: String, labels: String) -> Unit,
    onUpdatePrompt: (id: String, title: String, text: String, labels: String) -> Unit,
    onToggleFavorite: (id: String) -> Unit,
    onDeletePrompt: (id: String) -> Unit,
    onLoadInStudio: (String) -> Unit,
    onOpenStarterPacks: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val ext = LocalExtendedColors.current

    var editingEntry by remember { mutableStateOf<LibraryEntry?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var fillingTemplateEntry by remember { mutableStateOf<LibraryEntry?>(null) }
    var deletingEntry by remember { mutableStateOf<LibraryEntry?>(null) }

    val allLabels = remember(allEntries) {
        allEntries.flatMap { it.labels }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
            .map { it.key }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .padding(horizontal = LocalSpacing.current.screen, vertical = LocalSpacing.current.gap),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                placeholder = { Text("Search saved prompts") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${filteredEntries.size} saved prompt${if (filteredEntries.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onOpenStarterPacks,
                    modifier = Modifier.testTag("library_starter_packs_button")
                ) {
                    Icon(Icons.Outlined.LibraryAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Starter prompts")
                }
            }

            if (allLabels.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeLabel.isEmpty(),
                        onClick = { onLabelFilterChange("") },
                        label = { Text("All (${allEntries.size})") }
                    )
                    allLabels.forEach { label ->
                        FilterChip(
                            selected = activeLabel.equals(label, ignoreCase = true),
                            onClick = { onLabelFilterChange(if (activeLabel.equals(label, ignoreCase = true)) "" else label) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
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
                            text = if (allEntries.isEmpty()) stringResource(R.string.library_empty_title) else "No matching prompts",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (allEntries.isEmpty()) stringResource(R.string.library_empty_body)
                            else "Try clearing your search or label filter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (allEntries.isEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = onOpenStarterPacks,
                                modifier = Modifier.testTag("library_empty_starter_packs_button")
                            ) {
                                Icon(Icons.Outlined.LibraryAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Browse starter prompts")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(filteredEntries, key = { it.id }) { entry ->
                        val vars = remember(entry.text) { PromptEngine.extractVariables(entry.text) }
                        val isFav = entry.labels.any { it.equals("Favorite", ignoreCase = true) }
                        val savedPartialCount = templateVarDrafts[entry.id]?.size ?: 0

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
                                                    text = if (savedPartialCount > 0) "$savedPartialCount of ${vars.size} blanks filled"
                                                    else "${vars.size} ${if (vars.size == 1) "blank" else "blanks"} to fill",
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
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val sensitive = SecretsGuard.hasCredentials(entry.text)
                                            copyToClipboard(context, entry.title, entry.text, isSensitive = sensitive)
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
                                        IconButton(onClick = { deletingEntry = entry }) {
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
        val savedValues = templateVarDrafts[entry.id] ?: emptyMap()
        TemplateFillDialog(
            entry = entry,
            values = savedValues,
            onValueChange = { varName, value -> onUpdateTemplateVar(entry.id, varName, value) },
            onResetValues = { onClearTemplateVars(entry.id) },
            onCopyFilled = { filled ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val sensitive = SecretsGuard.hasCredentials(filled)
                copyToClipboard(context, entry.title, filled, isSensitive = sensitive)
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

    deletingEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { deletingEntry = null },
            title = { Text("Delete saved prompt?") },
            text = {
                Text(
                    text = "Permanently remove \"${entry.title}\" from your Prompt Library?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePrompt(entry.id)
                        deletingEntry = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingEntry = null }) { Text("Cancel") }
            }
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
    values: Map<String, String>,
    onValueChange: (varName: String, value: String) -> Unit,
    onResetValues: () -> Unit,
    onCopyFilled: (String) -> Unit,
    onLoadFilled: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val variables = remember(entry.text) { PromptEngine.extractVariables(entry.text) }
    val preview = PromptEngine.fillTemplate(entry.text, values)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fill Template: ${entry.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Inputs auto-save locally so you never lose half-filled variables.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                variables.forEach { name ->
                    OutlinedTextField(
                        value = values[name].orEmpty(),
                        onValueChange = { onValueChange(name, it) },
                        label = { Text("{{$name}}") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (values.isNotEmpty()) {
                        TextButton(onClick = onResetValues) { Text("Clear fields") }
                    }
                }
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
                TextButton(onClick = { onLoadFilled(preview) }) { Text("Optimize") }
                Button(onClick = { onCopyFilled(preview) }) { Text("Copy") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "LibraryScreen Light")
@Composable
private fun LibraryScreenLightPreview() {
    val entries = listOf(
        LibraryEntry(
            id = "lib-1",
            title = "Code Review Checklist",
            text = "Review {{pr_title}} for concurrency bugs, Compose state hoisting, and test coverage.",
            labels = listOf("Favorite", "Android"),
            framework = "CRISPE",
            engine = "Offline"
        ),
        LibraryEntry(
            id = "lib-2",
            title = "Release Notes Draft",
            text = "Summarize these merged pull requests into 3 user-facing Play Store bullet points.",
            labels = listOf("Release"),
            framework = "Concise",
            engine = "Offline"
        )
    )
    PromptOptimizerTheme(settings = AppSettings(colorMode = "light")) {
        LibraryScreen(
            allEntries = entries,
            filteredEntries = entries,
            searchQuery = "",
            activeLabel = "All",
            templateVarDrafts = emptyMap(),
            onSearchChange = {},
            onLabelFilterChange = {},
            onUpdateTemplateVar = { _, _, _ -> },
            onClearTemplateVars = {},
            onAddPrompt = { _, _, _ -> },
            onUpdatePrompt = { _, _, _, _ -> },
            onToggleFavorite = {},
            onDeletePrompt = {},
            onLoadInStudio = {},
            onOpenStarterPacks = {},
            onToast = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "LibraryScreen Dark")
@Composable
private fun LibraryScreenDarkPreview() {
    PromptOptimizerTheme(settings = AppSettings(colorMode = "dark")) {
        LibraryScreen(
            allEntries = emptyList(),
            filteredEntries = emptyList(),
            searchQuery = "",
            activeLabel = "All",
            templateVarDrafts = emptyMap(),
            onSearchChange = {},
            onLabelFilterChange = {},
            onUpdateTemplateVar = { _, _, _ -> },
            onClearTemplateVars = {},
            onAddPrompt = { _, _, _ -> },
            onUpdatePrompt = { _, _, _, _ -> },
            onToggleFavorite = {},
            onDeletePrompt = {},
            onLoadInStudio = {},
            onOpenStarterPacks = {},
            onToast = {}
        )
    }
}
