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
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BackupCategoryPreview
import com.example.data.BackupMergePreview
import com.example.data.ImportSummary
import com.example.domain.PromptEngine
import com.example.model.AppSettings
import com.example.model.BackupConflictStrategy
import com.example.model.EngineType
import com.example.model.PromptFramework
import com.example.model.PromptWorkflow
import com.example.model.ProviderApiKeys
import com.example.model.ProviderSettings
import androidx.compose.ui.tooling.preview.Preview
import com.example.ui.components.WorkflowBuilderDialog
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.PromptOptimizerTheme
import com.example.BuildConfig
import com.example.ui.theme.ColorMode
import com.example.ui.theme.FONT_SCALE_STEPS
import com.example.ui.theme.LocalSpacing
import com.example.ui.theme.PROMPT_PALETTES
import com.example.ui.theme.PromptThemeSpec
import com.example.ui.theme.ThemeFontStyle
import com.example.ui.theme.legacyThemeIsDark
import com.example.ui.theme.resolveThemeSpec
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt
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
    workflows: List<PromptWorkflow>,
    connectionTestStatus: String?,
    memoryProjectCount: Int,
    memoryNoteCount: Int,
    onSelectTheme: (String) -> Unit,
    onSelectColorMode: (String) -> Unit,
    onSelectFontStyle: (String) -> Unit,
    onSelectFontScale: (Float) -> Unit,
    onToggleCompactSpacing: (Boolean) -> Unit,
    onToggleEmail: (Boolean) -> Unit,
    onOpenMemory: () -> Unit,
    onOpenStarterPacks: () -> Unit,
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
    onSaveWorkflow: (PromptWorkflow) -> Unit,
    onDeleteWorkflow: (String) -> Unit,
    onResetWorkflows: () -> Unit,
    onExportBackupJson: suspend (passphrase: String?) -> String,
    onIsEncryptedBackup: (rawText: String) -> Boolean,
    onPreviewBackupJson: suspend (rawText: String, strategy: BackupConflictStrategy, passphrase: String?) -> Result<BackupMergePreview>,
    onImportBackupJson: suspend (rawText: String, strategy: BackupConflictStrategy, passphrase: String?) -> Result<ImportSummary>,
    onOpenInsights: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onRateAndReview: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalExtendedColors.current
    val activeEngine = EngineType.fromId(settings.engineId)

    var providerDraft by remember { mutableStateOf(settings.provider) }
    var keysDraft by remember { mutableStateOf(apiKeys) }
    var showAddFrameworkDialog by remember { mutableStateOf(false) }
    var showWorkflowBuilderDialog by remember { mutableStateOf(false) }
    var editingWorkflow by remember { mutableStateOf<PromptWorkflow?>(null) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }
    var showModelField by remember { mutableStateOf(false) }
    var showFrameworks by remember { mutableStateOf(false) }
    var showWorkflows by remember { mutableStateOf(false) }
    val spacing = LocalSpacing.current

    // SAF Backup Export/Import Dialog States
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExportPassphrase by remember { mutableStateOf("") }
    var pendingImportRaw by remember { mutableStateOf<String?>(null) }
    var pendingImportEncrypted by remember { mutableStateOf(false) }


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
                .padding(horizontal = spacing.screen, vertical = spacing.gap),
            verticalArrangement = Arrangement.spacedBy(spacing.gap)
        ) {
            // 1. Display
            SettingsSection(icon = Icons.Outlined.Palette, title = "Display") {
                SettingLabel("Light or dark")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = ColorMode.entries
                    val activeMode = if (legacyThemeIsDark(settings.themeId) != null) null else ColorMode.fromId(settings.colorMode)
                    modes.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = activeMode == mode,
                            onClick = { onSelectColorMode(mode.id) },
                            shape = SegmentedButtonDefaults.itemShape(idx, modes.size),
                            modifier = Modifier.testTag("settings_mode_${mode.id}")
                        ) { Text(mode.label, maxLines = 1) }
                    }
                }

                SettingLabel("Theme")
                val activeSpec = resolveThemeSpec(settings)
                PROMPT_PALETTES.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { palette ->
                            ThemeOptionCard(
                                spec = PromptThemeSpec(palette, activeSpec.isDark),
                                selected = palette.id == activeSpec.palette.id,
                                onClick = { onSelectTheme(palette.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                SettingLabel("Text size")
                val scaleIndex = FONT_SCALE_STEPS.indexOfFirst { it >= settings.fontScale - 0.001f }.coerceAtLeast(0)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("A", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = scaleIndex.toFloat(),
                        onValueChange = { onSelectFontScale(FONT_SCALE_STEPS[it.roundToInt().coerceIn(FONT_SCALE_STEPS.indices)]) },
                        valueRange = 0f..(FONT_SCALE_STEPS.size - 1).toFloat(),
                        steps = FONT_SCALE_STEPS.size - 2,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                            .testTag("settings_font_scale_slider")
                    )
                    Text("A", style = MaterialTheme.typography.titleLarge)
                }
                Surface(shape = MaterialTheme.shapes.medium, color = ext.sunken, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "This is how your prompts will look.",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                SettingLabel("Font")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val styles = ThemeFontStyle.entries
                    styles.forEachIndexed { idx, style ->
                        SegmentedButton(
                            selected = ThemeFontStyle.fromId(settings.fontStyleId) == style,
                            onClick = { onSelectFontStyle(style.id) },
                            shape = SegmentedButtonDefaults.itemShape(idx, styles.size),
                            modifier = Modifier.testTag("settings_font_${style.id}")
                        ) { Text(style.label) }
                    }
                }

                SwitchRow(
                    title = "Compact layout",
                    body = "Tighter spacing so more fits on screen.",
                    checked = settings.compactSpacing,
                    onCheckedChange = onToggleCompactSpacing,
                    tag = "toggle_compact_spacing"
                )
            }

            // 2. AI engine
            SettingsSection(icon = Icons.Outlined.CloudQueue, title = "AI engine") {
                Text(
                    text = "Offline works with no internet or key. The others need an API key from that company.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    EngineType.entries.forEach { engine ->
                        val hasKey = when (engine) {
                            EngineType.OFFLINE -> false
                            EngineType.FREELMAPI -> keysDraft.freeLlmApiKey.isNotBlank() || providerDraft.freeLlmApiUrl.isNotBlank()
                            EngineType.GEMINI -> keysDraft.geminiApiKey.isNotBlank()
                            EngineType.OPENAI -> keysDraft.openAiApiKey.isNotBlank()
                            EngineType.ANTHROPIC -> keysDraft.anthropicApiKey.isNotBlank()
                            EngineType.OPENROUTER -> keysDraft.openRouterApiKey.isNotBlank()
                        }
                        FilterChip(
                            selected = activeEngine == engine,
                            onClick = { onSelectEngine(engine) },
                            label = { Text(engine.label) },
                            trailingIcon = if (hasKey) {
                                { Icon(Icons.Default.Check, contentDescription = "Key added", modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier.testTag("engine_chip_${engine.id}")
                        )
                    }
                }

                if (activeEngine != EngineType.OFFLINE) {
                    when (activeEngine) {
                        EngineType.FREELMAPI -> {
                            OutlinedTextField(
                                value = providerDraft.freeLlmApiUrl,
                                onValueChange = { providerDraft = providerDraft.copy(freeLlmApiUrl = it) },
                                label = { Text("Server address") },
                                supportingText = { Text("For example http://127.0.0.1:11434 for Ollama on this phone.") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            SecretField(
                                value = keysDraft.freeLlmApiKey,
                                label = "API key (optional)",
                                onValueChange = { keysDraft = keysDraft.copy(freeLlmApiKey = it) }
                            )
                        }
                        EngineType.GEMINI -> SecretField(value = keysDraft.geminiApiKey, label = "Gemini API key", onValueChange = { keysDraft = keysDraft.copy(geminiApiKey = it) })
                        EngineType.OPENAI -> SecretField(value = keysDraft.openAiApiKey, label = "OpenAI API key", onValueChange = { keysDraft = keysDraft.copy(openAiApiKey = it) })
                        EngineType.ANTHROPIC -> SecretField(value = keysDraft.anthropicApiKey, label = "Claude API key", onValueChange = { keysDraft = keysDraft.copy(anthropicApiKey = it) })
                        EngineType.OPENROUTER -> SecretField(value = keysDraft.openRouterApiKey, label = "OpenRouter API key", onValueChange = { keysDraft = keysDraft.copy(openRouterApiKey = it) })
                        EngineType.OFFLINE -> Unit
                    }

                    ExpandableRow(
                        title = "Advanced: choose model",
                        expanded = showModelField,
                        onToggle = { showModelField = !showModelField },
                        tag = "settings_model_toggle"
                    )
                    AnimatedVisibility(visible = showModelField) {
                        val (modelValue, setModel) = when (activeEngine) {
                            EngineType.FREELMAPI -> providerDraft.freeLlmApiModel to { v: String -> providerDraft = providerDraft.copy(freeLlmApiModel = v) }
                            EngineType.GEMINI -> providerDraft.geminiModel to { v: String -> providerDraft = providerDraft.copy(geminiModel = v) }
                            EngineType.OPENAI -> providerDraft.openAiModel to { v: String -> providerDraft = providerDraft.copy(openAiModel = v) }
                            EngineType.ANTHROPIC -> providerDraft.anthropicModel to { v: String -> providerDraft = providerDraft.copy(anthropicModel = v) }
                            else -> providerDraft.openRouterModel to { v: String -> providerDraft = providerDraft.copy(openRouterModel = v) }
                        }
                        OutlinedTextField(
                            value = modelValue,
                            onValueChange = setModel,
                            label = { Text("Model name") },
                            supportingText = { Text("Leave as is unless you know the exact model you want.") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onSaveProviderAndKeys(providerDraft, keysDraft) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_provider_button")
                        ) { Text("Save") }
                        OutlinedButton(
                            onClick = {
                                onSaveProviderAndKeys(providerDraft, keysDraft)
                                onTestConnection(activeEngine, providerDraft, keysDraft)
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Test") }
                    }
                    connectionTestStatus?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (msg.startsWith("Connected")) ext.success else ext.warning
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Key, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Keys are stored encrypted on this phone and never synced.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 3. Memory
            SettingsSection(icon = Icons.Outlined.Memory, title = "Memory") {
                NavRow(
                    title = "Project notes",
                    body = when {
                        memoryProjectCount == 0 -> "Keep background notes and add them to prompts."
                        else -> "$memoryProjectCount ${if (memoryProjectCount == 1) "project" else "projects"} · $memoryNoteCount ${if (memoryNoteCount == 1) "note" else "notes"}"
                    },
                    onClick = onOpenMemory,
                    tag = "settings_open_memory"
                )
                SwitchRow(
                    title = "Block screenshots of private notes",
                    body = "Screenshots and the recent-apps preview stay blank while Memory is open.",
                    checked = settings.securePrivateMemoryScreen,
                    onCheckedChange = onToggleSecureMemoryScreen,
                    tag = "toggle_flag_secure"
                )
            }

            // 4. Features
            SettingsSection(icon = Icons.Outlined.Widgets, title = "Features") {
                SwitchRow(
                    title = "Email",
                    body = "Adds an Email tab for drafting and polishing replies.",
                    checked = settings.emailEnabled,
                    onCheckedChange = onToggleEmail,
                    tag = "toggle_email_feature"
                )
            }

            // 5. Privacy
            SettingsSection(icon = Icons.Outlined.Security, title = "Privacy") {
                SwitchRow(
                    title = "Hide personal details before sending",
                    body = "Removes emails, phone numbers and keys before anything goes to an online AI.",
                    checked = settings.maskPiiBeforeSending,
                    onCheckedChange = onToggleMaskPii,
                    tag = "toggle_mask_pii"
                )
                SwitchRow(
                    title = "Keep history",
                    body = "Saves past prompts in Library → History, with personal details hidden.",
                    checked = settings.saveHistory,
                    onCheckedChange = onToggleSaveHistory,
                    tag = "toggle_save_history"
                )
            }

            // 6. Data
            SettingsSection(icon = Icons.Outlined.Upload, title = "Backup") {
                Text(
                    text = "Save everything to a file you control, or bring it back. API keys are left out.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showExportDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("saf_export_button")
                    ) {
                        Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export")
                    }
                    OutlinedButton(
                        onClick = { openBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("saf_import_button")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import")
                    }
                }
                TextButton(
                    onClick = { showClearHistoryConfirm = true },
                    modifier = Modifier.testTag("settings_clear_history_button")
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear history", color = MaterialTheme.colorScheme.error)
                }
            }

            // 7. Prompt structures (frameworks)
            SettingsSection(icon = Icons.Outlined.Tune, title = "Prompt structures") {
                ExpandableRow(
                    title = "${frameworks.size} structures",
                    expanded = showFrameworks,
                    onToggle = { showFrameworks = !showFrameworks },
                    tag = "settings_frameworks_toggle"
                )
                AnimatedVisibility(visible = showFrameworks) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        frameworks.forEach { fw ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(fw.name, style = MaterialTheme.typography.titleSmall)
                                    Text(fw.tagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!fw.isDefault) {
                                    IconButton(onClick = { onDeleteFramework(fw.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete ${fw.name}", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { showAddFrameworkDialog = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add your own")
                            }
                            TextButton(onClick = onResetFrameworks) { Text("Reset to defaults") }
                        }
                    }
                }
            }

            // 7b. Multi-step workflows
            SettingsSection(icon = Icons.Outlined.PlayArrow, title = "Multi-step workflows") {
                ExpandableRow(
                    title = "${workflows.size} workflows",
                    expanded = showWorkflows,
                    onToggle = { showWorkflows = !showWorkflows },
                    tag = "settings_workflows_toggle"
                )
                AnimatedVisibility(visible = showWorkflows) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        workflows.forEach { wf ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(wf.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = wf.steps.joinToString(" → ") { PromptEngine.quickActionLabel(it) },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!wf.isDefault) {
                                    IconButton(
                                        onClick = {
                                            editingWorkflow = wf
                                            showWorkflowBuilderDialog = true
                                        }
                                    ) {
                                        Icon(
                                            Icons.Outlined.Edit,
                                            contentDescription = "Edit ${wf.name}",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onDeleteWorkflow(wf.id) }) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete ${wf.name}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    editingWorkflow = null
                                    showWorkflowBuilderDialog = true
                                },
                                modifier = Modifier.testTag("settings_new_workflow_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New workflow")
                            }
                            TextButton(onClick = onResetWorkflows) { Text("Reset to defaults") }
                        }
                    }
                }
            }

            // 8. Help
            SettingsSection(icon = Icons.AutoMirrored.Outlined.HelpOutline, title = "Help") {
                NavRow("Starter prompts", "Ready-made prompts to add to your Library.", onOpenStarterPacks, "settings_open_starter_packs")
                NavRow("Shortcuts guide", "Use the app from any text, the home screen, or Quick Settings.", onOpenOnboarding, "settings_open_onboarding_button")
                NavRow("Your stats", "How much your prompts improve over time.", onOpenInsights, "settings_open_insights_button")
                NavRow(
                    title = stringResource(R.string.settings_rate_review_title),
                    body = stringResource(R.string.settings_rate_review_body),
                    onClick = onRateAndReview,
                    tag = "settings_rate_review_button"
                )
            }

            Text(
                text = "PromptOptimizer ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 8.dp)
            )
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
                        text = "Includes saved prompts, memory notes, workflows, email styles, structures and history. API keys are left out.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SecretField(
                        value = pendingExportPassphrase,
                        label = "Optional encryption passphrase",
                        onValueChange = { pendingExportPassphrase = it },
                        noun = "passphrase",
                        placeholder = "Leave blank for plain extension-compatible JSON"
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
                    text = "This deletes all history on this phone. Saved prompts and memory notes stay.",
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

    // Import Smart Merge Preview + Conflict Resolution + Optional Passphrase Unlock Dialog
    pendingImportRaw?.let { raw ->
        var selectedStrategy by remember(raw) { mutableStateOf(BackupConflictStrategy.SKIP) }
        var passphrase by remember(raw) { mutableStateOf("") }
        var unlockedPassphrase by remember(raw) { mutableStateOf<String?>(null) }
        var mergePreview by remember(raw) { mutableStateOf<BackupMergePreview?>(null) }
        var isLoadingPreview by remember(raw) { mutableStateOf(false) }
        var importError by remember(raw) { mutableStateOf<String?>(null) }

        LaunchedEffect(raw, selectedStrategy, unlockedPassphrase, pendingImportEncrypted) {
            if (pendingImportEncrypted && unlockedPassphrase == null) {
                mergePreview = null
                return@LaunchedEffect
            }
            isLoadingPreview = true
            importError = null
            onPreviewBackupJson(raw, selectedStrategy, unlockedPassphrase)
                .onSuccess { preview ->
                    mergePreview = preview
                    isLoadingPreview = false
                }
                .onFailure { err ->
                    mergePreview = null
                    isLoadingPreview = false
                    importError = err.message ?: "Could not preview backup. Check file format or passphrase."
                }
        }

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
                        SecretField(
                            value = passphrase,
                            label = "Decryption passphrase",
                            onValueChange = {
                                passphrase = it
                                importError = null
                            },
                            noun = "passphrase"
                        )
                        OutlinedButton(
                            onClick = { unlockedPassphrase = passphrase.ifBlank { null } },
                            enabled = passphrase.isNotBlank() && !isLoadingPreview,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_unlock_preview_button")
                        ) {
                            Text(if (mergePreview != null) "Refresh Merge Preview" else "Unlock & Preview Merge")
                        }
                    }

                    if (isLoadingPreview) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Analyzing backup against your local library…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    mergePreview?.let { preview ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = ext.sunken,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_merge_preview_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Smart merge preview (v${preview.schemaVersion})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (preview.totalIncoming == 0) {
                                    Text(
                                        text = "No importable items found in this file.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (preview.totalNew > 0) {
                                            MergePreviewPill("+${preview.totalNew} new", ext.successSoft, ext.success)
                                        }
                                        if (preview.totalOverwrites > 0) {
                                            MergePreviewPill("${preview.totalOverwrites} overwrite", ext.warningSoft, ext.warning)
                                        }
                                        if (preview.totalDuplicates > 0) {
                                            MergePreviewPill("${preview.totalDuplicates} keep both", ext.accentSoft, ext.accentFg)
                                        }
                                        if (preview.totalSkipped > 0) {
                                            MergePreviewPill(
                                                "${preview.totalSkipped} skip",
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    preview.categories.forEach { cat ->
                                        val breakdown = buildList {
                                            if (cat.newCount > 0) add("+${cat.newCount} new")
                                            if (cat.overwriteCount > 0) add("${cat.overwriteCount} replace")
                                            if (cat.duplicateCount > 0) add("${cat.duplicateCount} copy")
                                            if (cat.skippedCount > 0) add("${cat.skippedCount} skip")
                                        }.joinToString(" · ")
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = cat.label,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = breakdown,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    if (preview.conflictingPromptTitles.isNotEmpty()) {
                                        Text(
                                            text = "Matching prompts: ${preview.conflictingPromptTitles.joinToString(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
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
                    enabled = !isLoadingPreview && (!pendingImportEncrypted || passphrase.isNotBlank()),
                    onClick = {
                        scope.launch {
                            onImportBackupJson(raw, selectedStrategy, passphrase.ifBlank { null })
                                .onSuccess { sum ->
                                    pendingImportRaw = null
                                    val wfNote = if (sum.workflowsImported > 0) ", ${sum.workflowsImported} workflows" else ""
                                    onToast(
                                        "Imported ${sum.libraryImported} prompts, ${sum.memoryEntriesImported} memories, ${sum.frameworksImported} structures$wfNote (${sum.skippedCount} skipped)"
                                    )
                                }
                                .onFailure { err ->
                                    importError = err.message ?: "Import failed. Check file format or passphrase."
                                }
                        }
                    }
                ) {
                    val label = mergePreview?.let { p ->
                        if (p.totalWillImport > 0) "Import (${p.totalWillImport})" else "Import"
                    } ?: "Import"
                    Text(label)
                }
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

    if (showWorkflowBuilderDialog) {
        WorkflowBuilderDialog(
            initialWorkflow = editingWorkflow,
            onSave = onSaveWorkflow,
            onDelete = if (editingWorkflow != null && editingWorkflow?.isDefault == false) onDeleteWorkflow else null,
            onDismiss = {
                showWorkflowBuilderDialog = false
                editingWorkflow = null
            }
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

@Composable
private fun SecretField(
    value: String,
    label: String,
    onValueChange: (String) -> Unit,
    noun: String = "key",
    placeholder: String? = null
) {
    var visible by remember { mutableStateOf(false) }
    val state = rememberTextFieldState(value)
    val latestOnChange by rememberUpdatedState(onValueChange)
    var lastPushed by remember { mutableStateOf(value) }
    // Typing pushes up to the caller; outside changes (reset, reload) pull down, ignoring echoes of our own push.
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { lastPushed = it; latestOnChange(it) }
    }
    LaunchedEffect(value) {
        if (value != lastPushed) state.setTextAndPlaceCursorAtEnd(value)
    }
    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.text.isNotEmpty()) {
                    IconButton(onClick = { state.clearText() }) {
                        Icon(Icons.Outlined.Clear, contentDescription = "Clear $noun", modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (visible) "Hide $noun" else "Show $noun",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SettingsSection(icon: ImageVector, title: String, content: @Composable ColumnScope.() -> Unit) {
    val spacing = LocalSpacing.current
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.card),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun SwitchRow(title: String, body: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, tag: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(tag))
    }
}

@Composable
private fun NavRow(title: String, body: String, onClick: () -> Unit, tag: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ExpandableRow(title: String, expanded: Boolean, onToggle: () -> Unit, tag: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(
            if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = if (expanded) "Collapse" else "Expand",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** A tappable mini preview of a palette: its background, a card, and its accent button. */
@Composable
private fun ThemeOptionCard(spec: PromptThemeSpec, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = spec.colors
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = MaterialTheme.shapes.medium
            )
            .padding(8.dp)
            .testTag("settings_theme_${spec.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.canvas)
                .padding(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(5.dp))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .width(28.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.accent)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = spec.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}


@Composable
private fun MergePreviewPill(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "SettingsScreen Light")
@Composable
private fun SettingsScreenLightPreview() {
    val previewSettings = AppSettings(colorMode = "light")
    PromptOptimizerTheme(settings = previewSettings) {
        SettingsScreen(
            settings = previewSettings,
            apiKeys = ProviderApiKeys(),
            frameworks = PromptEngine.DEFAULT_FRAMEWORKS,
            workflows = PromptEngine.DEFAULT_WORKFLOWS,
            connectionTestStatus = null,
            memoryProjectCount = 2,
            memoryNoteCount = 5,
            onSelectTheme = {},
            onSelectColorMode = {},
            onSelectFontStyle = {},
            onSelectFontScale = {},
            onToggleCompactSpacing = {},
            onToggleEmail = {},
            onOpenMemory = {},
            onOpenStarterPacks = {},
            onSelectEngine = {},
            onSaveProviderAndKeys = { _, _ -> },
            onTestConnection = { _, _, _ -> },
            onToggleSaveHistory = {},
            onToggleMaskPii = {},
            onToggleSecureMemoryScreen = {},
            onClearHistory = {},
            onSaveFramework = {},
            onDeleteFramework = {},
            onResetFrameworks = {},
            onSaveWorkflow = {},
            onDeleteWorkflow = {},
            onResetWorkflows = {},
            onExportBackupJson = { "{}" },
            onIsEncryptedBackup = { false },
            onPreviewBackupJson = { _, _, _ ->
                Result.success(
                    BackupMergePreview(
                        schemaVersion = 2,
                        categories = listOf(BackupCategoryPreview("Prompts", 3, 0, 0, 1))
                    )
                )
            },
            onImportBackupJson = { _, _, _ ->
                Result.success(ImportSummary(0, 0, 0, 0, 0, 0, 0))
            },
            onOpenInsights = {},
            onOpenOnboarding = {},
            onRateAndReview = {},
            onToast = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "SettingsScreen Dark")
@Composable
private fun SettingsScreenDarkPreview() {
    val previewSettings = AppSettings(colorMode = "dark", emailEnabled = true)
    PromptOptimizerTheme(settings = previewSettings) {
        SettingsScreen(
            settings = previewSettings,
            apiKeys = ProviderApiKeys(),
            frameworks = PromptEngine.DEFAULT_FRAMEWORKS,
            workflows = PromptEngine.DEFAULT_WORKFLOWS,
            connectionTestStatus = "Connected (42 ms)",
            memoryProjectCount = 3,
            memoryNoteCount = 8,
            onSelectTheme = {},
            onSelectColorMode = {},
            onSelectFontStyle = {},
            onSelectFontScale = {},
            onToggleCompactSpacing = {},
            onToggleEmail = {},
            onOpenMemory = {},
            onOpenStarterPacks = {},
            onSelectEngine = {},
            onSaveProviderAndKeys = { _, _ -> },
            onTestConnection = { _, _, _ -> },
            onToggleSaveHistory = {},
            onToggleMaskPii = {},
            onToggleSecureMemoryScreen = {},
            onClearHistory = {},
            onSaveFramework = {},
            onDeleteFramework = {},
            onResetFrameworks = {},
            onSaveWorkflow = {},
            onDeleteWorkflow = {},
            onResetWorkflows = {},
            onExportBackupJson = { "{}" },
            onIsEncryptedBackup = { false },
            onPreviewBackupJson = { _, _, _ ->
                Result.success(
                    BackupMergePreview(
                        schemaVersion = 2,
                        categories = listOf(BackupCategoryPreview("Prompts", 3, 0, 0, 1))
                    )
                )
            },
            onImportBackupJson = { _, _, _ ->
                Result.success(ImportSummary(0, 0, 0, 0, 0, 0, 0))
            },
            onOpenInsights = {},
            onOpenOnboarding = {},
            onRateAndReview = {},
            onToast = {}
        )
    }
}
