package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.firebase.FirebaseAiEngine
import com.example.firebase.FirestoreSyncRepository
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
import com.example.model.ProviderApiKeys
import com.example.model.ProviderSettings
import com.example.model.SmartShareBanner
import com.example.network.AiProviderClient
import com.example.network.ProviderResult
import com.example.network.StreamEvent
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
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

sealed interface CloudSyncState {
    data object Syncing : CloudSyncState
    data class Connected(val syncedCollections: Int) : CloudSyncState
    data class Error(val message: String) : CloudSyncState
}

/**
 * Per-user scoped ViewModel instantiated via `viewModel(key = currentUserId, factory = ...)`
 * so signing out or switching Google accounts tears down all Firestore listeners cleanly.
 */
class AppViewModel(
    private val repository: PromptRepository,
    private val firestoreSync: FirestoreSyncRepository,
    private val currentUserId: String,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val providerClient = AiProviderClient()
    private val firebaseAiEngine = FirebaseAiEngine()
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

    private val _cloudSyncState = MutableStateFlow<CloudSyncState>(CloudSyncState.Syncing)
    val cloudSyncState: StateFlow<CloudSyncState> = _cloudSyncState.asStateFlow()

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

    private var studioStreamJob: Job? = null
    private var emailStreamJob: Job? = null
    private var studioDraftSaveJob: Job? = null
    private var emailDraftSaveJob: Job? = null
    private var templateVarsSaveJob: Job? = null

    init {
        viewModelScope.launch {
            repository.initialize()
            val saved = repository.getCurrentSettings()

            val restoredStudio = _studio.value.draft.ifBlank { repository.loadDraft(KEY_STUDIO_DRAFT) }
            val restoredIncoming = _email.value.incomingEmail.ifBlank { repository.loadDraft(KEY_EMAIL_INCOMING) }
            val restoredNotes = _email.value.notes.ifBlank { repository.loadDraft(KEY_EMAIL_NOTES) }
            val restoredEmailOut = _email.value.draftOutput.ifBlank { repository.loadDraft(KEY_EMAIL_OUTPUT) }

            val rawVars = savedStateHandle.get<String>(KEY_TEMPLATE_VARS)
                ?.ifBlank { null }
                ?: repository.loadDraft(KEY_TEMPLATE_VARS)
            if (rawVars.isNotBlank()) {
                runCatching {
                    _templateVarDrafts.value = json.decodeFromString<Map<String, Map<String, String>>>(rawVars)
                }
            }

            _studio.update {
                it.copy(
                    draft = restoredStudio,
                    detectedSecrets = SecretsGuard.detectSecrets(restoredStudio),
                    selectedFrameworkId = saved.defaultFrameworkId,
                    selectedModeId = saved.modeId,
                    selectedIntensity = OptimizationIntensity.fromId(saved.intensityId),
                    selectedTargetProfileId = saved.targetProfileId,
                    selectedProfileId = saved.activeProfileId,
                    outputLanguage = saved.outputLanguage
                )
            }
            _email.update {
                it.copy(
                    incomingEmail = restoredIncoming,
                    notes = restoredNotes,
                    draftOutput = restoredEmailOut,
                    advisoryHints = EmailEngine.checkEmail(restoredIncoming, restoredEmailOut, restoredNotes)
                )
            }

            // Start authenticated real-time Firestore snapshot sync (gated by valid non-blank UID)
            if (currentUserId.isNotBlank()) {
                startCloudSyncObservers(currentUserId)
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

    private fun <T> observeCloudCollection(
        label: String,
        flow: Flow<T>,
        onData: suspend (T) -> Unit
    ) {
        viewModelScope.launch {
            flow.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Cloud sync stream error ($label)", rootError)
                _cloudSyncState.value = CloudSyncState.Error(rootError.message ?: "Cloud sync unavailable ($label)")
            }.collect { data ->
                onData(data)
                if (_cloudSyncState.value !is CloudSyncState.Error) {
                    _cloudSyncState.value = CloudSyncState.Connected(syncedCollections = 6)
                }
            }
        }
    }

    private fun startCloudSyncObservers(uid: String) {
        observeCloudCollection("library", firestoreSync.observeLibrary(uid)) { items ->
            if (items.isNotEmpty()) repository.mirrorLibraryFromCloud(items)
        }
        observeCloudCollection("memoryProjects", firestoreSync.observeMemoryProjects(uid)) { items ->
            if (items.isNotEmpty()) repository.mirrorMemoryProjectsFromCloud(items)
        }
        observeCloudCollection("memoryEntries", firestoreSync.observeMemoryEntries(uid)) { items ->
            if (items.isNotEmpty()) repository.mirrorMemoriesFromCloud(items)
        }
        observeCloudCollection("frameworks", firestoreSync.observeFrameworks(uid)) { items ->
            if (items.isNotEmpty()) repository.mirrorFrameworksFromCloud(items)
        }
        observeCloudCollection("emailStyles", firestoreSync.observeEmailStyles(uid)) { items ->
            if (items.isNotEmpty()) repository.mirrorEmailStylesFromCloud(items)
        }
        observeCloudCollection("history", firestoreSync.observeHistory(uid)) { items ->
            if (items.isNotEmpty()) repository.mirrorHistoryFromCloud(items)
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun consumePendingNavRoute() {
        _pendingNavRoute.value = null
    }

    // --- Smart Share Routing (ACTION_SEND) ---
    fun handleIncomingShare(text: String, subject: String = "") {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        val looksEmail = SmartShareDetector.looksLikeEmail(cleaned, subject)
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
            showToast("Email detected · opened in Email Replies Studio")
        } else {
            updateDraft(cleaned)
            _pendingNavRoute.value = ROUTE_STUDIO
            showToast("Loaded shared text into Optimizer Studio")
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
        updateDraft(banner.text)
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

    fun clearStudio() {
        cancelStudioStream()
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
                statusNotice = "Accepted rewrite as your active draft."
            )
        }
        showToast("Accepted rewrite into draft")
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
        val wordDiff = ScorerAndDiff.computeWordDiff(base, version.text)
        val stats = ScorerAndDiff.computeDiffStats(wordDiff)
        val sideBySide = ScorerAndDiff.computeSideBySideDiff(base, version.text)
        val eval = ScorerAndDiff.evaluateRewrite(base, version.text)
        val verScore = ScorerAndDiff.scorePrompt(version.text, st.resolvedFrameworkId.ifBlank { null })
        _studio.update {
            it.copy(
                activeVersionIndex = index,
                resultText = version.text,
                score = verScore,
                evaluation = eval,
                diffSegments = wordDiff,
                diffStats = stats,
                sideBySideRows = sideBySide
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

    fun runOptimize(quickActionId: String? = null, customInstruction: String = "", forceOffline: Boolean = false) {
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
            customInstruction = customInstruction,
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

            if (engine == EngineType.FIREBASE_AI) {
                val (sysPrompt, userMsg, fw) = PromptEngine.buildProviderPrompts(request, allFrameworks)
                _studio.update {
                    it.copy(
                        isOptimizing = true,
                        isStreaming = true,
                        originalDraftBeforeResult = trimmed,
                        resolvedFrameworkName = fw.name,
                        resolvedFrameworkId = fw.id,
                        usedEngineLabel = "${engine.label} · streaming…",
                        resultText = "",
                        errorMessage = null,
                        canFallbackOffline = false,
                        pendingFallbackQuickActionId = quickActionId,
                        statusNotice = if (!currentSettings.maskPiiBeforeSending) {
                            "Warning: PII masking is OFF for this live request."
                        } else null
                    )
                }
                try {
                    val result = firebaseAiEngine.streamCompletion(
                        systemPrompt = sysPrompt,
                        userPrompt = userMsg,
                        maskPiiBeforeSending = currentSettings.maskPiiBeforeSending,
                        onDelta = { acc -> _studio.update { it.copy(resultText = acc) } }
                    )
                    val maskNote = if (result.maskedPii) {
                        "Sensitive details were masked before sending and restored locally."
                    } else null
                    finalizeStudioResult(
                        originalDraft = trimmed,
                        outputText = result.text,
                        resolvedFw = fw,
                        engineLabel = result.modelUsed,
                        quickActionId = quickActionId,
                        notice = maskNote,
                        maskedPii = result.maskedPii,
                        saveHistory = currentSettings.saveHistory
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Log.e(TAG, "Firebase AI optimization failed", e)
                    _studio.update {
                        it.copy(
                            isOptimizing = false,
                            isStreaming = false,
                            canFallbackOffline = true,
                            pendingFallbackQuickActionId = quickActionId,
                            errorMessage = "Built-in Gemini error: ${e.localizedMessage ?: "Request interrupted"}"
                        )
                    }
                }
                return@launch
            }

            val (sysPrompt, userMsg, fw) = PromptEngine.buildProviderPrompts(request, allFrameworks)
            val keys = repository.getApiKeys()

            _studio.update {
                it.copy(
                    isOptimizing = true,
                    isStreaming = true,
                    originalDraftBeforeResult = trimmed,
                    resolvedFrameworkName = fw.name,
                    resolvedFrameworkId = fw.id,
                    usedEngineLabel = "${engine.label} · streaming…",
                    resultText = "",
                    errorMessage = null,
                    canFallbackOffline = false,
                    pendingFallbackQuickActionId = quickActionId,
                    statusNotice = if (!currentSettings.maskPiiBeforeSending) {
                        "Warning: PII masking is OFF for this live request."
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
                        is StreamEvent.Chunk -> {
                            _studio.update { it.copy(resultText = event.accumulated) }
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
        val qa = _studio.value.pendingFallbackQuickActionId
        runOptimize(quickActionId = qa, forceOffline = true)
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

        val nextIndex = existingVersions.size
        val newVersion = PromptVersion(
            index = nextIndex,
            label = "v$nextIndex · ${quickActionId?.replaceFirstChar { it.uppercase() } ?: resolvedFw.name}",
            text = outputText,
            frameworkName = resolvedFw.name,
            engineLabel = engineLabel,
            score = metrics.score.score
        )
        val updatedVersions = (existingVersions + newVersion).takeLast(13)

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
            val histEntry = repository.recordHistory(
                original = originalDraft,
                optimized = outputText,
                frameworkId = resolvedFw.id,
                frameworkName = resolvedFw.name,
                engineId = engineLabel,
                score = metrics.score.score
            )
            firestoreSync.recordHistory(histEntry)
        }
    }

    fun runWorkflow(workflowId: String) {
        val workflow = PromptEngine.DEFAULT_WORKFLOWS.find { it.id == workflowId } ?: return
        val initial = _studio.value.draft.trim()
        if (initial.isEmpty()) {
            _studio.update { it.copy(errorMessage = "Enter a draft prompt to run a workflow.") }
            return
        }
        cancelStudioStream()
        viewModelScope.launch {
            _studio.update { it.copy(isOptimizing = true, errorMessage = null, canFallbackOffline = false) }
            val (currentText, lastFw) = withContext(Dispatchers.Default) {
                var text = initial
                var fw = frameworks.value.first()
                for (step in workflow.steps) {
                    val req = OptimizationRequest(
                        draft = text,
                        frameworkId = _studio.value.selectedFrameworkId,
                        modeId = _studio.value.selectedModeId,
                        intensity = _studio.value.selectedIntensity,
                        targetProfileId = _studio.value.selectedTargetProfileId,
                        profileId = _studio.value.selectedProfileId,
                        quickActionId = step,
                        outputLanguage = _studio.value.outputLanguage
                    )
                    val pair = PromptEngine.generateOfflineOptimization(req, frameworks.value)
                    text = pair.first
                    fw = pair.second
                }
                text to fw
            }
            finalizeStudioResult(
                originalDraft = initial,
                outputText = currentText,
                resolvedFw = lastFw,
                engineLabel = "Workflow (${workflow.steps.size} steps)",
                quickActionId = workflow.name,
                notice = "Completed workflow: ${workflow.steps.joinToString(" → ")}",
                maskedPii = false,
                saveHistory = settings.value.saveHistory
            )
        }
    }

    // --- Library (Local Room FTS4 + Authenticated Firestore Sync) ---
    fun saveCurrentToLibrary(title: String, labels: String) {
        val st = _studio.value
        val body = st.resultText.ifBlank { st.draft }.trim()
        if (body.isEmpty()) return
        viewModelScope.launch {
            val saved = repository.saveLibraryEntry(
                title = title,
                text = body,
                original = st.draft,
                labelsInput = labels,
                framework = st.resolvedFrameworkName,
                engine = st.usedEngineLabel
            )
            firestoreSync.createLibraryEntry(saved)
                .onFailure { _cloudSyncState.value = CloudSyncState.Error(it.message ?: "Cloud sync pending") }
            showToast("Saved & synced to Prompt Library")
        }
    }

    fun addLibraryPrompt(title: String, text: String, labels: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val saved = repository.saveLibraryEntry(title = title, text = text, labelsInput = labels)
            firestoreSync.createLibraryEntry(saved)
                .onFailure { _cloudSyncState.value = CloudSyncState.Error(it.message ?: "Cloud sync pending") }
            showToast("Prompt added & synced")
        }
    }

    fun updateLibraryPrompt(id: String, title: String, text: String, labels: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.updateLibraryEntry(id, title, text, labels)
            val normalized = PromptEngine.normalizeLabels(labels)
            firestoreSync.updateLibraryEntry(id, title, text, normalized)
                .onFailure { _cloudSyncState.value = CloudSyncState.Error(it.message ?: "Cloud sync pending") }
            showToast("Prompt updated & synced")
        }
    }

    fun toggleFavorite(id: String) {
        viewModelScope.launch {
            repository.toggleFavoriteLibraryEntry(id)
            repository.getLibraryById(id)?.let { updated ->
                firestoreSync.updateLibraryEntry(updated.id, updated.title, updated.text, updated.labels)
            }
        }
    }

    fun deleteLibraryPrompt(id: String) {
        viewModelScope.launch {
            repository.deleteLibraryEntry(id)
            firestoreSync.deleteLibraryEntry(id)
            clearTemplateVariables(id)
            showToast("Prompt deleted")
        }
    }

    // --- Project Memory (Local Room FTS4 + Authenticated Firestore Sync) ---
    fun createProject(name: String, onError: (String) -> Unit) {
        viewModelScope.launch {
            repository.createMemoryProject(name)
                .onSuccess { proj ->
                    _memoryProjectFilter.value = proj.id
                    firestoreSync.createMemoryProject(proj)
                        .onFailure { _cloudSyncState.value = CloudSyncState.Error(it.message ?: "Cloud sync pending") }
                    showToast("Project \"${proj.name}\" created & synced")
                }
                .onFailure { onError(it.message ?: "Could not create project") }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            val childIds = memories.value.filter { it.projectId == projectId }.map { it.id }
            repository.deleteMemoryProject(projectId)
            firestoreSync.deleteMemoryProject(projectId, childIds)
            _studio.update { st ->
                val validIds = memories.value.filter { it.projectId != projectId }.map { it.id }.toSet()
                st.copy(attachedMemoryIds = st.attachedMemoryIds.intersect(validIds))
            }
            showToast("Project deleted")
        }
    }

    fun addMemory(projectId: String, title: String, text: String, type: String, isPrivate: Boolean, onError: (String) -> Unit) {
        viewModelScope.launch {
            repository.addMemoryEntry(projectId, title, text, type, isPrivate)
                .onSuccess { entry ->
                    // Ensure parent project exists in Firestore before creating memory entry
                    projects.value.find { it.id == projectId }?.let { parent ->
                        firestoreSync.createMemoryProject(parent)
                    }
                    firestoreSync.createMemoryEntry(entry)
                        .onFailure { _cloudSyncState.value = CloudSyncState.Error(it.message ?: "Cloud sync pending") }
                    showToast("Memory entry saved & synced")
                }
                .onFailure { onError(it.message ?: "Could not save memory") }
        }
    }

    fun toggleMemoryPrivacy(entryId: String) {
        viewModelScope.launch {
            repository.toggleMemoryPrivacy(entryId)
            val updated = repository.getMemoryById(entryId)
            if (updated != null) {
                if (updated.isPrivate) {
                    _studio.update { it.copy(attachedMemoryIds = it.attachedMemoryIds - entryId) }
                }
                firestoreSync.updateMemoryPrivacy(entryId, updated.isPrivate)
            }
        }
    }

    fun deleteMemory(entryId: String) {
        viewModelScope.launch {
            repository.deleteMemoryEntry(entryId)
            firestoreSync.deleteMemoryEntry(entryId)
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
            firestoreSync.upsertEmailStyle(updated)
            showToast("Saved & synced ${preset.name} writing style")
        }
    }

    fun applyLearnedEmailTrait(trait: String) {
        val st = _email.value
        val preset = emailStyles.value.find { it.id == st.activeStyleId } ?: return
        val merged = EmailEngine.mergeStyleTraits(preset.instructions, listOf(trait))
        val updated = preset.copy(instructions = merged)
        viewModelScope.launch {
            repository.saveEmailStyle(updated)
            firestoreSync.upsertEmailStyle(updated)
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

            if (engine == EngineType.FIREBASE_AI) {
                val payload = EmailEngine.buildProviderTask(task, st.incomingEmail, st.notes, st.draftOutput, preset)
                _email.update {
                    it.copy(
                        isGenerating = true,
                        isStreaming = true,
                        errorMessage = null,
                        canFallbackOffline = false,
                        pendingFallbackTask = task,
                        statusNotice = if (!currentSettings.maskPiiBeforeSending) {
                            "Warning: PII masking is OFF for this live email request."
                        } else "Streaming via Built-in Gemini…"
                    )
                }
                try {
                    val result = firebaseAiEngine.streamCompletion(
                        systemPrompt = payload.systemPrompt,
                        userPrompt = payload.userMessage,
                        maskPiiBeforeSending = currentSettings.maskPiiBeforeSending,
                        onDelta = { acc -> _email.update { it.copy(draftOutput = acc) } }
                    )
                    savedStateHandle[KEY_EMAIL_OUTPUT] = result.text
                    repository.saveDraft(KEY_EMAIL_OUTPUT, result.text)
                    _email.update {
                        it.copy(
                            isGenerating = false,
                            isStreaming = false,
                            draftOutput = result.text,
                            lastGeneratedDraft = result.text,
                            advisoryHints = EmailEngine.checkEmail(it.incomingEmail, result.text, it.notes),
                            learnedTraits = emptyList(),
                            lastMaskedPii = result.maskedPii,
                            canFallbackOffline = false,
                            statusNotice = "Generated via ${result.modelUsed} (${preset.name} style)" +
                                if (result.maskedPii) " · PII masked & restored" else ""
                        )
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Log.e(TAG, "Firebase AI email generation failed", e)
                    _email.update {
                        it.copy(
                            isGenerating = false,
                            isStreaming = false,
                            canFallbackOffline = true,
                            pendingFallbackTask = task,
                            errorMessage = "Built-in Gemini error: ${e.localizedMessage ?: "Request interrupted"}"
                        )
                    }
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
                        "Warning: PII masking is OFF for this live email request."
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
                                        if (event.maskedPii) " · PII masked & restored" else ""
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
        viewModelScope.launch { repository.updateSettings { it.copy(themeId = themeId) } }
    }

    fun setEngine(engine: EngineType) {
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

    fun completeOnboarding() {
        viewModelScope.launch { repository.updateSettings { it.copy(hasCompletedOnboarding = true) } }
    }

    fun openRouteFromShortcut(route: String) {
        _pendingNavRoute.value = route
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

        viewModelScope.launch {
            _studio.update { it.copy(isLoadingClarify = true, errorMessage = null) }
            try {
                val questions = if (engine == EngineType.FIREBASE_AI) {
                    firebaseAiEngine.generateClarifyingQuestions(trimmed, currentSettings.maskPiiBeforeSending)
                } else {
                    withContext(Dispatchers.Default) {
                        PromptCoachingEngine.generateOfflineClarifyingQuestions(trimmed)
                    }
                }
                _studio.update { it.copy(isLoadingClarify = false, clarifyingQuestions = questions) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Clarify questions failed; using local prompts", e)
                val localFallback = PromptCoachingEngine.generateOfflineClarifyingQuestions(trimmed)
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

        viewModelScope.launch {
            _studio.update { it.copy(isLoadingVariants = true, errorMessage = null) }
            try {
                val (rawVariants, modelLabel) = if (engine == EngineType.FIREBASE_AI) {
                    val contextNote = buildString {
                        if (state.selectedTargetProfileId.isNotBlank()) {
                            PromptEngine.TARGET_PROFILES.find { it.id == state.selectedTargetProfileId }?.let {
                                appendLine("Target model: ${it.name}. ${it.systemGuidance}")
                            }
                        }
                        if (attached.isNotEmpty()) {
                            appendLine("Attached memory context:")
                            attached.forEach { appendLine("- ${it.title}: ${it.text.take(260)}") }
                        }
                    }
                    firebaseAiEngine.generatePromptVariants(trimmed, contextNote, currentSettings.maskPiiBeforeSending)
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
                        statusNotice = "Generated ${options.size} competing variants via $modelLabel."
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Variant generation failed", e)
                val fallbackRaw = PromptCoachingEngine.generateOfflineVariants(request, frameworks.value)
                val fallbackOpts = fallbackRaw.map { v ->
                    PromptVariantOption(
                        id = v.id,
                        styleLabel = v.styleLabel,
                        summary = v.summary,
                        text = v.text,
                        score = ScorerAndDiff.scorePrompt(v.text),
                        wordCount = ScorerAndDiff.wordCount(v.text)
                    )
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
        val orig = _studio.value.originalDraftBeforeResult.ifBlank { _studio.value.draft }
        val resolvedFw = frameworks.value.find { it.id == "costar" } ?: frameworks.value.first()
        viewModelScope.launch {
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
        runOptimize(quickActionId = null, customInstruction = instruction)
        showToast("Fixing: ${trait.label}")
    }

    fun importStarterTemplate(template: StarterPromptTemplate) {
        viewModelScope.launch {
            val saved = repository.saveLibraryEntry(
                title = template.title,
                text = template.text,
                labelsInput = template.labels.joinToString(", ")
            )
            firestoreSync.createLibraryEntry(saved)
            showToast("Saved \"${template.title}\" to Library")
        }
    }

    fun importStarterPack(pack: StarterPromptPack) {
        viewModelScope.launch {
            val existingTitles = library.value.map { it.title.lowercase() }.toSet()
            var added = 0
            pack.templates.forEach { tpl ->
                if (tpl.title.lowercase() !in existingTitles) {
                    val saved = repository.saveLibraryEntry(
                        title = tpl.title,
                        text = tpl.text,
                        labelsInput = tpl.labels.joinToString(", ")
                    )
                    firestoreSync.createLibraryEntry(saved)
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
        viewModelScope.launch {
            repository.updateSettings { it.copy(provider = provider) }
            repository.saveApiKeys(keys)
            showToast("Saved provider settings & encrypted keys in Android Keystore")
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
            firestoreSync.upsertFramework(framework)
            showToast("Saved & synced framework \"${framework.name}\"")
        }
    }

    fun deleteFramework(id: String) {
        viewModelScope.launch {
            repository.deleteFramework(id)
            firestoreSync.deleteFramework(id)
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
            val ids = history.value.map { it.id }
            repository.clearHistory()
            firestoreSync.clearHistory(ids)
            showToast("Prompt history cleared")
        }
    }

    suspend fun exportBackupJson(passphrase: String?): String = repository.exportBackupJson(passphrase)

    fun isEncryptedBackup(rawText: String): Boolean = repository.isEncryptedBackup(rawText)

    suspend fun importBackupJson(
        rawText: String,
        strategy: BackupConflictStrategy,
        passphrase: String?
    ): Result<ImportSummary> = runCatching {
        val summary = repository.importBackupJson(rawText, strategy, passphrase)
        // Push newly imported entries to Firestore in background
        viewModelScope.launch {
            library.value.forEach { firestoreSync.createLibraryEntry(it) }
            projects.value.forEach { firestoreSync.createMemoryProject(it) }
            memories.value.forEach { firestoreSync.createMemoryEntry(it) }
        }
        summary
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
