package com.example.domain

import com.example.model.HistoryEntry
import com.example.model.OptimizationIntensity
import com.example.model.PromptFramework
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

data class ClarifyingQuestion(
    val id: String,
    val question: String,
    val options: List<String>,
    val selectedOption: String = "",
    val customAnswer: String = ""
) {
    val effectiveAnswer: String
        get() = customAnswer.trim().ifEmpty { selectedOption.trim() }
}

data class PromptVariantDraft(
    val id: String,
    val styleLabel: String,
    val summary: String,
    val text: String
)

data class PromptVariantOption(
    val id: String,
    val styleLabel: String,
    val summary: String,
    val text: String,
    val score: PromptScore,
    val wordCount: Int
)

data class StarterPromptTemplate(
    val id: String,
    val title: String,
    val description: String,
    val text: String,
    val labels: List<String>
)

data class StarterPromptPack(
    val id: String,
    val title: String,
    val subtitle: String,
    val categoryLabel: String,
    val templates: List<StarterPromptTemplate>
)

data class PromptAnalyticsSummary(
    val totalOptimizations: Int,
    val averageScore: Int?,
    val averageScoreLift: Int?,
    val vagueWordsEliminated: Int,
    val libraryCount: Int,
    val memoryCount: Int,
    val topFrameworks: List<Pair<String, Int>>,
    val recentScoreTrend: List<Int>
)

object PromptCoachingEngine {

    /**
     * Fast local detector identifying short or underspecified drafts that benefit from clarifying questions.
     */
    fun shouldSuggestClarify(draft: String): Boolean {
        val trimmed = draft.trim()
        if (trimmed.length < 10) return false
        val words = ScorerAndDiff.wordCount(trimmed)
        val score = ScorerAndDiff.scorePrompt(trimmed).score ?: 0
        return (words in 3..32 && score < 45) || score < 30
    }

    /**
     * Generates targeted trait-improvement instructions for one-tap Score Breakdown fixes.
     */
    fun buildTraitFixInstruction(trait: TraitResult): String = when (trait.id) {
        "role" -> "Add a clear, domain-specific expert role/persona at the start of the prompt."
        "format" -> "Add an explicit Output Format section specifying structure (headings, bullets, table, or JSON) and exact deliverables."
        "steps" -> "Add clear step-by-step execution guidelines so the model decomposes the task in ordered steps."
        "constraints" -> "Add a dedicated Constraints & Edge Cases section defining strict boundaries, pitfalls to avoid, and failure modes."
        "verification" -> "Add a final Verification & Self-Check step asking the model to validate assumptions, cite sources, and double-check requirements."
        "context" -> "Add a concise Context & Background section framing the purpose and problem statement before instructions."
        "success" -> "Add explicit Success Criteria defining what a high-impact, immediately actionable answer looks like."
        else -> "Strengthen the prompt by explicitly addressing: ${trait.label}."
    }

    /**
     * Same fixes worded for the finished prompt. Offline there is no AI to act on an editing
     * instruction, so this text is added to the prompt as is.
     */
    fun buildOfflineTraitFix(trait: TraitResult): String = when (trait.id) {
        "role" -> "Act as an experienced expert in this subject."
        "format" -> "Output format: short headings with bullets, ready to use."
        "steps" -> "Work through this step by step, in order."
        "constraints" -> "Constraints: stay within the request, do not invent facts, and flag edge cases."
        "verification" -> "Before answering, double-check the result and list any assumptions."
        "context" -> "Context: use the background given above. If something important is missing, say what it is."
        "success" -> "Success criteria: the answer is specific, complete, and immediately actionable."
        else -> "Make sure the answer covers: ${trait.label}."
    }

    /**
     * Formats answered clarifying questions into structured context appended to the rewrite request.
     */
    fun formatClarifyAnswers(questions: List<ClarifyingQuestion>): String {
        val answered = questions.filter { it.effectiveAnswer.isNotEmpty() }
        if (answered.isEmpty()) return ""
        return buildString {
            appendLine("Clarifying decisions provided by the user:")
            answered.forEach { q ->
                appendLine("- ${q.question} -> ${q.effectiveAnswer}")
            }
        }.trim()
    }

    /**
     * Local offline clarifying questions used only when the user explicitly chooses Offline mode.
     */
    fun generateOfflineClarifyingQuestions(draft: String): List<ClarifyingQuestion> {
        val score = ScorerAndDiff.scorePrompt(draft)
        val missedIds = score.missed.map { it.id }.toSet()
        val questions = mutableListOf<ClarifyingQuestion>()

        if ("format" in missedIds) {
            questions.add(
                ClarifyingQuestion(
                    id = "output_format",
                    question = "What output format works best?",
                    options = listOf("Structured Markdown", "Concise bullets", "Step-by-step plan", "JSON schema")
                )
            )
        }
        if ("context" in missedIds || "role" in missedIds) {
            questions.add(
                ClarifyingQuestion(
                    id = "target_audience",
                    question = "Who is the audience or expert lens?",
                    options = listOf("Senior engineer", "Executive / stakeholder", "Everyday beginner", "Technical writer")
                )
            )
        }
        if ("constraints" in missedIds || "success" in missedIds) {
            questions.add(
                ClarifyingQuestion(
                    id = "key_constraint",
                    question = "Which guardrail matters most?",
                    options = listOf("Keep it brief", "Flag edge cases", "Verify assumptions", "No jargon")
                )
            )
        }
        if (questions.isEmpty()) {
            questions.add(
                ClarifyingQuestion(
                    id = "tone_style",
                    question = "What tone should the response use?",
                    options = listOf("Direct & practical", "Analytical", "Friendly & clear", "Formal")
                )
            )
        }
        return questions.take(3)
    }

    /**
     * Local offline 3-variant generation used in Offline mode or as fallback.
     */
    fun generateOfflineVariants(
        request: OptimizationRequest,
        frameworks: List<PromptFramework>
    ): List<PromptVariantDraft> {
        val specs = listOf(
            Triple("concise", "Concise", "Tight, direct rewrite with minimal overhead.") to "concise",
            Triple("structured", "Structured", "Role, context, deliverable format, and quality bar.") to "create",
            Triple("reasoning", "Deep Reasoning", "Step-by-step decomposition with edge-case verification.") to "chain-of-thought"
        )
        return specs.map { (meta, fwId) ->
            val (id, label, summary) = meta
            val variantReq = request.copy(
                frameworkId = fwId,
                intensity = if (id == "concise") OptimizationIntensity.LIGHT else OptimizationIntensity.BALANCED
            )
            val (text, _) = PromptEngine.generateOfflineOptimization(variantReq, frameworks)
            PromptVariantDraft(id = id, styleLabel = label, summary = summary, text = text)
        }
    }

    private val coachingJson = Json { ignoreUnknownKeys = true }

    fun buildLiveClarifyPrompts(draft: String): Pair<String, String> {
        val sys = """You are a prompt clarity coach. Return ONLY a raw JSON array (no markdown fences, no commentary) of 2 to 3 short clarifying questions that would make the user's draft prompt significantly stronger.
Each element must be an object: {"id":"short_slug","question":"Short question under 90 chars","options":["Option 1","Option 2","Option 3","Option 4"]}."""
        val user = "Draft prompt:\n$draft"
        return sys to user
    }

    fun parseClarifyingQuestionsJson(raw: String): List<ClarifyingQuestion> {
        val cleaned = extractJsonArraySlice(raw) ?: return emptyList()
        return runCatching {
            coachingJson.parseToJsonElement(cleaned).jsonArray.mapIndexedNotNull { idx, elem ->
                val obj = elem.jsonObject
                val question = obj["question"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (question.isEmpty()) return@mapIndexedNotNull null
                val options = obj["options"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    ?.take(4)
                    .orEmpty()
                if (options.size < 2) return@mapIndexedNotNull null
                ClarifyingQuestion(
                    id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "q_$idx" },
                    question = question,
                    options = options
                )
            }.take(3)
        }.getOrDefault(emptyList())
    }

    fun buildLiveVariantsPrompts(request: OptimizationRequest): Pair<String, String> {
        val sys = """You are an expert prompt engineer. Return ONLY a raw JSON array (no markdown fences, no prose) of exactly 3 distinct, ready-to-use prompt rewrites of the user's draft:
1. id="concise", styleLabel="Concise" (shortest high-clarity rewrite)
2. id="structured", styleLabel="Structured" (clear role, context, constraints, and output format)
3. id="reasoning", styleLabel="Deep Reasoning" (step-by-step analysis, trade-offs, and verification)
Each item must be: {"id":"...","styleLabel":"...","summary":"One-sentence difference","text":"Full rewritten prompt"}."""
        val user = buildString {
            appendLine("Draft prompt:")
            appendLine(request.draft)
            if (request.attachedMemories.isNotEmpty()) {
                appendLine()
                appendLine("Attached context:")
                request.attachedMemories.forEach { m -> appendLine("- ${m.title}: ${m.text.take(600)}") }
            }
        }.trim()
        return sys to user
    }

    fun parseVariantsJson(raw: String): List<PromptVariantDraft> {
        val cleaned = extractJsonArraySlice(raw) ?: return emptyList()
        return runCatching {
            coachingJson.parseToJsonElement(cleaned).jsonArray.mapIndexedNotNull { idx, elem ->
                val obj = elem.jsonObject
                val text = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (text.isEmpty()) return@mapIndexedNotNull null
                val label = obj["styleLabel"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    .ifBlank { "Variant ${idx + 1}" }
                PromptVariantDraft(
                    id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "var_$idx" },
                    styleLabel = label,
                    summary = obj["summary"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        .ifBlank { "Alternative rewrite style." },
                    text = text
                )
            }.take(3)
        }.getOrDefault(emptyList())
    }

    private fun extractJsonArraySlice(raw: String): String? {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        if (start < 0 || end <= start) return null
        return raw.substring(start, end + 1)
    }

    /**
     * Computes live quality & usage insights from recorded optimization history, library, and memory.
     */
    fun computeAnalytics(
        history: List<HistoryEntry>,
        libraryCount: Int,
        memoryCount: Int
    ): PromptAnalyticsSummary {
        val scoredEntries = history.mapNotNull { entry ->
            val after = entry.score ?: ScorerAndDiff.scorePrompt(entry.optimized, entry.frameworkId).score
            val before = ScorerAndDiff.scorePrompt(entry.original, entry.frameworkId).score
            if (after != null) Triple(before, after, entry) else null
        }

        val avgScore = scoredEntries.takeIf { it.isNotEmpty() }
            ?.map { it.second }
            ?.average()
            ?.roundToInt()

        val lifts = scoredEntries.mapNotNull { (before, after, _) ->
            if (before != null) after - before else null
        }
        val avgLift = lifts.takeIf { it.isNotEmpty() }?.average()?.roundToInt()

        val vagueRemoved = history.sumOf { entry ->
            val ev = ScorerAndDiff.evaluateRewrite(entry.original, entry.optimized)
            (ev.vagueBefore - ev.vagueAfter).coerceAtLeast(0)
        }

        val topFrameworks = history
            .groupingBy { it.frameworkName.ifBlank { "Auto" } }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }

        val trend = history
            .take(12)
            .reversed()
            .mapNotNull { it.score ?: ScorerAndDiff.scorePrompt(it.optimized, it.frameworkId).score }

        return PromptAnalyticsSummary(
            totalOptimizations = history.size,
            averageScore = avgScore,
            averageScoreLift = avgLift,
            vagueWordsEliminated = vagueRemoved,
            libraryCount = libraryCount,
            memoryCount = memoryCount,
            topFrameworks = topFrameworks,
            recentScoreTrend = trend
        )
    }

    val STARTER_PACKS: List<StarterPromptPack> = listOf(
        StarterPromptPack(
            id = "pack_engineering",
            title = "Engineering & Code",
            subtitle = "Architecture reviews, debugging, and safe refactoring templates.",
            categoryLabel = "Engineering",
            templates = listOf(
                StarterPromptTemplate(
                    id = "tpl_code_review",
                    title = "PR Architecture & Risk Review",
                    description = "Spots edge cases, concurrency bugs, and API design flaws.",
                    labels = listOf("Engineering", "Code Review"),
                    text = """Act as a staff {{language}} engineer conducting a rigorous pull request review.

Context:
- Component / Feature: {{feature_name}}
- Goal of change: {{change_goal}}

Review the code below step-by-step for:
1. Correctness bugs, nullability issues, and edge cases
2. Performance bottlenecks or memory leaks
3. Security, input validation, and error-handling gaps
4. Maintainability and testability improvements

Output format:
- **Critical blockers** (must fix before merge, with concrete code fixes)
- **Non-blocking suggestions** (grouped by impact)
- **Missing test cases** to add

Constraints:
- Do not rewrite working code purely for style.
- State any assumptions explicitly before recommending architectural changes.

Code to review:
{{code_snippet}}"""
                ),
                StarterPromptTemplate(
                    id = "tpl_bug_triage",
                    title = "Root-Cause Bug Investigator",
                    description = "Structured hypothesis testing for stubborn stack traces.",
                    labels = listOf("Engineering", "Debugging"),
                    text = """Act as a principal systems debugger specializing in {{stack_or_framework}}.

Problem statement:
- Observed behavior: {{observed_bug}}
- Expected behavior: {{expected_behavior}}
- Error / stack trace: {{error_log}}

Execution steps:
1. Identify the top 3 most probable root causes ranked by likelihood.
2. For each cause, specify the exact diagnostic check or log line that confirms or rules it out.
3. Propose the minimal safe fix plus a regression test to prevent recurrence.

Constraints:
- Do not guess missing file contents; list exact files or runtime details needed if uncertain."""
                ),
                StarterPromptTemplate(
                    id = "tpl_refactor_plan",
                    title = "Zero-Downtime Refactor Plan",
                    description = "Incremental migration checklist with rollback safety.",
                    labels = listOf("Engineering", "Planning"),
                    text = """Act as a software architect designing an incremental refactor for {{module_name}}.

Current pain points: {{pain_points}}
Target outcome: {{target_state}}

Deliverable (Markdown):
1. Target architecture & module boundaries
2. Phased rollout steps (each independently shippable and testable)
3. Edge cases, backward-compatibility risks, and rollback plan
4. Verification checklist proving parity before removing legacy code."""
                )
            )
        ),
        StarterPromptPack(
            id = "pack_writing",
            title = "Writing & Strategy",
            subtitle = "Turn messy notes into executive briefs, specs, and clear narratives.",
            categoryLabel = "Writing",
            templates = listOf(
                StarterPromptTemplate(
                    id = "tpl_exec_brief",
                    title = "Executive Brief Distiller",
                    description = "Condenses long updates into a 60-second decision brief.",
                    labels = listOf("Writing", "Strategy"),
                    text = """Act as a chief-of-staff writing an executive brief for {{audience}}.

Source notes:
{{raw_notes}}

Output format:
- **Bottom Line Up Front (BLUF):** 2 sentences max
- **Key Decisions Needed:** Bulleted with owner & deadline
- **Risks & Trade-offs:** Concrete impact + mitigation
- **Immediate Next Steps:** Ordered top 3 actions

Constraints:
- Eliminate filler, jargon, and vague qualifiers.
- Keep total length under {{max_words}} words and flag any missing facts."""
                ),
                StarterPromptTemplate(
                    id = "tpl_product_spec",
                    title = "One-Page Feature Spec",
                    description = "Produces scoped user stories, non-goals, and acceptance criteria.",
                    labels = listOf("Writing", "Product"),
                    text = """Act as a senior product manager drafting a crisp one-page spec for {{feature_name}}.

Problem & target user: {{user_problem}}
Key constraint: {{constraint}}

Include these sections:
1. Problem Statement & Success Metric
2. User Journey (happy path + top 3 edge cases)
3. Scope & Explicit Non-Goals
4. Measurable Acceptance Criteria

Verify that every requirement is testable and flag open questions at the end."""
                ),
                StarterPromptTemplate(
                    id = "tpl_polish_prose",
                    title = "Clarity & Voice Editor",
                    description = "Tightens drafts while keeping your authentic tone.",
                    labels = listOf("Writing", "Editing"),
                    text = """Act as a senior editor polishing the draft below for {{target_reader}}.

Desired tone: {{tone}}

Instructions:
1. Cut redundant phrases and passive voice while preserving every factual claim and original intent.
2. Strengthen transitions and opening hook.
3. Return the revised draft followed by 3 concise bullets explaining the highest-impact edits made.

Draft:
{{draft_text}}"""
                )
            )
        ),
        StarterPromptPack(
            id = "pack_email",
            title = "Email & Comms",
            subtitle = "High-stakes follow-ups, tactful pushback, and crisp meeting recaps.",
            categoryLabel = "Comms",
            templates = listOf(
                StarterPromptTemplate(
                    id = "tpl_graceful_pushback",
                    title = "Tactful Scope Pushback",
                    description = "Declines or defers requests cleanly while preserving goodwill.",
                    labels = listOf("Comms", "Email"),
                    text = """Draft a warm, direct email to {{recipient_role}} pushing back on {{requested_item}}.

Reason / constraint: {{reason}}
Alternative I can offer: {{alternative_offer}}

Requirements:
- Acknowledge their goal in 1 sentence without over-apologizing.
- State the boundary clearly and present the concrete alternative with timeline.
- Keep under 130 words and end with a simple yes/no confirmation question."""
                ),
                StarterPromptTemplate(
                    id = "tpl_meeting_recap",
                    title = "Meeting Notes to Action Recap",
                    description = "Extracts decisions, owners, and deadlines from rough notes.",
                    labels = listOf("Comms", "Meetings"),
                    text = """Convert the raw meeting notes below into a scannable recap email for {{team_name}}.

Output format:
- **Summary** (2 sentences max)
- **Decisions Locked In** (bullets)
- **Action Items** (table: Task | Owner | Due Date)
- **Open Questions** (only items left unresolved)

Constraint: Do not invent owners or dates—mark missing ones as [TBD].

Raw notes:
{{meeting_notes}}"""
                )
            )
        ),
        StarterPromptPack(
            id = "pack_research",
            title = "Research & Analysis",
            subtitle = "Decision matrices, competitive teardowns, and structured synthesis.",
            categoryLabel = "Analysis",
            templates = listOf(
                StarterPromptTemplate(
                    id = "tpl_decision_matrix",
                    title = "Weighted Decision Matrix",
                    description = "Compares options objectively with trade-offs and red flags.",
                    labels = listOf("Analysis", "Strategy"),
                    text = """Act as a strategy analyst evaluating {{decision_topic}}.

Options to compare: {{options_list}}
Top evaluation criteria: {{criteria_list}}
Key constraint: {{primary_constraint}}

Output format:
1. Markdown comparison table scoring each option (1-5) against every criterion
2. Top 2 hidden risks or failure modes for each option
3. Clear recommendation with the exact condition that would flip the decision

Self-check: Verify every claim distinguishes established facts from assumptions."""
                ),
                StarterPromptTemplate(
                    id = "tpl_learn_fast",
                    title = "First-Principles Concept Deep Dive",
                    description = "Master any complex topic fast with mental models and quiz checks.",
                    labels = listOf("Analysis", "Learning"),
                    text = """Act as an expert tutor teaching {{topic}} to someone with background in {{current_background}}.

Structure the explanation as:
1. Core intuition in plain English (one concrete analogy)
2. How it actually works under the hood (step-by-step)
3. Top 3 common misconceptions and why people get tripped up
4. A 3-question self-check quiz (with hidden/separated answers) to verify understanding."""
                )
            )
        )
    )
}
