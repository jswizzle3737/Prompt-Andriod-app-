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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.EmailEngine
import com.example.domain.EmailTask
import com.example.model.AppSettings
import com.example.model.EmailStylePreset
import com.example.model.EngineType
import com.example.model.SmartShareBanner
import com.example.ui.components.SectionLabelRow
import com.example.ui.components.VoiceDictationButton
import com.example.ui.components.copyToClipboard
import com.example.ui.components.sharePlainText
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.LocalSpacing
import com.example.ui.theme.PromptOptimizerTheme
import com.example.viewmodel.EmailStudioUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmailScreen(
    state: EmailStudioUiState,
    settings: AppSettings,
    styles: List<EmailStylePreset>,
    smartShareBanner: SmartShareBanner?,
    onSelectStyle: (String) -> Unit,
    onIncomingChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onDraftChange: (String) -> Unit,
    onSaveStyleInstructions: (styleId: String, instructions: String) -> Unit,
    onApplyLearnedTrait: (String) -> Unit,
    onRunTask: (EmailTask) -> Unit,
    onCancelStream: () -> Unit,
    onOfflineFallback: () -> Unit,
    onClear: () -> Unit,
    onSwitchShareToStudio: () -> Unit,
    onDismissShareBanner: () -> Unit,
    onAppendVoiceNotes: (String) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val voiceUnavailable = stringResource(R.string.voice_unavailable)
    val haptic = LocalHapticFeedback.current
    val ext = LocalExtendedColors.current
    val activeEngine = EngineType.fromId(settings.engineId)
    val activeStyle = styles.find { it.id == state.activeStyleId } ?: styles.firstOrNull()
    var showStyleEditor by remember { mutableStateOf(false) }
    var styleDraft by remember(activeStyle?.id) { mutableStateOf(activeStyle?.instructions.orEmpty()) }

    LaunchedEffect(activeStyle?.instructions) {
        styleDraft = activeStyle?.instructions.orEmpty()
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
                .padding(horizontal = LocalSpacing.current.screen, vertical = LocalSpacing.current.gap),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Smart Share Routing Banner (One-tap switch back to Optimizer Studio)
            AnimatedVisibility(visible = smartShareBanner != null) {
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
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = ext.accentFg, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Shared email detected. Prefer to optimize it as a prompt?",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.accentFg,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onSwitchShareToStudio,
                            modifier = Modifier.testTag("smart_share_to_studio_button")
                        ) { Text("Optimize") }
                        IconButton(onClick = onDismissShareBanner) {
                            Icon(Icons.Outlined.Clear, contentDescription = "Dismiss share notice", modifier = Modifier.size(18.dp))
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
                        Icon(Icons.Outlined.WarningAmber, contentDescription = "Privacy filter off", tint = ext.warning, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Privacy filter is off. Email addresses and the thread are sent to ${activeEngine.label} as typed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Style Profile Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    styles.forEach { preset ->
                        FilterChip(
                            selected = preset.id == state.activeStyleId,
                            onClick = { onSelectStyle(preset.id) },
                            label = { Text(preset.name) },
                            modifier = Modifier.testTag("email_style_${preset.id}")
                        )
                    }
                }
                TextButton(onClick = { showStyleEditor = !showStyleEditor }) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Style")
                }
            }

            // Editable Style Rules Card
            AnimatedVisibility(visible = showStyleEditor && activeStyle != null) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${activeStyle?.name} Writing Instructions",
                            style = MaterialTheme.typography.titleSmall
                        )
                        OutlinedTextField(
                            value = styleDraft,
                            onValueChange = { styleDraft = it },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Button(
                                onClick = {
                                    activeStyle?.let { onSaveStyleInstructions(it.id, styleDraft) }
                                    showStyleEditor = false
                                }
                            ) { Text("Save Style") }
                        }
                    }
                }
            }

            // Incoming Email & Reply Notes
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionLabelRow(
                        title = "Incoming Email (Optional for Compose)",
                        trailing = {
                            if (state.incomingEmail.isNotEmpty() || state.notes.isNotEmpty() || state.draftOutput.isNotEmpty()) {
                                TextButton(onClick = onClear) {
                                    Icon(Icons.Outlined.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clear")
                                }
                            }
                        }
                    )
                    OutlinedTextField(
                        value = state.incomingEmail,
                        onValueChange = onIncomingChange,
                        placeholder = { Text("Paste the email thread you received…") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("email_incoming_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Reply Notes or Compose Brief", style = MaterialTheme.typography.titleSmall)
                        VoiceDictationButton(
                            onTextResult = onAppendVoiceNotes,
                            onUnavailable = { onToast(voiceUnavailable) },
                            testTag = "email_voice_dictate_button"
                        )
                    }
                    OutlinedTextField(
                        value = state.notes,
                        onValueChange = onNotesChange,
                        placeholder = { Text("Key points to cover, decisions, dates, or brief for a new email…") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("email_notes_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onRunTask(EmailTask.REPLY) },
                            enabled = !state.isGenerating,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("email_draft_reply_button")
                        ) {
                            if (state.isGenerating) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Outlined.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isStreaming) "Streaming…" else "Draft Reply")
                        }
                        if (state.isGenerating) {
                            OutlinedButton(
                                onClick = onCancelStream,
                                modifier = Modifier.testTag("email_cancel_stream_button")
                            ) {
                                Icon(Icons.Outlined.Cancel, contentDescription = "Cancel email generation", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cancel")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onRunTask(EmailTask.COMPOSE) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Compose New")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            EmailTask.SUMMARY,
                            EmailTask.POLISH,
                            EmailTask.SHORTER,
                            EmailTask.FORMAL,
                            EmailTask.FRIENDLY
                        ).forEach { task ->
                            AssistChip(
                                onClick = { onRunTask(task) },
                                enabled = !state.isGenerating,
                                leadingIcon = {
                                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                                },
                                label = { Text(task.label) }
                            )
                        }
                    }
                }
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
                        Text(err, color = ext.danger, style = MaterialTheme.typography.bodySmall)
                        if (state.canFallbackOffline) {
                            OutlinedButton(
                                onClick = onOfflineFallback,
                                modifier = Modifier.testTag("email_offline_fallback_button")
                            ) {
                                Icon(Icons.Outlined.OfflineBolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Use Instant Offline Draft")
                            }
                        }
                    }
                }
            }

            state.statusNotice?.let { notice ->
                Surface(shape = MaterialTheme.shapes.medium, color = ext.accentSoft) {
                    Text(notice, color = ext.accentFg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                }
            }

            // Generated Draft Editor
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Draft Output (Editable)", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = state.draftOutput,
                        onValueChange = onDraftChange,
                        placeholder = { Text(stringResource(R.string.email_empty_draft)) },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("email_draft_output")
                    )

                    AnimatedVisibility(visible = state.learnedTraits.isNotEmpty()) {
                        Surface(shape = MaterialTheme.shapes.medium, color = ext.accentSoft) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Detected style preferences from your edit:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.accentFg
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    state.learnedTraits.forEach { trait ->
                                        AssistChip(
                                            onClick = { onApplyLearnedTrait(trait) },
                                            leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                            label = { Text(trait) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.advisoryHints.isNotEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = ext.warningSoft,
                            border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Info, contentDescription = null, tint = ext.warning, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pre-send Check", style = MaterialTheme.typography.labelMedium, color = ext.warning)
                                }
                                state.advisoryHints.forEach { hint ->
                                    Text(
                                        text = "• $hint",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                copyToClipboard(
                                    context = context,
                                    label = "Email Draft",
                                    text = state.draftOutput,
                                    isSensitive = state.lastMaskedPii
                                )
                                onToast(
                                    if (state.lastMaskedPii) "Copied privately (clipboard preview hidden)"
                                    else "Copied email draft"
                                )
                            },
                            enabled = state.draftOutput.isNotBlank(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Draft")
                        }
                        OutlinedButton(
                            onClick = { sharePlainText(context, state.draftOutput, "Send email draft") },
                            enabled = state.draftOutput.isNotBlank(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share to Mail")
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "EmailScreen Light")
@Composable
private fun EmailScreenLightPreview() {
    val previewSettings = AppSettings(colorMode = "light", emailEnabled = true)
    PromptOptimizerTheme(settings = previewSettings) {
        EmailScreen(
            state = EmailStudioUiState(
                incomingEmail = "Hi team, can we confirm the beta rollout timeline before Friday?",
                notes = "Confirm rollout starts Monday at 10% and ramps to 100% by Thursday.",
                draftOutput = "Hi all,\n\nYes—our beta rollout begins Monday at 10% and will ramp to 100% by Thursday pending crash-free checks.\n\nBest,"
            ),
            settings = previewSettings,
            styles = EmailEngine.DEFAULT_STYLE_PRESETS,
            smartShareBanner = null,
            onSelectStyle = {},
            onIncomingChange = {},
            onNotesChange = {},
            onDraftChange = {},
            onSaveStyleInstructions = { _, _ -> },
            onApplyLearnedTrait = {},
            onRunTask = {},
            onCancelStream = {},
            onOfflineFallback = {},
            onClear = {},
            onSwitchShareToStudio = {},
            onDismissShareBanner = {},
            onAppendVoiceNotes = {},
            onToast = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "EmailScreen Dark")
@Composable
private fun EmailScreenDarkPreview() {
    val previewSettings = AppSettings(colorMode = "dark", emailEnabled = true)
    PromptOptimizerTheme(settings = previewSettings) {
        EmailScreen(
            state = EmailStudioUiState(
                incomingEmail = "Could you share a brief summary of the accessibility fixes?",
                draftOutput = ""
            ),
            settings = previewSettings,
            styles = EmailEngine.DEFAULT_STYLE_PRESETS,
            smartShareBanner = null,
            onSelectStyle = {},
            onIncomingChange = {},
            onNotesChange = {},
            onDraftChange = {},
            onSaveStyleInstructions = { _, _ -> },
            onApplyLearnedTrait = {},
            onRunTask = {},
            onCancelStream = {},
            onOfflineFallback = {},
            onClear = {},
            onSwitchShareToStudio = {},
            onDismissShareBanner = {},
            onAppendVoiceNotes = {},
            onToast = {}
        )
    }
}
