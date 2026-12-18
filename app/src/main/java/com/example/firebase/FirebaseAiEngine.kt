package com.example.firebase

import android.util.Log
import com.example.domain.ClarifyingQuestion
import com.example.domain.PromptVariantDraft
import com.example.domain.SecretsGuard
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FirebaseAiEngine"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class FirebaseAiStreamResult(
    val text: String,
    val modelUsed: String,
    val maskedPii: Boolean
)

/**
 * Built-in zero-setup Gemini AI engine powered by Firebase AI Logic (`Firebase.ai`).
 * Uses `gemini-4-hydrogen` (ThinkingLevel.LOW) by default with automatic split-timeout failover
 * to `gemini-3.5-flash-lite` (ThinkingLevel.MINIMAL) on transient availability errors.
 */
class FirebaseAiEngine {

    private val clarifySchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "Short snake_case identifier"),
                        "question" to Schema.string(description = "Concise clarifying question under 16 words"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "3 to 4 short quick-select answer labels under 6 words each"
                        )
                    )
                ),
                description = "2 to 3 highest-impact clarifying questions to sharpen the user's rough prompt"
            )
        )
    )

    private val variantsSchema = Schema.obj(
        properties = mapOf(
            "variants" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(description = "concise, structured, or reasoning"),
                        "styleLabel" to Schema.string(description = "Concise, Structured, or Deep Reasoning"),
                        "summary" to Schema.string(description = "One short sentence explaining this variant's angle"),
                        "prompt" to Schema.string(description = "The complete optimized prompt text ready to copy")
                    )
                ),
                description = "Exactly 3 competing prompt rewrites: Concise, Structured, and Deep Reasoning"
            )
        )
    )

    private fun buildTextModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemPrompt) },
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun buildStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryClarifyModel by lazy {
        buildStructuredModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, clarifySchema, maxTokens = 4096)
    }

    private val fallbackClarifyModel by lazy {
        buildStructuredModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, clarifySchema, maxTokens = 4096)
    }

    private val primaryVariantsModel by lazy {
        buildStructuredModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, variantsSchema, maxTokens = 8192)
    }

    private val fallbackVariantsModel by lazy {
        buildStructuredModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, variantsSchema, maxTokens = 8192)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (model: GenerativeModel, modelLabel: String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primary, "Built-in Gemini")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL_NAME", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL_NAME", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            block(fallback, "Built-in Gemini Lite")
        }
    }

    /**
     * Streams a live optimization or email reply from Firebase AI Logic with pre-flight PII redaction
     * and automatic split-timeout failover.
     */
    suspend fun streamCompletion(
        systemPrompt: String,
        userPrompt: String,
        maskPiiBeforeSending: Boolean,
        onDelta: (accumulated: String) -> Unit
    ): FirebaseAiStreamResult {
        val masked = if (maskPiiBeforeSending) {
            SecretsGuard.maskSensitive(userPrompt)
        } else {
            null
        }
        val safeUserPrompt = masked?.text ?: userPrompt
        val didMask = masked?.changed == true

        val primary = buildTextModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, systemPrompt)
        val fallback = buildTextModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, systemPrompt)

        val (text, modelLabel) = runWithFallback(primary, fallback) { model, label ->
            val accumulated = StringBuilder()
            model.generateContentStream(safeUserPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    val current = accumulated.toString()
                    onDelta(masked?.restore?.invoke(current) ?: current)
                }
            }
            val finalRaw = accumulated.toString().trim()
            (masked?.restore?.invoke(finalRaw) ?: finalRaw) to label
        }

        if (text.isBlank()) {
            throw IllegalStateException("Built-in Gemini returned an empty response.")
        }
        return FirebaseAiStreamResult(text = text, modelUsed = modelLabel, maskedPii = didMask)
    }

    /**
     * Generates 2 to 3 targeted clarifying questions in structured JSON to resolve ambiguity before rewriting.
     */
    suspend fun generateClarifyingQuestions(
        draft: String,
        maskPiiBeforeSending: Boolean
    ): List<ClarifyingQuestion> {
        val masked = if (maskPiiBeforeSending) SecretsGuard.maskSensitive(draft) else null
        val safeDraft = masked?.text ?: draft
        val prompt = buildString {
            appendLine("You are a senior prompt engineering coach.")
            appendLine("Read the user's rough prompt below and ask 2 to 3 crisp clarifying questions that would most improve the rewrite (e.g., audience, output format, constraints, or tone).")
            appendLine("Keep each question concise and provide 3 to 4 short quick-select options per question.")
            appendLine()
            appendLine("Rough prompt:")
            appendLine(safeDraft)
        }

        val jsonText = runWithFallback(primaryClarifyModel, fallbackClarifyModel) { model, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Clarify returned an empty response.")
        }

        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("questions")
        val results = mutableListOf<ClarifyingQuestion>()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val id = item.optString("id", "q_${i + 1}").ifBlank { "q_${i + 1}" }
            val q = item.optString("question", "").trim()
            val optsArr = item.optJSONArray("options")
            val opts = buildList {
                if (optsArr != null) {
                    for (j in 0 until optsArr.length()) {
                        val opt = optsArr.optString(j, "").trim()
                        if (opt.isNotEmpty()) add(opt)
                    }
                }
            }
            if (q.isNotEmpty()) {
                results.add(ClarifyingQuestion(id = id, question = q, options = opts.take(4)))
            }
        }
        return results.take(3)
    }

    /**
     * Generates 3 competing prompt variants (Concise, Structured, Deep Reasoning) in structured JSON.
     */
    suspend fun generatePromptVariants(
        draft: String,
        contextInstructions: String,
        maskPiiBeforeSending: Boolean
    ): Pair<List<PromptVariantDraft>, String> {
        val maskedDraft = if (maskPiiBeforeSending) SecretsGuard.maskSensitive(draft) else null
        val maskedCtx = if (maskPiiBeforeSending && contextInstructions.isNotBlank()) {
            SecretsGuard.maskSensitive(contextInstructions)
        } else null
        val safeDraft = maskedDraft?.text ?: draft
        val safeContext = maskedCtx?.text ?: contextInstructions

        val prompt = buildString {
            appendLine("You are an expert prompt optimizer. Rewrite the user's rough prompt into 3 distinct, high-craft competing variants:")
            appendLine("1. id='concise', styleLabel='Concise': Tight, direct, zero fluff, maximum signal-to-token ratio.")
            appendLine("2. id='structured', styleLabel='Structured': Explicit expert role, context, deliverable format, constraints, and success criteria.")
            appendLine("3. id='reasoning', styleLabel='Deep Reasoning': Step-by-step decomposition, edge-case analysis, and a final self-verification pass.")
            appendLine("Preserve every requirement, URL, placeholder {{var}}, and literal from the rough prompt.")
            if (safeContext.isNotBlank()) {
                appendLine()
                appendLine("Additional user constraints & context:")
                appendLine(safeContext)
            }
            appendLine()
            appendLine("Rough prompt:")
            appendLine(safeDraft)
        }

        val (jsonText, modelLabel) = runWithFallback(primaryVariantsModel, fallbackVariantsModel) { model, label ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString() to label
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Variant generator returned an empty response.")
        }

        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("variants")
        val variants = mutableListOf<PromptVariantDraft>()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val id = item.optString("id", "variant_${i + 1}")
            val styleLabel = item.optString("styleLabel", "Variant ${i + 1}").trim()
            val summary = item.optString("summary", "").trim()
            val rawRewritten = item.optString("prompt", "").trim()
            val rewritten = maskedDraft?.restore?.invoke(rawRewritten) ?: rawRewritten
            if (rewritten.isNotEmpty()) {
                variants.add(
                    PromptVariantDraft(
                        id = id,
                        styleLabel = styleLabel,
                        summary = summary,
                        text = rewritten
                    )
                )
            }
        }
        if (variants.isEmpty()) {
            throw IllegalStateException("No prompt variants were returned.")
        }
        return variants.take(3) to modelLabel
    }
}
