package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.ImportSummary
import com.example.model.AppSettings
import com.example.model.BackupConflictStrategy
import com.example.model.EngineType
import com.example.model.PromptFramework
import com.example.model.ProviderApiKeys
import com.example.model.ProviderSettings
import com.example.ui.components.ThemeSwatchDots
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.PROMPT_THEMES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    apiKeys: ProviderApiKeys,
    frameworks: List<PromptFramework>,
    connectionTestStatus: String?,
    onSelectTheme: (String) -> Unit,
    onSelectEngine: (EngineType) -> Unit,
    onSaveProviderAndKeys: (ProviderSettings, ProviderApiKeys) -> Unit,
    onTestConnection: (EngineType, ProviderSettings, ProviderApiKeys) -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    onToggleMaskPii: (Boolean) -> Unit,
    onToggleSecureMemoryScreen: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onSaveFramework: (PromptFramework) -> Unit,
    onDeleteFramework: (String) -> Unit,
    onResetFrameworks: () -> Unit,
    onExportBackupJson: suspend (passphrase: String?) -> String,
    onIsEncryptedBackup: (rawText: String) -> Boolean,
    onImportBackupJson: suspend (rawText: String, strategy: BackupConflictStrategy, passphrase: String?) -> Result<ImportSummary>,
    onOpenInsights: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalExtendedColors.current
    val activeEngine = EngineType.fromId(settings.engineId)

    var providerDraft by remember { mutableStateOf(settings.provider) }
    var keysDraft by remember { mutableStateOf(apiKeys) }
    var showAddFrameworkDialog by remember { mutableStateOf(false) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }

    // SAF Backup Export/Import Dialog States
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExportPassphrase by remember { mutableStateOf("") }
    var pendingImportRaw by remember { mutableStateOf<String?>(null) }
    var pendingImportEncrypted by remember { mutableStateOf(false) }

    var showFreeLlmKey by remember { mutableStateOf(false) }
    var showGeminiKey by remember { mutableStateOf(false) }
    var showOpenAiKey by remember { mutableStateOf(false) }
    var showAnthropicKey by remember { mutableStateOf(false) }
    var showOpenRouterKey by remember { mutableStateOf(false) }

    LaunchedEffect(settings.provider) { providerDraft = settings.provider }
    LaunchedEffect(apiKeys) { keysDraft = apiKeys }

    // Zero-Permission SAF CreateDocument Launcher
    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val passphraseToUse = pendingExportPassphrase
        pendingExportPassphrase = ""
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val payload = onExportBackupJson(passphraseToUse.ifBlank { null })
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file.")
                }
            }.onSuccess {
                val encNote = if (passphraseToUse.isNotBlank()) " (passphrase-encrypted)" else ""
                onToast("Exported backup bundle$encNote")
            }.onFailure { err ->
                onToast("Export failed: ${err.message ?: "Unknown error"}")
            }
        }
    }

    // Zero-Permission SAF OpenDocument Launcher (bounded to 10 MB to prevent OOM)
    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val maxBytes = 10 * 1024 * 1024
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > maxBytes) {
                                error("Backup file exceeds the 10 MB safety limit.")
                            }
                            out.write(buf, 0, read)
                        }
                        out.toString(Charsets.UTF_8.name())
                    } ?: error("Unable to read selected file.")
                }
            }.onSuccess { raw ->
                pendingImportEncrypted = onIsEncryptedBackup(raw)
                pendingImportRaw = raw
            }.onFailure { err ->
                onToast("Could not read backup: ${err.message ?: "Unknown error"}")
            }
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Insights & Android Shortcuts Guide Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Insights & Android Shortcuts", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Track optimization score lift and framework usage, or revisit the guide for text-selection actions, Quick Settings tile, and launcher shortcuts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenInsights,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_open_insights_button")
                        ) {
                            Icon(Icons.Outlined.Insights, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Quality Stats")
                        }
                        OutlinedButton(
                            onClick = onOpenOnboarding,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_open_onboarding_button")
                        ) {
                            Icon(Icons.Outlined.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Shortcut Guide")
                        }
                    }
                }
            }

            // 2. Appearance — all 15 PromptOptimizer designs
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

            // 3. Engine & Hardware-Backed AI Provider Keys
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
                        Text("Engine & Live AI Providers", style = MaterialTheme.typography.titleMedium)
                    }

                    Surface(shape = MaterialTheme.shapes.medium, color = ext.successSoft) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Key, contentDescription = null, tint = ext.success, modifier = Modifier.size(16.dp))
                            Text(
                                text = "API keys are encrypted on-device with Android Keystore (AES-256-GCM) and never logged or synced to cloud.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.success
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EngineType.entries.forEach { engine ->
                            val hasKey = when (engine) {
                                EngineType.OFFLINE -> true
                                EngineType.FREELMAPI -> keysDraft.freeLlmApiKey.isNotBlank() || providerDraft.freeLlmApiUrl.isNotBlank()
                                EngineType.GEMINI -> keysDraft.geminiApiKey.isNotBlank()
                                EngineType.OPENAI -> keysDraft.openAiApiKey.isNotBlank()
                                EngineType.ANTHROPIC -> keysDraft.anthropicApiKey.isNotBlank()
                                EngineType.OPENROUTER -> keysDraft.openRouterApiKey.isNotBlank()
                            }
                            FilterChip(
                                selected = activeEngine == engine,
                                onClick = { onSelectEngine(engine) },
                                label = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(engine.label)
                                        if (hasKey && engine != EngineType.OFFLINE) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = "Key configured",
                                                modifier = Modifier.size(13.dp),
                                                tint = if (activeEngine == engine) MaterialTheme.colorScheme.primary else ext.success
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("engine_chip_${engine.id}")
                            )
                        }
                    }

                    when (activeEngine) {
                        EngineType.OFFLINE -> {
                            Text(
                                text = "Offline templates work immediately with zero latency and zero network calls.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        EngineType.FREELMAPI -> {
                            OutlinedTextField(
                                value = providerDraft.freeLlmApiUrl,
                                onValueChange = { providerDraft = providerDraft.copy(freeLlmApiUrl = it) },
                                label = { Text("Gateway Base URL") },
                                supportingText = { Text("Accepts local http://127.0.0.1:11434 (Ollama, LM Studio) or remote HTTPS proxies.") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = keysDraft.freeLlmApiKey,
                                onValueChange = { keysDraft = keysDraft.copy(freeLlmApiKey = it) },
                                label = { Text("Unified API Key (Optional for local)") },
                                visualTransformation = if (showFreeLlmKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (keysDraft.freeLlmApiKey.isNotEmpty()) {
                                            IconButton(onClick = { keysDraft = keysDraft.copy(freeLlmApiKey = "") }) {
                                                Icon(Icons.Outlined.Clear, contentDescription = "Clear key", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        IconButton(onClick = { showFreeLlmKey = !showFreeLlmKey }) {
                                            Icon(
                                                if (showFreeLlmKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = if (showFreeLlmKey) "Hide key" else "Show key",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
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
                                value = keysDraft.geminiApiKey,
                                onValueChange = { keysDraft = keysDraft.copy(geminiApiKey = it) },
                                label = { Text("Gemini API Key (Keystore Encrypted)") },
                                visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (keysDraft.geminiApiKey.isNotEmpty()) {
                                            IconButton(onClick = { keysDraft = keysDraft.copy(geminiApiKey = "") }) {
                                                Icon(Icons.Outlined.Clear, contentDescription = "Clear key", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                                            Icon(
                                                if (showGeminiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = if (showGeminiKey) "Hide key" else "Show key",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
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
                                value = keysDraft.openAiApiKey,
                                onValueChange = { keysDraft = keysDraft.copy(openAiApiKey = it) },
                                label = { Text("OpenAI API Key (Keystore Encrypted)") },
                                visualTransformation = if (showOpenAiKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (keysDraft.openAiApiKey.isNotEmpty()) {
                                            IconButton(onClick = { keysDraft = keysDraft.copy(openAiApiKey = "") }) {
                                                Icon(Icons.Outlined.Clear, contentDescription = "Clear key", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        IconButton(onClick = { showOpenAiKey = !showOpenAiKey }) {
                                            Icon(
                                                if (showOpenAiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = if (showOpenAiKey) "Hide key" else "Show key",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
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
                                value = keysDraft.anthropicApiKey,
                                onValueChange = { keysDraft = keysDraft.copy(anthropicApiKey = it) },
                                label = { Text("Anthropic API Key (Keystore Encrypted)") },
                                visualTransformation = if (showAnthropicKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (keysDraft.anthropicApiKey.isNotEmpty()) {
                                            IconButton(onClick = { keysDraft = keysDraft.copy(anthropicApiKey = "") }) {
                                                Icon(Icons.Outlined.Clear, contentDescription = "Clear key", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        IconButton(onClick = { showAnthropicKey = !showAnthropicKey }) {
                                            Icon(
                                                if (showAnthropicKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = if (showAnthropicKey) "Hide key" else "Show key",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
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
                                value = keysDraft.openRouterApiKey,
                                onValueChange = { keysDraft = keysDraft.copy(openRouterApiKey = it) },
                                label = { Text("OpenRouter API Key (Keystore Encrypted)") },
                                visualTransformation = if (showOpenRouterKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (keysDraft.openRouterApiKey.isNotEmpty()) {
                                            IconButton(onClick = { keysDraft = keysDraft.copy(openRouterApiKey = "") }) {
                                                Icon(Icons.Outlined.Clear, contentDescription = "Clear key", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        IconButton(onClick = { showOpenRouterKey = !showOpenRouterKey }) {
                                            Icon(
                                                if (showOpenRouterKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = if (showOpenRouterKey) "Hide key" else "Show key",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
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
                                onClick = { onSaveProviderAndKeys(providerDraft, keysDraft) },
                                modifier = Modifier.testTag("save_provider_button")
                            ) { Text("Save to Keystore") }
                            OutlinedButton(
                                onClick = {
                                    onSaveProviderAndKeys(providerDraft, keysDraft)
                                    onTestConnection(activeEngine, providerDraft, keysDraft)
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

            // 4. Lossless SAF Backup & Browser Extension Portability
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Backup & Extension Portability (SAF)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Export or import a zero-permission versioned JSON bundle (Library, Project Memory, Email Styles, Frameworks, History). Compatible with desktop Chrome extension JSON exports; excludes raw API keys by default.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showExportDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("saf_export_button")
                        ) {
                            Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = { openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("saf_import_button")
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import JSON")
                        }
                    }
                }
            }

            // 5. Privacy, OS Hygiene & History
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
                        Text("Security & Privacy Hygiene", style = MaterialTheme.typography.titleMedium)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pre-flight PII & credential redaction", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Enforced in the network interceptor before prompts or Project Memory leave your device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.maskPiiBeforeSending,
                            onCheckedChange = onToggleMaskPii,
                            modifier = Modifier.testTag("toggle_mask_pii")
                        )
                    }

                    AnimatedVisibility(visible = !settings.maskPiiBeforeSending) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = ext.warningSoft,
                            border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = ext.warning, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Redaction disabled: emails, phone numbers, and keys in prompts will be sent raw to live AI providers.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Block screenshots on Private Memory", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Applies Android FLAG_SECURE while viewing Project Memory so screenshots and recents stay blank.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settings.securePrivateMemoryScreen,
                            onCheckedChange = onToggleSecureMemoryScreen,
                            modifier = Modifier.testTag("toggle_flag_secure")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Save redacted prompt history", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Automatically redacts recognized secrets and PII before saving history.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = settings.saveHistory, onCheckedChange = onToggleSaveHistory)
                    }

                    OutlinedButton(
                        onClick = { showClearHistoryConfirm = true },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("settings_clear_history_button")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear All History")
                    }
                }
            }

            // 6. Frameworks Manager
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

            Spacer(Modifier.height(16.dp))
        }
    }

    // Export Backup Dialog (Optional Passphrase Encryption)
    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = {
                pendingExportPassphrase = ""
                showExportDialog = false
            },
            title = { Text("Export Backup Bundle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Includes Prompt Library, Project Memory, Email Styles, Custom Frameworks, and History. Raw API keys are excluded by default.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pendingExportPassphrase,
                        onValueChange = { pendingExportPassphrase = it },
                        label = { Text("Optional encryption passphrase") },
                        placeholder = { Text("Leave blank for plain extension-compatible JSON") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportDialog = false
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        createBackupLauncher.launch("promptoptimizer-backup-$stamp.json")
                    }
                ) { Text("Choose File Location") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingExportPassphrase = ""
                        showExportDialog = false
                    }
                ) { Text("Cancel") }
            }
        )
    }

    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            title = { Text("Clear all prompt history?") },
            text = {
                Text(
                    text = "This permanently removes all recorded optimization history from this device. Your Prompt Library and Project Memory will not be affected.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearHistoryConfirm = false
                        onClearHistory()
                    }
                ) { Text("Clear History") }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirm = false }) { Text("Cancel") }
            }
        )
    }

    // Import Conflict Resolution + Optional Passphrase Unlock Dialog
    pendingImportRaw?.let { raw ->
        var selectedStrategy by remember { mutableStateOf(BackupConflictStrategy.SKIP) }
        var passphrase by remember { mutableStateOf("") }
        var importError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { pendingImportRaw = null },
            title = { Text("Import Backup Bundle") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (pendingImportEncrypted) {
                        Text(
                            text = "This backup is passphrase-encrypted (AES-256-GCM).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it; importError = null },
                            label = { Text("Decryption passphrase") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Text("If an imported item matches an existing entry:", style = MaterialTheme.typography.labelLarge)
                    BackupConflictStrategy.entries.forEach { strategy ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { selectedStrategy = strategy }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedStrategy == strategy,
                                onClick = { selectedStrategy = strategy }
                            )
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text(strategy.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = strategy.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    importError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            onImportBackupJson(raw, selectedStrategy, passphrase.ifBlank { null })
                                .onSuccess { sum ->
                                    pendingImportRaw = null
                                    onToast(
                                        "Imported ${sum.libraryImported} prompts, ${sum.memoryEntriesImported} memories, ${sum.frameworksImported} frameworks (${sum.skippedCount} skipped)"
                                    )
                                }
                                .onFailure { err ->
                                    importError = err.message ?: "Import failed. Check file format or passphrase."
                                }
                        }
                    }
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportRaw = null }) { Text("Cancel") }
            }
        )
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
