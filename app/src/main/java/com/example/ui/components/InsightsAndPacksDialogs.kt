package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.PromptAnalyticsSummary
import com.example.domain.PromptCoachingEngine
import com.example.domain.StarterPromptPack
import com.example.domain.StarterPromptTemplate
import com.example.ui.theme.LocalExtendedColors

@Composable
fun StarterPacksDialog(
    onAddTemplate: (StarterPromptTemplate) -> Unit,
    onAddPack: (StarterPromptPack) -> Unit,
    onUseTemplateInStudio: (StarterPromptTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalExtendedColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.LibraryAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Text("Starter Prompt Packs", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(PromptCoachingEngine.STARTER_PACKS, key = { it.id }) { pack ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pack.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = pack.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = { onAddPack(pack) },
                                    modifier = Modifier.testTag("add_pack_${pack.id}")
                                ) {
                                    Text("Add All")
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            pack.templates.forEach { tpl ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = ext.sunken
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(tpl.title, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            text = tpl.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    onUseTemplateInStudio(tpl)
                                                    onDismiss()
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) { Text("Use") }
                                            TextButton(
                                                onClick = { onAddTemplate(tpl) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("add_template_${tpl.id}")
                                            ) { Text("Save") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun PromptAnalyticsDialog(
    summary: PromptAnalyticsSummary,
    onDismiss: () -> Unit
) {
    val ext = LocalExtendedColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Insights, contentDescription = null, tint = primaryColor, modifier = Modifier.size(22.dp))
                Text("Quality & Usage Insights", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile(
                        label = "Optimizations",
                        value = summary.totalOptimizations.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Avg Score",
                        value = summary.averageScore?.toString() ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricTile(
                        label = "Avg Score Lift",
                        value = summary.averageScoreLift?.let { if (it >= 0) "+$it" else "$it" } ?: "—",
                        highlight = (summary.averageScoreLift ?: 0) > 0,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "Vague Cut",
                        value = summary.vagueWordsEliminated.toString(),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (summary.recentScoreTrend.size >= 2) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = ext.sunken,
                        border = BorderStroke(1.dp, gridColor)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Recent Quality Score Trend", style = MaterialTheme.typography.labelLarge)
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(92.dp)
                            ) {
                                val pts = summary.recentScoreTrend
                                val stepX = if (pts.size > 1) size.width / (pts.size - 1) else size.width
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, size.height * 0.5f),
                                    end = Offset(size.width, size.height * 0.5f),
                                    strokeWidth = 1f
                                )
                                val path = Path()
                                pts.forEachIndexed { i, sc ->
                                    val clamped = sc.coerceIn(0, 100) / 100f
                                    val x = i * stepX
                                    val y = size.height - (clamped * (size.height - 16f) + 8f)
                                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    drawCircle(color = primaryColor, radius = 5f, center = Offset(x, y))
                                }
                                drawPath(
                                    path = path,
                                    color = primaryColor,
                                    style = Stroke(width = 4f, cap = StrokeCap.Round)
                                )
                            }
                        }
                    }
                }

                if (summary.topFrameworks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Most Used Frameworks", style = MaterialTheme.typography.labelLarge)
                        val maxCount = summary.topFrameworks.maxOf { it.second }.coerceAtLeast(1)
                        summary.topFrameworks.forEach { (name, count) ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(name, style = MaterialTheme.typography.bodySmall)
                                    Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                LinearProgressIndicator(
                                    progress = { count.toFloat() / maxCount.toFloat() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp),
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Optimize a few prompts to unlock score trend charts and framework insights.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = gridColor)
                Text(
                    text = "Saved library: ${summary.libraryCount} prompts · Project Memory: ${summary.memoryCount} notes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = if (highlight) ext.successSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = if (highlight) ext.success else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun OnboardingGuideDialog(
    onOpenStarterPacks: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Text("Welcome to PromptOptimizer", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GuideRow(
                    icon = Icons.Outlined.Bolt,
                    title = "Instant Offline + 5 Live AI Providers",
                    body = "Start optimizing immediately with built-in offline templates—no account needed. Add your own key for FreeLLMAPI, OpenRouter, Gemini, OpenAI, or Claude in Settings anytime, encrypted with Android Keystore."
                )
                GuideRow(
                    icon = Icons.Outlined.TouchApp,
                    title = "Optimize in Any App",
                    body = "Highlight text in Gmail, Claude, ChatGPT, or Gemini and tap \"Optimize / Reply\" in the text-selection menu to rewrite in place."
                )
                GuideRow(
                    icon = Icons.Outlined.Share,
                    title = "Quick Settings Tile & Smart Share",
                    body = "Add the \"Prompt Library\" tile to your Quick Settings shade for instant copy, share emails directly to switch modes, or long-press the app icon for Studio and Email shortcuts."
                )
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenStarterPacks()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("onboarding_browse_packs_button")
                ) {
                    Icon(Icons.Outlined.LibraryAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Browse Starter Prompt Packs")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("onboarding_get_started_button")
            ) {
                Text("Get Started")
            }
        }
    )
}

@Composable
private fun GuideRow(
    icon: ImageVector,
    title: String,
    body: String
) {
    val ext = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ext.sunken
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
