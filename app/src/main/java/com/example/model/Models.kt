package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class EngineType(
    val id: String,
    val label: String,
    val shortDesc: String,
    val fullLabel: String,
    val fullDesc: String
) {
    OFFLINE("offline", "Offline", "No API required", "Offline frameworks", "No API required · instant local rules"),
    FREELMAPI("freellmapi", "FreeLLMAPI", "Local gateway", "FreeLLMAPI Gateway", "Local OpenAI-compatible server"),
    OPENROUTER("openrouter", "OpenRouter", "Your key", "OpenRouter", "Your API key · free models available"),
    GEMINI("gemini", "Gemini", "Your key", "Google Gemini", "Your Gemini API key"),
    OPENAI("openai", "OpenAI", "Your key", "OpenAI", "Your OpenAI API key"),
    ANTHROPIC("anthropic", "Claude", "Your key", "Anthropic Claude", "Your Anthropic API key");

    companion object {
        fun fromId(id: String): EngineType = entries.find { it.id == id } ?: OFFLINE
    }
}

@Serializable
data class PromptFramework(
    val id: String,
    val name: String,
    val emoji: String,
    val tagline: String,
    val systemPrompt: String,
    val template: String,
    val isDefault: Boolean = false
)

@Serializable
data class TaskMode(
    val id: String,
    val name: String,
    val description: String,
    val instructions: String
)

@Serializable
enum class OptimizationIntensity(
    val id: String,
    val label: String,
    val description: String,
    val instructions: String
) {
    LIGHT(
        "light",
        "Light",
        "Small fixes only. Keeps your wording where it already works.",
        "Make only minimal changes. Keep the draft's wording, order and structure where they still work, and fix only what is unclear or missing."
    ),
    BALANCED(
        "balanced",
        "Balanced",
        "Clearer and more complete, without reorganizing it.",
        ""
    ),
    AGGRESSIVE(
        "aggressive",
        "Thorough",
        "Rewrite freely while keeping every requirement.",
        "You may restructure and rewrite the draft substantially, including its order and format, provided every requirement and every verbatim token in the original survives."
    );

    companion object {
        fun fromId(id: String): OptimizationIntensity = entries.find { it.id == id } ?: BALANCED
    }
}

@Serializable
data class TargetModelProfile(
    val id: String,
    val name: String,
    val systemGuidance: String,
    val offlineNote: String,
    val webUrl: String,
    /** Google Play ID of the assistant's own app; null when only its website is used. */
    val androidPackage: String? = null
)

@Serializable
data class PromptProfile(
    val id: String,
    val name: String,
    val instructions: String,
    val isBuiltIn: Boolean = true
)

@Serializable
data class PromptWorkflow(
    val id: String,
    val name: String,
    val steps: List<String>,
    val isDefault: Boolean = false
)

@Serializable
data class QuickAction(
    val id: String,
    val label: String,
    val description: String
)

@Serializable
data class LibraryEntry(
    val id: String,
    val title: String,
    val text: String,
    val original: String = "",
    val labels: List<String> = emptyList(),
    val framework: String = "",
    val engine: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class MemoryProject(
    val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class MemoryEntry(
    val id: String,
    val projectId: String,
    val title: String,
    val text: String,
    val type: String = "Note",
    val source: String = "",
    val isPrivate: Boolean = true,
    val isArchived: Boolean = false,
    val expiresAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class HistoryEntry(
    val id: String,
    val original: String,
    val optimized: String,
    val frameworkId: String,
    val frameworkName: String,
    val engineId: String,
    val score: Int? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class PromptVersion(
    val index: Int,
    val label: String,
    val text: String,
    val frameworkName: String,
    val engineLabel: String,
    val score: Int?,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class EmailStyleSample(
    val id: String,
    val name: String,
    val text: String,
    val selected: Boolean = true
)

@Serializable
data class EmailStylePreset(
    val id: String,
    val name: String,
    val instructions: String,
    val samples: List<EmailStyleSample> = emptyList()
)

/**
 * Hardware-backed API key bundle stored ONLY in Android Keystore via SecureKeyVault.
 * Never serialized into plain DataStore or logged.
 */
@Serializable
data class ProviderApiKeys(
    val freeLlmApiKey: String = "",
    val openAiApiKey: String = "",
    val anthropicApiKey: String = "",
    val geminiApiKey: String = "",
    val openRouterApiKey: String = ""
) {
    override fun toString(): String = "ProviderApiKeys(redacted)"
}

/** Swaps old defaults that providers retired for today's defaults, so saved settings keep working. */
fun ProviderSettings.withRetiredModelsReplaced(): ProviderSettings {
    val d = ProviderSettings()
    return copy(
        anthropicModel = if (anthropicModel == "claude-3-5-sonnet-20241022") d.anthropicModel else anthropicModel,
        openAiModel = if (openAiModel == "gpt-4o-mini") d.openAiModel else openAiModel,
        geminiModel = if (geminiModel == "gemini-2.5-flash") d.geminiModel else geminiModel
    )
}

/**
 * Non-secret provider routing settings safe for DataStore preferences.
 */
@Serializable
data class ProviderSettings(
    val freeLlmApiUrl: String = "http://127.0.0.1:31415",
    val freeLlmApiModel: String = "auto",
    val openAiModel: String = "gpt-6-luna",
    val anthropicModel: String = "claude-opus-5-5",
    val geminiModel: String = "gemini-3.5-flash-lite",
    val openRouterModel: String = "openrouter/auto",
    val timeoutSeconds: Int = 45
)

@Serializable
data class AppSettings(
    val themeId: String = "ink",
    val colorMode: String = "system",
    val fontStyleId: String = "sans",
    val fontScale: Float = 1.0f,
    val compactSpacing: Boolean = false,
    val emailEnabled: Boolean = false,
    val engineId: String = EngineType.OFFLINE.id,
    val defaultFrameworkId: String = "auto",
    val modeId: String = "auto",
    val intensityId: String = OptimizationIntensity.BALANCED.id,
    val targetProfileId: String = "",
    val activeProfileId: String = "",
    val outputLanguage: String = "Auto",
    val saveHistory: Boolean = true,
    val maskPiiBeforeSending: Boolean = true,
    val securePrivateMemoryScreen: Boolean = true,
    val hasCompletedOnboarding: Boolean = false,
    val firstLaunchEpochMs: Long = 0L,
    val completedOptimizationsCount: Int = 0,
    val lastReviewPromptEpochMs: Long = 0L,
    val reviewPromptCount: Int = 0,
    val provider: ProviderSettings = ProviderSettings()
)

enum class BackupConflictStrategy(val label: String, val description: String) {
    SKIP("Skip existing", "Keep your current Android entries untouched when IDs or titles match."),
    OVERWRITE("Overwrite", "Replace matching entries with the imported version."),
    KEEP_BOTH("Keep both", "Import conflicting items as new copies without losing either.")
}

data class SmartShareBanner(
    val text: String,
    val subject: String = "",
    val detectedAsEmail: Boolean
)
