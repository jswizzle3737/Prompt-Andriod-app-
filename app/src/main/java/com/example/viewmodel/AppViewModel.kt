package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PromptRepository
import com.example.domain.DiffSegment
import com.example.domain.EmailEngine
import com.example.domain.EmailTask
import com.example.domain.ExplanationChip
import com.example.domain.OptimizationRequest
import com.example.domain.PromptEngine
import com.example.domain.PromptScore
import com.example.domain.RewriteEvaluation
import com.example.domain.ScorerAndDiff
import com.example.domain.SecretsGuard
import com.example.model.AppSettings
import com.example.model.EmailStylePreset
import com.example.model.EngineType
import com.example.model.HistoryEntry
import com.example.model.LibraryEntry
import com.example.model.MemoryEntry
import com.example.model.MemoryProject
import com.example.model.OptimizationIntensity
import com.example.model.PromptFramework
import com.example.model.PromptVersion
import com.example.model.ProviderSettings
import com.example.network.AiProviderClient
import com.example.network.ProviderResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StudioUiState(
    val draft: String = "",
    val selectedFrameworkId: String = "auto",
    val selectedModeId: String = "auto",
    val selectedIntensity: OptimizationIntensity = OptimizationIntensity.BALANCED,
    val selectedTargetProfileId: String = "",
    val selectedProfileId: String = "",
    val outputLanguage: String = "Auto",
    val attachedMemoryIds: Set<String> = emptySet(),
    val isOptimizing: Boolean = false,
    val resultText: String = "",
    val resolvedFrameworkName: String = "",
    val resolvedFrameworkId: String = "",
    val usedEngineLabel: String = "",
    val score: PromptScore? = null,
    val evaluation: RewriteEvaluation? = null,
    val chips: List<ExplanationChip> = emptyList(),
    val diffSegments: List<DiffSegment> = emptyList(),
    val showDiff: Boolean = false,
    val versions: List<PromptVersion> = emptyList(),
    val activeVersionIndex: Int = -1,
    val detectedSecrets: List<String> = emptyList(),
    val statusNotice: String? = null,
    val errorMessage: String? = null
)

data class EmailStudioUiState(
    val activeStyleId: String = "professional",
    val incomingEmail: String = "",
    val notes: String = "",
    val draftOutput: String = "",
    val lastGeneratedDraft: String = "",
    val advisoryHints: List<String> = emptyList(),
    val learnedTraits: List<String> = emptyList(),
    val isGenerating: Boolean = false,
    val statusNotice: String? = null,
    val errorMessage: String? = null
)

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PromptRepository(application.applicationContext)
    private val providerClient = AiProviderClient()

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val frameworks: StateFlow<List<PromptFramework>> = repository.frameworks
    val library: StateFlow<List<LibraryEntry>> = repository.library
    val projects: StateFlow<List<MemoryProject>> = repository.projects
    val memories: StateFlow<List<MemoryEntry>> = repository.memories
    val history: StateFlow<List<HistoryEntry>> = repository.history
    val emailStyles: StateFlow<List<EmailStylePreset>> = repository.emailStyles

    private val _studio = MutableStateFlow(StudioUiState())
    val studio: StateFlow<StudioUiState> = _studio.asStateFlow()

    private val _email = MutableStateFlow(EmailStudioUiState())
    val email: StateFlow<EmailStudioUiState> = _email.asStateFlow()

    private val _connectionTestStatus = MutableStateFlow<String?>(null)
    val connectionTestStatus: StateFlow<String?> = _connectionTestStatus.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.loadAll()
            val saved = repository.getCurrentSettings()
            _studio.update {
                it.copy(
                    selectedFrameworkId = saved.defaultFrameworkId,
                    selectedModeId = saved.modeId,
                    selectedIntensity = OptimizationIntensity.fromId(saved.intensityId),
                    selectedTargetProfileId = saved.targetProfileId,
                    selectedProfileId = saved.activeProfileId,
                    outputLanguage = saved.outputLanguage
                )
            }
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    // --- Studio Actions ---
    fun updateDraft(text: String) {
        _studio.update {
            it.copy(
                draft = text,
                detectedSecrets = SecretsGuard.detectSecrets(text),
                errorMessage = null
            )
        }
    }

    fun redactDraftSecrets() {
        val current = _studio.value.draft
        val redacted = SecretsGuard.redactCredentials(current)
        _studio.update {
            it.copy(
                draft = redacted,
                detectedSecrets = SecretsGuard.detectSecrets(redacted),
                statusNotice = "Recognized credentials redacted locally."
            )
        }
    }

    fun clearStudio() {
        _studio.update {
            it.copy(
                draft = "",
                resultText = "",
                score = null,
                evaluation = null,
                chips = emptyList(),
                diffSegments = emptyList(),
                versions = emptyList(),
                activeVersionIndex = -1,
                detectedSecrets = emptyList(),
                statusNotice = null,
                errorMessage = null
            )
        }
    }

    fun selectFramework(id: String) {
        _studio.update { it.copy(selectedFrameworkId = id) }
    }

    fun selectMode(id: String) {
        _studio.update { it.copy(selectedModeId = id) }
    }

    fun selectIntensity(intensity: OptimizationIntensity) {
        _studio.update { it.copy(selectedIntensity = intensity) }
    }

    fun selectTargetProfile(id: String) {
        _studio.update { it.copy(selectedTargetProfileId = id) }
    }

    fun selectProfile(id: String) {
        _studio.update { it.copy(selectedProfileId = id) }
    }

    fun selectOutputLanguage(lang: String) {
        _studio.update { it.copy(outputLanguage = lang) }
    }

    fun toggleDiffView() {
        _studio.update { it.copy(showDiff = !it.showDiff) }
    }

    fun selectVersion(index: Int) {
        val st = _studio.value
        val version = st.versions.getOrNull(index) ?: return
        _studio.update {
            it.copy(
                activeVersionIndex = index,
                resultText = version.text,
                diffSegments = ScorerAndDiff.computeWordDiff(st.draft, version.text)
            )
        }
    }

    fun toggleAttachedMemory(entryId: String) {
        _studio.update { st ->
            val next = st.attachedMemoryIds.toMutableSet()
            if (entryId in next) {
                next.remove(entryId)
            } else {
                if (next.size >= 3) {
                    showToast("Attach up to 3 memory excerpts at once.")
                    return@update st
                }
                next.add(entryId)
            }
            st.copy(attachedMemoryIds = next)
        }
    }

    fun loadTextIntoStudio(text: String) {
        updateDraft(text)
        showToast("Loaded into Optimizer Studio")
    }

    fun runOptimize(quickActionId: String? = null, customInstruction: String = "") {
        val state = _studio.value
        val trimmed = state.draft.trim()
        if (trimmed.isEmpty()) {
            _studio.update { it.copy(errorMessage = "Enter a draft prompt first.") }
            return
        }
        val currentSettings = settings.value
        val engine = EngineType.fromId(currentSettings.engineId)
        val attached = memories.value.filter { it.id in state.attachedMemoryIds && !it.isPrivate }.take(3)
        val request = OptimizationRequest(
            draft = trimmed,
            frameworkId = state.selectedFrameworkId,
            modeId = state.selectedModeId,
            intensity = state.selectedIntensity,
            targetProfileId = state.selectedTargetProfileId,
            profileId = state.selectedProfileId,
            quickActionId = quickActionId,
            customInstruction = customInstruction,
            outputLanguage = state.outputLanguage,
            attachedMemories = attached
        )

        viewModelScope.launch {
            _studio.update { it.copy(isOptimizing = true, errorMessage = null, statusNotice = null) }

            val allFrameworks = frameworks.value
            val (outputText, resolvedFw, engineLabel, notice) = if (engine == EngineType.OFFLINE) {
                val (localOut, fw) = PromptEngine.generateOfflineOptimization(request, allFrameworks)
                QuadResult(localOut, fw, EngineType.OFFLINE.label, null)
            } else {
                val (sysPrompt, userMsg, fw) = PromptEngine.buildProviderPrompts(request, allFrameworks)
                when (val res = providerClient.generate(engine, currentSettings.provider, sysPrompt, userMsg, currentSettings.maskPiiBeforeSending)) {
                    is ProviderResult.Success -> {
                        val maskNote = if (res.maskedCount) "Sensitive details were masked before sending and restored locally." else null
                        QuadResult(res.text, fw, engine.label, maskNote)
                    }
                    is ProviderResult.Error -> {
                        val (fallbackOut, fallbackFw) = PromptEngine.generateOfflineOptimization(request, allFrameworks)
                        QuadResult(
                            fallbackOut,
                            fallbackFw,
                            "Offline (Fallback)",
                            "Provider unavailable (${res.message}). Used offline ${fallbackFw.name} fallback."
                        )
                    }
                }
            }

            val signals = if (engineLabel.startsWith("Offline")) PromptEngine.analyzePromptSignals(trimmed) else null
            val score = ScorerAndDiff.scorePrompt(outputText, resolvedFw.id)
            val evaluation = ScorerAndDiff.evaluateRewrite(trimmed, outputText)
            val chips = PromptEngine.buildExplanationChips(resolvedFw.id, state.selectedTargetProfileId, signals?.signal)
            val diff = ScorerAndDiff.computeWordDiff(trimmed, outputText)

            val existingVersions = if (state.versions.isEmpty()) {
                listOf(
                    PromptVersion(
                        index = 0,
                        label = "Original",
                        text = trimmed,
                        frameworkName = "Draft",
                        engineLabel = "Original",
                        score = ScorerAndDiff.scorePrompt(trimmed, resolvedFw.id).score
                    )
                )
            } else state.versions

            val nextIndex = existingVersions.size
            val newVersion = PromptVersion(
                index = nextIndex,
                label = "v$nextIndex · ${quickActionId?.replaceFirstChar { it.uppercase() } ?: resolvedFw.name}",
                text = outputText,
                frameworkName = resolvedFw.name,
                engineLabel = engineLabel,
                score = score.score
            )
            val updatedVersions = (existingVersions + newVersion).takeLast(13)

            _studio.update {
                it.copy(
                    isOptimizing = false,
                    resultText = outputText,
                    resolvedFrameworkName = resolvedFw.name,
                    resolvedFrameworkId = resolvedFw.id,
                    usedEngineLabel = engineLabel,
                    score = score,
                    evaluation = evaluation,
                    chips = chips,
                    diffSegments = diff,
                    versions = updatedVersions,
                    activeVersionIndex = updatedVersions.lastIndex,
                    statusNotice = notice
                )
            }

            if (currentSettings.saveHistory) {
                repository.recordHistory(
                    original = trimmed,
                    optimized = outputText,
                    frameworkId = resolvedFw.id,
                    frameworkName = resolvedFw.name,
                    engineId = engineLabel,
                    score = score.score
                )
            }
        }
    }

    fun runWorkflow(workflowId: String) {
        val workflow = PromptEngine.DEFAULT_WORKFLOWS.find { it.id == workflowId } ?: return
        val initial = _studio.value.draft.trim()
        if (initial.isEmpty()) {
            _studio.update { it.copy(errorMessage = "Enter a draft prompt to run a workflow.") }
            return
        }
        viewModelScope.launch {
            _studio.update { it.copy(isOptimizing = true, errorMessage = null) }
            var currentText = initial
            var lastFw = frameworks.value.first()
            for (step in workflow.steps) {
                val req = OptimizationRequest(
                    draft = currentText,
                    frameworkId = _studio.value.selectedFrameworkId,
                    modeId = _studio.value.selectedModeId,
                    intensity = _studio.value.selectedIntensity,
                    targetProfileId = _studio.value.selectedTargetProfileId,
                    profileId = _studio.value.selectedProfileId,
                    quickActionId = step,
                    outputLanguage = _studio.value.outputLanguage
                )
                val (next, fw) = PromptEngine.generateOfflineOptimization(req, frameworks.value)
                currentText = next
                lastFw = fw
            }
            val score = ScorerAndDiff.scorePrompt(currentText, lastFw.id)
            val evaluation = ScorerAndDiff.evaluateRewrite(initial, currentText)
            val diff = ScorerAndDiff.computeWordDiff(initial, currentText)
            val chips = PromptEngine.buildExplanationChips(lastFw.id, _studio.value.selectedTargetProfileId, null)
            _studio.update { st ->
                val base = st.versions.ifEmpty {
                    listOf(PromptVersion(0, "Original", initial, "Draft", "Original", null))
                }
                val v = PromptVersion(base.size, "Workflow · ${workflow.name}", currentText, lastFw.name, "Workflow", score.score)
                val all = (base + v).takeLast(13)
                st.copy(
                    isOptimizing = false,
                    resultText = currentText,
                    resolvedFrameworkName = lastFw.name,
                    resolvedFrameworkId = lastFw.id,
                    usedEngineLabel = "Workflow (${workflow.steps.size} steps)",
                    score = score,
                    evaluation = evaluation,
                    chips = chips,
                    diffSegments = diff,
                    versions = all,
                    activeVersionIndex = all.lastIndex,
                    statusNotice = "Completed workflow: ${workflow.steps.joinToString(" → ")}"
                )
            }
        }
    }

    // --- Library ---
    fun saveCurrentToLibrary(title: String, labels: String) {
        val st = _studio.value
        val body = st.resultText.ifBlank { st.draft }.trim()
        if (body.isEmpty()) return
        viewModelScope.launch {
            repository.saveLibraryEntry(
                title = title,
                text = body,
                original = st.draft,
                labelsInput = labels,
                framework = st.resolvedFrameworkName,
                engine = st.usedEngineLabel
            )
            showToast("Saved to Prompt Library")
        }
    }

    fun addLibraryPrompt(title: String, text: String, labels: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.saveLibraryEntry(title = title, text = text, labelsInput = labels)
            showToast("Prompt added to Library")
        }
    }

    fun updateLibraryPrompt(id: String, title: String, text: String, labels: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.updateLibraryEntry(id, title, text, labels)
            showToast("Prompt updated")
        }
    }

    fun toggleFavorite(id: String) {
        viewModelScope.launch { repository.toggleFavoriteLibraryEntry(id) }
    }

    fun deleteLibraryPrompt(id: String) {
        viewModelScope.launch {
            repository.deleteLibraryEntry(id)
            showToast("Prompt deleted")
        }
    }

    // --- Project Memory ---
    fun createProject(name: String, onError: (String) -> Unit) {
        viewModelScope.launch {
            repository.createMemoryProject(name)
                .onSuccess { showToast("Project \"${it.name}\" created") }
                .onFailure { onError(it.message ?: "Could not create project") }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteMemoryProject(projectId)
            _studio.update { st ->
                val validIds = memories.value.map { it.id }.toSet()
                st.copy(attachedMemoryIds = st.attachedMemoryIds.intersect(validIds))
            }
            showToast("Project deleted")
        }
    }

    fun addMemory(projectId: String, title: String, text: String, type: String, isPrivate: Boolean, onError: (String) -> Unit) {
        viewModelScope.launch {
            repository.addMemoryEntry(projectId, title, text, type, isPrivate)
                .onSuccess { showToast("Memory entry saved") }
                .onFailure { onError(it.message ?: "Could not save memory") }
        }
    }

    fun toggleMemoryPrivacy(entryId: String) {
        viewModelScope.launch {
            repository.toggleMemoryPrivacy(entryId)
            val entry = memories.value.find { it.id == entryId }
            if (entry?.isPrivate == true) {
                _studio.update { it.copy(attachedMemoryIds = it.attachedMemoryIds - entryId) }
            }
        }
    }

    fun deleteMemory(entryId: String) {
        viewModelScope.launch {
            repository.deleteMemoryEntry(entryId)
            _studio.update { it.copy(attachedMemoryIds = it.attachedMemoryIds - entryId) }
        }
    }

    // --- Email Studio ---
    fun selectEmailStyle(styleId: String) {
        _email.update { it.copy(activeStyleId = styleId) }
    }

    fun updateEmailIncoming(text: String) {
        _email.update {
            it.copy(
                incomingEmail = text,
                advisoryHints = EmailEngine.checkEmail(text, it.draftOutput, it.notes),
                errorMessage = null
            )
        }
    }

    fun updateEmailNotes(text: String) {
        _email.update {
            it.copy(
                notes = text,
                advisoryHints = EmailEngine.checkEmail(it.incomingEmail, it.draftOutput, text),
                errorMessage = null
            )
        }
    }

    fun updateEmailDraft(text: String) {
        _email.update {
            val learned = EmailEngine.styleFromEdit(it.lastGeneratedDraft, text)
            it.copy(
                draftOutput = text,
                advisoryHints = EmailEngine.checkEmail(it.incomingEmail, text, it.notes),
                learnedTraits = learned
            )
        }
    }

    fun saveEmailStyleInstructions(styleId: String, instructions: String) {
        val preset = emailStyles.value.find { it.id == styleId } ?: return
        viewModelScope.launch {
            repository.saveEmailStyle(preset.copy(instructions = instructions.trim().take(3000)))
            showToast("Saved ${preset.name} writing style")
        }
    }

    fun applyLearnedEmailTrait(trait: String) {
        val st = _email.value
        val preset = emailStyles.value.find { it.id == st.activeStyleId } ?: return
        val merged = EmailEngine.mergeStyleTraits(preset.instructions, listOf(trait))
        viewModelScope.launch {
            repository.saveEmailStyle(preset.copy(instructions = merged))
            _email.update { it.copy(learnedTraits = it.learnedTraits - trait) }
            showToast("Added preference to ${preset.name} style")
        }
    }

    fun runEmailTask(task: EmailTask) {
        val st = _email.value
        val preset = emailStyles.value.find { it.id == st.activeStyleId } ?: EmailEngine.DEFAULT_STYLE_PRESETS.first()
        if ((task == EmailTask.REPLY || task == EmailTask.SUMMARY) && st.incomingEmail.isBlank()) {
            _email.update { it.copy(errorMessage = "Paste the incoming email first.") }
            return
        }
        if (task == EmailTask.COMPOSE && st.notes.isBlank()) {
            _email.update { it.copy(errorMessage = "Enter a short brief for the email you want to write.") }
            return
        }
        if (task in setOf(EmailTask.POLISH, EmailTask.SHORTER, EmailTask.FORMAL, EmailTask.FRIENDLY) && st.draftOutput.isBlank()) {
            _email.update { it.copy(errorMessage = "Generate or paste a draft first.") }
            return
        }

        val currentSettings = settings.value
        val engine = EngineType.fromId(currentSettings.engineId)

        viewModelScope.launch {
            _email.update { it.copy(isGenerating = true, errorMessage = null, statusNotice = null) }
            val (resultText, notice) = if (engine == EngineType.OFFLINE) {
                EmailEngine.generateOfflineEmail(task, st.incomingEmail, st.notes, st.draftOutput, preset) to
                    "Generated locally (${preset.name} style)"
            } else {
                val payload = EmailEngine.buildProviderTask(task, st.incomingEmail, st.notes, st.draftOutput, preset)
                when (val res = providerClient.generate(engine, currentSettings.provider, payload.systemPrompt, payload.userMessage, currentSettings.maskPiiBeforeSending)) {
                    is ProviderResult.Success -> res.text to "Generated via ${engine.label} (${preset.name} style)"
                    is ProviderResult.Error -> {
                        EmailEngine.generateOfflineEmail(task, st.incomingEmail, st.notes, st.draftOutput, preset) to
                            "Provider unavailable (${res.message}). Used local email helper."
                    }
                }
            }
            _email.update {
                it.copy(
                    isGenerating = false,
                    draftOutput = resultText,
                    lastGeneratedDraft = resultText,
                    advisoryHints = EmailEngine.checkEmail(it.incomingEmail, resultText, it.notes),
                    learnedTraits = emptyList(),
                    statusNotice = notice
                )
            }
        }
    }

    fun clearEmailWorkspace() {
        _email.update {
            it.copy(
                incomingEmail = "",
                notes = "",
                draftOutput = "",
                lastGeneratedDraft = "",
                advisoryHints = emptyList(),
                learnedTraits = emptyList(),
                statusNotice = null,
                errorMessage = null
            )
        }
    }

    // --- Settings & Frameworks CRUD ---
    fun setTheme(themeId: String) {
        viewModelScope.launch { repository.updateSettings { it.copy(themeId = themeId) } }
    }

    fun setEngine(engine: EngineType) {
        viewModelScope.launch { repository.updateSettings { it.copy(engineId = engine.id) } }
    }

    fun setAdvancedMode(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(advancedMode = enabled) } }
    }

    fun setSaveHistory(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(saveHistory = enabled) } }
    }

    fun setMaskPii(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(maskPiiBeforeSending = enabled) } }
    }

    fun saveProviderSettings(provider: ProviderSettings) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(provider = provider) }
            showToast("Provider settings saved")
        }
    }

    fun testProviderConnection(engine: EngineType, provider: ProviderSettings) {
        viewModelScope.launch {
            _connectionTestStatus.value = "Testing ${engine.label}…"
            when (val res = providerClient.testConnection(engine, provider)) {
                is ProviderResult.Success -> _connectionTestStatus.value = "Connected: ${res.text.take(80)}"
                is ProviderResult.Error -> _connectionTestStatus.value = "Failed: ${res.message}"
            }
        }
    }

    fun upsertCustomFramework(framework: PromptFramework) {
        viewModelScope.launch {
            repository.upsertFramework(framework)
            showToast("Saved framework \"${framework.name}\"")
        }
    }

    fun deleteFramework(id: String) {
        viewModelScope.launch {
            repository.deleteFramework(id)
            showToast("Framework removed")
        }
    }

    fun resetDefaultFrameworks() {
        viewModelScope.launch {
            repository.resetFrameworks()
            showToast("Default frameworks restored")
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            showToast("Prompt history cleared")
        }
    }

    private data class QuadResult(
        val text: String,
        val framework: PromptFramework,
        val engineLabel: String,
        val notice: String?
    )
}
