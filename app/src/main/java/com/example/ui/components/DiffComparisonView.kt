package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.DiffOp
import com.example.domain.DiffSegment
import com.example.domain.DiffStats
import com.example.domain.DiffViewMode
import com.example.domain.LineDiffKind
import com.example.domain.LineDiffRow
import com.example.domain.ScorerAndDiff
import com.example.ui.theme.ExtendedColors
import com.example.ui.theme.LocalExtendedColors

/**
 * 3-way Segmented Mode Switcher: Final | Inline | Split.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiffModeSelector(
    mode: DiffViewMode,
    onSelectMode: (DiffViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val modes = listOf(
        DiffViewMode.FINAL to stringResource(R.string.diff_mode_final),
        DiffViewMode.INLINE to stringResource(R.string.diff_mode_inline),
        DiffViewMode.SIDE_BY_SIDE to stringResource(R.string.diff_mode_split)
    )
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        modes.forEachIndexed { index, (itemMode, label) ->
            val tag = when (itemMode) {
                DiffViewMode.FINAL -> "result_final_only_tab"
                DiffViewMode.INLINE -> "result_inline_diff_tab"
                DiffViewMode.SIDE_BY_SIDE -> "result_split_diff_tab"
            }
            SegmentedButton(
                selected = mode == itemMode,
                onClick = { onSelectMode(itemMode) },
                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                modifier = Modifier.testTag(tag)
            ) {
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Compact metrics + legend strip showing added/removed word pills, quality score lift,
 * and an optional expand-to-fullscreen trigger.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiffSummaryStrip(
    stats: DiffStats?,
    originalScore: Int?,
    optimizedScore: Int?,
    onExpandFullScreen: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (stats != null) {
                DiffStatPill(
                    text = "+${stats.addedWords} added",
                    containerColor = ext.successSoft,
                    contentColor = ext.success,
                    dotColor = ext.success,
                    modifier = Modifier.testTag("diff_added_words_pill")
                )
                DiffStatPill(
                    text = "−${stats.removedWords} removed",
                    containerColor = ext.dangerSoft,
                    contentColor = ext.danger,
                    dotColor = ext.danger,
                    modifier = Modifier.testTag("diff_removed_words_pill")
                )
            }
            if (originalScore != null && optimizedScore != null) {
                val delta = optimizedScore - originalScore
                val deltaSign = if (delta >= 0) "+$delta" else "$delta"
                val (bg, fg) = when {
                    delta > 0 -> ext.successSoft to ext.success
                    delta < 0 -> ext.warningSoft to ext.warning
                    else -> ext.accentSoft to ext.accentFg
                }
                DiffStatPill(
                    text = "Score $originalScore → $optimizedScore ($deltaSign)",
                    containerColor = bg,
                    contentColor = fg,
                    dotColor = null,
                    modifier = Modifier.testTag("diff_score_delta_pill")
                )
            }
        }

        if (onExpandFullScreen != null) {
            IconButton(
                onClick = onExpandFullScreen,
                modifier = Modifier.testTag("diff_expand_fullscreen_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.OpenInFull,
                    contentDescription = stringResource(R.string.cd_expand_diff),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun DiffStatPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    dotColor: Color?,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

/**
 * Annotated inline word-level diff block with clear legend and text selection support.
 */
@Composable
fun InlineDiffPanel(
    segments: List<DiffSegment>,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    val annotated = remember(segments, ext) { buildInlineAnnotatedDiff(segments, ext) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DiffLegendItem(
                label = "Removed",
                color = ext.danger,
                bgColor = ext.dangerSoft,
                strikethrough = true
            )
            DiffLegendItem(
                label = "Added",
                color = ext.success,
                bgColor = ext.successSoft,
                strikethrough = false
            )
        }
        SelectionContainer {
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inline_word_diff_block")
            )
        }
    }
}

@Composable
private fun DiffLegendItem(
    label: String,
    color: Color,
    bgColor: Color,
    strikethrough: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = bgColor
        ) {
            Text(
                text = if (strikethrough) "abc" else "abc",
                style = MaterialTheme.typography.labelSmall.copy(
                    textDecoration = if (strikethrough) TextDecoration.LineThrough else TextDecoration.None
                ),
                color = color,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Aligned side-by-side comparison showing Original Draft (left) vs Optimized Prompt (right)
 * with intra-line word highlights and muted placeholders for added/removed sections.
 */
@Composable
fun SideBySideDiffPanel(
    rows: List<LineDiffRow>,
    originalWordCount: Int,
    optimizedWordCount: Int,
    modifier: Modifier = Modifier
) {
    val ext = LocalExtendedColors.current
    val outlineColor = MaterialTheme.colorScheme.outlineVariant

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val showLineNumbers = maxWidth >= 460.dp
        val bodyStyle = if (maxWidth >= 460.dp) {
            MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp)
        } else {
            MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp)
        }
        val cellPaddingH = if (maxWidth >= 460.dp) 10.dp else 7.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("side_by_side_diff_block")
        ) {
            // Split Column Headers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            ) {
                SplitColumnHeader(
                    title = stringResource(R.string.diff_original_label),
                    meta = "$originalWordCount w",
                    accentColor = ext.danger,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(outlineColor)
                )
                SplitColumnHeader(
                    title = stringResource(R.string.diff_optimized_label),
                    meta = "$optimizedWordCount w",
                    accentColor = ext.success,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = outlineColor)

            // Aligned Side-by-Side Diff Rows
            SelectionContainer {
                Column(modifier = Modifier.fillMaxWidth()) {
                    rows.forEachIndexed { index, row ->
                        val leftCellBg = when (row.kind) {
                            LineDiffKind.REMOVED -> ext.dangerSoft.copy(alpha = 0.45f)
                            LineDiffKind.MODIFIED -> ext.dangerSoft.copy(alpha = 0.22f)
                            LineDiffKind.ADDED -> ext.sunken
                            LineDiffKind.UNCHANGED -> Color.Transparent
                        }
                        val rightCellBg = when (row.kind) {
                            LineDiffKind.ADDED -> ext.successSoft.copy(alpha = 0.45f)
                            LineDiffKind.MODIFIED -> ext.successSoft.copy(alpha = 0.22f)
                            LineDiffKind.REMOVED -> ext.sunken
                            LineDiffKind.UNCHANGED -> Color.Transparent
                        }

                        val leftAnnotated = remember(row.leftSegments, ext) {
                            buildPaneAnnotatedSegments(row.leftSegments, isRightPane = false, ext = ext)
                        }
                        val rightAnnotated = remember(row.rightSegments, ext) {
                            buildPaneAnnotatedSegments(row.rightSegments, isRightPane = true, ext = ext)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            // Left Pane (Original)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(leftCellBg)
                                    .padding(horizontal = cellPaddingH, vertical = 6.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                if (showLineNumbers) {
                                    Text(
                                        text = row.leftLineNumber?.toString() ?: "·",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.width(22.dp)
                                    )
                                }
                                if (row.leftSegments.isEmpty()) {
                                    Text(
                                        text = "—",
                                        style = bodyStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    )
                                } else {
                                    Text(
                                        text = leftAnnotated,
                                        style = bodyStyle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(outlineColor)
                            )

                            // Right Pane (Optimized)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(rightCellBg)
                                    .padding(horizontal = cellPaddingH, vertical = 6.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                if (showLineNumbers) {
                                    Text(
                                        text = row.rightLineNumber?.toString() ?: "·",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.width(22.dp)
                                    )
                                }
                                if (row.rightSegments.isEmpty()) {
                                    Text(
                                        text = "—",
                                        style = bodyStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    )
                                } else {
                                    Text(
                                        text = rightAnnotated,
                                        style = bodyStyle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        if (index < rows.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = outlineColor.copy(alpha = 0.45f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitColumnHeader(
    title: String,
    meta: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Full-screen edge-to-edge comparison modal giving side-by-side and inline diffs maximum breathing room.
 * Reusable from both StudioScreen and HistoryDialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenDiffDialog(
    originalText: String,
    optimizedText: String,
    subtitle: String,
    initialMode: DiffViewMode = DiffViewMode.SIDE_BY_SIDE,
    originalScore: Int? = null,
    optimizedScore: Int? = null,
    onCopyOriginal: () -> Unit,
    onCopyOptimized: () -> Unit,
    onAccept: (() -> Unit)? = null,
    onRevert: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val ext = LocalExtendedColors.current
    var modalMode by remember(initialMode) {
        mutableStateOf(if (initialMode == DiffViewMode.FINAL) DiffViewMode.SIDE_BY_SIDE else initialMode)
    }

    val diffSegments = remember(originalText, optimizedText) {
        ScorerAndDiff.computeWordDiff(originalText, optimizedText)
    }
    val diffStats = remember(diffSegments) {
        ScorerAndDiff.computeDiffStats(diffSegments)
    }
    val sideBySideRows = remember(originalText, optimizedText) {
        ScorerAndDiff.computeSideBySideDiff(originalText, optimizedText)
    }
    val origWords = remember(originalText) { ScorerAndDiff.wordCount(originalText) }
    val optWords = remember(optimizedText) { ScorerAndDiff.wordCount(optimizedText) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("fullscreen_diff_dialog"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                // Top Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                        Text(
                            text = stringResource(R.string.diff_compare_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("fullscreen_diff_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cd_close_diff),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Mode Switcher (Inline vs Split) + Summary Pills
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = modalMode == DiffViewMode.INLINE,
                            onClick = { modalMode = DiffViewMode.INLINE },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            modifier = Modifier.testTag("fullscreen_diff_inline_tab")
                        ) { Text(stringResource(R.string.diff_mode_inline)) }
                        SegmentedButton(
                            selected = modalMode == DiffViewMode.SIDE_BY_SIDE,
                            onClick = { modalMode = DiffViewMode.SIDE_BY_SIDE },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            modifier = Modifier.testTag("fullscreen_diff_split_tab")
                        ) { Text(stringResource(R.string.diff_mode_split)) }
                    }

                    DiffSummaryStrip(
                        stats = diffStats,
                        originalScore = originalScore,
                        optimizedScore = optimizedScore
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Scrollable Comparison Surface
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    shape = MaterialTheme.shapes.large,
                    color = ext.sunken,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        if (modalMode == DiffViewMode.INLINE) {
                            InlineDiffPanel(
                                segments = diffSegments,
                                modifier = Modifier.padding(14.dp)
                            )
                        } else {
                            SideBySideDiffPanel(
                                rows = sideBySideRows,
                                originalWordCount = origWords,
                                optimizedWordCount = optWords
                            )
                        }
                    }
                }

                // Bottom Action Bar
                HorizontalDivider(
                    modifier = Modifier.padding(top = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onCopyOriginal,
                        modifier = Modifier.testTag("fullscreen_copy_original_button")
                    ) {
                        Icon(
                            Icons.Outlined.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_original),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Original")
                    }

                    if (onRevert != null) {
                        OutlinedButton(
                            onClick = {
                                onRevert()
                                onDismiss()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("fullscreen_revert_button")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Revert")
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    if (onAccept != null) {
                        Button(
                            onClick = {
                                onAccept()
                                onDismiss()
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("fullscreen_accept_button")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Accept")
                        }
                    } else {
                        Button(
                            onClick = onCopyOptimized,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("fullscreen_copy_optimized_button")
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Optimized")
                        }
                    }
                }
            }
        }
    }
}

private fun buildInlineAnnotatedDiff(
    segments: List<DiffSegment>,
    ext: ExtendedColors
): AnnotatedString = buildAnnotatedString {
    for (seg in segments) {
        when (seg.op) {
            DiffOp.EQUAL -> append(seg.text)
            DiffOp.INSERT -> withStyle(
                SpanStyle(
                    background = ext.successSoft,
                    color = ext.success,
                    fontWeight = FontWeight.Medium
                )
            ) { append(seg.text) }
            DiffOp.DELETE -> withStyle(
                SpanStyle(
                    background = ext.dangerSoft,
                    color = ext.danger,
                    textDecoration = TextDecoration.LineThrough
                )
            ) { append(seg.text) }
        }
    }
}

private fun buildPaneAnnotatedSegments(
    segments: List<DiffSegment>,
    isRightPane: Boolean,
    ext: ExtendedColors
): AnnotatedString = buildAnnotatedString {
    for (seg in segments) {
        when {
            seg.op == DiffOp.EQUAL -> append(seg.text)
            seg.op == DiffOp.DELETE && !isRightPane -> withStyle(
                SpanStyle(
                    background = ext.dangerSoft,
                    color = ext.danger,
                    textDecoration = TextDecoration.LineThrough
                )
            ) { append(seg.text) }
            seg.op == DiffOp.INSERT && isRightPane -> withStyle(
                SpanStyle(
                    background = ext.successSoft,
                    color = ext.success,
                    fontWeight = FontWeight.Medium
                )
            ) { append(seg.text) }
            else -> append(seg.text)
        }
    }
}
