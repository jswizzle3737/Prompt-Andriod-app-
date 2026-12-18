package com.example

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PromptRepository
import com.example.domain.EmailEngine
import com.example.domain.EmailTask
import com.example.domain.OptimizationRequest
import com.example.domain.PromptEngine
import com.example.domain.SecretsGuard
import com.example.domain.SmartShareDetector
import com.example.model.AppSettings
import com.example.model.EmailStylePreset
import com.example.model.EngineType
import com.example.model.PromptFramework
import com.example.model.ProviderApiKeys
import com.example.network.AiProviderClient
import com.example.network.StreamEvent
import com.example.ui.components.copyToClipboard
import com.example.ui.components.showCopyConfirmation
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.PromptOptimizerTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Translucent in-place text-selection toolbar Activity (`ACTION_PROCESS_TEXT`).
 * Highlight text in Gmail, ChatGPT, Claude, or Gemini -> tap "Optimize / Reply" ->
 * transform and replace in-place or copy in under 2 seconds.
 */
class ProcessTextActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val selectedText = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty().trim()
        val isReadOnly = intent?.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true) ?: true

        if (selectedText.isEmpty()) {
            finish()
            return
        }

        val repository = PromptRepository(applicationContext)
        val providerClient = AiProviderClient()

        setContent {
            var settings by remember { mutableStateOf(AppSettings()) }
            var frameworks by remember { mutableStateOf(PromptEngine.DEFAULT_FRAMEWORKS) }
            var apiKeys by remember { mutableStateOf(ProviderApiKeys()) }
            var emailStyle by remember { mutableStateOf(EmailEngine.DEFAULT_STYLE_PRESETS.first()) }

            LaunchedEffect(Unit) {
                repository.initialize()
                settings = repository.getCurrentSettings()
                frameworks = repository.frameworks.first()
                apiKeys = repository.getApiKeys()
                // Use the user's saved (and style-learned) Professional preset, not the factory default.
                val styles = repository.emailStyles.first()
                emailStyle = styles.firstOrNull { it.id == "professional" } ?: styles.firstOrNull() ?: emailStyle
            }

            PromptOptimizerTheme(settings = settings) {
                ProcessTextSheet(
                    selectedText = selectedText,
                    isReadOnly = isReadOnly,
                    settings = settings,
                    frameworks = frameworks,
                    apiKeys = apiKeys,
                    emailStyle = emailStyle,
                    providerClient = providerClient,
                    onReplaceInPlace = { replacement ->
                        val resultIntent = Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, replacement)
                        setResult(Activity.RESULT_OK, resultIntent)
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }
}

@Composable
private fun ProcessTextSheet(
    selectedText: String,
    isReadOnly: Boolean,
    settings: AppSettings,
    frameworks: List<PromptFramework>,
    apiKeys: ProviderApiKeys,
    emailStyle: EmailStylePreset,
    providerClient: AiProviderClient,
    onReplaceInPlace: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val ext = LocalExtendedColors.current
    val activeEngine = remember(settings.engineId) { EngineType.fromId(settings.engineId) }

    var isEmailMode by remember { mutableStateOf(settings.emailEnabled && SmartShareDetector.looksLikeEmail(selectedText)) }
    var selectedFrameworkId by remember { mutableStateOf("auto") }
    var outputText by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    val hasSensitive = remember(selectedText) { SecretsGuard.detectSecrets(selectedText).isNotEmpty() }

    fun runLocalInstant(actionId: String? = null) {
        activeJob?.cancel()
        errorMsg = null
        outputText = if (isEmailMode) {
            val task = when (actionId) {
                "summary" -> EmailTask.SUMMARY
                "shorter" -> EmailTask.SHORTER
                "formal" -> EmailTask.FORMAL
                "friendly" -> EmailTask.FRIENDLY
                else -> EmailTask.REPLY
            }
            EmailEngine.generateOfflineEmail(
                task = task,
                incomingEmail = selectedText,
                notes = "",
                currentDraft = selectedText,
                stylePreset = emailStyle
            )
        } else {
            PromptEngine.generateOfflineOptimization(
                request = OptimizationRequest(
                    draft = selectedText,
                    frameworkId = selectedFrameworkId,
                    quickActionId = actionId
                ),
                frameworks = frameworks
            ).first
        }
    }

    fun runTransform(actionId: String? = null) {
        val engine = EngineType.fromId(settings.engineId)
        if (engine == EngineType.OFFLINE) {
            runLocalInstant(actionId)
            return
        }
        activeJob?.cancel()
        errorMsg = null
        outputText = ""
        isRunning = true

        val (sysPrompt, userMsg) = if (isEmailMode) {
            val task = when (actionId) {
                "summary" -> EmailTask.SUMMARY
                "shorter" -> EmailTask.SHORTER
                "formal" -> EmailTask.FORMAL
                "friendly" -> EmailTask.FRIENDLY
                else -> EmailTask.REPLY
            }
            val payload = EmailEngine.buildProviderTask(
                task = task,
                incomingEmail = selectedText,
                notes = "",
                currentDraft = selectedText,
                stylePreset = emailStyle
            )
            payload.systemPrompt to payload.userMessage
        } else {
            val built = PromptEngine.buildProviderPrompts(
                request = OptimizationRequest(
                    draft = selectedText,
                    frameworkId = selectedFrameworkId,
                    quickActionId = actionId
                ),
                frameworks = frameworks
            )
            built.first to built.second
        }

        activeJob = scope.launch {
            providerClient.generateStream(
                engine = engine,
                settings = settings.provider,
                apiKeys = apiKeys,
                systemPrompt = sysPrompt,
                userMessage = userMsg,
                maskPii = settings.maskPiiBeforeSending
            ).collect { event ->
                when (event) {
                    is StreamEvent.Chunk -> outputText = event.accumulated
                    is StreamEvent.Completed -> {
                        outputText = event.finalText
                        isRunning = false
                    }
                    is StreamEvent.Error -> {
                        isRunning = false
                        errorMsg = event.message
                    }
                }
            }
        }
    }

    // Auto-run instant offline preview immediately on launch so result is ready in < 1s
    LaunchedEffect(selectedText, frameworks) {
        if (outputText.isEmpty() && !isRunning) {
            runLocalInstant(null)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Optimize / Reply", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ext.accentSoft
                        ) {
                            Text(
                                text = activeEngine.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.accentFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", modifier = Modifier.size(20.dp))
                    }
                }

                if (hasSensitive) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = ext.warningSoft,
                        border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, tint = ext.warning, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Credentials detected — clipboard preview will be hidden.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Mode Switch: Optimize vs Email Reply (Email only when switched on in Settings)
                if (settings.emailEnabled) SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !isEmailMode,
                        onClick = { isEmailMode = false; runLocalInstant(null) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Optimize Prompt") }
                    SegmentedButton(
                        selected = isEmailMode,
                        onClick = { isEmailMode = true; runLocalInstant("reply") },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Email Reply") }
                }

                // Pre-flight warning: text selected in Gmail or a chat app often holds addresses and
                // names. Make it explicit when a live provider would receive it unredacted.
                val liveEngine = EngineType.fromId(settings.engineId)
                if (!settings.maskPiiBeforeSending && liveEngine != EngineType.OFFLINE) {
                    Text(
                        text = "Redaction is off. Live actions send this text to ${liveEngine.label} without masking emails, phone numbers or keys.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Quick Actions strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isEmailMode) {
                        listOf("reply" to "Draft Reply", "summary" to "Summarize", "shorter" to "Shorten", "formal" to "Formal", "friendly" to "Friendly").forEach { (id, label) ->
                            AssistChip(onClick = { runTransform(id) }, label = { Text(label) })
                        }
                    } else {
                        PromptEngine.QUICK_ACTIONS.take(7).forEach { action ->
                            AssistChip(onClick = { runTransform(action.id) }, label = { Text(action.label) })
                        }
                    }
                }

                if (!isEmailMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedFrameworkId == "auto",
                            onClick = { selectedFrameworkId = "auto"; runTransform(null) },
                            label = { Text("⚡ Auto") }
                        )
                        frameworks.take(7).forEach { fw ->
                            FilterChip(
                                selected = selectedFrameworkId == fw.id,
                                onClick = { selectedFrameworkId = fw.id; runTransform(null) },
                                label = { Text("${fw.emoji} ${fw.name}") }
                            )
                        }
                    }
                }

                // Result Preview Box
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ext.sunken,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp, max = 220.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (isRunning && outputText.isEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Streaming response…", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            Text(
                                text = outputText.ifBlank { selectedText },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                errorMsg?.let { err ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.danger,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { runLocalInstant(null) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text("Offline Fallback") }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeEngine != EngineType.OFFLINE && !isRunning) {
                        TextButton(
                            onClick = { runTransform(if (isEmailMode) "reply" else null) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("process_text_live_button")
                        ) {
                            Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Optimize Live")
                        }
                    } else {
                        Spacer(Modifier.width(4.dp))
                    }
                    TextButton(
                        onClick = {
                            val sendIntent = Intent(context, MainActivity::class.java).apply {
                                action = Intent.ACTION_SEND
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, outputText.ifBlank { selectedText })
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                            context.startActivity(sendIntent)
                            onDismiss()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("process_text_open_app_button")
                    ) {
                        Icon(Icons.Outlined.NorthEast, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open in App")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isRunning) {
                        OutlinedButton(
                            onClick = {
                                activeJob?.cancel()
                                isRunning = false
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("process_text_cancel_button")
                        ) {
                            Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel")
                        }
                    } else {
                        if (!isReadOnly) {
                            Button(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                    onReplaceInPlace(outputText.ifBlank { selectedText })
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("process_text_replace_button")
                            ) {
                                Icon(Icons.Outlined.Done, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Replace")
                            }
                        }
                        Button(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                copyToClipboard(
                                    context = context,
                                    label = "PromptOptimizer Result",
                                    text = outputText.ifBlank { selectedText },
                                    isSensitive = hasSensitive || SecretsGuard.containsSensitive(outputText)
                                )
                                showCopyConfirmation(context, "Copied to clipboard")
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("process_text_copy_button")
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isReadOnly) "Copy & Return" else "Copy")
                        }
                    }
                }
            }
        }
    }
}
