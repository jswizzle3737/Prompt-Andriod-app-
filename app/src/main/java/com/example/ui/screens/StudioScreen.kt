package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.foundation.text.selection.SelectionContainer
import com.example.R
import com.example.domain.DiffViewMode
import com.example.domain.PromptEngine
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
import com.example.ui.components.SectionLabelRow
import com.example.ui.components.SideBySideDiffPanel
import com.example.ui.components.VoiceDictationButton
import com.example.ui.components.copyToClipboard
import com.example.ui.components.sharePlainText
import com.example.ui.theme.LocalExtendedColors
import com.example.viewmodel.StudioUiState

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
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
    onUseVariant: (com.example.domain.PromptVariantOption) -> Unit,
    onDismissVariants: () -> Unit,
    onApplyTraitFix: (TraitResult) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val ext = LocalExtendedColors.current
    val activeEngine = EngineType.fromId(settings.engineId)

    var showSaveDialog by remember { mutableStateOf(false) }
    var showControlsSheet by remember { mutableStateOf(false) }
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
            // Smart Share Routing Banner (One-tap switch between Optimizer Studio & Email Replies)
            AnimatedVisibility(visible = smartShareBanner != null) {
                smartShareBanner?.let { banner ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = ext.accentSoft,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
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

            // Explicit Pre-Flight PII Warning whenever redaction is toggled OFF on a live provider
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
                            text = "PII & credential redaction is OFF. Raw prompts and attached memory excerpts will be sent to ${activeEngine.label}.",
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

            // Dead-Clean Simple Mode Draft Input Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    SectionLabelRow(
                        title = "Prompt Draft",
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$draftWords words · ~$draftTokens tok",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                VoiceDictationButton(
                                    onTextResult = onAppendVoiceText,
                                    onUnavailable = { onToast(context.getString(R.string.voice_unavailable)) },
                                    testTag = "studio_voice_button"
                                )
                                if (state.draft.isNotEmpty() || state.resultText.isNotEmpty()) {
                                    TextButton(
                                        onClick = onClear,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("studio_clear_button")
                                    ) {
                                        Text(stringResource(R.string.action_clear))
                                    }
                                }
                            }
                        }
                    )
                    Spacer(Modifier.height(6.dp))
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

                    // One-Tap Quick Actions Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PromptEngine.QUICK_ACTIONS.forEach { action ->
                            AssistChip(
                                onClick = { onOptimize(action.id) },
                                enabled = !state.isOptimizing,
                                label = { Text(action.label) },
                                modifier = Modifier.testTag("quick_action_${action.id}")
                            )
                        }
                    }
                }
            }

            // Progressive Disclosure: Single Summary Pill Row -> Opens M3 ModalBottomSheet
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { showControlsSheet = true }
                    .testTag("studio_controls_summary_pill"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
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
                            contentDescription = "Open advanced prompt controls",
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
                        Text(
                            text = summaryParts.joinToString(" · "),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Tune",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Primary Optimize CTA + Visible Cancel Button during live SSE streaming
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

            // Coaching Actions Row: Clarify First + 3 Competing Variants
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onRequestClarify,
                    enabled = !state.isOptimizing && !state.isLoadingClarify && state.draft.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("studio_clarify_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    if (state.isLoadingClarify) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.HelpOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (state.showClarifyHint) "Clarify First" else stringResource(R.string.action_clarify),
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onGenerateVariants,
                    enabled = !state.isOptimizing && !state.isLoadingVariants && state.draft.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("studio_variants_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    if (state.isLoadingVariants) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.Layers, contentDescription = null, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_variants), maxLines = 1)
                }
            }

            // 3 Competing Prompt Variants Picker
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

            // Resilient Error Banner with One-Tap Instant Offline Fallback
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

            // Optimized Result Card with Mobile-First Inline Diff & Accept / Revert
            if (state.resultText.isNotEmpty()) {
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
                                ScoreBadge(sc, modifier = Modifier.testTag("result_score_badge"))
                            }
                        }

                        // 3-Way Segmented Toggle: Final | Inline | Split
                        if (!state.isStreaming && state.diffSegments.isNotEmpty()) {
                            DiffModeSelector(
                                mode = state.diffViewMode,
                                onSelectMode = onSelectDiffViewMode
                            )

                            DiffSummaryStrip(
                                stats = state.diffStats,
                                originalScore = state.originalScore?.score,
                                optimizedScore = state.score?.score,
                                onExpandFullScreen = { showFullScreenDiff = true }
                            )
                        }

                        // Versions strip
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

                        // Final text, Inline Diff, or Side-by-Side Split Diff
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

                        // Explanation Chips
                        if (state.chips.isNotEmpty() && !state.isStreaming) {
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

                        // Evaluation summary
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

                        // Interactive Score Breakdown & One-Tap Trait Fixes
                        if (!state.isStreaming && state.score != null && (state.score.hit.isNotEmpty() || state.score.missed.isNotEmpty())) {
                            ScoreBreakdownCard(
                                score = state.score,
                                isBusy = state.isOptimizing,
                                onApplyTraitFix = onApplyTraitFix
                            )
                        }

                        // One-Tap Accept & Revert Bar
                        if (!state.isStreaming) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onAcceptResult,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("accept_rewrite_button")
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Accept")
                                }
                                OutlinedButton(
                                    onClick = onRevertResult,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("revert_rewrite_button")
                                ) {
                                    Icon(Icons.Outlined.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Revert")
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Copy / Share / Save Bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                    onClick = { sharePlainText(context, state.resultText) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.testTag("share_result_button")
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_share))
                                }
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
            } else {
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

    // Progressive Disclosure ModalBottomSheet for all Advanced Controls
    if (showControlsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showControlsSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Optimization Controls", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { showControlsSheet = false }) { Text("Done") }
                }

                // 1. Frameworks
                Text("Framework", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // 2. Intensity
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

                // 3. Task Mode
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

                // 4. Target AI Model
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

                // 5. Instruction Profile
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

                // 6. Multi-Step Workflows
                Text("Multi-Step Workflows", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PromptEngine.DEFAULT_WORKFLOWS.forEach { wf ->
                        OutlinedButton(
                            onClick = {
                                showControlsSheet = false
                                onRunWorkflow(wf.id)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("workflow_${wf.id}")
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("${wf.name} (${wf.steps.size})")
                        }
                    }
                }

                // 7. Project Memory Attachments
                if (attachableMemories.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Memory, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Attach Project Memory (${state.attachedMemoryIds.size}/3)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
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

                Spacer(Modifier.height(16.dp))
            }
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
