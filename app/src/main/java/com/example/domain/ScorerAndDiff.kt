package com.example.domain

import kotlin.math.ceil
import kotlin.math.roundToInt

data class TraitResult(
    val id: String,
    val label: String,
    val weight: Int,
    val matched: Boolean
)

data class PromptScore(
    val score: Int?,
    val hit: List<TraitResult>,
    val missed: List<TraitResult>
)

data class IntentReview(
    val checked: Int,
    val retained: Int,
    val missingCount: Int,
    val addedCount: Int,
    val summary: String
)

data class RewriteEvaluation(
    val wordsBefore: Int,
    val wordsAfter: Int,
    val deltaPercent: Int?,
    val vagueBefore: Int,
    val vagueAfter: Int,
    val intent: IntentReview
)

enum class DiffOp { EQUAL, INSERT, DELETE }

enum class DiffViewMode { FINAL, INLINE, SIDE_BY_SIDE }

enum class LineDiffKind { UNCHANGED, MODIFIED, REMOVED, ADDED }

data class DiffSegment(
    val op: DiffOp,
    val text: String
)

data class DiffStats(
    val addedWords: Int,
    val removedWords: Int,
    val unchangedWords: Int
)

data class LineDiffRow(
    val leftLineNumber: Int?,
    val rightLineNumber: Int?,
    val leftSegments: List<DiffSegment>,
    val rightSegments: List<DiffSegment>,
    val kind: LineDiffKind
)

object ScorerAndDiff {

    private data class ScoringTrait(
        val id: String,
        val label: String,
        val weight: Int,
        val pattern: Regex
    )

    private val SCORING_TRAITS = listOf(
        ScoringTrait("role", "Expert role", 20, Regex("\\b(act as|you are|adopt|persona|take the role|as an expert|as a|as the)\\b", RegexOption.IGNORE_CASE)),
        ScoringTrait("format", "Output format", 20, Regex("(output format|deliverable|expected output|format(?:ted|ting)?\\b|markdown|json|table|headings?|bullets?|sections?)", RegexOption.IGNORE_CASE)),
        ScoringTrait("steps", "Step-by-step", 15, Regex("(step[- ]by[- ]step|\\n\\s*\\d+\\.\\s|first,|decompose|break\\b[^.]*\\binto|ordered steps|execution guidelines)", RegexOption.IGNORE_CASE)),
        ScoringTrait("constraints", "Constraints & edge cases", 15, Regex("(constraint|edge case|requirement|must not|do not|don't|limitations?|trade-?offs?|pitfalls?|prerequisites?|failure modes?)", RegexOption.IGNORE_CASE)),
        ScoringTrait("verification", "Verify & cite", 10, Regex("(verif|valid|self-?check|sanity|double-?check|cite|citation|quote|sources?|assumptions?)", RegexOption.IGNORE_CASE)),
        ScoringTrait("context", "Context first", 15, Regex("(context|background|purpose|circumstances|problem statement)", RegexOption.IGNORE_CASE)),
        ScoringTrait("success", "Success criteria", 20, Regex("(success|criteria|quality bar|must include|acceptance|immediately actionable|high-impact|what good looks like|expected deliverable)", RegexOption.IGNORE_CASE))
    )

    private val TECHNIQUE_TO_TRAIT = mapOf(
        "persona" to "role",
        "context" to "context",
        "decomposition" to "steps",
        "outputContract" to "format",
        "edgeCases" to "constraints",
        "verification" to "verification"
    )

    private val INTENT_PATTERNS = listOf(
        "scope" to Regex("\\b(?:except|excluding|include only|preserve|keep|avoid|leave unchanged|no more than|no fewer than)\\b[^\\r\\n;.!?]{0,72}", RegexOption.IGNORE_CASE),
        "references" to Regex("\\b[A-Z]{2,12}-\\d+\\b|\\b[\\w.+%-]{1,64}@[\\w.-]{1,190}\\.[a-z]{2,24}\\b|[\"“][^\"”\\n]{2,80}[\"”]"),
        "literals" to Regex("https?://[^\\s<>\"'`]+|\\{\\{[^{}\\n]{1,120}\\}\\}|`[^`\\n]{1,160}`|\\b[\\w.-]+\\.(?:js|ts|kt|py|rs|go|java|css|html|json|yaml|md|pdf|sql|csv)\\b", RegexOption.IGNORE_CASE),
        "quantities" to Regex("\\b(?:[$€£]\\s*)?\\d+(?:[.,]\\d+)*(?:\\s*%|\\s*(?:ms|seconds?|minutes?|hours?|days?|weeks?|months?|years?|words?|tokens?|pages?))?\\b", RegexOption.IGNORE_CASE),
        "formats" to Regex("\\b(?:JSON|YAML|CSV|XML|Markdown|plain text|PDF|DOCX|HTML)\\b", RegexOption.IGNORE_CASE),
        "requirements" to Regex("\\b(?:must(?:\\s+not)?|do\\s+not|don['’]t|never|only|exactly|at\\s+least|at\\s+most|required|without)\\b[^\\r\\n;.!?]{0,120}", RegexOption.IGNORE_CASE)
    )

    private val VAGUE_TERMS = Regex("\\b(?:things?|stuff|somehow|as needed|etc|and so on|soon|better|appropriate|somewhere|some time|a while|several|various|reasonable)\\b", RegexOption.IGNORE_CASE)

    fun contractTraitIds(frameworkId: String): List<String>? {
        if (frameworkId == "concise") return emptyList()
        val techIds = PromptEngine.FRAMEWORK_TECHNIQUES[frameworkId] ?: return null
        val mapped = techIds.mapNotNull { TECHNIQUE_TO_TRAIT[it] }.distinct()
        return mapped.ifEmpty { null }
    }

    fun scorePrompt(text: String, frameworkId: String? = null): PromptScore {
        val contract = frameworkId?.let { contractTraitIds(it) }
        val traits = when {
            contract == null -> SCORING_TRAITS
            contract.isEmpty() -> emptyList()
            else -> SCORING_TRAITS.filter { it.id in contract }
        }
        val totalWeight = traits.sumOf { it.weight }
        if (traits.isEmpty() || totalWeight == 0) {
            return PromptScore(score = null, hit = emptyList(), missed = emptyList())
        }
        val hit = mutableListOf<TraitResult>()
        val missed = mutableListOf<TraitResult>()
        for (trait in traits) {
            val matched = trait.pattern.containsMatchIn(text)
            val result = TraitResult(trait.id, trait.label, trait.weight, matched)
            if (matched) hit.add(result) else missed.add(result)
        }
        val earned = hit.sumOf { it.weight }
        return PromptScore(
            score = ((earned.toDouble() / totalWeight) * 100.0).roundToInt(),
            hit = hit,
            missed = missed
        )
    }

    fun wordCount(text: String): Int {
        if (text.isBlank()) return 0
        return Regex("[\\p{L}\\p{N}]+(?:['-][\\p{L}\\p{N}]+)*").findAll(text).count()
    }

    fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        return ceil(text.length / 4.0).toInt()
    }

    private fun normalizeIntent(value: String): String =
        value.lowercase()
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace(Regex("[*_#]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.', ',', ';', '!', '?')

    fun reviewPromptIntent(original: String, rewrite: String): IntentReview {
        val src = original.take(40000)
        val dst = rewrite.take(40000)
        var checked = 0
        var missing = 0
        var added = 0
        val notes = mutableListOf<String>()

        for ((kind, regex) in INTENT_PATTERNS) {
            val beforeSet = regex.findAll(src)
                .map { if (kind == "literals") it.value.trim() else normalizeIntent(it.value) }
                .filter { it.isNotEmpty() }
                .take(80)
                .toSet()
            val afterSet = regex.findAll(dst)
                .map { if (kind == "literals") it.value.trim() else normalizeIntent(it.value) }
                .filter { it.isNotEmpty() }
                .take(80)
                .toSet()
            val kept = beforeSet.count { it in afterSet }
            val kindMissing = beforeSet.size - kept
            val kindAdded = afterSet.count { it !in beforeSet }
            checked += beforeSet.size
            missing += kindMissing
            added += kindAdded
            if (kindMissing > 0) {
                notes.add("$kind: $kindMissing possibly missing")
            }
        }

        val retained = checked - missing
        val summary = buildString {
            if (checked > 0) {
                append("Markers retained: $retained/$checked")
            } else {
                append("No explicit constraints detected")
            }
            if (notes.isNotEmpty()) {
                append(" · ")
                append(notes.joinToString(", "))
            }
        }
        return IntentReview(checked, retained, missing, added, summary)
    }

    fun evaluateRewrite(original: String, rewrite: String): RewriteEvaluation {
        val before = wordCount(original)
        val after = wordCount(rewrite)
        val pct = if (before > 0) (((after - before).toDouble() / before) * 100.0).roundToInt() else null
        return RewriteEvaluation(
            wordsBefore = before,
            wordsAfter = after,
            deltaPercent = pct,
            vagueBefore = VAGUE_TERMS.findAll(original).count(),
            vagueAfter = VAGUE_TERMS.findAll(rewrite).count(),
            intent = reviewPromptIntent(original, rewrite)
        )
    }

    /**
     * Word-level LCS diff between original and optimized prompt for the Compare view.
     */
    fun computeWordDiff(original: String, revised: String): List<DiffSegment> {
        val tokenRegex = Regex("\\s+|\\S+")
        val a = tokenRegex.findAll(original).map { it.value }.toList()
        val b = tokenRegex.findAll(revised).map { it.value }.toList()

        // Guard against quadratic blowup on huge inputs
        if (a.size > 450 || b.size > 450) {
            return listOf(
                DiffSegment(DiffOp.DELETE, original),
                DiffSegment(DiffOp.INSERT, revised)
            )
        }

        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val raw = mutableListOf<DiffSegment>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> {
                    raw.add(DiffSegment(DiffOp.EQUAL, a[i]))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    raw.add(DiffSegment(DiffOp.DELETE, a[i]))
                    i++
                }
                else -> {
                    raw.add(DiffSegment(DiffOp.INSERT, b[j]))
                    j++
                }
            }
        }
        while (i < n) {
            raw.add(DiffSegment(DiffOp.DELETE, a[i++]))
        }
        while (j < m) {
            raw.add(DiffSegment(DiffOp.INSERT, b[j++]))
        }

        // Coalesce consecutive identical ops
        val merged = mutableListOf<DiffSegment>()
        for (seg in raw) {
            val last = merged.lastOrNull()
            if (last != null && last.op == seg.op) {
                merged[merged.lastIndex] = DiffSegment(seg.op, last.text + seg.text)
            } else {
                merged.add(seg)
            }
        }
        return merged
    }

    /**
     * Summarizes added, removed, and unchanged word counts from computed diff segments.
     */
    fun computeDiffStats(segments: List<DiffSegment>): DiffStats {
        var added = 0
        var removed = 0
        var unchanged = 0
        for (seg in segments) {
            val count = wordCount(seg.text)
            when (seg.op) {
                DiffOp.INSERT -> added += count
                DiffOp.DELETE -> removed += count
                DiffOp.EQUAL -> unchanged += count
            }
        }
        return DiffStats(addedWords = added, removedWords = removed, unchangedWords = unchanged)
    }

    /**
     * Computes aligned side-by-side comparison rows using line-level LCS paired with
     * intra-line word-level highlighting so original and optimized sections align cleanly.
     */
    fun computeSideBySideDiff(original: String, revised: String): List<LineDiffRow> {
        val leftLines = original.replace("\r\n", "\n").split("\n")
        val rightLines = revised.replace("\r\n", "\n").split("\n")

        if (leftLines.size > 240 || rightLines.size > 240) {
            val maxRows = maxOf(leftLines.size, rightLines.size)
            return List(maxRows) { idx ->
                val l = leftLines.getOrNull(idx)
                val r = rightLines.getOrNull(idx)
                when {
                    l != null && r != null && l == r -> LineDiffRow(
                        leftLineNumber = idx + 1,
                        rightLineNumber = idx + 1,
                        leftSegments = listOf(DiffSegment(DiffOp.EQUAL, l)),
                        rightSegments = listOf(DiffSegment(DiffOp.EQUAL, r)),
                        kind = LineDiffKind.UNCHANGED
                    )
                    l != null && r != null -> LineDiffRow(
                        leftLineNumber = idx + 1,
                        rightLineNumber = idx + 1,
                        leftSegments = listOf(DiffSegment(DiffOp.DELETE, l)),
                        rightSegments = listOf(DiffSegment(DiffOp.INSERT, r)),
                        kind = LineDiffKind.MODIFIED
                    )
                    l != null -> LineDiffRow(
                        leftLineNumber = idx + 1,
                        rightLineNumber = null,
                        leftSegments = listOf(DiffSegment(DiffOp.DELETE, l)),
                        rightSegments = emptyList(),
                        kind = LineDiffKind.REMOVED
                    )
                    else -> LineDiffRow(
                        leftLineNumber = null,
                        rightLineNumber = idx + 1,
                        leftSegments = emptyList(),
                        rightSegments = listOf(DiffSegment(DiffOp.INSERT, r.orEmpty())),
                        kind = LineDiffKind.ADDED
                    )
                }
            }
        }

        val n = leftLines.size
        val m = rightLines.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (leftLines[i].trim() == rightLines[j].trim()) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val rows = mutableListOf<LineDiffRow>()
        val pendingRemoved = mutableListOf<Pair<Int, String>>()
        val pendingAdded = mutableListOf<Pair<Int, String>>()

        fun flushPending() {
            if (pendingRemoved.isEmpty() && pendingAdded.isEmpty()) return
            val pairs = minOf(pendingRemoved.size, pendingAdded.size)
            for (k in 0 until pairs) {
                val (lNum, lText) = pendingRemoved[k]
                val (rNum, rText) = pendingAdded[k]
                val wordSegs = computeWordDiff(lText, rText)
                val lSegs = wordSegs.filter { it.op != DiffOp.INSERT }
                val rSegs = wordSegs.filter { it.op != DiffOp.DELETE }
                rows.add(
                    LineDiffRow(
                        leftLineNumber = lNum,
                        rightLineNumber = rNum,
                        leftSegments = lSegs.ifEmpty { listOf(DiffSegment(DiffOp.EQUAL, lText)) },
                        rightSegments = rSegs.ifEmpty { listOf(DiffSegment(DiffOp.EQUAL, rText)) },
                        kind = LineDiffKind.MODIFIED
                    )
                )
            }
            for (k in pairs until pendingRemoved.size) {
                val (lNum, lText) = pendingRemoved[k]
                rows.add(
                    LineDiffRow(
                        leftLineNumber = lNum,
                        rightLineNumber = null,
                        leftSegments = listOf(DiffSegment(DiffOp.DELETE, lText)),
                        rightSegments = emptyList(),
                        kind = LineDiffKind.REMOVED
                    )
                )
            }
            for (k in pairs until pendingAdded.size) {
                val (rNum, rText) = pendingAdded[k]
                rows.add(
                    LineDiffRow(
                        leftLineNumber = null,
                        rightLineNumber = rNum,
                        leftSegments = emptyList(),
                        rightSegments = listOf(DiffSegment(DiffOp.INSERT, rText)),
                        kind = LineDiffKind.ADDED
                    )
                )
            }
            pendingRemoved.clear()
            pendingAdded.clear()
        }

        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                leftLines[i].trim() == rightLines[j].trim() -> {
                    flushPending()
                    rows.add(
                        LineDiffRow(
                            leftLineNumber = i + 1,
                            rightLineNumber = j + 1,
                            leftSegments = listOf(DiffSegment(DiffOp.EQUAL, leftLines[i])),
                            rightSegments = listOf(DiffSegment(DiffOp.EQUAL, rightLines[j])),
                            kind = LineDiffKind.UNCHANGED
                        )
                    )
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    pendingRemoved.add((i + 1) to leftLines[i])
                    i++
                }
                else -> {
                    pendingAdded.add((j + 1) to rightLines[j])
                    j++
                }
            }
        }
        while (i < n) {
            pendingRemoved.add((i + 1) to leftLines[i])
            i++
        }
        while (j < m) {
            pendingAdded.add((j + 1) to rightLines[j])
            j++
        }
        flushPending()
        return rows
    }
}
