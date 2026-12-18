package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.AppSettings
import com.example.model.EngineType
import com.example.model.PromptFramework
import com.example.model.ProviderSettings
import com.example.ui.components.ThemeSwatchDots
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.PROMPT_THEMES
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    frameworks: List<PromptFramework>,
    connectionTestStatus: String?,
    onSelectTheme: (String) -> Unit,
    onSelectEngine: (EngineType) -> Unit,
    onSaveProvider: (ProviderSettings) -> Unit,
    onTestConnection: (EngineType, ProviderSettings) -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    onToggleMaskPii: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onSaveFramework: (PromptFramework) -> Unit,
    onDeleteFramework: (String) -> Unit,
    onResetFrameworks: () -> Unit
) {
    val ext = LocalExtendedColors.current
    val activeEngine = EngineType.fromId(settings.engineId)
    var providerDraft by remember { mutableStateOf(settings.provider) }
    var showAddFrameworkDialog by remember { mutableStateOf(false) }

    LaunchedEffect(settings.provider) {
        providerDraft = settings.provider
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Appearance — all 15 PromptOptimizer designs
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Appearance (15 Designs)", style = MaterialTheme.typography.titleMedium)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PROMPT_THEMES.forEach { theme ->
                            val selected = theme.id == settings.themeId
                            Surface(
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { onSelectTheme(theme.id) }
                                    .testTag("settings_theme_${theme.id}"),
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ThemeSwatchDots(theme)
                                    Text(
                                        text = theme.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (selected) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Engine & AI Providers
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CloudQueue, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Engine & AI Providers", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Offline templates work immediately with zero API keys. Connect your own provider or local FreeLLMAPI gateway for live AI rewrites.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EngineType.entries.forEach { engine ->
                            FilterChip(
                                selected = activeEngine == engine,
                                onClick = { onSelectEngine(engine) },
                                label = { Text(engine.label) },
                                modifier = Modifier.testTag("engine_chip_${engine.id}")
                            )
                        }
                    }

                    when (activeEngine) {
                        EngineType.OFFLINE -> {
                            Surface(shape = MaterialTheme.shapes.medium, color = ext.successSoft) {
                                Text(
                                    text = "Offline mode active: zero latency, 100% on-device heuristic templates & rules.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.success,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        EngineType.FREELMAPI -> {
                            OutlinedTextField(
                                value = providerDraft.freeLlmApiUrl,
                                onValueChange = { providerDraft = providerDraft.copy(freeLlmApiUrl = it) },
                                label = { Text("Gateway Base URL") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = providerDraft.freeLlmApiKey,
                                onValueChange = { providerDraft = providerDraft.copy(freeLlmApiKey = it) },
                                label = { Text("FreeLLMAPI Unified Key") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = providerDraft.freeLlmApiModel,
                                onValueChange = { providerDraft = providerDraft.copy(freeLlmApiModel = it) },
                                label = { Text("Model ID (or auto)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        EngineType.GEMINI -> {
                            OutlinedTextField(
                                value = providerDraft.geminiApiKey,
                                onValueChange = { providerDraft = providerDraft.copy(geminiApiKey = it) },
                                label = { Text("Gemini API Key") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = providerDraft.geminiModel,
                                onValueChange = { providerDraft = providerDraft.copy(geminiModel = it) },
                                label = { Text("Gemini Model ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        EngineType.OPENAI -> {
                            OutlinedTextField(
                                value = providerDraft.openAiApiKey,
                                onValueChange = { providerDraft = providerDraft.copy(openAiApiKey = it) },
                                label = { Text("OpenAI API Key") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = providerDraft.openAiModel,
                                onValueChange = { providerDraft = providerDraft.copy(openAiModel = it) },
                                label = { Text("OpenAI Model ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        EngineType.ANTHROPIC -> {
                            OutlinedTextField(
                                value = providerDraft.anthropicApiKey,
                                onValueChange = { providerDraft = providerDraft.copy(anthropicApiKey = it) },
                                label = { Text("Anthropic API Key") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = providerDraft.anthropicModel,
                                onValueChange = { providerDraft = providerDraft.copy(anthropicModel = it) },
                                label = { Text("Claude Model ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        EngineType.OPENROUTER -> {
                            OutlinedTextField(
                                value = providerDraft.openRouterApiKey,
                                onValueChange = { providerDraft = providerDraft.copy(openRouterApiKey = it) },
                                label = { Text("OpenRouter API Key") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = providerDraft.openRouterModel,
                                onValueChange = { providerDraft = providerDraft.copy(openRouterModel = it) },
                                label = { Text("OpenRouter Model ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (activeEngine != EngineType.OFFLINE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onSaveProvider(providerDraft) },
                                modifier = Modifier.testTag("save_provider_button")
                            ) { Text("Save Keys") }
                            OutlinedButton(
                                onClick = {
                                    onSaveProvider(providerDraft)
                                    onTestConnection(activeEngine, providerDraft)
                                }
                            ) { Text("Test Connection") }
                        }
                        connectionTestStatus?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (msg.startsWith("Connected")) ext.success else ext.warning
                            )
                        }
                    }
                }
            }

            // 3. Frameworks Manager
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Widgets, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Frameworks (${frameworks.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        Row {
                            IconButton(onClick = onResetFrameworks) {
                                Icon(Icons.Outlined.Restore, contentDescription = "Reset default frameworks", modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { showAddFrameworkDialog = true }) {
                                Icon(Icons.Default.Add, contentDescription = "Add custom framework", modifier = Modifier.size(22.dp))
                            }
                        }
                    }

                    frameworks.forEach { fw ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${fw.emoji} ${fw.name}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = fw.tagline,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!fw.isDefault) {
                                IconButton(onClick = { onDeleteFramework(fw.id) }) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete custom framework",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            // 4. Privacy & History
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Privacy & Local History", style = MaterialTheme.typography.titleMedium)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mask PII & redact credentials", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Replaces emails, phones, and SSNs with temporary tokens before AI provider calls, and redacts API keys.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = settings.maskPiiBeforeSending, onCheckedChange = onToggleMaskPii)
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Save prompt history locally", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "History entries automatically redact recognized secrets and personal details.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = settings.saveHistory, onCheckedChange = onToggleSaveHistory)
                    }

                    OutlinedButton(
                        onClick = onClearHistory,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear All Local History")
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showAddFrameworkDialog) {
        AddFrameworkDialog(
            onSave = { fw ->
                onSaveFramework(fw)
                showAddFrameworkDialog = false
            },
            onDismiss = { showAddFrameworkDialog = false }
        )
    }
}

@Composable
private fun AddFrameworkDialog(
    onSave: (PromptFramework) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("🧩") }
    var tagline by remember { mutableStateOf("") }
    var template by remember { mutableStateOf("### Goal\n{{prompt}}\n\n### Constraints\n- ") }
    var systemPrompt by remember { mutableStateOf("Rewrite the user's draft clearly and concisely. Return only the rewritten prompt.") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Custom Framework") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = emoji,
                        onValueChange = { emoji = it.take(4) },
                        label = { Text("Icon") },
                        singleLine = true,
                        modifier = Modifier.width(72.dp)
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = tagline,
                    onValueChange = { tagline = it },
                    label = { Text("Short description") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = template,
                    onValueChange = { template = it },
                    label = { Text("Offline template (uses {{prompt}})") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = systemPrompt,
                    onValueChange = { systemPrompt = it },
                    label = { Text("Provider system prompt") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        PromptFramework(
                            id = "custom_${UUID.randomUUID().toString().take(8)}",
                            name = name.trim(),
                            emoji = emoji.ifBlank { "🧩" },
                            tagline = tagline.trim().ifBlank { "Custom prompt framework" },
                            systemPrompt = systemPrompt.trim(),
                            template = template.trim(),
                            isDefault = false
                        )
                    )
                },
                enabled = name.isNotBlank() && template.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
