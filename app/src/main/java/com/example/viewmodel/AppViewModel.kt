package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BackupMergePreview
import com.example.data.ImportSummary
import com.example.data.PromptRepository
import com.example.domain.ClarifyingQuestion
import com.example.domain.DiffSegment
import com.example.domain.DiffStats
import com.example.domain.DiffViewMode
import com.example.domain.EmailEngine
import com.example.domain.EmailTask
import com.example.domain.ExplanationChip
import com.example.domain.LineDiffRow
import com.example.domain.OptimizationRequest
import com.example.domain.PromptAnalyticsSummary
import com.example.domain.PromptCoachingEngine
import com.example.domain.PromptEngine
import com.example.domain.PromptScore
import com.example.domain.PromptVariantOption
import com.example.domain.RewriteEvaluation
import com.example.domain.ScorerAndDiff
import com.example.domain.SecretsGuard
import com.example.domain.SmartShareDetector
import com.example.domain.StarterPromptPack
import com.example.domain.StarterPromptTemplate
import com.example.domain.TraitResult
import com.example.ui.theme.ColorMode
import com.example.ui.theme.findPalette
import com.example.ui.theme.legacyThemeIsDark
import com.example.model.AppSettings
import com.example.model.BackupConflictStrategy
import com.example.model.EmailStylePreset
import com.example.model.EngineType
import com.example.model.HistoryEntry
import com.example.model.LibraryEntry
import com.example.model.MemoryEntry
import com.example.model.MemoryProject
import com.example.model.OptimizationIntensity
import com.example.model.PromptFramework
import com.example.model.PromptVersion
import com.example.model.PromptWorkflow
import com.example.model.ProviderApiKeys
import com.example.model.ProviderSettings
import com.example.model.SmartShareBanner
import com.example.network.AiProviderClient
import com.example.network.ProviderResult
import com.example.network.StreamEvent
import com.example.review.InAppReviewPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class StudioUiState(
    val draft: String = "",
    val originalDraftBeforeResult: String = "",
    val selectedFrameworkId: String = "auto",
    val selectedModeId: String = "auto",
    val selectedIntensity: OptimizationIntensity = OptimizationIntensity.BALANCED,
    val selectedTargetProfileId: String = "",
    val selectedProfileId: String = "",
    val outputLanguage: String = "Auto",
    val attachedMemoryIds: Set<String> = emptySet(),
    val isOptimizing: Boolean = false,
    val isStreaming: Boolean = false,
    val resultText: String = "",
    val resolvedFrameworkName: String = "",
    val resolvedFrameworkId: String = "",
    val usedEngineLabel: String = "",
    val score: PromptScore? = null,
    val originalScore: PromptScore? = null,
    val evaluation: RewriteEvaluation? = null,
    val chips: List<ExplanationChip> = emptyList(),
    val diffSegments: List<DiffSegment> = emptyList(),
    val diffStats: DiffStats? = null,
    val sideBySideRows: List<LineDiffRow> = emptyList(),
    val diffViewMode: DiffViewMode = DiffViewMode.FINAL,
    val versions: List<PromptVersion> = emptyList(),
    val activeVersionIndex: Int = -1,
    val detectedSecrets: List<String> = emptyList(),
    val lastMaskedPii: Boolean = false,
    val canFallbackOffline: Boolean = false,
    val pendingFallbackQuickActionId: String? = null,
    val pendingFallbackInstruction: String = "",
    val clarifyingQuestions: List<ClarifyingQuestion> = emptyList(),
    val isLoadingClarify: Boolean = false,
    val showClarifyHint: Boolean = false,
    val variants: List<PromptVariantOption> = emptyList(),
    val isLoadingVariants: Boolean = false,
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
    val isStreaming: Boolean = false,
    val canFallbackOffline: Boolean = false,
    val pendingFallbackTask: EmailTask? = null,
    val lastMaskedPii: Boolean = false,
    val statusNotice: String? = null,
    val errorMessage: String? = null
)

class AppViewModel(
    private val repository: PromptRepository,
    private val savedStateHandle: SavedStateHandle,
    private val providerClient: AiProviderClient = AiProviderClient()
) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val apiKeys: StateFlow<ProviderApiKeys> = repository.apiKeys

    val frameworks: StateFlow<List<PromptFramework>> = repository.frameworks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PromptEngine.DEFAULT_FRAMEWORKS)

    val library: StateFlow<List<LibraryEntry>> = repository.library
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val projects: StateFlow<List<MemoryProject>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntry>> = repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryEntry>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val emailStyles: StateFlow<List<EmailStylePreset>> = repository.emailStyles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EmailEngine.DEFAULT_STYLE_PRESETS)

    val workflows: StateFlow<List<PromptWorkflow>> = repository.workflows
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PromptEngine.DEFAULT_WORKFLOWS)

    val analytics: StateFlow<PromptAnalyticsSummary> = combine(history, library, memories) { hist, lib, mem ->
        withContext(Dispatchers.Default) {
            PromptCoachingEngine.computeAnalytics(hist, lib.size, mem.size)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PromptAnalyticsSummary(0, null, null, 0, 0, 0, emptyList(), emptyList())
    )

    // --- FTS4 Search State (Off-Main-Thread via Room FTS4) ---
    private val _libraryQuery = MutableStateFlow("")
    val libraryQuery: StateFlow<String> = _libraryQuery.asStateFlow()

    private val _libraryLabelFilter = MutableStateFlow("")
    val libraryLabelFilter: StateFlow<String> = _libraryLabelFilter.asStateFlow()

    private val _filteredLibrary = MutableStateFlow<List<LibraryEntry>>(emptyList())
    val filteredLibrary: StateFlow<List<LibraryEntry>> = _filteredLibrary.asStateFlow()

    private val _memoryProjectFilter = MutableStateFlow("")
    val memoryProjectFilter: StateFlow<String> = _memoryProjectFilter.asStateFlow()

    private val _memoryQuery = MutableStateFlow("")
    val memoryQuery: StateFlow<String> = _memoryQuery.asStateFlow()

    private val _filteredMemories = MutableStateFlow<List<MemoryEntry>>(emptyList())
    val filteredMemories: StateFlow<List<MemoryEntry>> = _filteredMemories.asStateFlow()

    // --- Zero-Loss Partial {{variable}} Inputs ---
    private val _templateVarDrafts = MutableStateFlow<Map<String, Map<String, String>>>(emptyMap())
    val templateVarDrafts: StateFlow<Map<String, Map<String, String>>> = _templateVarDrafts.asStateFlow()

    // --- Smart Share Routing Banner ---
    private val _smartShareBanner = MutableStateFlow<SmartShareBanner?>(null)
    val smartShareBanner: StateFlow<SmartShareBanner?> = _smartShareBanner.asStateFlow()

    private val _pendingNavRoute = MutableStateFlow<String?>(null)
    val pendingNavRoute: StateFlow<String?> = _pendingNavRoute.asStateFlow()

    // --- Core Feature UI State ---
    private val _studio = MutableStateFlow(
        StudioUiState(
            draft = savedStateHandle.get<String>(KEY_STUDIO_DRAFT).orEmpty()
        )
    )
    val studio: StateFlow<StudioUiState> = _studio.asStateFlow()

    private val _email = MutableStateFlow(
        EmailStudioUiState(
            incomingEmail = savedStateHandle.get<String>(KEY_EMAIL_INCOMING).orEmpty(),
            notes = savedStateHandle.get<String>(KEY_EMAIL_NOTES).orEmpty(),
            draftOutput = savedStateHandle.get<String>(KEY_EMAIL_OUTPUT).orEmpty()
        )
    )
    val email: StateFlow<EmailStudioUiState> = _email.asStateFlow()

    private val _connectionTestStatus = MutableStateFlow<String?>(null)
    val connectionTestStatus: StateFlow<String?> = _connectionTestStatus.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    /** True once after loaded text replaced existing work, so the screen can offer Undo. */
    private val _draftReplaced = MutableStateFlow(false)
    val draftReplaced: StateFlow<Boolean> = _draftReplaced.asStateFlow()

    private val _pendingInAppReview = MutableStateFlow(false)
    val pendingInAppReview: StateFlow<Boolean> = _pendingInAppReview.asStateFlow()

    private var studioStreamJob: Job? = null
    private var versionSelectJob: Job? = null
    private var clarifyJob: Job? = null
    private var variantsJob: Job? = null
    private var emailStreamJob: Job? = null
    private var studioDraftSaveJob: Job? = null
    private var emailDraftSaveJob: Job? = null
    private var templateVarsSaveJob: Job? = null

    private var userModifiedFramework = false
    private var userModifiedMode = false
    private var userModifiedIntensity = false
    private var userModifiedTargetProfile = false
    private var userModifiedProfile = false
    private var userModifiedLanguage = false

    private val restoreJob: Job

    init {
        restoreJob = viewModelScope.launch {
            repository.initialize()
            val saved = repository.getCurrentSettings()

            val persistedStudio = repository.loadDraft(KEY_STUDIO_DRAFT)
            val persistedIncoming = repository.loadDraft(KEY_EMAIL_INCOMING)
            val persistedNotes = repository.loadDraft(KEY_EMAIL_NOTES)
            val persistedEmailOut = repository.loadDraft(KEY_EMAIL_OUTPUT)

            val rawVars = savedStateHandle.get<String>(KEY_TEMPLATE_VARS)
                ?.ifBlank { null }
                ?: repository.loadDraft(KEY_TEMPLATE_VARS)
            if (rawVars.isNotBlank() && _templateVarDrafts.value.isEmpty()) {
                val _ = runCatching {
                    _templateVarDrafts.value = json.decodeFromString<Map<String, Map<String, String>>>(rawVars)
                }
            }

            _studio.update {
                val finalDraft = it.draft.ifBlank { persistedStudio }
                it.copy(
                    draft = finalDraft,
                    detectedSecrets = SecretsGuard.detectSecrets(finalDraft),
                    showClarifyHint = PromptCoachingEngine.shouldSuggestClarify(finalDraft),
                    selectedFrameworkId = if (userModifiedFramework) it.selectedFrameworkId else saved.defaultFrameworkId,
                    selectedModeId = if (userModifiedMode) it.selectedModeId else saved.modeId,
                    selectedIntensity = if (userModifiedIntensity) it.selectedIntensity else OptimizationIntensity.fromId(saved.intensityId),
                    selectedTargetProfileId = if (userModifiedTargetProfile) it.selectedTargetProfileId else saved.targetProfileId,
                    selectedProfileId = if (userModifiedProfile) it.selectedProfileId else saved.activeProfileId,
                    outputLanguage = if (userModifiedLanguage) it.outputLanguage else saved.outputLanguage
                )
            }
            _email.update {
                val finalIncoming = it.incomingEmail.ifBlank { persistedIncoming }
                val finalNotes = it.notes.ifBlank { persistedNotes }
                val finalEmailOut = it.draftOutput.ifBlank { persistedEmailOut }
                it.copy(
                    incomingEmail = finalIncoming,
                    notes = finalNotes,
                    draftOutput = finalEmailOut,
                    advisoryHints = EmailEngine.checkEmail(finalIncoming, finalEmailOut, finalNotes)
                )
            }
        }

        // Reactive Room FTS4 Library search (always off-main-thread on Dispatchers.IO)
        viewModelScope.launch {
            combine(library, _libraryQuery, _libraryLabelFilter) { _, q, lbl -> q to lbl }
                .collect { (q, lbl) ->
                    _filteredLibrary.value = repository.searchLibraryFts(q, lbl)
                }
        }

        // Reactive Room FTS4 Memory search (always off-main-thread on Dispatchers.IO)
        viewModelScope.launch {
            combine(memories, _memoryProjectFilter, _memoryQuery) { _, proj, q -> proj to q }
                .collect { (proj, q) ->
                    _filteredMemories.value = repository.searchMemoriesFts(q, proj)
                }
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun consumeDraftReplaced() {
        _draftReplaced.value = false
    }

    fun consumePendingNavRoute() {
        _pendingNavRoute.value = null
    }

    // --- Smart Share Routing (ACTION_SEND) ---
    fun handleIncomingShare(text: String, subject: String = "") {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            // Read persisted settings so cold starts honor opt-in Email routing before StateFlow warms up.
            val currentSettings = repository.getCurrentSettings()
            val looksEmail = currentSettings.emailEnabled && SmartShareDetector.looksLikeEmail(cleaned, subject)
            _smartShareBanner.value = SmartShareBanner(
                text = cleaned,
                subject = subject.trim(),
                detectedAsEmail = looksEmail
            )
            if (looksEmail) {
                val formatted = if (subject.isNotBlank() && !cleaned.startsWith("Subject:", ignoreCase = true)) {
                    "Subject: ${subject.trim()}\n\n$cleaned"
                } else cleaned
                updateEmailIncoming(formatted)
                _pendingNavRoute.value = ROUTE_EMAIL
                showToast("Email detected, opened in Email")
            } else {
                // On a cold start, let the saved draft load first so it can be undone back to.
                restoreJob.join()
                replaceDraft(cleaned, "Shared text added to Optimize")
                _pendingNavRoute.value = ROUTE_STUDIO
            }
        }
    }

    fun routeShareToEmail() {
        val banner = _smartShareBanner.value ?: return
        val formatted = if (banner.subject.isNotBlank() && !banner.text.startsWith("Subject:", ignoreCase = true)) {
            "Subject: ${banner.subject}\n\n${banner.text}"
        } else banner.text
        updateEmailIncoming(formatted)
        _smartShareBanner.value = banner.copy(detectedAsEmail = true)
        _pendingNavRoute.value = ROUTE_EMAIL
    }

    fun routeShareToStudio() {
        val banner = _smartShareBanner.value ?: return
        replaceDraft(banner.text, "Shared text added to Optimize")
        _smartShareBanner.value = banner.copy(detectedAsEmail = false)
        _pendingNavRoute.value = ROUTE_STUDIO
    }

    fun dismissSmartShare() {
        _smartShareBanner.value = null
    }

    // --- FTS4 Search Controls ---
    fun updateLibrarySearch(query: String) {
        _libraryQuery.value = query
    }

    fun updateLibraryLabelFilter(label: String) {
        _libraryLabelFilter.value = label
    }

    fun updateMemoryProjectFilter(projectId: String) {
        _memoryProjectFilter.value = projectId
    }

    fun updateMemorySearch(query: String) {
        _memoryQuery.value = query
    }

    // --- Partial {{variable}} Template Persistence ---
    fun updateTemplateVariable(entryId: String, varName: String, value: String) {
        val current = _templateVarDrafts.value.toMutableMap()
        val entryMap = (current[entryId] ?: emptyMap()).toMutableMap()
        if (value.isEmpty()) entryMap.remove(varName) else entryMap[varName] = value
        if (entryMap.isEmpty()) current.remove(entryId) else current[entryId] = entryMap
        _templateVarDrafts.value = current
        scheduleTemplateVarsSave(current)
    }

    fun clearTemplateVariables(entryId: String) {
        val current = _templateVarDrafts.value.toMutableMap()
        current.remove(entryId)
        _templateVarDrafts.value = current
        scheduleTemplateVarsSave(current)
    }

    private fun scheduleTemplateVarsSave(map: Map<String, Map<String, String>>) {
        val encoded = runCatching { json.encodeToString(map) }.getOrDefault("{}")
        savedStateHandle[KEY_TEMPLATE_VARS] = encoded
        templateVarsSaveJob?.cancel()
        templateVarsSaveJob = viewModelScope.launch {
            delay(450)
            repository.saveDraft(KEY_TEMPLATE_VARS, encoded)
        }
    }

    // --- Studio Actions + Debounced Zero-Loss Draft Auto-Save ---
    fun updateDraft(text: String) {
        savedStateHandle[KEY_STUDIO_DRAFT] = text
        _studio.update {
            it.copy(
                draft = text,
                detectedSecrets = SecretsGuard.detectSecrets(text),
                showClarifyHint = PromptCoachingEngine.shouldSuggestClarify(text),
                errorMessage = null
            )
        }
        studioDraftSaveJob?.cancel()
        studioDraftSaveJob = viewModelScope.launch {
            delay(450)
            repository.saveDraft(KEY_STUDIO_DRAFT, text)
        }
    }

    fun redactDraftSecrets() {
        val current = _studio.value.draft
        val redacted = SecretsGuard.redactCredentials(current)
        updateDraft(redacted)
        _studio.update { it.copy(statusNotice = "Recognized credentials redacted locally.") }
    }

    private var clearedStudioSnapshot: StudioUiState? = null

    /** Clears the draft and result; [undoClearStudio] restores them until the next clear. */
    fun clearStudio() {
        studioDraftSaveJob?.cancel()
        studioDraftSaveJob = null
        cancelStudioStream()
        clarifyJob?.cancel()
        clarifyJob = null
        variantsJob?.cancel()
        variantsJob = null
        val current = _studio.value
        if (current.draft.isNotEmpty() || current.resultText.isNotEmpty()) clearedStudioSnapshot = current
        savedStateHandle[KEY_STUDIO_DRAFT] = ""
        viewModelScope.launch { repository.saveDraft(KEY_STUDIO_DRAFT, "") }
        _studio.update {
            it.copy(
                draft = "",
                originalDraftBeforeResult = "",
                resultText = "",
                score = null,
                originalScore = null,
                evaluation = null,
                chips = emptyList(),
                diffSegments = emptyList(),
                diffStats = null,
                sideBySideRows = emptyList(),
                diffViewMode = DiffViewMode.FINAL,
                versions = emptyList(),
                activeVersionIndex = -1,
                detectedSecrets = emptyList(),
                lastMaskedPii = false,
                canFallbackOffline = false,
                pendingFallbackQuickActionId = null,
                statusNotice = null,
                errorMessage = null,
                showClarifyHint = false,
                clarifyingQuestions = emptyList(),
                isLoadingClarify = false,
                variants = emptyList(),
                isLoadingVariants = false
            )
        }
    }

    fun undoClearStudio() {
        val snapshot = clearedStudioSnapshot ?: return
        clearedStudioSnapshot = null
        studioDraftSaveJob?.cancel()
        studioDraftSaveJob = null
        cancelStudioStream()
        clarifyJob?.cancel()
        clarifyJob = null
        variantsJob?.cancel()
        variantsJob = null
        savedStateHandle[KEY_STUDIO_DRAFT] = snapshot.draft
        viewModelScope.launch { repository.saveDraft(KEY_STUDIO_DRAFT, snapshot.draft) }
        _studio.value = snapshot.copy(
            isOptimizing = false,
            isStreaming = false,
            isLoadingClarify = false,
            isLoadingVariants = false
        )
    }

    // Options chosen on the Optimize screen are remembered as the defaults for next time.
    private fun rememberOption(change: (AppSettings) -> AppSettings) {
        viewModelScope.launch { repository.updateSettings(change) }
    }

    fun selectFramework(id: String) {
        userModifiedFramework = true
        _studio.update { it.copy(selectedFrameworkId = id) }
        rememberOption { it.copy(defaultFrameworkId = id) }
    }

    fun selectMode(id: String) {
        userModifiedMode = true
        _studio.update { it.copy(selectedModeId = id) }
        rememberOption { it.copy(modeId = id) }
    }

    fun selectIntensity(intensity: OptimizationIntensity) {
        userModifiedIntensity = true
        _studio.update { it.copy(selectedIntensity = intensity) }
        rememberOption { it.copy(intensityId = intensity.id) }
    }

    fun selectTargetProfile(id: String) {
        userModifiedTargetProfile = true
        _studio.update { it.copy(selectedTargetProfileId = id) }
        rememberOption { it.copy(targetProfileId = id) }
    }

    fun selectProfile(id: String) {
        userModifiedProfile = true
        _studio.update { it.copy(selectedProfileId = id) }
        rememberOption { it.copy(activeProfileId = id) }
    }

    fun selectOutputLanguage(language: String) {
        userModifiedLanguage = true
        _studio.update { it.copy(outputLanguage = language) }
        rememberOption { it.copy(outputLanguage = language) }
    }

    /** Puts every option back to its default, here and in the saved defaults. */
    fun resetOptimizeOptions() {
        userModifiedFramework = true
        userModifiedMode = true
        userModifiedIntensity = true
        userModifiedTargetProfile = true
        userModifiedProfile = true
        userModifiedLanguage = true
        _studio.update {
            it.copy(
                selectedFrameworkId = "auto",
                selectedModeId = "auto",
                selectedIntensity = OptimizationIntensity.BALANCED,
                selectedTargetProfileId = "",
                selectedProfileId = "",
                outputLanguage = "Auto",
                attachedMemoryIds = emptySet()
            )
        }
        rememberOption {
            it.copy(
                defaultFrameworkId = "auto",
                modeId = "auto",
                intensityId = OptimizationIntensity.BALANCED.id,
                targetProfileId = "",
                activeProfileId = "",
                outputLanguage = "Auto"
            )
        }
    }

    fun setDiffViewMode(mode: DiffViewMode) {
        _studio.update { it.copy(diffViewMode = mode) }
    }

    fun acceptOptimizedResult() {
        val st = _studio.value
        if (st.resultText.isBlank()) return
        val accepted = st.resultText
        updateDraft(accepted)
        _studio.update {
            it.copy(
                originalDraftBeforeResult = accepted,
                originalScore = st.score,
                diffSegments = emptyList(),
                diffStats = null,
                sideBySideRows = emptyList(),
                diffViewMode = DiffViewMode.FINAL,
                statusNotice = "Moved into your prompt so you can keep editing."
            )
        }
        showToast("Accepted rewrite into draft")
        maybeTriggerInAppReview()
    }

    fun revertToOriginalDraft() {
        val st = _studio.value
        val original = st.originalDraftBeforeResult.ifBlank { st.draft }
        updateDraft(original)
        _studio.update {
            it.copy(
                resultText = "",
                score = null,
                originalScore = null,
                evaluation = null,
                chips = emptyList(),
                diffSegments = emptyList(),
                diffStats = null,
                sideBySideRows = emptyList(),
                diffViewMode = DiffViewMode.FINAL,
                statusNotice = "Reverted to original draft."
            )
        }
        showToast("Reverted to original draft")
    }

    fun selectVersion(index: Int) {
        val st = _studio.value
        val version = st.versions.getOrNull(index) ?: return
        val base = st.originalDraftBeforeResult.ifBlank { st.draft }
        val frameworkId = st.resolvedFrameworkId.ifBlank { null }
        _studio.update { it.copy(activeVersionIndex = index, resultText = version.text) }
        versionSelectJob?.cancel()
        versionSelectJob = viewModelScope.launch {
            val computed = withContext(Dispatchers.Default) {
                val wordDiff = ScorerAndDiff.computeWordDiff(base, version.text)
                val stats = ScorerAndDiff.computeDiffStats(wordDiff)
                val sideBySide = ScorerAndDiff.computeSideBySideDiff(base, version.text)
                val eval = ScorerAndDiff.evaluateRewrite(base, version.text)
                val verScore = ScorerAndDiff.scorePrompt(version.text, frameworkId)
                Tuple5(wordDiff, stats, sideBySide, eval, verScore)
            }
            _studio.update { current ->
                if (current.activeVersionIndex != index) current else current.copy(
                    score = computed.fifth,
                    evaluation = computed.fourth,
                    diffSegments = computed.first,
                    diffStats = computed.second,
                    sideBySideRows = computed.third
                )
            }
        }
    }

    private data class Tuple5<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )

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

    fun loadTextIntoStudio(text: String) = replaceDraft(text, "Added to Optimize")

    /** Starts over with [text]. If that replaced earlier work, [undoClearStudio] brings it back. */
    private fun replaceDraft(text: String, message: String) {
        val hadWork = _studio.value.run { draft.isNotBlank() || resultText.isNotBlank() }
        clearStudio()
        updateDraft(text)
        if (hadWork) _draftReplaced.value = true else showToast(message)
    }

    fun cancelStudioStream() {
        studioStreamJob?.cancel()
        studioStreamJob = null
        _studio.update {
            if (it.isOptimizing || it.isStreaming) {
                it.copy(
                    isOptimizing = false,
                    isStreaming = false,
                    statusNotice = "Streaming cancelled."
                )
            } else it
        }
    }

    fun runOptimize(
        quickActionId: String? = null,
        customInstruction: String = "",
        offlineInstruction: String = customInstruction,
        forceOffline: Boolean = false
    ) {
        val state = _studio.value
        val trimmed = state.draft.trim()
        if (trimmed.isEmpty()) {
            _studio.update { it.copy(errorMessage = "Enter a draft prompt first.") }
            return
        }

        cancelStudioStream()
        val currentSettings = settings.value
        val engine = if (forceOffline) EngineType.OFFLINE else EngineType.fromId(currentSettings.engineId)
        val attached = memories.value.filter { it.id in state.attachedMemoryIds && !it.isPrivate }.take(3)
        val request = OptimizationRequest(
            draft = trimmed,
            frameworkId = state.selectedFrameworkId,
            modeId = state.selectedModeId,
            intensity = state.selectedIntensity,
            targetProfileId = state.selectedTargetProfileId,
            profileId = state.selectedProfileId,
            quickActionId = quickActionId,
            customInstruction = if (engine == EngineType.OFFLINE) offlineInstruction else customInstruction,
            outputLanguage = state.outputLanguage,
            attachedMemories = attached
        )

        studioStreamJob = viewModelScope.launch {
            val allFrameworks = frameworks.value
            if (engine == EngineType.OFFLINE) {
                _studio.update {
                    it.copy(
                        isOptimizing = true,
                        isStreaming = false,
                        errorMessage = null,
                        canFallbackOffline = false,
                        statusNotice = null
                    )
                }
                val (localOut, fw) = withContext(Dispatchers.Default) {
                    PromptEngine.generateOfflineOptimization(request, allFrameworks)
                }
                val label = if (forceOffline) "Offline (Fallback)" else EngineType.OFFLINE.label
                finalizeStudioResult(
                    originalDraft = trimmed,
                    outputText = localOut,
                    resolvedFw = fw,
                    engineLabel = label,
                    quickActionId = quickActionId,
                    notice = if (forceOffline) "Generated instantly with offline ${fw.name} template." else null,
                    maskedPii = false,
                    saveHistory = currentSettings.saveHistory
                )
                return@launch
            }

            val (sysPrompt, userMsg, fw) = PromptEngine.buildProviderPrompts(request, allFrameworks)
            val keys = repository.getApiKeys()

            _studio.update {
                it.copy(
                    isOptimizing = true,
                    isStreaming = false,
                    errorMessage = null,
                    canFallbackOffline = false,
                    pendingFallbackQuickActionId = quickActionId,
                    pendingFallbackInstruction = offlineInstruction,
                    statusNotice = if (!currentSettings.maskPiiBeforeSending) {
                        "Privacy filter is off for this request."
                    } else null
                )
            }

            try {
                providerClient.generateStream(
                    engine = engine,
                    settings = currentSettings.provider,
                    apiKeys = keys,
                    systemPrompt = sysPrompt,
                    userMessage = userMsg,
                    maskPii = currentSettings.maskPiiBeforeSending
                ).collect { event ->
                    when (event) {
                        // The previous result stays up until new text arrives; its score and diff go with it.
                        is StreamEvent.Chunk -> _studio.update {
                            it.copy(
                                isStreaming = true,
                                originalDraftBeforeResult = trimmed,
                                resolvedFrameworkName = fw.name,
                                resolvedFrameworkId = fw.id,
                                usedEngineLabel = engine.label,
                                resultText = event.accumulated,
                                score = null,
                                originalScore = null,
                                evaluation = null,
                                chips = emptyList(),
                                diffSegments = emptyList(),
                                diffStats = null,
                                sideBySideRows = emptyList(),
                                activeVersionIndex = -1
                            )
                        }
                        is StreamEvent.Completed -> {
                            val maskNote = if (event.maskedPii) {
                                "Sensitive details were masked before sending and restored locally."
                            } else null
                            finalizeStudioResult(
                                originalDraft = trimmed,
                                outputText = event.finalText,
                                resolvedFw = fw,
                                engineLabel = engine.label,
                                quickActionId = quickActionId,
                                notice = maskNote,
                                maskedPii = event.maskedPii,
                                saveHistory = currentSettings.saveHistory
                            )
                        }
                        is StreamEvent.Error -> {
                            _studio.update {
                                it.copy(
                                    isOptimizing = false,
                                    isStreaming = false,
                                    canFallbackOffline = true,
                                    pendingFallbackQuickActionId = quickActionId,
                                    errorMessage = "${engine.label} error: ${event.message}"
                                )
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _studio.update {
                    it.copy(
                        isOptimizing = false,
                        isStreaming = false,
                        canFallbackOffline = true,
                        pendingFallbackQuickActionId = quickActionId,
                        errorMessage = "${engine.label} failed: ${e.message ?: "Request interrupted"}"
                    )
                }
            }
        }
    }

    fun runOfflineFallback() {
        val st = _studio.value
        runOptimize(
            quickActionId = st.pendingFallbackQuickActionId,
            customInstruction = st.pendingFallbackInstruction,
            forceOffline = true
        )
    }

    private suspend fun finalizeStudioResult(
        originalDraft: String,
        outputText: String,
        resolvedFw: PromptFramework,
        engineLabel: String,
        quickActionId: String?,
        notice: String?,
        maskedPii: Boolean,
        saveHistory: Boolean
    ) {
        val state = _studio.value
        val metrics = withContext(Dispatchers.Default) {
            val signals = if (engineLabel.startsWith("Offline")) PromptEngine.analyzePromptSignals(originalDraft) else null
            val sc = ScorerAndDiff.scorePrompt(outputText, resolvedFw.id)
            val origSc = ScorerAndDiff.scorePrompt(originalDraft, resolvedFw.id)
            val ev = ScorerAndDiff.evaluateRewrite(originalDraft, outputText)
            val ch = PromptEngine.buildExplanationChips(resolvedFw.id, state.selectedTargetProfileId, signals?.signal)
            val df = ScorerAndDiff.computeWordDiff(originalDraft, outputText)
            val stats = ScorerAndDiff.computeDiffStats(df)
            val sbs = ScorerAndDiff.computeSideBySideDiff(originalDraft, outputText)
            StudioMetrics(sc, origSc, ev, ch, df, stats, sbs)
        }

        val existingVersions = if (state.versions.isEmpty()) {
            listOf(
                PromptVersion(
                    index = 0,
                    label = "Original",
                    text = originalDraft,
                    frameworkName = "Draft",
                    engineLabel = "Original",
                    score = metrics.originalScore.score
                )
            )
        } else state.versions

        val nextIndex = existingVersions.last().index + 1
        val newVersion = PromptVersion(
            index = nextIndex,
            label = "v$nextIndex · ${quickActionId?.replaceFirstChar { it.uppercase() } ?: resolvedFw.name}",
            text = outputText,
            frameworkName = resolvedFw.name,
            engineLabel = engineLabel,
            score = metrics.score.score
        )
        // Cap the list, but never drop "Original".
        val updatedVersions = existingVersions.take(1) + (existingVersions.drop(1) + newVersion).takeLast(12)

        _studio.update {
            it.copy(
                isOptimizing = false,
                isStreaming = false,
                originalDraftBeforeResult = originalDraft,
                resultText = outputText,
                resolvedFrameworkName = resolvedFw.name,
                resolvedFrameworkId = resolvedFw.id,
                usedEngineLabel = engineLabel,
                score = metrics.score,
                originalScore = metrics.originalScore,
                evaluation = metrics.evaluation,
                chips = metrics.chips,
                diffSegments = metrics.diff,
                diffStats = metrics.diffStats,
                sideBySideRows = metrics.sideBySideRows,
                versions = updatedVersions,
                activeVersionIndex = updatedVersions.lastIndex,
                lastMaskedPii = maskedPii,
                canFallbackOffline = false,
                errorMessage = null,
                statusNotice = notice
            )
        }

        if (saveHistory) {
            repository.recordHistory(
                original = originalDraft,
                optimized = outputText,
                frameworkId = resolvedFw.id,
                frameworkName = resolvedFw.name,
                engineId = engineLabel,
                score = metrics.score.score
            )
        }
        repository.recordOptimizationCompleted()
    }

    fun runWorkflow(workflowId: String) {
        val state = _studio.value
        val initial = state.draft.trim()
        if (initial.isEmpty()) {
            _studio.update { it.copy(errorMessage = "Enter a draft prompt to run a workflow.") }
            return
        }
        val attached = memories.value.filter { it.id in state.attachedMemoryIds && !it.isPrivate }.take(3)
        cancelStudioStream()
        studioStreamJob = viewModelScope.launch {
            val allWorkflows = workflows.value.ifEmpty { PromptEngine.DEFAULT_WORKFLOWS }
            val workflow = allWorkflows.find { it.id == workflowId }
                ?: repository.workflows.first().find { it.id == workflowId }
                ?: return@launch
            if (workflow.steps.isEmpty()) return@launch

            val currentSettings = settings.value
            val engine = EngineType.fromId(currentSettings.engineId)
            val apiKeysSnapshot = if (engine != EngineType.OFFLINE) repository.getApiKeys() else ProviderApiKeys()

            _studio.update {
                it.copy(
                    isOptimizing = true,
                    isStreaming = false,
                    errorMessage = null,
                    canFallbackOffline = false,
                    statusNotice = "Running ${workflow.name} (${workflow.steps.size} steps)…"
                )
            }

            var currentText = initial
            var lastFw = frameworks.value.firstOrNull() ?: PromptEngine.DEFAULT_FRAMEWORKS.first()
            var usedLive = false
            var fellBackOffline = false
            var maskedAny = false

            for ((stepIndex, step) in workflow.steps.withIndex()) {
                val stepLabel = PromptEngine.quickActionLabel(step)
                _studio.update {
                    it.copy(statusNotice = "Step ${stepIndex + 1}/${workflow.steps.size}: $stepLabel…")
                }
                val req = OptimizationRequest(
                    draft = currentText,
                    frameworkId = state.selectedFrameworkId,
                    modeId = state.selectedModeId,
                    intensity = state.selectedIntensity,
                    targetProfileId = state.selectedTargetProfileId,
                    profileId = state.selectedProfileId,
                    quickActionId = step,
                    outputLanguage = state.outputLanguage,
                    attachedMemories = if (stepIndex == workflow.steps.lastIndex) attached else emptyList()
                )

                if (engine != EngineType.OFFLINE && !fellBackOffline) {
                    val (sysPrompt, userMsg, resolvedFw) = withContext(Dispatchers.Default) {
                        PromptEngine.buildProviderPrompts(req, frameworks.value)
                    }
                    when (val res = providerClient.generateOnce(
                        engine = engine,
                        settings = currentSettings.provider,
                        apiKeys = apiKeysSnapshot,
                        systemPrompt = sysPrompt,
                        userMessage = userMsg,
                        maskPii = currentSettings.maskPiiBeforeSending
                    )) {
                        is ProviderResult.Success -> {
                            currentText = res.text
                            lastFw = resolvedFw
                            usedLive = true
                            if (res.maskedCount) maskedAny = true
                        }
                        is ProviderResult.Error -> {
                            fellBackOffline = true
                            val pair = withContext(Dispatchers.Default) {
                                PromptEngine.generateOfflineOptimization(req, frameworks.value)
                            }
                            currentText = pair.first
                            lastFw = pair.second
                        }
                    }
                } else {
                    val pair = withContext(Dispatchers.Default) {
                        PromptEngine.generateOfflineOptimization(req, frameworks.value)
                    }
                    currentText = pair.first
                    lastFw = pair.second
                }
            }

            val stepTrail = workflow.steps.joinToString(" → ") { PromptEngine.quickActionLabel(it) }
            val modeSuffix = when {
                usedLive && fellBackOffline -> " (${engine.label} + offline fallback)"
                usedLive -> " via ${engine.label}"
                else -> " (offline)"
            }
            finalizeStudioResult(
                originalDraft = initial,
                outputText = currentText,
                resolvedFw = lastFw,
                engineLabel = "Workflow (${workflow.steps.size} steps)",
                quickActionId = workflow.name,
                notice = "Completed ${workflow.name}: $stepTrail$modeSuffix",
                maskedPii = maskedAny,
                saveHistory = currentSettings.saveHistory
            )
        }
    }

    // --- Library (Local Room FTS4) ---
    fun saveCurrentToLibrary(title: String, labels: String) {
        val st = _studio.value
        val body = st.resultText.ifBlank { st.draft }.trim()
        if (body.isEmpty()) return
        viewModelScope.launch {
            repository.saveLibraryEntry(
                title = title,
                text = body,
                original = if (st.resultText.isBlank()) st.draft else st.originalDraftBeforeResult.ifBlank { st.draft },
                labelsInput = labels,
                framework = st.resolvedFrameworkName,
                engine = st.usedEngineLabel
            )
            showToast("Saved to Prompt Library")
            checkInAppReviewEligibility()
        }
    }

    private fun maybeTriggerInAppReview() {
        viewModelScope.launch {
            checkInAppReviewEligibility()
        }
    }

    private suspend fun checkInAppReviewEligibility() {
        if (_pendingInAppReview.value) return
        val current = repository.getCurrentSettings()
        if (InAppReviewPolicy.shouldRequestInAppReview(current, System.currentTimeMillis())) {
            _pendingInAppReview.value = true
        }
    }

    fun consumePendingInAppReview() {
        _pendingInAppReview.value = false
    }

    fun markInAppReviewPrompted() {
        viewModelScope.launch {
            repository.recordReviewPromptAttempt()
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
        viewModelScope.launch {
            repository.toggleFavoriteLibraryEntry(id)
        }
    }

    fun deleteLibraryPrompt(id: String) {
        viewModelScope.launch {
            repository.deleteLibraryEntry(id)
            clearTemplateVariables(id)
            showToast("Prompt deleted")
        }
    }

    // --- Project Memory (Local Room FTS4) ---
    fun createProject(name: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            repository.createMemoryProject(name)
                .onSuccess { proj ->
                    _memoryProjectFilter.value = proj.id
                    showToast("Project \"${proj.name}\" created")
                    onSuccess()
                }
                .onFailure { onError(it.message ?: "Could not create project") }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteMemoryProject(projectId)
            _studio.update { st ->
                val validIds = memories.value.filter { it.projectId != projectId }.map { it.id }.toSet()
                st.copy(attachedMemoryIds = st.attachedMemoryIds.intersect(validIds))
            }
            showToast("Project deleted")
        }
    }

    fun addMemory(
        projectId: String,
        title: String,
        text: String,
        type: String,
        isPrivate: Boolean,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.addMemoryEntry(projectId, title, text, type, isPrivate)
                .onSuccess {
                    showToast("Memory entry saved locally")
                    onSuccess()
                }
                .onFailure { onError(it.message ?: "Could not save memory") }
        }
    }

    /**
     * Creates an attachable background note directly from Studio (auto-creating a "General"
     * project if none exist yet) and attaches it to the active prompt when under the 3-note cap.
     */
    fun quickAddAndAttachMemory(
        projectId: String?,
        title: String,
        text: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val resolvedProjectId = projectId?.takeIf { id -> projects.value.any { it.id == id } }
                ?: projects.value.firstOrNull()?.id
                ?: run {
                    val created = repository.getOrCreateDefaultProject("General")
                    created.getOrNull()?.id ?: run {
                        onError(created.exceptionOrNull()?.message ?: "Could not create project")
                        return@launch
                    }
                }

            repository.addMemoryEntry(
                projectId = resolvedProjectId,
                title = title,
                text = text,
                type = "Note",
                isPrivate = false
            ).onSuccess { entry ->
                var attachedNow = false
                _studio.update { st ->
                    if (st.attachedMemoryIds.size < 3) {
                        attachedNow = true
                        st.copy(attachedMemoryIds = st.attachedMemoryIds + entry.id)
                    } else {
                        st
                    }
                }
                showToast(
                    if (attachedNow) "Note saved and attached"
                    else "Note saved (3 notes already attached)"
                )
                onSuccess()
            }.onFailure { err ->
                onError(err.message ?: "Could not save note")
            }
        }
    }

    fun toggleMemoryPrivacy(entryId: String) {
        viewModelScope.launch {
            repository.toggleMemoryPrivacy(entryId)
            val updated = repository.getMemoryById(entryId)
            if (updated != null && updated.isPrivate) {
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

    // --- Email Studio + Debounced Zero-Loss Auto-Save + Streaming ---
    fun selectEmailStyle(styleId: String) {
        _email.update { it.copy(activeStyleId = styleId) }
    }

    fun updateEmailIncoming(text: String) {
        savedStateHandle[KEY_EMAIL_INCOMING] = text
        _email.update {
            it.copy(
                incomingEmail = text,
                advisoryHints = EmailEngine.checkEmail(text, it.draftOutput, it.notes),
                errorMessage = null
            )
        }
        scheduleEmailDraftSave()
    }

    fun updateEmailNotes(text: String) {
        savedStateHandle[KEY_EMAIL_NOTES] = text
        _email.update {
            it.copy(
                notes = text,
                advisoryHints = EmailEngine.checkEmail(it.incomingEmail, it.draftOutput, text),
                errorMessage = null
            )
        }
        scheduleEmailDraftSave()
    }

    fun updateEmailDraft(text: String) {
        savedStateHandle[KEY_EMAIL_OUTPUT] = text
        _email.update {
            val learned = EmailEngine.styleFromEdit(it.lastGeneratedDraft, text)
            it.copy(
                draftOutput = text,
                advisoryHints = EmailEngine.checkEmail(it.incomingEmail, text, it.notes),
                learnedTraits = learned
            )
        }
        scheduleEmailDraftSave()
    }

    private fun scheduleEmailDraftSave() {
        emailDraftSaveJob?.cancel()
        emailDraftSaveJob = viewModelScope.launch {
            delay(450)
            val st = _email.value
            repository.saveDraft(KEY_EMAIL_INCOMING, st.incomingEmail)
            repository.saveDraft(KEY_EMAIL_NOTES, st.notes)
            repository.saveDraft(KEY_EMAIL_OUTPUT, st.draftOutput)
        }
    }

    fun saveEmailStyleInstructions(styleId: String, instructions: String) {
        val preset = emailStyles.value.find { it.id == styleId } ?: return
        val updated = preset.copy(instructions = instructions.trim().take(3000))
        viewModelScope.launch {
            repository.saveEmailStyle(updated)
            showToast("Saved ${preset.name} writing style")
        }
    }

    fun applyLearnedEmailTrait(trait: String) {
        val st = _email.value
        val preset = emailStyles.value.find { it.id == st.activeStyleId } ?: return
        val merged = EmailEngine.mergeStyleTraits(preset.instructions, listOf(trait))
        val updated = preset.copy(instructions = merged)
        viewModelScope.launch {
            repository.saveEmailStyle(updated)
            _email.update { it.copy(learnedTraits = it.learnedTraits - trait) }
            showToast("Added preference to ${preset.name} style")
        }
    }

    fun cancelEmailStream() {
        emailStreamJob?.cancel()
        emailStreamJob = null
        _email.update {
            if (it.isGenerating || it.isStreaming) {
                it.copy(isGenerating = false, isStreaming = false, statusNotice = "Email streaming cancelled.")
            } else it
        }
    }

    fun runEmailTask(task: EmailTask, forceOffline: Boolean = false) {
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

        cancelEmailStream()
        val currentSettings = settings.value
        val engine = if (forceOffline) EngineType.OFFLINE else EngineType.fromId(currentSettings.engineId)

        emailStreamJob = viewModelScope.launch {
            if (engine == EngineType.OFFLINE) {
                _email.update {
                    it.copy(isGenerating = true, isStreaming = false, errorMessage = null, canFallbackOffline = false)
                }
                val localOut = withContext(Dispatchers.Default) {
                    EmailEngine.generateOfflineEmail(task, st.incomingEmail, st.notes, st.draftOutput, preset)
                }
                savedStateHandle[KEY_EMAIL_OUTPUT] = localOut
                repository.saveDraft(KEY_EMAIL_OUTPUT, localOut)
                _email.update {
                    it.copy(
                        isGenerating = false,
                        isStreaming = false,
                        draftOutput = localOut,
                        lastGeneratedDraft = localOut,
                        advisoryHints = EmailEngine.checkEmail(it.incomingEmail, localOut, it.notes),
                        learnedTraits = emptyList(),
                        lastMaskedPii = false,
                        canFallbackOffline = false,
                        statusNotice = if (forceOffline) "Generated with offline fallback (${preset.name} style)"
                        else "Generated locally (${preset.name} style)"
                    )
                }
                return@launch
            }

            val payload = EmailEngine.buildProviderTask(task, st.incomingEmail, st.notes, st.draftOutput, preset)
            val keys = repository.getApiKeys()
            _email.update {
                it.copy(
                    isGenerating = true,
                    isStreaming = true,
                    errorMessage = null,
                    canFallbackOffline = false,
                    pendingFallbackTask = task,
                    statusNotice = if (!currentSettings.maskPiiBeforeSending) {
                        "Privacy filter is off for this request."
                    } else "Streaming via ${engine.label}…"
                )
            }

            try {
                providerClient.generateStream(
                    engine = engine,
                    settings = currentSettings.provider,
                    apiKeys = keys,
                    systemPrompt = payload.systemPrompt,
                    userMessage = payload.userMessage,
                    maskPii = currentSettings.maskPiiBeforeSending
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Chunk -> {
                            _email.update { it.copy(draftOutput = event.accumulated) }
                        }
                        is StreamEvent.Completed -> {
                            savedStateHandle[KEY_EMAIL_OUTPUT] = event.finalText
                            repository.saveDraft(KEY_EMAIL_OUTPUT, event.finalText)
                            _email.update {
                                it.copy(
                                    isGenerating = false,
                                    isStreaming = false,
                                    draftOutput = event.finalText,
                                    lastGeneratedDraft = event.finalText,
                                    advisoryHints = EmailEngine.checkEmail(it.incomingEmail, event.finalText, it.notes),
                                    learnedTraits = emptyList(),
                                    lastMaskedPii = event.maskedPii,
                                    canFallbackOffline = false,
                                    statusNotice = "Generated via ${engine.label} (${preset.name} style)" +
                                        if (event.maskedPii) " · personal details hidden and restored" else ""
                                )
                            }
                        }
                        is StreamEvent.Error -> {
                            _email.update {
                                it.copy(
                                    isGenerating = false,
                                    isStreaming = false,
                                    canFallbackOffline = true,
                                    pendingFallbackTask = task,
                                    errorMessage = "${engine.label} error: ${event.message}"
                                )
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _email.update {
                    it.copy(
                        isGenerating = false,
                        isStreaming = false,
                        canFallbackOffline = true,
                        pendingFallbackTask = task,
                        errorMessage = "${engine.label} failed: ${e.message ?: "Request interrupted"}"
                    )
                }
            }
        }
    }

    fun runEmailOfflineFallback() {
        val task = _email.value.pendingFallbackTask ?: EmailTask.REPLY
        runEmailTask(task, forceOffline = true)
    }

    fun clearEmailWorkspace() {
        emailDraftSaveJob?.cancel()
        emailDraftSaveJob = null
        cancelEmailStream()
        savedStateHandle[KEY_EMAIL_INCOMING] = ""
        savedStateHandle[KEY_EMAIL_NOTES] = ""
        savedStateHandle[KEY_EMAIL_OUTPUT] = ""
        viewModelScope.launch {
            repository.saveDraft(KEY_EMAIL_INCOMING, "")
            repository.saveDraft(KEY_EMAIL_NOTES, "")
            repository.saveDraft(KEY_EMAIL_OUTPUT, "")
        }
        _email.update {
            it.copy(
                incomingEmail = "",
                notes = "",
                draftOutput = "",
                lastGeneratedDraft = "",
                advisoryHints = emptyList(),
                learnedTraits = emptyList(),
                lastMaskedPii = false,
                canFallbackOffline = false,
                pendingFallbackTask = null,
                statusNotice = null,
                errorMessage = null
            )
        }
    }

    // --- Settings, Hardware Key Vault & SAF Backup ---
    fun setTheme(themeId: String) {
        viewModelScope.launch {
            repository.updateSettings { s ->
                // A pre-v6 theme carried its own light/dark; keep that look when the user first picks a new palette.
                val legacyDark = legacyThemeIsDark(s.themeId)
                val mode = if (legacyDark != null && s.colorMode == ColorMode.SYSTEM.id) {
                    if (legacyDark) ColorMode.DARK.id else ColorMode.LIGHT.id
                } else s.colorMode
                s.copy(themeId = themeId, colorMode = mode)
            }
        }
    }

    fun setColorMode(modeId: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(colorMode = modeId, themeId = findPalette(it.themeId).id) }
        }
    }

    fun setFontStyle(styleId: String) {
        viewModelScope.launch { repository.updateSettings { it.copy(fontStyleId = styleId) } }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch { repository.updateSettings { it.copy(fontScale = scale) } }
    }

    fun setCompactSpacing(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(compactSpacing = enabled) } }
    }

    fun setEmailEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(emailEnabled = enabled) } }
    }

    fun setEngine(engine: EngineType) {
        _connectionTestStatus.value = null
        viewModelScope.launch { repository.updateSettings { it.copy(engineId = engine.id) } }
    }

    fun setSaveHistory(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(saveHistory = enabled) } }
    }

    fun setMaskPii(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(maskPiiBeforeSending = enabled) } }
    }

    fun setSecurePrivateMemoryScreen(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(securePrivateMemoryScreen = enabled) } }
    }

    suspend fun needsOnboarding(): Boolean = !repository.getCurrentSettings().hasCompletedOnboarding

    fun completeOnboarding() {
        viewModelScope.launch { repository.updateSettings { it.copy(hasCompletedOnboarding = true) } }
    }

    fun openRouteFromShortcut(route: String) {
        viewModelScope.launch {
            val currentSettings = repository.getCurrentSettings()
            _pendingNavRoute.value = if (route == ROUTE_EMAIL && !currentSettings.emailEnabled) ROUTE_STUDIO else route
        }
    }

    fun appendDictatedStudioDraft(spoken: String) {
        val existing = _studio.value.draft
        val combined = if (existing.isBlank()) spoken else "${existing.trimEnd()} $spoken"
        updateDraft(combined)
        showToast("Added voice dictation to draft")
    }

    fun appendDictatedEmailNotes(spoken: String) {
        val existing = _email.value.notes
        val combined = if (existing.isBlank()) spoken else "${existing.trimEnd()} $spoken"
        updateEmailNotes(combined)
        showToast("Added voice dictation to notes")
    }

    // --- Smart Prompt Coaching: Clarify, 3 Competing Variants, One-Tap Trait Fixes ---
    fun requestClarifyingQuestions() {
        val trimmed = _studio.value.draft.trim()
        if (trimmed.isEmpty()) {
            _studio.update { it.copy(errorMessage = "Enter a draft prompt first to clarify it.") }
            return
        }

        val currentSettings = settings.value
        val engine = EngineType.fromId(currentSettings.engineId)

        clarifyJob?.cancel()
        clarifyJob = viewModelScope.launch {
            _studio.update { it.copy(isLoadingClarify = true, errorMessage = null) }
            try {
                var liveQuestions: List<ClarifyingQuestion> = emptyList()
                var fallbackNote: String? = null
                if (engine != EngineType.OFFLINE) {
                    val (sys, user) = PromptCoachingEngine.buildLiveClarifyPrompts(trimmed)
                    val keys = repository.getApiKeys()
                    when (val res = providerClient.generateOnce(
                        engine = engine,
                        settings = currentSettings.provider,
                        apiKeys = keys,
                        systemPrompt = sys,
                        userMessage = user,
                        maskPii = currentSettings.maskPiiBeforeSending
                    )) {
                        is ProviderResult.Success -> {
                            liveQuestions = PromptCoachingEngine.parseClarifyingQuestionsJson(res.text)
                            if (liveQuestions.isEmpty()) {
                                fallbackNote = "Used local clarifying questions."
                            }
                        }
                        is ProviderResult.Error -> {
                            fallbackNote = "${engine.label} unavailable — using local clarifying questions."
                        }
                    }
                }
                val questions = if (liveQuestions.isNotEmpty()) {
                    liveQuestions
                } else {
                    withContext(Dispatchers.Default) {
                        PromptCoachingEngine.generateOfflineClarifyingQuestions(trimmed)
                    }
                }
                _studio.update {
                    it.copy(
                        isLoadingClarify = false,
                        clarifyingQuestions = questions,
                        statusNotice = fallbackNote ?: it.statusNotice
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Clarify questions failed; using local prompts", e)
                val localFallback = withContext(Dispatchers.Default) {
                    PromptCoachingEngine.generateOfflineClarifyingQuestions(trimmed)
                }
                _studio.update {
                    it.copy(
                        isLoadingClarify = false,
                        clarifyingQuestions = localFallback,
                        statusNotice = "Used quick local clarifying questions."
                    )
                }
            }
        }
    }

    fun updateClarifySelection(questionId: String, option: String) {
        _studio.update { st ->
            st.copy(
                clarifyingQuestions = st.clarifyingQuestions.map { q ->
                    if (q.id == questionId) q.copy(selectedOption = option) else q
                }
            )
        }
    }

    fun updateClarifyCustomAnswer(questionId: String, text: String) {
        _studio.update { st ->
            st.copy(
                clarifyingQuestions = st.clarifyingQuestions.map { q ->
                    if (q.id == questionId) q.copy(customAnswer = text) else q
                }
            )
        }
    }

    fun dismissClarify() {
        _studio.update { it.copy(clarifyingQuestions = emptyList()) }
    }

    fun applyClarifyAndOptimize() {
        val questions = _studio.value.clarifyingQuestions
        val extra = PromptCoachingEngine.formatClarifyAnswers(questions)
        _studio.update { it.copy(clarifyingQuestions = emptyList()) }
        runOptimize(quickActionId = null, customInstruction = extra)
    }

    fun generateCompetingVariants() {
        val state = _studio.value
        val trimmed = state.draft.trim()
        if (trimmed.isEmpty()) {
            _studio.update { it.copy(errorMessage = "Enter a draft prompt first to generate variants.") }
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
            outputLanguage = state.outputLanguage,
            attachedMemories = attached
        )

        variantsJob?.cancel()
        variantsJob = viewModelScope.launch {
            _studio.update { it.copy(isLoadingVariants = true, errorMessage = null) }
            try {
                var liveVariants: List<com.example.domain.PromptVariantDraft> = emptyList()
                var liveError: String? = null
                if (engine != EngineType.OFFLINE) {
                    val (sys, user) = PromptCoachingEngine.buildLiveVariantsPrompts(request)
                    val keys = repository.getApiKeys()
                    when (val res = providerClient.generateOnce(
                        engine = engine,
                        settings = currentSettings.provider,
                        apiKeys = keys,
                        systemPrompt = sys,
                        userMessage = user,
                        maskPii = currentSettings.maskPiiBeforeSending
                    )) {
                        is ProviderResult.Success -> {
                            liveVariants = PromptCoachingEngine.parseVariantsJson(res.text)
                            if (liveVariants.isEmpty()) liveError = "Could not parse live variants"
                        }
                        is ProviderResult.Error -> {
                            liveError = res.message
                        }
                    }
                }
                val (rawVariants, modelLabel) = if (liveVariants.isNotEmpty()) {
                    liveVariants to engine.label
                } else {
                    withContext(Dispatchers.Default) {
                        PromptCoachingEngine.generateOfflineVariants(request, frameworks.value) to "Offline Templates"
                    }
                }
                val options = withContext(Dispatchers.Default) {
                    rawVariants.map { v ->
                        PromptVariantOption(
                            id = v.id,
                            styleLabel = v.styleLabel,
                            summary = v.summary,
                            text = v.text,
                            score = ScorerAndDiff.scorePrompt(v.text),
                            wordCount = ScorerAndDiff.wordCount(v.text)
                        )
                    }
                }
                _studio.update {
                    it.copy(
                        isLoadingVariants = false,
                        variants = options,
                        statusNotice = if (liveError != null) {
                            "${engine.label} unavailable ($liveError). Showing offline variants."
                        } else {
                            "Generated ${options.size} competing variants via $modelLabel."
                        }
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Variant generation failed", e)
                val fallbackOpts = withContext(Dispatchers.Default) {
                    val fallbackRaw = PromptCoachingEngine.generateOfflineVariants(request, frameworks.value)
                    fallbackRaw.map { v ->
                        PromptVariantOption(
                            id = v.id,
                            styleLabel = v.styleLabel,
                            summary = v.summary,
                            text = v.text,
                            score = ScorerAndDiff.scorePrompt(v.text),
                            wordCount = ScorerAndDiff.wordCount(v.text)
                        )
                    }
                }
                _studio.update {
                    it.copy(
                        isLoadingVariants = false,
                        variants = fallbackOpts,
                        errorMessage = "Live variants unavailable (${e.localizedMessage ?: "error"}). Showing offline variants instead."
                    )
                }
            }
        }
    }

    fun applyVariant(variant: PromptVariantOption) {
        val orig = _studio.value.draft.trim()
        val targetFwId = when (variant.id) {
            "concise" -> "concise"
            "reasoning" -> "chain-of-thought"
            else -> "create"
        }
        val resolvedFw = frameworks.value.find { it.id == targetFwId } ?: frameworks.value.first()
        cancelStudioStream()
        studioStreamJob = viewModelScope.launch {
            finalizeStudioResult(
                originalDraft = orig,
                outputText = variant.text,
                resolvedFw = resolvedFw,
                engineLabel = "Variant · ${variant.styleLabel}",
                quickActionId = variant.id,
                notice = "Loaded ${variant.styleLabel} variant for comparison.",
                maskedPii = false,
                saveHistory = settings.value.saveHistory
            )
            _studio.update { it.copy(variants = emptyList()) }
        }
    }

    fun clearVariants() {
        _studio.update { it.copy(variants = emptyList()) }
    }

    fun applyTraitFix(trait: TraitResult) {
        val base = _studio.value.resultText.ifBlank { _studio.value.draft }
        if (base.isBlank()) return
        val instruction = PromptCoachingEngine.buildTraitFixInstruction(trait)
        updateDraft(base)
        runOptimize(
            quickActionId = "custom",
            customInstruction = instruction,
            offlineInstruction = PromptCoachingEngine.buildOfflineTraitFix(trait)
        )
        showToast("Fixing: ${trait.label}")
    }

    fun importStarterTemplate(template: StarterPromptTemplate) {
        viewModelScope.launch {
            repository.saveLibraryEntry(
                title = template.title,
                text = template.text,
                labelsInput = template.labels.joinToString(", ")
            )
            showToast("Saved \"${template.title}\" to Library")
        }
    }

    fun importStarterPack(pack: StarterPromptPack) {
        viewModelScope.launch {
            val existingTitles = repository.getAllLibraryTitlesLowercase()
            var added = 0
            pack.templates.forEach { tpl ->
                if (tpl.title.lowercase() !in existingTitles) {
                    repository.saveLibraryEntry(
                        title = tpl.title,
                        text = tpl.text,
                        labelsInput = tpl.labels.joinToString(", ")
                    )
                    added++
                }
            }
            showToast(
                if (added > 0) "Added $added template${if (added == 1) "" else "s"} from ${pack.title}"
                else "All templates from ${pack.title} are already in Library"
            )
        }
    }

    fun saveProviderAndKeys(provider: ProviderSettings, keys: ProviderApiKeys) {
        _connectionTestStatus.value = null
        viewModelScope.launch {
            try {
                repository.updateSettings { it.copy(provider = provider) }
                repository.saveApiKeys(keys)
                showToast("Saved. Keys are encrypted on this phone.")
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save provider settings or keys", e)
                showToast("Could not save keys securely: ${e.message ?: "Keystore error"}")
            }
        }
    }

    fun testProviderConnection(engine: EngineType, provider: ProviderSettings, keys: ProviderApiKeys) {
        viewModelScope.launch {
            _connectionTestStatus.value = "Testing ${engine.label}…"
            when (val res = providerClient.testConnection(engine, provider, keys)) {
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
            showToast("Default structures restored")
        }
    }

    fun upsertCustomWorkflow(workflow: PromptWorkflow) {
        viewModelScope.launch {
            runCatching { repository.upsertWorkflow(workflow) }
                .onSuccess { saved -> showToast("Saved workflow \"${saved.name}\"") }
                .onFailure { err -> showToast(err.message ?: "Could not save workflow") }
        }
    }

    fun deleteWorkflow(id: String) {
        viewModelScope.launch {
            repository.deleteWorkflow(id)
            showToast("Workflow removed")
        }
    }

    fun resetDefaultWorkflows() {
        viewModelScope.launch {
            repository.resetWorkflows()
            showToast("Default workflows restored")
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            showToast("Prompt history cleared")
        }
    }

    suspend fun exportBackupJson(passphrase: String?): String = repository.exportBackupJson(passphrase)

    fun isEncryptedBackup(rawText: String): Boolean = repository.isEncryptedBackup(rawText)

    suspend fun previewBackupImport(
        rawText: String,
        strategy: BackupConflictStrategy,
        passphrase: String?
    ): Result<BackupMergePreview> = try {
        Result.success(repository.previewBackupImport(rawText, strategy, passphrase))
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun importBackupJson(
        rawText: String,
        strategy: BackupConflictStrategy,
        passphrase: String?
    ): Result<ImportSummary> = try {
        Result.success(repository.importBackupJson(rawText, strategy, passphrase))
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    private data class StudioMetrics(
        val score: PromptScore,
        val originalScore: PromptScore,
        val evaluation: RewriteEvaluation,
        val chips: List<ExplanationChip>,
        val diff: List<DiffSegment>,
        val diffStats: DiffStats,
        val sideBySideRows: List<LineDiffRow>
    )

    companion object {
        private const val TAG = "AppViewModel"
        private const val KEY_STUDIO_DRAFT = "draft_studio"
        private const val KEY_EMAIL_INCOMING = "draft_email_incoming"
        private const val KEY_EMAIL_NOTES = "draft_email_notes"
        private const val KEY_EMAIL_OUTPUT = "draft_email_output"
        private const val KEY_TEMPLATE_VARS = "draft_template_vars"

        const val ROUTE_STUDIO = "studio"
        const val ROUTE_EMAIL = "email"
    }
}
