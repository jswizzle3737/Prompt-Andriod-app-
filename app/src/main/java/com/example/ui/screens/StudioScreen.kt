package com.example.ui.screens

import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.model.PromptWorkflow
import com.example.model.SmartShareBanner
import com.example.ui.components.ClarifyingQuestionsDialog
import com.example.ui.components.DiffModeSelector
import com.example.ui.components.DiffSummaryStrip
import com.example.ui.components.FullScreenDiffDialog
import com.example.ui.components.InlineDiffPanel
import com.example.ui.components.PromptVariantsCard
import com.example.ui.components.SaveToLibraryDialog
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.style.TextOverflow
import com.example.model.MemoryProject
import com.example.ui.components.ScoreBadge
import com.example.ui.components.ScoreBreakdownCard
import com.example.ui.components.SideBySideDiffPanel
import com.example.ui.components.WorkflowBuilderDialog
import com.example.ui.components.StudioQuickNotesSheet
import com.example.ui.components.VoiceDictationButton
import com.example.ui.components.copyToClipboard
import com.example.ui.components.sharePlainText
import androidx.compose.ui.tooling.preview.Preview
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.PromptOptimizerTheme
import com.example.ui.theme.LocalSpacing
import com.example.viewmodel.StudioUiState

private val QUICK_STARTER_PROMPTS = listOf(
    "Fix code" to "Fix this crash in my Kotlin coroutine flow and explain the root cause with a clean unit test.",
    "Write a spec" to "Draft a concise product spec for a mobile offline sync feature including edge cases and rollout metrics.",
    "Summarize" to "Summarize key trends, anomalies, and three prioritized recommendations from this quarterly report."
)

/** Quick actions shown under the prompt. The rest live in the Options sheet. */
private const val VISIBLE_QUICK_ACTIONS = 4

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    state: StudioUiState,
    settings: AppSettings,
    frameworks: List<PromptFramework>,
    workflows: List<PromptWorkflow>,
    memoryProjects: List<MemoryProject>,
    attachableMemories: List<MemoryEntry>,
    privateMemoryCount: Int,
    smartShareBanner: SmartShareBanner?,
    onDraftChange: (String) -> Unit,
    onRedactSecrets: () -> Unit,
    onClear: () -> Unit,
    onSelectFramework: (String) -> Unit,
    onSelectMode: (String) -> Unit,
    onSelectIntensity: (OptimizationIntensity) -> Unit,
    onSelectTargetProfile: (String) -> Unit,
    onSelectProfile: (String) -> Unit,
    onSelectOutputLanguage: (String) -> Unit,
    onResetOptions: () -> Unit,
    onSelectDiffViewMode: (DiffViewMode) -> Unit,
    onAcceptResult: () -> Unit,
    onRevertResult: () -> Unit,
    onSelectVersion: (Int) -> Unit,
    onToggleMemory: (String) -> Unit,
    onQuickAddAndAttachMemory: (projectId: String?, title: String, text: String, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onOpenMemory: () -> Unit,
    onOptimize: (quickActionId: String?) -> Unit,
    onCancelStream: () -> Unit,
    onOfflineFallback: () -> Unit,
    onRunWorkflow: (String) -> Unit,
    onSaveWorkflow: (PromptWorkflow) -> Unit,
    onDeleteWorkflow: (String) -> Unit,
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
    val spacing = LocalSpacing.current
    val activeEngine = EngineType.fromId(settings.engineId)

    var showSaveDialog by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    var showQuickNotes by remember { mutableStateOf(false) }
    var showMoreActions by remember { mutableStateOf(false) }
    var showWorkflowBuilder by remember { mutableStateOf(false) }
    var editingWorkflow by remember { mutableStateOf<PromptWorkflow?>(null) }
    var showResultDetails by remember { mutableStateOf(false) }
    var showFullScreenDiff by remember { mutableStateOf(false) }
    var clarifyNudgeDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(state.draft.isBlank()) {
        if (state.draft.isBlank()) {
            clarifyNudgeDismissed = false
        }
    }

    val draftWords = remember(state.draft) { ScorerAndDiff.wordCount(state.draft) }

    val customizedControlCount = remember(
        state.selectedFrameworkId, state.selectedModeId, state.selectedIntensity,
        state.selectedTargetProfileId, state.selectedProfileId, state.attachedMemoryIds, state.outputLanguage
    ) {
        listOf(
            state.selectedFrameworkId != "auto",
            state.selectedModeId != "auto",
            state.selectedIntensity != OptimizationIntensity.BALANCED,
            state.selectedTargetProfileId.isNotEmpty(),
            state.selectedProfileId.isNotEmpty(),
            state.outputLanguage != "Auto",
            state.attachedMemoryIds.isNotEmpty()
        ).count { it }
    }
    val optionsSummary = remember(
        state.selectedFrameworkId, state.selectedModeId, state.selectedIntensity, state.selectedTargetProfileId,
        state.selectedProfileId, state.outputLanguage, state.attachedMemoryIds, frameworks
    ) { optionsSummary(state, frameworks) }
    val detailsExpanded = showResultDetails || state.diffViewMode != DiffViewMode.FINAL
    val isSensitiveCopy = state.detectedSecrets.isNotEmpty() || state.lastMaskedPii || state.attachedMemoryIds.isNotEmpty()

    fun copyResult() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        copyToClipboard(context, "Optimized Prompt", state.resultText, isSensitive = isSensitiveCopy)
        onToast(if (isSensitiveCopy) "Copied (preview hidden for privacy)" else "Copied")
    }

    fun pasteFromClipboard() {
        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
        val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        if (text.isBlank()) onToast("Clipboard is empty") else onDraftChange(text)
    }

    fun cycleDiffMode() {
        if (state.resultText.isBlank() || state.isStreaming || state.diffSegments.isEmpty()) return
        val next = when (state.diffViewMode) {
            DiffViewMode.FINAL -> DiffViewMode.INLINE
            DiffViewMode.INLINE -> DiffViewMode.SIDE_BY_SIDE
            DiffViewMode.SIDE_BY_SIDE -> DiffViewMode.FINAL
        }
        showResultDetails = next != DiffViewMode.FINAL
        onSelectDiffViewMode(next)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val mod = event.isCtrlPressed || event.isMetaPressed
                when {
                    event.key == Key.Escape && state.isOptimizing -> {
                        onCancelStream()
                        true
                    }
                    mod && event.key == Key.Enter && state.draft.isNotBlank() && !state.isOptimizing -> {
                        onOptimize(null)
                        true
                    }
                    mod && !event.isShiftPressed && event.key == Key.K && !state.isOptimizing -> {
                        showOptions = !showOptions
                        true
                    }
                    mod && !event.isShiftPressed && event.key == Key.S && (state.resultText.isNotBlank() || state.draft.isNotBlank()) -> {
                        showSaveDialog = true
                        true
                    }
                    mod && event.isShiftPressed && event.key == Key.C && state.resultText.isNotBlank() && !state.isStreaming -> {
                        copyResult()
                        true
                    }
                    mod && event.isShiftPressed && event.key == Key.D && state.resultText.isNotBlank() && !state.isStreaming -> {
                        cycleDiffMode()
                        true
                    }
                    mod && event.isShiftPressed && event.key == Key.F && state.resultText.isNotBlank() && !state.isStreaming -> {
                        showFullScreenDiff = true
                        true
                    }
                    mod && event.isShiftPressed && event.key == Key.V && state.draft.isNotBlank() && !state.isOptimizing -> {
                        onGenerateVariants()
                        true
                    }
                    mod && event.isShiftPressed && event.key == Key.Q && state.draft.isNotBlank() && !state.isOptimizing -> {
                        onRequestClarify()
                        true
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        val isExpandedLayout = maxWidth >= 840.dp

        val inputPaneContent: @Composable ColumnScope.() -> Unit = {
            // One notice at a time, most important first.
            when {
                state.detectedSecrets.isNotEmpty() -> NoticeBanner(
                    icon = Icons.Outlined.Shield,
                    tint = ext.danger,
                    background = ext.dangerSoft,
                    text = "Looks like a password or key: ${state.detectedSecrets.joinToString(", ")}. Hide it before sending.",
                    actionLabel = "Hide it",
                    onAction = onRedactSecrets,
                    actionTag = "redact_secrets_button"
                )
                smartShareBanner != null && settings.emailEnabled -> NoticeBanner(
                    icon = Icons.Outlined.Email,
                    tint = ext.accentFg,
                    background = ext.accentSoft,
                    text = "Shared text added. Want to reply to it as an email?",
                    actionLabel = "Open Email",
                    onAction = onSwitchShareToEmail,
                    actionTag = "smart_share_to_email_button",
                    onDismiss = onDismissShareBanner
                )
                activeEngine != EngineType.OFFLINE && !settings.maskPiiBeforeSending -> NoticeBanner(
                    icon = Icons.Outlined.WarningAmber,
                    tint = ext.warning,
                    background = ext.warningSoft,
                    text = "Privacy filter is off. Emails, phone numbers and keys are sent to ${activeEngine.label} as typed."
                )
            }

            // 1. Prompt input
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(spacing.card),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Your prompt",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        VoiceDictationButton(
                            onTextResult = onAppendVoiceText,
                            onUnavailable = { onToast(voiceUnavailable) },
                            testTag = "studio_voice_button"
                        )
                        if (state.draft.isEmpty() && state.resultText.isEmpty()) {
                            TextButton(onClick = ::pasteFromClipboard, modifier = Modifier.testTag("studio_paste_button")) {
                                Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_paste))
                            }
                        } else {
                            TextButton(onClick = onClear, modifier = Modifier.testTag("studio_clear_button")) {
                                Icon(Icons.Outlined.Clear, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_clear))
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.draft,
                        onValueChange = onDraftChange,
                        placeholder = { Text(stringResource(R.string.studio_draft_placeholder)) },
                        textStyle = MaterialTheme.typography.bodyLarge,
                        minLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_draft_input")
                    )

                    if (state.draft.isBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Try:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            QUICK_STARTER_PROMPTS.forEach { (label, prompt) ->
                                AssistChip(onClick = { onDraftChange(prompt) }, label = { Text(label) })
                            }
                        }
                    } else {
                        Text(
                            text = "$draftWords ${if (draftWords == 1) "word" else "words"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }

            // 2. Options + Optimize
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showOptions = true },
                    enabled = !state.isOptimizing,
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("studio_controls_summary_pill"),
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    BadgedBox(badge = { if (customizedControlCount > 0) Badge { Text("$customizedControlCount") } }) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("Options")
                }

                if (state.isOptimizing) {
                    OutlinedButton(
                        onClick = onCancelStream,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("cancel_stream_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Stop")
                    }
                } else {
                    Button(
                        onClick = { onOptimize(null) },
                        enabled = state.draft.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("optimize_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Optimize",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // 2b. Compact Studio toolkit: Clarify, 3 versions, Notes
            StudioToolkitRow(
                hasDraft = state.draft.isNotBlank(),
                isOptimizing = state.isOptimizing,
                isLoadingClarify = state.isLoadingClarify,
                isLoadingVariants = state.isLoadingVariants,
                highlightClarify = state.showClarifyHint && state.resultText.isEmpty(),
                attachedNotesCount = state.attachedMemoryIds.size,
                onRequestClarify = onRequestClarify,
                onGenerateVariants = onGenerateVariants,
                onOpenQuickNotes = { showQuickNotes = true }
            )

            // 2c. Contextual Clarify nudge when the draft is short or underspecified
            AnimatedVisibility(
                visible = state.showClarifyHint &&
                    !clarifyNudgeDismissed &&
                    !state.isOptimizing &&
                    !state.isLoadingClarify &&
                    state.resultText.isEmpty() &&
                    state.clarifyingQuestions.isEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                NoticeBanner(
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    tint = ext.accentFg,
                    background = ext.accentSoft,
                    text = stringResource(R.string.studio_clarify_nudge_text),
                    actionLabel = stringResource(R.string.action_clarify),
                    onAction = onRequestClarify,
                    actionTag = "clarify_nudge_action",
                    onDismiss = { clarifyNudgeDismissed = true }
                )
            }

            if (optionsSummary.isNotEmpty()) {
                Text(
                    text = optionsSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { showOptions = true }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("studio_options_summary")
                )
            }

            // 3. A few one-tap actions, only once there's something to act on
            AnimatedVisibility(
                visible = state.draft.isNotBlank() && !state.isOptimizing,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PromptEngine.QUICK_ACTIONS.take(VISIBLE_QUICK_ACTIONS).forEach { action ->
                        AssistChip(
                            onClick = { onOptimize(action.id) },
                            label = { Text(action.label) },
                            modifier = Modifier.testTag("quick_action_${action.id}")
                        )
                    }
                    AssistChip(
                        onClick = { showMoreActions = true },
                        label = { Text("More") },
                        leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("quick_action_more")
                    )
                }
            }
        }

        val outputPaneContent: @Composable ColumnScope.() -> Unit = {
            AnimatedVisibility(visible = state.variants.isNotEmpty()) {
                PromptVariantsCard(
                    variants = state.variants,
                    onUseVariant = onUseVariant,
                    onCopyVariant = { variant ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        copyToClipboard(
                            context = context,
                            label = "Prompt Variant (${variant.styleLabel})",
                            text = variant.text,
                            isSensitive = state.detectedSecrets.isNotEmpty() || state.attachedMemoryIds.isNotEmpty()
                        )
                        onToast("Copied ${variant.styleLabel} version")
                    },
                    onDismiss = onDismissVariants
                )
            }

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
                        Text(text = err, color = ext.danger, style = MaterialTheme.typography.bodyMedium)
                        if (state.canFallbackOffline) {
                            OutlinedButton(
                                onClick = onOfflineFallback,
                                modifier = Modifier.testTag("studio_offline_fallback_button")
                            ) {
                                Icon(Icons.Outlined.OfflineBolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Try offline instead")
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
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // 4. Result
            AnimatedVisibility(
                visible = state.resultText.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.card),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.isStreaming) "Writing…" else "Optimized prompt",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (state.resolvedFrameworkName.isNotBlank()) {
                                    Text(
                                        text = "${state.resolvedFrameworkName} structure, ${state.usedEngineLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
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

                        if (isExpandedLayout && !state.isStreaming && state.diffSegments.isNotEmpty()) {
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

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = ext.sunken,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            when {
                                !state.isStreaming && state.diffViewMode == DiffViewMode.INLINE && state.diffSegments.isNotEmpty() ->
                                    InlineDiffPanel(segments = state.diffSegments, modifier = Modifier.padding(12.dp))
                                !state.isStreaming && state.diffViewMode == DiffViewMode.SIDE_BY_SIDE && state.sideBySideRows.isNotEmpty() -> {
                                    val origText = state.originalDraftBeforeResult.ifBlank { state.draft }
                                    SideBySideDiffPanel(
                                        rows = state.sideBySideRows,
                                        originalWordCount = state.evaluation?.wordsBefore ?: ScorerAndDiff.wordCount(origText),
                                        optimizedWordCount = state.evaluation?.wordsAfter ?: ScorerAndDiff.wordCount(state.resultText)
                                    )
                                }
                                else -> SelectionContainer {
                                    Text(
                                        text = state.resultText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp)
                                            .testTag("optimized_result_text")
                                    )
                                }
                            }
                        }

                        if (!state.isStreaming) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = ::copyResult,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("copy_result_button"),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_copy))
                                }
                                OutlinedButton(
                                    onClick = onAcceptResult,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("accept_rewrite_button"),
                                    shape = MaterialTheme.shapes.medium
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Keep editing")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                ResultAction(Icons.Outlined.BookmarkBorder, "Save", "save_to_library_button") { showSaveDialog = true }
                                ResultAction(Icons.Outlined.Share, stringResource(R.string.action_share), "share_result_button") {
                                    sharePlainText(context, state.resultText)
                                }
                                ResultAction(Icons.AutoMirrored.Outlined.Undo, "Original", "revert_rewrite_button", onClick = onRevertResult)
                                ResultAction(Icons.Outlined.Add, stringResource(R.string.action_new_prompt), "new_prompt_button", onClick = onClear)
                            }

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
                                                if (state.diffViewMode != DiffViewMode.FINAL) onSelectDiffViewMode(DiffViewMode.FINAL)
                                            } else {
                                                showResultDetails = true
                                            }
                                        }
                                        .testTag("studio_result_details_toggle"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.CompareArrows,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "What changed",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (detailsExpanded) "Hide" else "Show",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                AnimatedVisibility(visible = detailsExpanded) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (!isExpandedLayout && state.diffSegments.isNotEmpty()) {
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
                                                    Surface(shape = RoundedCornerShape(999.dp), color = ext.accentSoft) {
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
                                            val deltaStr = ev.deltaPercent?.let { pct -> if (pct >= 0) " (+$pct%)" else " ($pct%)" }.orEmpty()
                                            Text(
                                                text = "${ev.wordsBefore} → ${ev.wordsAfter} words$deltaStr · ${ev.intent.summary}",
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

            if (isExpandedLayout && state.resultText.isEmpty() && state.variants.isEmpty() && state.errorMessage == null) {
                PowerUserWorkspaceCard()
            }
        }

        if (isExpandedLayout) {
            Row(
                modifier = Modifier
                    .widthIn(max = 1360.dp)
                    .fillMaxSize()
                    .padding(horizontal = spacing.screen, vertical = spacing.gap)
                    .testTag("studio_two_pane_layout"),
                horizontalArrangement = Arrangement.spacedBy(spacing.gap)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(spacing.gap)
                ) {
                    inputPaneContent()
                    Spacer(Modifier.height(spacing.gap))
                }
                Column(
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(spacing.gap)
                ) {
                    outputPaneContent()
                    Spacer(Modifier.height(spacing.gap))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.screen, vertical = spacing.gap),
                verticalArrangement = Arrangement.spacedBy(spacing.gap)
            ) {
                inputPaneContent()
                outputPaneContent()
                Spacer(Modifier.height(spacing.gap))
            }
        }
    }

    if (showOptions) {
        OptimizeOptionsSheet(
            state = state,
            frameworks = frameworks,
            attachableMemories = attachableMemories,
            customizedCount = customizedControlCount,
            onSelectFramework = onSelectFramework,
            onSelectMode = onSelectMode,
            onSelectIntensity = onSelectIntensity,
            onSelectTargetProfile = onSelectTargetProfile,
            onSelectProfile = onSelectProfile,
            onSelectOutputLanguage = onSelectOutputLanguage,
            onToggleMemory = onToggleMemory,
            onManageNotes = {
                showOptions = false
                showQuickNotes = true
            },
            onReset = onResetOptions,
            onDismiss = { showOptions = false }
        )
    }

    if (showQuickNotes) {
        StudioQuickNotesSheet(
            projects = memoryProjects,
            attachableMemories = attachableMemories,
            privateMemoryCount = privateMemoryCount,
            attachedMemoryIds = state.attachedMemoryIds,
            onToggleMemory = onToggleMemory,
            onQuickAddAndAttach = onQuickAddAndAttachMemory,
            onOpenFullMemory = onOpenMemory,
            onDismiss = { showQuickNotes = false }
        )
    }

    if (showMoreActions) {
        MoreActionsSheet(
            state = state,
            workflows = workflows,
            onRun = { action ->
                showMoreActions = false
                action()
            },
            onOptimize = onOptimize,
            onRunWorkflow = onRunWorkflow,
            onCreateWorkflow = {
                showMoreActions = false
                editingWorkflow = null
                showWorkflowBuilder = true
            },
            onEditWorkflow = { wf ->
                showMoreActions = false
                editingWorkflow = wf
                showWorkflowBuilder = true
            },
            onDismiss = { showMoreActions = false }
        )
    }

    if (showWorkflowBuilder) {
        WorkflowBuilderDialog(
            initialWorkflow = editingWorkflow,
            onSave = onSaveWorkflow,
            onDelete = if (editingWorkflow != null && editingWorkflow?.isDefault == false) onDeleteWorkflow else null,
            onDismiss = {
                showWorkflowBuilder = false
                editingWorkflow = null
            }
        )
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
                onToast("Copied original")
            },
            onCopyOptimized = ::copyResult,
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

@Composable
private fun NoticeBanner(
    icon: ImageVector,
    tint: Color,
    background: Color,
    text: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    actionTag: String = "",
    onDismiss: (() -> Unit)? = null
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = background,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 6.dp)
            )
            if (actionLabel != null) {
                TextButton(onClick = onAction, modifier = Modifier.testTag(actionTag)) {
                    Text(actionLabel, color = tint, fontWeight = FontWeight.SemiBold)
                }
            }
            if (onDismiss != null) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Outlined.Clear,
                        contentDescription = stringResource(R.string.cd_dismiss_nudge),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioToolkitRow(
    hasDraft: Boolean,
    isOptimizing: Boolean,
    isLoadingClarify: Boolean,
    isLoadingVariants: Boolean,
    highlightClarify: Boolean,
    attachedNotesCount: Int,
    onRequestClarify: () -> Unit,
    onGenerateVariants: () -> Unit,
    onOpenQuickNotes: () -> Unit
) {
    val notesLabel = if (attachedNotesCount > 0) {
        stringResource(R.string.studio_toolkit_notes_count, attachedNotesCount)
    } else {
        stringResource(R.string.studio_toolkit_notes)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioToolkitAction(
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            label = stringResource(R.string.action_clarify),
            highlighted = highlightClarify && hasDraft && !isOptimizing,
            loading = isLoadingClarify,
            enabled = hasDraft && !isOptimizing && !isLoadingClarify,
            testTag = "studio_clarify_button",
            onClick = onRequestClarify,
            modifier = Modifier.weight(1f)
        )
        StudioToolkitAction(
            icon = Icons.Outlined.Layers,
            label = stringResource(R.string.action_variants),
            highlighted = false,
            loading = isLoadingVariants,
            enabled = hasDraft && !isOptimizing && !isLoadingVariants,
            testTag = "studio_variants_button",
            onClick = onGenerateVariants,
            modifier = Modifier.weight(1f)
        )
        StudioToolkitAction(
            icon = Icons.Outlined.Memory,
            label = notesLabel,
            highlighted = attachedNotesCount > 0,
            loading = false,
            enabled = !isOptimizing,
            testTag = "studio_notes_button",
            onClick = onOpenQuickNotes,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StudioToolkitAction(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    loading: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    val containerColor = when {
        highlighted -> ext.accentSoft
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        highlighted -> ext.accentFg
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        highlighted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = contentColor
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ResultAction(icon: ImageVector, label: String, tag: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        modifier = Modifier.testTag(tag)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

private val OUTPUT_LANGUAGES = listOf(
    "Auto", "English", "French", "Spanish", "Portuguese", "German", "Italian", "Chinese", "Japanese", "Korean", "Hindi", "Arabic"
)

/** One readable line describing only what's been changed from the defaults. */
private fun optionsSummary(state: StudioUiState, frameworks: List<PromptFramework>): String {
    val parts = buildList {
        PromptEngine.MODES.find { it.id == state.selectedModeId && it.id != "auto" }?.let { add(it.name) }
        PromptEngine.TARGET_PROFILES.find { it.id == state.selectedTargetProfileId }?.let { add("for ${it.name}") }
        if (state.selectedIntensity != OptimizationIntensity.BALANCED) add("${state.selectedIntensity.label.lowercase()} changes")
        frameworks.find { it.id == state.selectedFrameworkId }?.let { add("${it.name} structure") }
        PromptEngine.DEFAULT_PROFILES.find { it.id == state.selectedProfileId }?.let { add("${it.name.lowercase()} style") }
        if (state.outputLanguage != "Auto") add("in ${state.outputLanguage}")
        val notes = state.attachedMemoryIds.size
        if (notes > 0) add("$notes ${if (notes == 1) "note" else "notes"} added")
    }
    return parts.joinToString(", ").replaceFirstChar { it.uppercase() }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun OptimizeOptionsSheet(
    state: StudioUiState,
    frameworks: List<PromptFramework>,
    attachableMemories: List<MemoryEntry>,
    customizedCount: Int,
    onSelectFramework: (String) -> Unit,
    onSelectMode: (String) -> Unit,
    onSelectIntensity: (OptimizationIntensity) -> Unit,
    onSelectTargetProfile: (String) -> Unit,
    onSelectProfile: (String) -> Unit,
    onSelectOutputLanguage: (String) -> Unit,
    onToggleMemory: (String) -> Unit,
    onManageNotes: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedMode = PromptEngine.MODES.find { it.id == state.selectedModeId }
    val selectedFramework = frameworks.find { it.id == state.selectedFrameworkId }
    val selectedProfile = PromptEngine.DEFAULT_PROFILES.find { it.id == state.selectedProfileId }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Options", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Your choices are kept for next time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onReset,
                    enabled = customizedCount > 0,
                    modifier = Modifier.testTag("studio_reset_controls_button")
                ) { Text("Reset") }
            }

            OptionGroup("What it's for", helper = selectedMode?.description) {
                ChipFlow {
                    PromptEngine.MODES.forEach { mode ->
                        FilterChip(
                            selected = state.selectedModeId == mode.id,
                            onClick = { onSelectMode(mode.id) },
                            label = { Text(mode.name) },
                            modifier = Modifier.testTag("mode_chip_${mode.id}")
                        )
                    }
                }
            }

            OptionGroup(
                "Which AI will read it",
                helper = if (state.selectedTargetProfileId.isEmpty()) "Works well with any assistant." else "Shaped to how this assistant reads prompts."
            ) {
                ChipFlow {
                    FilterChip(
                        selected = state.selectedTargetProfileId.isEmpty(),
                        onClick = { onSelectTargetProfile("") },
                        label = { Text("Any") }
                    )
                    PromptEngine.TARGET_PROFILES.forEach { target ->
                        FilterChip(
                            selected = state.selectedTargetProfileId == target.id,
                            onClick = { onSelectTargetProfile(target.id) },
                            label = { Text(target.name) },
                            modifier = Modifier.testTag("target_chip_${target.id}")
                        )
                    }
                }
            }

            OptionGroup("How much to change", helper = state.selectedIntensity.description) {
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
            }

            OptionGroup(
                "Structure",
                helper = selectedFramework?.tagline ?: "Picks the best layout for what you wrote."
            ) {
                ChipFlow {
                    FilterChip(
                        selected = state.selectedFrameworkId == "auto",
                        onClick = { onSelectFramework("auto") },
                        label = { Text("Auto") },
                        modifier = Modifier.testTag("framework_chip_auto")
                    )
                    frameworks.forEach { fw ->
                        FilterChip(
                            selected = state.selectedFrameworkId == fw.id,
                            onClick = { onSelectFramework(fw.id) },
                            label = { Text(fw.name) },
                            modifier = Modifier.testTag("framework_chip_${fw.id}")
                        )
                    }
                }
            }

            OptionGroup(
                "Style",
                helper = if (selectedProfile == null) "No extra style rules." else "Adds ${selectedProfile.name.lowercase()} wording and checks."
            ) {
                ChipFlow {
                    FilterChip(
                        selected = state.selectedProfileId.isEmpty(),
                        onClick = { onSelectProfile("") },
                        label = { Text("None") }
                    )
                    PromptEngine.DEFAULT_PROFILES.forEach { profile ->
                        FilterChip(
                            selected = state.selectedProfileId == profile.id,
                            onClick = { onSelectProfile(profile.id) },
                            label = { Text(profile.name) },
                            modifier = Modifier.testTag("style_chip_${profile.id}")
                        )
                    }
                }
            }

            OptionGroup(
                "Language of the answer",
                helper = if (state.outputLanguage == "Auto") "Same language as your prompt." else "The AI is asked to answer in ${state.outputLanguage}."
            ) {
                ChipFlow {
                    OUTPUT_LANGUAGES.forEach { lang ->
                        FilterChip(
                            selected = state.outputLanguage == lang,
                            onClick = { onSelectOutputLanguage(lang) },
                            label = { Text(lang) },
                            modifier = Modifier.testTag("language_chip_${lang.lowercase()}")
                        )
                    }
                }
            }

            OptionGroup(
                "Background notes",
                helper = if (attachableMemories.isEmpty()) "Save reusable context like your role or project details."
                else "Up to 3 notes are sent along as background. ${state.attachedMemoryIds.size} of 3 added."
            ) {
                if (attachableMemories.isNotEmpty()) {
                    ChipFlow {
                        attachableMemories.take(12).forEach { mem ->
                            FilterChip(
                                selected = mem.id in state.attachedMemoryIds,
                                onClick = { onToggleMemory(mem.id) },
                                enabled = mem.id in state.attachedMemoryIds || state.attachedMemoryIds.size < 3,
                                label = { Text(mem.title.take(28)) }
                            )
                        }
                    }
                }
                TextButton(
                    onClick = onManageNotes,
                    modifier = Modifier.testTag("studio_options_manage_notes_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (attachableMemories.isEmpty()) "Add a background note" else "Add or manage notes")
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("studio_options_done"),
                shape = MaterialTheme.shapes.medium
            ) { Text("Done") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MoreActionsSheet(
    state: StudioUiState,
    workflows: List<PromptWorkflow>,
    onRun: (() -> Unit) -> Unit,
    onOptimize: (String?) -> Unit,
    onRunWorkflow: (String) -> Unit,
    onCreateWorkflow: () -> Unit,
    onEditWorkflow: (PromptWorkflow) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ext = LocalExtendedColors.current
    val enabled = state.draft.isNotBlank() && !state.isOptimizing

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text("More ways to optimize", style = MaterialTheme.typography.titleLarge)

            OptionGroup("Rewrite as") {
                ChipFlow {
                    PromptEngine.QUICK_ACTIONS.drop(VISIBLE_QUICK_ACTIONS).forEach { action ->
                        AssistChip(
                            onClick = { onRun { onOptimize(action.id) } },
                            enabled = enabled,
                            label = { Text(action.label) },
                            modifier = Modifier.testTag("quick_action_${action.id}")
                        )
                    }
                }
            }

            OptionGroup(
                "Multi-step workflows",
                helper = "Each step feeds its output into the next. Works offline or with your active AI engine."
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    workflows.forEach { wf ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = ext.sunken,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = wf.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = wf.steps.joinToString(" → ") { PromptEngine.quickActionLabel(it) },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!wf.isDefault) {
                                    IconButton(
                                        onClick = { onEditWorkflow(wf) },
                                        modifier = Modifier.testTag("edit_workflow_${wf.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "Edit ${wf.name}",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                AssistChip(
                                    onClick = { onRun { onRunWorkflow(wf.id) } },
                                    enabled = enabled,
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("Run") },
                                    modifier = Modifier.testTag("workflow_${wf.id}")
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onCreateWorkflow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_new_workflow_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create custom workflow")
                    }
                }
            }

            if (!enabled) {
                Text(
                    text = "Type a prompt first to run a rewrite or workflow.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OptionGroup(title: String, helper: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        content()
        if (!helper.isNullOrBlank()) {
            Text(helper, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) { content() }
}


@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "StudioScreen Light")
@Composable
private fun StudioScreenLightPreview() {
    val previewSettings = AppSettings(colorMode = "light")
    val previewProject = MemoryProject(id = "proj-1", name = "Android App")
    val previewMemories = listOf(
        MemoryEntry(
            id = "mem-1",
            projectId = previewProject.id,
            title = "Tech Stack",
            text = "Kotlin, Jetpack Compose, Room, DataStore, Material 3.",
            type = "Preference",
            isPrivate = false
        )
    )
    PromptOptimizerTheme(settings = previewSettings) {
        StudioScreen(
            state = StudioUiState(
                draft = "Write a concise onboarding checklist for a new Android developer joining our team.",
                attachedMemoryIds = setOf("mem-1")
            ),
            settings = previewSettings,
            frameworks = PromptEngine.DEFAULT_FRAMEWORKS,
            workflows = PromptEngine.DEFAULT_WORKFLOWS,
            attachableMemories = previewMemories,
            memoryProjects = listOf(previewProject),
            privateMemoryCount = 1,
            smartShareBanner = null,
            onDraftChange = {},
            onRedactSecrets = {},
            onClear = {},
            onSelectFramework = {},
            onSelectMode = {},
            onSelectIntensity = {},
            onSelectTargetProfile = {},
            onSelectProfile = {},
            onSelectOutputLanguage = {},
            onResetOptions = {},
            onSelectDiffViewMode = {},
            onAcceptResult = {},
            onRevertResult = {},
            onSelectVersion = {},
            onToggleMemory = {},
            onOptimize = {},
            onCancelStream = {},
            onOfflineFallback = {},
            onRunWorkflow = {},
            onSaveWorkflow = {},
            onDeleteWorkflow = {},
            onSaveToLibrary = { _, _ -> },
            onSwitchShareToEmail = {},
            onDismissShareBanner = {},
            onAppendVoiceText = {},
            onRequestClarify = {},
            onSelectClarifyOption = { _, _ -> },
            onClarifyCustomAnswerChange = { _, _ -> },
            onApplyClarifyAndOptimize = {},
            onDismissClarify = {},
            onGenerateVariants = {},
            onUseVariant = {},
            onDismissVariants = {},
            onApplyTraitFix = {},
            onQuickAddAndAttachMemory = { _, _, _, _, _ -> },
            onOpenMemory = {},
            onToast = {}
        )
    }
}

@Composable
private fun PowerUserWorkspaceCard() {
    val ext = LocalExtendedColors.current
    val spacing = LocalSpacing.current
    val shortcuts = listOf(
        "Ctrl + Enter" to "Optimize current draft",
        "Ctrl + Shift + D" to "Cycle Final / Inline / Split diff",
        "Ctrl + Shift + F" to "Expand full-screen diff",
        "Ctrl + Shift + V" to "Generate 3 competing versions",
        "Ctrl + Shift + Q" to "Ask clarifying questions",
        "Ctrl + Shift + C" to "Copy optimized result",
        "Ctrl + S" to "Save prompt to Library",
        "Ctrl + K" to "Open framework & model options",
        "Ctrl + 1–4" to "Switch workspace tabs"
    )
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_shortcuts_card")
    ) {
        Column(
            modifier = Modifier.padding(spacing.card),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.CompareArrows,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Split Diff & Power Shortcuts",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                text = "Optimize a draft on the left to inspect live word-level and side-by-side diffs, quality traits, and competing versions right here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            shortcuts.forEach { (keys, desc) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ext.sunken,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = keys,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 1024, heightDp = 720, name = "StudioScreen Tablet Two-Pane")
@Composable
private fun StudioScreenTabletPreview() {
    val previewSettings = AppSettings(colorMode = "light")
    val original = "Write a concise onboarding checklist for a new Android developer joining our team."
    val sampleResult = "Role: Staff Android Engineer.\nTask: Create a Day-1 through Week-2 onboarding checklist for a new Android developer.\nFormat: Grouped markdown checklist with verification steps."
    val diffSegs = ScorerAndDiff.computeWordDiff(original, sampleResult)
    val diffStats = ScorerAndDiff.computeDiffStats(diffSegs)
    val sideRows = ScorerAndDiff.computeSideBySideDiff(original, sampleResult)
    PromptOptimizerTheme(settings = previewSettings) {
        StudioScreen(
            state = StudioUiState(
                draft = original,
                resultText = sampleResult,
                originalDraftBeforeResult = original,
                resolvedFrameworkId = "crispe",
                resolvedFrameworkName = "CRISPE",
                usedEngineLabel = "Offline",
                score = ScorerAndDiff.scorePrompt(sampleResult, "crispe"),
                originalScore = ScorerAndDiff.scorePrompt(original, "crispe"),
                diffViewMode = DiffViewMode.SIDE_BY_SIDE,
                diffSegments = diffSegs,
                diffStats = diffStats,
                sideBySideRows = sideRows
            ),
            settings = previewSettings,
            frameworks = PromptEngine.DEFAULT_FRAMEWORKS,
            workflows = PromptEngine.DEFAULT_WORKFLOWS,
            attachableMemories = emptyList(),
            memoryProjects = emptyList(),
            privateMemoryCount = 0,
            smartShareBanner = null,
            onDraftChange = {},
            onRedactSecrets = {},
            onClear = {},
            onSelectFramework = {},
            onSelectMode = {},
            onSelectIntensity = {},
            onSelectTargetProfile = {},
            onSelectProfile = {},
            onSelectOutputLanguage = {},
            onResetOptions = {},
            onSelectDiffViewMode = {},
            onAcceptResult = {},
            onRevertResult = {},
            onSelectVersion = {},
            onToggleMemory = {},
            onOptimize = {},
            onCancelStream = {},
            onOfflineFallback = {},
            onRunWorkflow = {},
            onSaveWorkflow = {},
            onDeleteWorkflow = {},
            onSaveToLibrary = { _, _ -> },
            onSwitchShareToEmail = {},
            onDismissShareBanner = {},
            onAppendVoiceText = {},
            onRequestClarify = {},
            onSelectClarifyOption = { _, _ -> },
            onClarifyCustomAnswerChange = { _, _ -> },
            onApplyClarifyAndOptimize = {},
            onDismissClarify = {},
            onGenerateVariants = {},
            onUseVariant = {},
            onDismissVariants = {},
            onApplyTraitFix = {},
            onQuickAddAndAttachMemory = { _, _, _, _, _ -> },
            onOpenMemory = {},
            onToast = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "StudioScreen Dark Result")
@Composable
private fun StudioScreenDarkPreview() {
    val previewSettings = AppSettings(colorMode = "dark")
    val sampleResult = "Role: Staff Android Engineer.\nTask: Create a Day-1 through Week-2 onboarding checklist for a new Android developer.\nFormat: Grouped markdown checklist with verification steps."
    PromptOptimizerTheme(settings = previewSettings) {
        StudioScreen(
            state = StudioUiState(
                draft = "Write a concise onboarding checklist for a new Android developer joining our team.",
                resultText = sampleResult,
                originalDraftBeforeResult = "Write a concise onboarding checklist for a new Android developer joining our team.",
                resolvedFrameworkId = "crispe",
                resolvedFrameworkName = "CRISPE",
                score = ScorerAndDiff.scorePrompt(sampleResult, "crispe")
            ),
            settings = previewSettings,
            frameworks = PromptEngine.DEFAULT_FRAMEWORKS,
            workflows = PromptEngine.DEFAULT_WORKFLOWS,
            attachableMemories = emptyList(),
            memoryProjects = emptyList(),
            privateMemoryCount = 0,
            smartShareBanner = null,
            onDraftChange = {},
            onRedactSecrets = {},
            onClear = {},
            onSelectFramework = {},
            onSelectMode = {},
            onSelectIntensity = {},
            onSelectTargetProfile = {},
            onSelectProfile = {},
            onSelectOutputLanguage = {},
            onResetOptions = {},
            onSelectDiffViewMode = {},
            onAcceptResult = {},
            onRevertResult = {},
            onSelectVersion = {},
            onToggleMemory = {},
            onOptimize = {},
            onCancelStream = {},
            onOfflineFallback = {},
            onRunWorkflow = {},
            onSaveWorkflow = {},
            onDeleteWorkflow = {},
            onSaveToLibrary = { _, _ -> },
            onSwitchShareToEmail = {},
            onDismissShareBanner = {},
            onAppendVoiceText = {},
            onRequestClarify = {},
            onSelectClarifyOption = { _, _ -> },
            onClarifyCustomAnswerChange = { _, _ -> },
            onApplyClarifyAndOptimize = {},
            onDismissClarify = {},
            onGenerateVariants = {},
            onUseVariant = {},
            onDismissVariants = {},
            onApplyTraitFix = {},
            onQuickAddAndAttachMemory = { _, _, _, _, _ -> },
            onOpenMemory = {},
            onToast = {}
        )
    }
}
