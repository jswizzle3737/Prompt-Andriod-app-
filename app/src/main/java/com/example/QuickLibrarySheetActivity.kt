package com.example

import android.content.Intent
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.PromptRepository
import com.example.domain.PromptEngine
import com.example.domain.SecretsGuard
import com.example.model.AppSettings
import com.example.model.LibraryEntry
import com.example.ui.components.copyToClipboard
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.PromptOptimizerTheme
import com.example.viewmodel.QuickLibraryViewModel

/**
 * Compact Quick Library bottom-sheet launcher triggered from Quick Settings TileService.
 * Uses Room FTS4 search on Dispatchers.IO, supports inline {{variable}} filling,
 * copies with haptic feedback, and auto-dismisses back to the previous app.
 */
class QuickLibrarySheetActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefillEntryId = intent?.getStringExtra(EXTRA_PREFILL_ENTRY_ID)?.trim().orEmpty()

        setContent {
            val viewModel: QuickLibraryViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                        QuickLibraryViewModel(
                            prefillEntryId = prefillEntryId,
                            repository = PromptRepository.getInstance(app.applicationContext)
                        )
                    }
                }
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            PromptOptimizerTheme(settings = uiState.settings) {
                QuickLibrarySheetContent(
                    query = uiState.query,
                    results = uiState.results,
                    initialPrefillEntry = uiState.initialPrefillEntry,
                    onQueryChange = viewModel::updateQuery,
                    onDismiss = { finish() }
                )
            }
        }
    }

    companion object {
        const val EXTRA_PREFILL_ENTRY_ID = "extra_prefill_entry_id"
    }
}

@Composable
private fun QuickLibrarySheetContent(
    query: String,
    results: List<LibraryEntry>,
    initialPrefillEntry: LibraryEntry?,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val ext = LocalExtendedColors.current
    var fillingEntry by remember { mutableStateOf<LibraryEntry?>(null) }
    LaunchedEffect(initialPrefillEntry) {
        if (initialPrefillEntry != null && fillingEntry == null) {
            fillingEntry = initialPrefillEntry
        }
    }
    val varValues = remember(fillingEntry?.id) { mutableStateMapOf<String, String>() }

    fun copyAndClose(label: String, text: String) {
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        copyToClipboard(
            context = context,
            label = label,
            text = text,
            isSensitive = SecretsGuard.hasCredentials(text)
        )
        Toast.makeText(context, "Copied \"$label\"", Toast.LENGTH_SHORT).show()
        onDismiss()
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
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Bookmarks,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = fillingEntry?.let { "Fill: ${it.title}" } ?: "Quick Prompt Library",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Dismiss", modifier = Modifier.size(20.dp))
                    }
                }

                val currentFilling = fillingEntry
                if (currentFilling != null) {
                    val vars = remember(currentFilling.text) { PromptEngine.extractVariables(currentFilling.text) }
                    val filledPreview = PromptEngine.fillTemplate(currentFilling.text, varValues)
                    Column(
                        modifier = Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        vars.forEach { name ->
                            OutlinedTextField(
                                value = varValues[name].orEmpty(),
                                onValueChange = { varValues[name] = it },
                                label = { Text("{{$name}}") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = ext.sunken,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = filledPreview,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = { fillingEntry = null }) { Text("Back") }
                        Button(
                            onClick = { copyAndClose(currentFilling.title, filledPreview) },
                            modifier = Modifier.testTag("qs_sheet_copy_filled_button")
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy & Return")
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        placeholder = { Text("Search saved prompts") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("qs_sheet_search_input")
                    )

                    if (results.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (query.isBlank()) "Save prompts in PromptOptimizer to access them instantly from Quick Settings."
                                else "No matching prompts found.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(context, MainActivity::class.java).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                        }
                                    )
                                    onDismiss()
                                },
                                modifier = Modifier.testTag("qs_sheet_open_app_button")
                            ) {
                                Icon(Icons.Outlined.NorthEast, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open PromptOptimizer")
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 340.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 8.dp)
                        ) {
                            items(results, key = { it.id }) { entry ->
                                val vars = remember(entry.text) { PromptEngine.extractVariables(entry.text) }
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (vars.isNotEmpty()) fillingEntry = entry
                                            else copyAndClose(entry.title, entry.text)
                                        },
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                if (entry.labels.any { it.equals("Favorite", ignoreCase = true) }) {
                                                    Icon(
                                                        imageVector = Icons.Default.Star,
                                                        contentDescription = "Favorite",
                                                        tint = ext.warning,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                                Text(
                                                    text = entry.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = entry.text,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        if (vars.isNotEmpty()) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = ext.accentSoft
                                            ) {
                                                Text(
                                                    text = "Fill (${vars.size})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ext.accentFg,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.ContentCopy,
                                                contentDescription = "Copy prompt",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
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
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 640, name = "QuickLibrarySheet Light")
@Composable
private fun QuickLibrarySheetLightPreview() {
    val previewSettings = AppSettings(colorMode = "light")
    PromptOptimizerTheme(settings = previewSettings) {
        QuickLibrarySheetContent(
            query = "",
            results = listOf(
                LibraryEntry(
                    id = "ql-1",
                    title = "PR Review Checklist",
                    text = "Review {{pr_title}} focusing on coroutine safety, Compose recomposition, and edge cases.",
                    labels = listOf("Favorite", "Android")
                ),
                LibraryEntry(
                    id = "ql-2",
                    title = "Release Notes Summary",
                    text = "Turn these merged commits into crisp customer-facing Play Store release notes.",
                    labels = listOf("Release")
                )
            ),
            initialPrefillEntry = null,
            onQueryChange = {},
            onDismiss = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 640, name = "QuickLibrarySheet Dark")
@Composable
private fun QuickLibrarySheetDarkPreview() {
    val previewSettings = AppSettings(colorMode = "dark")
    PromptOptimizerTheme(settings = previewSettings) {
        QuickLibrarySheetContent(
            query = "PR",
            results = listOf(
                LibraryEntry(
                    id = "ql-1",
                    title = "PR Review Checklist",
                    text = "Review {{pr_title}} focusing on coroutine safety, Compose recomposition, and edge cases.",
                    labels = listOf("Favorite", "Android")
                )
            ),
            initialPrefillEntry = null,
            onQueryChange = {},
            onDismiss = {}
        )
    }
}
