package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppSettings
import com.example.model.MemoryEntry
import com.example.model.MemoryProject
import com.example.ui.components.SecureWindowEffect
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalSpacing
import com.example.ui.theme.PromptOptimizerTheme

private val MEMORY_TYPES = listOf(
    "Note", "Instruction", "Preference", "Decision", "Task",
    "Requirement", "Workflow", "Prompt", "Research", "Document"
)

@Composable
fun MemoryScreen(
    projects: List<MemoryProject>,
    allMemories: List<MemoryEntry>,
    filteredMemories: List<MemoryEntry>,
    selectedProjectId: String,
    searchQuery: String,
    attachedMemoryIds: Set<String>,
    secureScreenEnabled: Boolean,
    onSelectProject: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onCreateProject: (String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onDeleteProject: (String) -> Unit,
    onAddMemory: (projectId: String, title: String, text: String, type: String, isPrivate: Boolean, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onTogglePrivacy: (String) -> Unit,
    onToggleAttach: (String) -> Unit,
    onDeleteMemory: (String) -> Unit
) {
    // OS Privacy Hygiene: Apply FLAG_SECURE while Private Project Memory screen is visible
    SecureWindowEffect(enabled = secureScreenEnabled)

    val ext = LocalExtendedColors.current
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showNewMemoryDialog by remember { mutableStateOf(false) }
    var deletingProject by remember { mutableStateOf<MemoryProject?>(null) }
    var deletingMemory by remember { mutableStateOf<MemoryEntry?>(null) }

    LaunchedEffect(projects, selectedProjectId) {
        if (selectedProjectId.isEmpty() || projects.none { it.id == selectedProjectId }) {
            onSelectProject(projects.firstOrNull()?.id.orEmpty())
        }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Projects", style = MaterialTheme.typography.titleMedium)
                    if (secureScreenEnabled) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ext.successSoft
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.VerifiedUser,
                                    contentDescription = "Screen capture protection active",
                                    tint = ext.success,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Protected",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.success
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { showNewProjectDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("new_memory_project_button")
                ) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Project")
                }
            }

            if (projects.isEmpty()) {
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
                            imageVector = Icons.Outlined.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(stringResource(R.string.memory_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = stringResource(R.string.memory_empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    projects.forEach { proj ->
                        val count = allMemories.count { it.projectId == proj.id }
                        FilterChip(
                            selected = proj.id == selectedProjectId,
                            onClick = { onSelectProject(proj.id) },
                            label = { Text("${proj.name} ($count)") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        placeholder = { Text("Search notes") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("memory_search_input")
                    )
                    IconButton(
                        onClick = {
                            deletingProject = projects.find { it.id == selectedProjectId }
                        },
                        modifier = Modifier.testTag("delete_memory_project_button")
                    ) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete selected project",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ext.accentSoft
                ) {
                    Text(
                        text = "New notes start private. Unlock a note to add it to prompts (${attachedMemoryIds.size} of 3 added).",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.accentFg,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (filteredMemories.isEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (searchQuery.isBlank()) "No entries in this project yet. Tap + to add a note, decision, or requirement."
                            else "No matching memory entries found.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 84.dp)
                    ) {
                        items(filteredMemories, key = { it.id }) { entry ->
                            val isAttached = entry.id in attachedMemoryIds
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(
                                    width = if (isAttached) 1.5.dp else 1.dp,
                                    color = if (isAttached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = entry.type,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onTogglePrivacy(entry.id) }) {
                                            Icon(
                                                imageVector = if (entry.isPrivate) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                                contentDescription = if (entry.isPrivate) "Private (tap to allow attaching)" else "Attachable (tap to mark private)",
                                                tint = if (entry.isPrivate) ext.warning else ext.success,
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

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (entry.isPrivate) {
                                            Text(
                                                text = "Private · unlock to attach",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ext.warning
                                            )
                                        } else {
                                            TextButton(onClick = { onToggleAttach(entry.id) }) {
                                                Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (isAttached) "Added to prompt" else "Add to prompt")
                                            }
                                        }

                                        IconButton(onClick = { deletingMemory = entry }) {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = "Delete memory entry",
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

        if (selectedProjectId.isNotEmpty()) {
            FloatingActionButton(
                onClick = { showNewMemoryDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("add_memory_entry_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add memory entry")
            }
        }
    }

    if (showNewProjectDialog) {
        var name by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var isSubmitting by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showNewProjectDialog = false },
            title = { Text("New Memory Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        label = { Text("Project name") },
                        placeholder = { Text("e.g., Q4 Product Launch, NDA Review") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        isSubmitting = true
                        onCreateProject(
                            name,
                            {
                                isSubmitting = false
                                showNewProjectDialog = false
                            },
                            { err ->
                                isSubmitting = false
                                error = err
                            }
                        )
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSubmitting,
                    onClick = { showNewProjectDialog = false }
                ) { Text("Cancel") }
            }
        )
    }

    if (showNewMemoryDialog && selectedProjectId.isNotEmpty()) {
        var title by remember { mutableStateOf("") }
        var text by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("Note") }
        var isPrivate by remember { mutableStateOf(true) }
        var error by remember { mutableStateOf<String?>(null) }
        var isSubmitting by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showNewMemoryDialog = false },
            title = { Text("New note") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; error = null },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MEMORY_TYPES.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { type = t },
                                label = { Text(t) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it; error = null },
                        label = { Text("Content") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isPrivate, onCheckedChange = { isPrivate = it })
                        Spacer(Modifier.width(4.dp))
                        Text("Keep private by default", style = MaterialTheme.typography.bodySmall)
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        isSubmitting = true
                        onAddMemory(
                            selectedProjectId,
                            title,
                            text,
                            type,
                            isPrivate,
                            {
                                isSubmitting = false
                                showNewMemoryDialog = false
                            },
                            { err ->
                                isSubmitting = false
                                error = err
                            }
                        )
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSubmitting,
                    onClick = { showNewMemoryDialog = false }
                ) { Text("Cancel") }
            }
        )
    }

    deletingProject?.let { proj ->
        val noteCount = allMemories.count { it.projectId == proj.id }
        AlertDialog(
            onDismissRequest = { deletingProject = null },
            title = { Text("Delete \"${proj.name}\"?") },
            text = {
                Text(
                    text = if (noteCount > 0) {
                        "This permanently deletes the project and all $noteCount note${if (noteCount == 1) "" else "s"} inside it."
                    } else {
                        "This permanently deletes this empty memory project."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProject(proj.id)
                        deletingProject = null
                    }
                ) { Text("Delete Project") }
            },
            dismissButton = {
                TextButton(onClick = { deletingProject = null }) { Text("Cancel") }
            }
        )
    }

    deletingMemory?.let { entry ->
        AlertDialog(
            onDismissRequest = { deletingMemory = null },
            title = { Text("Delete memory note?") },
            text = {
                Text(
                    text = "Remove \"${entry.title}\" permanently from this project?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMemory(entry.id)
                        deletingMemory = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingMemory = null }) { Text("Cancel") }
            }
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "MemoryScreen Light")
@Composable
private fun MemoryScreenLightPreview() {
    val projects = listOf(
        MemoryProject(id = "p-1", name = "Android App"),
        MemoryProject(id = "p-2", name = "Product Launch")
    )
    val memories = listOf(
        MemoryEntry(
            id = "m-1",
            projectId = "p-1",
            title = "Architecture Stack",
            text = "Kotlin, Jetpack Compose Material 3, Room FTS4, DataStore Preferences, local-first.",
            type = "Preference",
            isPrivate = false
        ),
        MemoryEntry(
            id = "m-2",
            projectId = "p-1",
            title = "Release Signing Notes",
            text = "Upload keystore lives in CI secrets only; never bundle credentials in source.",
            type = "Decision",
            isPrivate = true
        )
    )
    PromptOptimizerTheme(settings = AppSettings(colorMode = "light")) {
        MemoryScreen(
            projects = projects,
            allMemories = memories,
            filteredMemories = memories,
            selectedProjectId = "p-1",
            searchQuery = "",
            attachedMemoryIds = setOf("m-1"),
            secureScreenEnabled = false,
            onSelectProject = {},
            onSearchChange = {},
            onCreateProject = { _, _, _ -> },
            onDeleteProject = {},
            onAddMemory = { _, _, _, _, _, _, _ -> },
            onTogglePrivacy = {},
            onToggleAttach = {},
            onDeleteMemory = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "MemoryScreen Dark")
@Composable
private fun MemoryScreenDarkPreview() {
    PromptOptimizerTheme(settings = AppSettings(colorMode = "dark")) {
        MemoryScreen(
            projects = emptyList(),
            allMemories = emptyList(),
            filteredMemories = emptyList(),
            selectedProjectId = "",
            searchQuery = "",
            attachedMemoryIds = emptySet(),
            secureScreenEnabled = false,
            onSelectProject = {},
            onSearchChange = {},
            onCreateProject = { _, _, _ -> },
            onDeleteProject = {},
            onAddMemory = { _, _, _, _, _, _, _ -> },
            onTogglePrivacy = {},
            onToggleAttach = {},
            onDeleteMemory = {}
        )
    }
}
