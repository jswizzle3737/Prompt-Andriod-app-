package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PromptEngine
import com.example.domain.ScorerAndDiff
import com.example.model.AppSettings
import com.example.model.MemoryEntry
import com.example.model.OptimizationIntensity
import com.example.model.PromptFramework
import com.example.ui.components.SaveToLibraryDialog
import com.example.ui.components.ScoreBadge
import com.example.ui.components.SectionLabelRow
import com.example.ui.components.WordDiffBlock
import com.example.ui.components.copyToClipboard
import com.example.ui.components.sharePlainText
import com.example.ui.theme.LocalExtendedColors
import com.example.viewmodel.StudioUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    state: StudioUiState,
    settings: AppSettings,
    frameworks: List<PromptFramework>,
    attachableMemories: List<MemoryEntry>,
    onDraftChange: (String) -> Unit,
    onRedactSecrets: () -> Unit,
    onClear: () -> Unit,
    onSelectFramework: (String) -> Unit,
    onSelectMode: (String) -> Unit,
    onSelectIntensity: (OptimizationIntensity) -> Unit,
    onSelectTargetProfile: (String) -> Unit,
    onSelectProfile: (String) -> Unit,
    onToggleAdvanced: (Boolean) -> Unit,
    onToggleDiff: () -> Unit,
    onSelectVersion: (Int) -> Unit,
    onToggleMemory: (String) -> Unit,
    onOptimize: (quickActionId: String?) -> Unit,
    onRunWorkflow: (String) -> Unit,
    onSaveToLibrary: (title: String, labels: String) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalExtendedColors.current
    var showSaveDialog by remember { mutableStateOf(false) }

    val draftWords = remember(state.draft) { ScorerAndDiff.wordCount(state.draft) }
    val draftTokens = remember(state.draft) { ScorerAndDiff.estimateTokens(state.draft) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Simple vs Advanced mode bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = !settings.advancedMode,
                        onClick = { onToggleAdvanced(false) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.testTag("mode_simple_button")
                    ) { Text("Simple") }
                    SegmentedButton(
                        selected = settings.advancedMode,
                        onClick = { onToggleAdvanced(true) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.testTag("mode_advanced_button")
                    ) { Text("Advanced") }
                }

                if (state.draft.isNotEmpty() || state.resultText.isNotEmpty()) {
                    TextButton(
                        onClick = onClear,
                        modifier = Modifier.testTag("studio_clear_button")
                    ) {
                        Icon(Icons.Outlined.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_clear))
                    }
                }
            }

            // Secret / credential warning banner
            AnimatedVisibility(visible = state.detectedSecrets.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ext.dangerSoft,
                    border = BorderStroke(1.dp, ext.danger.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = "Credential warning",
                            tint = ext.danger,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Possible credential detected",
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.danger
                            )
                            Text(
                                text = "Found ${state.detectedSecrets.joinToString(", ")}. Redact before sharing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(
                            onClick = onRedactSecrets,
                            modifier = Modifier.testTag("redact_secrets_button")
                        ) {
                            Text("Redact", color = ext.danger)
                        }
                    }
                }
            }

            // Draft Prompt Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    SectionLabelRow(
                        title = "Your Draft Prompt",
                        trailing = {
                            Text(
                                text = "$draftWords words · ~$draftTokens tokens",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = state.draft,
                        onValueChange = onDraftChange,
                        placeholder = {
                            Text(
                                stringResource(R.string.studio_draft_placeholder),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_draft_input")
                    )

                    Spacer(Modifier.height(10.dp))

                    // Quick Action Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PromptEngine.QUICK_ACTIONS.forEach { action ->
                            AssistChip(
                                onClick = { onOptimize(action.id) },
                                label = { Text(action.label) },
                                modifier = Modifier.testTag("quick_action_${action.id}")
                            )
                        }
                    }
                }
            }

            // Framework Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val activeFw = frameworks.find { it.id == state.selectedFrameworkId }
                SectionLabelRow(
                    title = "Framework",
                    trailing = {
                        Text(
                            text = activeFw?.tagline ?: "Auto picks the best framework locally",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.selectedFrameworkId == "auto",
                        onClick = { onSelectFramework("auto") },
                        label = { Text("⚡ Auto") },
                        modifier = Modifier.testTag("framework_chip_auto")
                    )
                    frameworks.forEach { fw ->
                        FilterChip(
                            selected = state.selectedFrameworkId == fw.id,
                            onClick = { onSelectFramework(fw.id) },
                            label = { Text("${fw.emoji} ${fw.name}") },
                            modifier = Modifier.testTag("framework_chip_${fw.id}")
                        )
                    }
                }
            }

            // Advanced Controls Panel
            AnimatedVisibility(visible = settings.advancedMode) {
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
                            Icon(
                                Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Advanced Controls", style = MaterialTheme.typography.titleSmall)
                        }

                        // Intensity
                        Text("Editing Intensity", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            OptimizationIntensity.entries.forEachIndexed { idx, level ->
                                SegmentedButton(
                                    selected = state.selectedIntensity == level,
                                    onClick = { onSelectIntensity(level) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, OptimizationIntensity.entries.size),
                                    modifier = Modifier.testTag("intensity_${level.id}")
                                ) {
                                    Text(level.label)
                                }
                            }
                        }

                        // Task Mode
                        Text("Task Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PromptEngine.MODES.forEach { mode ->
                                FilterChip(
                                    selected = state.selectedModeId == mode.id,
                                    onClick = { onSelectMode(mode.id) },
                                    label = { Text(mode.name) }
                                )
                            }
                        }

                        // Target AI Model
                        Text("Target AI Model", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = state.selectedTargetProfileId.isEmpty(),
                                onClick = { onSelectTargetProfile("") },
                                label = { Text("Any Model") }
                            )
                            PromptEngine.TARGET_PROFILES.forEach { target ->
                                FilterChip(
                                    selected = state.selectedTargetProfileId == target.id,
                                    onClick = { onSelectTargetProfile(target.id) },
                                    label = { Text(target.name) }
                                )
                            }
                        }

                        // Instruction Profile
                        Text("Instruction Profile", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = state.selectedProfileId.isEmpty(),
                                onClick = { onSelectProfile("") },
                                label = { Text("None") }
                            )
                            PromptEngine.DEFAULT_PROFILES.forEach { profile ->
                                FilterChip(
                                    selected = state.selectedProfileId == profile.id,
                                    onClick = { onSelectProfile(profile.id) },
                                    label = { Text(profile.name) }
                                )
                            }
                        }

                        // Multi-Step Workflows
                        Text("Multi-Step Workflows", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PromptEngine.DEFAULT_WORKFLOWS.forEach { wf ->
                                OutlinedButton(
                                    onClick = { onRunWorkflow(wf.id) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("workflow_${wf.id}")
                                ) {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("${wf.name} (${wf.steps.size})")
                                }
                            }
                        }

                        // Project Memory Excerpt Picker
                        if (attachableMemories.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Memory, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Attach Project Memory (${state.attachedMemoryIds.size}/3)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                attachableMemories.take(8).forEach { mem ->
                                    FilterChip(
                                        selected = mem.id in state.attachedMemoryIds,
                                        onClick = { onToggleMemory(mem.id) },
                                        label = { Text(mem.title.take(28)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Primary Optimize CTA
            Button(
                onClick = { onOptimize(null) },
                enabled = !state.isOptimizing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("optimize_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                if (state.isOptimizing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Optimizing…")
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (state.selectedFrameworkId == "auto") "Optimize Prompt (Auto)"
                        else "Optimize with ${frameworks.find { it.id == state.selectedFrameworkId }?.name ?: "Framework"}",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            state.errorMessage?.let { err ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ext.dangerSoft
                ) {
                    Text(
                        text = err,
                        color = ext.danger,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            state.statusNotice?.let { notice ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ext.accentSoft
                ) {
                    Text(
                        text = notice,
                        color = ext.accentFg,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Optimized Result Card
            if (state.resultText.isNotEmpty()) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Optimized Prompt",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${state.resolvedFrameworkName} · ${state.usedEngineLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            state.score?.score?.let { sc ->
                                ScoreBadge(sc, modifier = Modifier.testTag("result_score_badge"))
                            }
                        }

                        // Versions strip
                        if (state.versions.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.versions.forEachIndexed { idx, v ->
                                    FilterChip(
                                        selected = idx == state.activeVersionIndex,
                                        onClick = { onSelectVersion(idx) },
                                        label = { Text(v.label) }
                                    )
                                }
                            }
                        }

                        // Result Text or Diff View
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = ext.sunken,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            if (state.showDiff) {
                                WordDiffBlock(
                                    segments = state.diffSegments,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                )
                            } else {
                                Text(
                                    text = state.resultText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                        .testTag("optimized_result_text")
                                )
                            }
                        }

                        // Explanation Chips
                        if (state.chips.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                state.chips.forEach { chip ->
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = ext.accentSoft
                                    ) {
                                        Text(
                                            text = chip.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.accentFg,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Evaluation & Intent Preservation summary
                        state.evaluation?.let { ev ->
                            val deltaStr = ev.deltaPercent?.let { pct ->
                                if (pct >= 0) "+$pct%" else "$pct%"
                            } ?: ""
                            Text(
                                text = "${ev.wordsBefore} → ${ev.wordsAfter} words ($deltaStr) · ${ev.intent.summary}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Action Bar (Copy, Share, Compare, Save)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Button(
                                    onClick = {
                                        copyToClipboard(context, "Optimized Prompt", state.resultText)
                                        onToast("Copied optimized prompt")
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    modifier = Modifier.testTag("copy_result_button")
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_copy))
                                }

                                OutlinedButton(
                                    onClick = { sharePlainText(context, state.resultText) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.testTag("share_result_button")
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_share))
                                }
                            }

                            Row {
                                IconButton(
                                    onClick = onToggleDiff,
                                    modifier = Modifier.testTag("toggle_compare_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CompareArrows,
                                        contentDescription = stringResource(R.string.action_compare),
                                        tint = if (state.showDiff) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { showSaveDialog = true },
                                    modifier = Modifier.testTag("save_to_library_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.BookmarkBorder,
                                        contentDescription = stringResource(R.string.cd_save_library),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Clean zero-state hint card
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = stringResource(R.string.studio_empty_output),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showSaveDialog) {
        SaveToLibraryDialog(
            initialText = state.resultText.ifBlank { state.draft },
            onSave = onSaveToLibrary,
            onDismiss = { showSaveDialog = false }
        )
    }
}
