package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.domain.PromptEngine
import com.example.model.AppSettings
import com.example.model.PromptWorkflow
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.PromptOptimizerTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkflowBuilderDialog(
    initialWorkflow: PromptWorkflow? = null,
    onSave: (PromptWorkflow) -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val ext = LocalExtendedColors.current
    val isEditing = initialWorkflow != null && !initialWorkflow.isDefault
    var name by remember(initialWorkflow) { mutableStateOf(initialWorkflow?.name.orEmpty()) }
    var steps by remember(initialWorkflow) {
        mutableStateOf(
            PromptEngine.sanitizeWorkflowSteps(
                initialWorkflow?.steps ?: listOf("improve", "professional")
            )
        )
    }

    val canAddMore = steps.size < PromptEngine.MAX_WORKFLOW_STEPS
    val canSave = name.trim().isNotEmpty() && steps.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isEditing) "Edit Workflow" else "New Multi-Step Workflow")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Chain up to ${PromptEngine.MAX_WORKFLOW_STEPS} rewrite passes. Each step feeds into the next and works offline or with your active AI engine.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Workflow name") },
                    placeholder = { Text("e.g., Executive Launch Brief") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workflow_builder_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pipeline (${steps.size}/${PromptEngine.MAX_WORKFLOW_STEPS})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (steps.isNotEmpty()) {
                        Text(
                            text = steps.joinToString(" → ") { PromptEngine.quickActionLabel(it) },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                if (steps.isEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = ext.sunken,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Tap any step below to start building your chain.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        steps.forEachIndexed { index, stepId ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = ext.sunken,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("workflow_builder_step_$index")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = ext.accentSoft
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ext.accentFg,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = PromptEngine.quickActionLabel(stepId),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (index > 0) {
                                                val updated = steps.toMutableList()
                                                val item = updated.removeAt(index)
                                                updated.add(index - 1, item)
                                                steps = updated
                                            }
                                        },
                                        enabled = index > 0,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ArrowUpward,
                                            contentDescription = "Move step up",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (index < steps.lastIndex) {
                                                val updated = steps.toMutableList()
                                                val item = updated.removeAt(index)
                                                updated.add(index + 1, item)
                                                steps = updated
                                            }
                                        },
                                        enabled = index < steps.lastIndex,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ArrowDownward,
                                            contentDescription = "Move step down",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            steps = steps.filterIndexed { i, _ -> i != index }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Remove step",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = if (canAddMore) "Add step" else "Maximum ${PromptEngine.MAX_WORKFLOW_STEPS} steps reached",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PromptEngine.QUICK_ACTIONS.forEach { action ->
                        AssistChip(
                            onClick = {
                                if (canAddMore) {
                                    steps = steps + action.id
                                }
                            },
                            enabled = canAddMore,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text(action.label) },
                            modifier = Modifier.testTag("workflow_add_step_${action.id}")
                        )
                    }
                }

                if (isEditing && onDelete != null && initialWorkflow != null) {
                    TextButton(
                        onClick = {
                            onDelete(initialWorkflow.id)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("workflow_builder_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Delete workflow", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    onSave(
                        PromptWorkflow(
                            id = if (isEditing) initialWorkflow?.id.orEmpty() else "",
                            name = name.trim(),
                            steps = steps,
                            isDefault = false
                        )
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("workflow_builder_save_button")
            ) {
                Text(if (isEditing) "Update" else "Save Workflow")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Preview(showBackground = true, name = "WorkflowBuilderDialog Light")
@Composable
private fun WorkflowBuilderDialogLightPreview() {
    PromptOptimizerTheme(settings = AppSettings(colorMode = "light")) {
        WorkflowBuilderDialog(
            initialWorkflow = PromptWorkflow(
                id = "wf-exec",
                name = "Executive Launch Brief",
                steps = listOf("grammar", "improve", "professional"),
                isDefault = false
            ),
            onSave = {},
            onDelete = {},
            onDismiss = {}
        )
    }
}

@Preview(showBackground = true, name = "WorkflowBuilderDialog Dark")
@Composable
private fun WorkflowBuilderDialogDarkPreview() {
    PromptOptimizerTheme(settings = AppSettings(colorMode = "dark")) {
        WorkflowBuilderDialog(
            initialWorkflow = null,
            onSave = {},
            onDismiss = {}
        )
    }
}
