package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.DiffViewMode
import com.example.domain.PromptEngine
import com.example.domain.PromptVariantOption
import com.example.domain.ScorerAndDiff
import com.example.domain.TraitResult
import com.example.model.AppSettings
import com.example.model.EngineType
import com.example.model.MemoryEntry
import com.example.model.OptimizationIntensity
import com.example.model.PromptFramework
import com.example.model.SmartShareBanner
import com.example.ui.components.ClarifyingQuestionsDialog
import com.example.ui.components.DiffModeSelector
import com.example.ui.components.DiffSummaryStrip
import com.example.ui.components.FullScreenDiffDialog
import com.example.ui.components.InlineDiffPanel
import com.example.ui.components.PromptVariantsCard
import com.example.ui.components.SaveToLibraryDialog
import com.example.ui.components.ScoreBadge
import com.example.ui.components.ScoreBreakdownCard
import com.example.ui.components.SideBySideDiffPanel
import com.example.ui.components.VoiceDictationButton
import com.example.ui.components.copyToClipboard
import com.example.ui.components.sharePlainText
import com.example.ui.theme.LocalExtendedColors
import com.example.viewmodel.StudioUiState

private val QUICK_STARTER_PROMPTS = listOf(
    "Debug code" to "Fix this crash in my Kotlin coroutine flow and explain the root cause with a clean unit test.",
    "Write spec" to "Draft a concise product spec for a mobile offline sync feature including edge cases and rollout metrics.",
    "Analyze data" to "Summarize key trends, anomalies, and three prioritized recommendations from this quarterly report."
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    state: StudioUiState,
    settings: AppSettings,
    frameworks: List<PromptFramework>,
    attachableMemories: List<MemoryEntry>,
    smartShareBanner: SmartShareBanner?,
    onDraftChange: (String) -> Unit,
    onRedactSecrets: () -> Unit,
    onClear: () -> Unit,
    onSelectFramework: (String) -> Unit,
    onSelectMode: (String) -> Unit,
    onSelectIntensity: (OptimizationIntensity) -> Unit,
    onSelectTargetProfile: (String) -> Unit,
    onSelectProfile: (String) -> Unit,
    onSelectDiffViewMode: (DiffViewMode) -> Unit,
    onAcceptResult: () -> Unit,
    onRevertResult: () -> Unit,
    onSelectVersion: (Int) -> Unit,
    onToggleMemory: (String) -> Unit,
    onOptimize: (quickActionId: String?) -> Unit,
    onCancelStream: () -> Unit,
    onOfflineFallback: () -> Unit,
    onRunWorkflow: (String) -> Unit,
    onSaveToLibrary: (title: String, labels: String) -> Unit,
    onSwitchShareToEmail: () -> Unit,
    onDismissShareBanner: () -> Unit,
    onAppendVoiceText: (String) -> Unit,
    onRequestClarify: () -> Unit,
    onSelectClarifyOption: (questionId: String, option: String) -> Unit,
    onClarifyCustomAnswerChange: (questionId: String, text: String) -> Unit,
    onApplyClarifyAndOptimize: () -> Unit,
    onDismissClarify: () -> Unit,
    onGenerateVariants: () -> Unit,
    onUseVariant: (PromptVariantOption) -> Unit,
    onDismissVariants: () -> Unit,
    onApplyTraitFix: (TraitResult) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val voiceUnavailable = stringResource(R.string.voice_unavailable)
    val haptic = LocalHapticFeedback.current
    val ext = LocalExtendedColors.current
    val activeEngine = EngineType.fromId(settings.engineId)

    var showSaveDialog by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var advancedTabIndex by remember { mutableIntStateOf(0) }
    var showResultDetails by remember { mutableStateOf(false) }
    var showFullScreenDiff by remember { mutableStateOf(false) }

    val draftWords = remember(state.draft) { ScorerAndDiff.wordCount(state.draft) }
    val draftTokens = remember(state.draft) { ScorerAndDiff.estimateTokens(state.draft) }

    val activeFrameworkLabel = remember(state.selectedFrameworkId, frameworks) {
        if (state.selectedFrameworkId == "auto") "Auto"
        else frameworks.find { it.id == state.selectedFrameworkId }?.name ?: "Auto"
    }
    val activeModeLabel = remember(state.selectedModeId) {
        PromptEngine.MODES.find { it.id == state.selectedModeId }?.name ?: "Auto"
    }
    val activeTargetLabel = remember(state.selectedTargetProfileId) {
        PromptEngine.TARGET_PROFILES.find { it.id == state.selectedTargetProfileId }?.name
    }

    val customizedControlCount = remember(
        state.selectedFrameworkId,
        state.selectedModeId,
        state.selectedIntensity,
        state.selectedTargetProfileId,
        state.selectedProfileId,
        state.attachedMemoryIds
    ) {
        var count = 0
        if (state.selectedFrameworkId != "auto") count++
        if (state.selectedModeId != "auto") count++
        if (state.selectedIntensity != OptimizationIntensity.BALANCED) count++
        if (state.selectedTargetProfileId.isNotEmpty()) count++
        if (state.selectedProfileId.isNotEmpty()) count++
        if (state.attachedMemoryIds.isNotEmpty()) count++
        count
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (advancedExpanded) 180f else 0f,
        label = "advanced_drawer_chevron"
    )
    val detailsExpanded = showResultDetails || state.diffViewMode != DiffViewMode.FINAL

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Smart Share Routing Banner
            AnimatedVisibility(visible = smartShareBanner != null) {
                smartShareBanner?.let {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = ext.accentSoft,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Email,
                                contentDescription = null,
                                tint = ext.accentFg,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Shared text loaded. Need an email reply instead?",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.accentFg,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onSwitchShareToEmail,
                                modifier = Modifier.testTag("smart_share_to_email_button")
                            ) {
                                Text("Email Studio")
                            }
                            IconButton(onClick = onDismissShareBanner) {
                                Icon(Icons.Outlined.Clear, contentDescription = "Dismiss share notice", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Explicit Pre-Flight PII Warning whenever redaction is OFF on a live provider
            AnimatedVisibility(visible = activeEngine != EngineType.OFFLINE && !settings.maskPiiBeforeSending) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ext.warningSoft,
                    border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "PII redaction disabled warning",
                            tint = ext.warning,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "PII & credential redaction is OFF. Raw prompts will be sent to ${activeEngine.label}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Local Secret / Credential Detection Banner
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
                                text = "Found ${state.detectedSecrets.joinToString(", ")}. Redact locally before sharing.",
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

            // 1. Clean Quick-Start Draft Card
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Prompt Draft",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (state.draft.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "$draftWords w · ~$draftTokens tok",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            VoiceDictationButton(
                                onTextResult = onAppendVoiceText,
                                onUnavailable = { onToast(voiceUnavailable) },
                                testTag = "studio_voice_button"
                            )
                            if (state.draft.isNotEmpty() || state.resultText.isNotEmpty()) {
                                IconButton(
                                    onClick = onClear,
                                    modifier = Modifier.testTag("studio_clear_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Clear,
                                        contentDescription = stringResource(R.string.cd_clear_draft),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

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

                    // Starter quick-fill chips only when empty — zero clutter once typing
                    AnimatedVisibility(visible = state.draft.isBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Try:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            QUICK_STARTER_PROMPTS.forEach { (label, prompt) ->
                                AssistChip(
                                    onClick = { onDraftChange(prompt) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // 2. Primary Optimize CTA (+ Cancel while streaming)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onOptimize(null) },
                    enabled = !state.isOptimizing,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("optimize_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    if (state.isOptimizing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(if (state.isStreaming) "Streaming…" else "Optimizing…")
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.selectedFrameworkId == "auto") "Optimize Prompt"
                            else "Optimize · $activeFrameworkLabel",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (state.isOptimizing) {
                    OutlinedButton(
                        onClick = onCancelStream,
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("cancel_stream_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Outlined.Cancel, contentDescription = "Cancel generation", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cancel")
                    }
                }
            }

            // 3. Contextual Quick-Tools Strip (revealed cleanly once draft has text)
            AnimatedVisibility(
                visible = state.draft.isNotBlank() && !state.isOptimizing,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = onRequestClarify,
                        enabled = !state.isLoadingClarify,
                        leadingIcon = {
                            if (state.isLoadingClarify) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        },
                        label = {
                            Text(if (state.showClarifyHint) "Clarify First" else stringResource(R.string.action_clarify))
                        },
                        modifier = Modifier.testTag("studio_clarify_button")
                    )
                    AssistChip(
                        onClick = onGenerateVariants,
                        enabled = !state.isLoadingVariants,
                        leadingIcon = {
                            if (state.isLoadingVariants) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        },
                        label = { Text(stringResource(R.string.action_variants)) },
                        modifier = Modifier.testTag("studio_variants_button")
                    )
                    PromptEngine.QUICK_ACTIONS.take(5).forEach { action ->
                        AssistChip(
                            onClick = { onOptimize(action.id) },
                            label = { Text(action.label) },
                            modifier = Modifier.testTag("quick_action_${action.id}")
                        )
                    }
                }
            }

            // 4. Inline Collapsible Advanced Controls Drawer
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (advancedExpanded || customizedControlCount > 0) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                )
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable { advancedExpanded = !advancedExpanded }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("studio_controls_summary_pill"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = "Toggle advanced controls",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            val summaryParts = buildList {
                                add(activeFrameworkLabel)
                                if (state.selectedModeId != "auto") add(activeModeLabel)
                                add(state.selectedIntensity.label)
                                activeTargetLabel?.let { add(it) }
                                if (state.attachedMemoryIds.isNotEmpty()) add("${state.attachedMemoryIds.size} memory")
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Advanced Controls",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = summaryParts.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (customizedControlCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = ext.accentSoft
                                ) {
                                    Text(
                                        text = "$customizedControlCount active",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.accentFg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = if (advancedExpanded) "Collapse advanced controls" else "Expand advanced controls",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(22.dp)
                                    .rotate(chevronRotation)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = advancedExpanded,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            val drawerTabs = listOf("Style", "Context", "Workflows")
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                drawerTabs.forEachIndexed { idx, label ->
                                    SegmentedButton(
                                        selected = advancedTabIndex == idx,
                                        onClick = { advancedTabIndex = idx },
                                        shape = SegmentedButtonDefaults.itemShape(idx, drawerTabs.size),
                                        modifier = Modifier.testTag("studio_advanced_tab_${label.lowercase()}")
                                    ) {
                                        Text(label, maxLines = 1)
                                    }
                                }
                            }

                            when (advancedTabIndex) {
                                0 -> {
                                    Text("Framework", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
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

                                    Text("Editing Intensity", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        OptimizationIntensity.entries.forEachIndexed { idx, level ->
                                            SegmentedButton(
                                                selected = state.selectedIntensity == level,
                                                onClick = { onSelectIntensity(level) },
                                                shape = SegmentedButtonDefaults.itemShape(idx, OptimizationIntensity.entries.size),
                                                modifier = Modifier.testTag("intensity_${level.id}")
                                            ) { Text(level.label) }
                                        }
                                    }

                                    Text("Task Mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PromptEngine.MODES.forEach { mode ->
                                            FilterChip(
                                                selected = state.selectedModeId == mode.id,
                                                onClick = { onSelectMode(mode.id) },
                                                label = { Text(mode.name) }
                                            )
                                        }
                                    }
                                }

                                1 -> {
                                    Text("Target AI Model", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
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

                                    Text("Instruction Profile", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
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

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.Memory, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Attach Project Memory (${state.attachedMemoryIds.size}/3)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (attachableMemories.isEmpty()) {
                                        Text(
                                            text = "Mark notes as attachable in the Memory tab to inject project context here.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            attachableMemories.take(12).forEach { mem ->
                                                FilterChip(
                                                    selected = mem.id in state.attachedMemoryIds,
                                                    onClick = { onToggleMemory(mem.id) },
                                                    label = { Text(mem.title.take(28)) }
                                                )
                                            }
                                        }
                                    }
                                }

                                else -> {
                                    Text("All Quick Actions", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PromptEngine.QUICK_ACTIONS.forEach { action ->
                                            AssistChip(
                                                onClick = {
                                                    advancedExpanded = false
                                                    onOptimize(action.id)
                                                },
                                                enabled = !state.isOptimizing,
                                                label = { Text(action.label) }
                                            )
                                        }
                                    }

                                    Text("Multi-Step Workflows", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        PromptEngine.DEFAULT_WORKFLOWS.forEach { wf ->
                                            OutlinedButton(
                                                onClick = {
                                                    advancedExpanded = false
                                                    onRunWorkflow(wf.id)
                                                },
                                                enabled = !state.isOptimizing,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                modifier = Modifier.testTag("workflow_${wf.id}")
                                            ) {
                                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("${wf.name} (${wf.steps.size})")
                                            }
                                        }
                                    }
                                }
                            }

                            if (customizedControlCount > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = {
                                            onSelectFramework("auto")
                                            onSelectMode("auto")
                                            onSelectIntensity(OptimizationIntensity.BALANCED)
                                            onSelectTargetProfile("")
                                            onSelectProfile("")
                                            state.attachedMemoryIds.toList().forEach { onToggleMemory(it) }
                                        },
                                        modifier = Modifier.testTag("studio_reset_controls_button")
                                    ) {
                                        Text("Reset to Defaults")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. 3 Competing Prompt Variants Picker
            AnimatedVisibility(visible = state.variants.isNotEmpty()) {
                val isSensitiveVariantCopy = state.detectedSecrets.isNotEmpty() || state.attachedMemoryIds.isNotEmpty()
                PromptVariantsCard(
                    variants = state.variants,
                    onUseVariant = onUseVariant,
                    onCopyVariant = { variant ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        copyToClipboard(
                            context = context,
                            label = "Prompt Variant (${variant.styleLabel})",
                            text = variant.text,
                            isSensitive = isSensitiveVariantCopy
                        )
                        onToast("Copied ${variant.styleLabel} variant")
                    },
                    onDismiss = onDismissVariants
                )
            }

            // 6. Resilient Error Banner with One-Tap Instant Offline Fallback
            state.errorMessage?.let { err ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ext.dangerSoft,
                    border = BorderStroke(1.dp, ext.danger.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = err, color = ext.danger, style = MaterialTheme.typography.bodySmall)
                        if (state.canFallbackOffline) {
                            OutlinedButton(
                                onClick = onOfflineFallback,
                                modifier = Modifier.testTag("studio_offline_fallback_button")
                            ) {
                                Icon(Icons.Outlined.OfflineBolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Use Instant Offline Template")
                            }
                        }
                    }
                }
            }

            state.statusNotice?.let { notice ->
                Surface(shape = MaterialTheme.shapes.medium, color = ext.accentSoft) {
                    Text(
                        text = notice,
                        color = ext.accentFg,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // 7. Streamlined Optimized Result Card
            AnimatedVisibility(
                visible = state.resultText.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                val isSensitiveCopy = state.detectedSecrets.isNotEmpty() ||
                    state.lastMaskedPii ||
                    state.attachedMemoryIds.isNotEmpty()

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
                                    text = if (state.isStreaming) "Live Stream" else "Optimized Prompt",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${state.resolvedFrameworkName} · ${state.usedEngineLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            state.score?.score?.let { sc ->
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { showResultDetails = !showResultDetails },
                                    contentAlignment = Alignment.Center
                                ) {
                                    ScoreBadge(sc, modifier = Modifier.testTag("result_score_badge"))
                                }
                            }
                        }

                        // Versions strip (only if user has iterated multiple versions)
                        if (state.versions.size > 1 && !state.isStreaming) {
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

                        // Output text / active diff view
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = ext.sunken,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            when {
                                !state.isStreaming && state.diffViewMode == DiffViewMode.INLINE && state.diffSegments.isNotEmpty() -> {
                                    InlineDiffPanel(
                                        segments = state.diffSegments,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                                !state.isStreaming && state.diffViewMode == DiffViewMode.SIDE_BY_SIDE && state.sideBySideRows.isNotEmpty() -> {
                                    val origText = state.originalDraftBeforeResult.ifBlank { state.draft }
                                    SideBySideDiffPanel(
                                        rows = state.sideBySideRows,
                                        originalWordCount = state.evaluation?.wordsBefore ?: ScorerAndDiff.wordCount(origText),
                                        optimizedWordCount = state.evaluation?.wordsAfter ?: ScorerAndDiff.wordCount(state.resultText)
                                    )
                                }
                                else -> {
                                    SelectionContainer {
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
                            }
                        }

                        // Unified Primary Action Bar: Copy, Share, Accept, Revert, Save
                        if (!state.isStreaming) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            copyToClipboard(
                                                context = context,
                                                label = "Optimized Prompt",
                                                text = state.resultText,
                                                isSensitive = isSensitiveCopy
                                            )
                                            onToast(
                                                if (isSensitiveCopy) "Copied privately (clipboard preview hidden)"
                                                else "Copied optimized prompt"
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                        modifier = Modifier.testTag("copy_result_button")
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_copy))
                                    }

                                    OutlinedButton(
                                        onClick = onAcceptResult,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier.testTag("accept_rewrite_button")
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Use")
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = onRevertResult,
                                        modifier = Modifier.testTag("revert_rewrite_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.Undo,
                                            contentDescription = "Revert to original draft",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { sharePlainText(context, state.resultText) },
                                        modifier = Modifier.testTag("share_result_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Share,
                                            contentDescription = stringResource(R.string.action_share),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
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
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            // Collapsible Compare & Score Details inside Result Card
                            if (state.diffSegments.isNotEmpty() || state.score != null) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable {
                                            if (detailsExpanded) {
                                                showResultDetails = false
                                                if (state.diffViewMode != DiffViewMode.FINAL) {
                                                    onSelectDiffViewMode(DiffViewMode.FINAL)
                                                }
                                            } else {
                                                showResultDetails = true
                                            }
                                        }
                                        .padding(vertical = 8.dp)
                                        .testTag("studio_result_details_toggle"),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.CompareArrows,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        val missedCount = state.score?.missed?.size ?: 0
                                        val detailsLabel = if (missedCount > 0) {
                                            "Compare diff & $missedCount quick fix${if (missedCount == 1) "" else "es"}"
                                        } else {
                                            "Compare diff & score breakdown"
                                        }
                                        Text(
                                            text = detailsLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = if (detailsExpanded) "Hide" else "Show",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                AnimatedVisibility(visible = detailsExpanded) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (state.diffSegments.isNotEmpty()) {
                                            DiffModeSelector(
                                                mode = state.diffViewMode,
                                                onSelectMode = { mode ->
                                                    showResultDetails = true
                                                    onSelectDiffViewMode(mode)
                                                }
                                            )
                                            DiffSummaryStrip(
                                                stats = state.diffStats,
                                                originalScore = state.originalScore?.score,
                                                optimizedScore = state.score?.score,
                                                onExpandFullScreen = { showFullScreenDiff = true }
                                            )
                                        }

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

                                        if (state.score != null && (state.score.hit.isNotEmpty() || state.score.missed.isNotEmpty())) {
                                            ScoreBreakdownCard(
                                                score = state.score,
                                                isBusy = state.isOptimizing,
                                                onApplyTraitFix = onApplyTraitFix
                                            )
                                        }
                                    }
                                }
                            }
                        }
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

    if (showFullScreenDiff && state.resultText.isNotEmpty()) {
        val originalSource = state.originalDraftBeforeResult.ifBlank { state.draft }
        val isSensitiveCopy = state.detectedSecrets.isNotEmpty() ||
            state.lastMaskedPii ||
            state.attachedMemoryIds.isNotEmpty()
        FullScreenDiffDialog(
            originalText = originalSource,
            optimizedText = state.resultText,
            subtitle = "${state.resolvedFrameworkName} · ${state.usedEngineLabel}",
            initialMode = if (state.diffViewMode == DiffViewMode.FINAL) DiffViewMode.SIDE_BY_SIDE else state.diffViewMode,
            originalScore = state.originalScore?.score,
            optimizedScore = state.score?.score,
            onCopyOriginal = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                copyToClipboard(context, "Original Prompt", originalSource, isSensitive = isSensitiveCopy)
                onToast("Copied original draft")
            },
            onCopyOptimized = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                copyToClipboard(context, "Optimized Prompt", state.resultText, isSensitive = isSensitiveCopy)
                onToast(
                    if (isSensitiveCopy) "Copied privately (clipboard preview hidden)"
                    else "Copied optimized prompt"
                )
            },
            onAccept = onAcceptResult,
            onRevert = onRevertResult,
            onDismiss = { showFullScreenDiff = false }
        )
    }

    if (state.clarifyingQuestions.isNotEmpty()) {
        ClarifyingQuestionsDialog(
            questions = state.clarifyingQuestions,
            onSelectOption = onSelectClarifyOption,
            onCustomAnswerChange = onClarifyCustomAnswerChange,
            onApplyAndOptimize = onApplyClarifyAndOptimize,
            onDismiss = onDismissClarify
        )
    }
}
