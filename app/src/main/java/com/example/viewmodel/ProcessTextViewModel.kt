package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PromptRepository
import com.example.domain.EmailEngine
import com.example.domain.EmailTask
import com.example.domain.OptimizationRequest
import com.example.domain.PromptEngine
import com.example.domain.SecretsGuard
import com.example.domain.SmartShareDetector
import com.example.model.AppSettings
import com.example.model.EngineType
import com.example.model.PromptFramework
import com.example.model.ProviderApiKeys
import com.example.network.AiProviderClient
import com.example.network.StreamEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ProcessTextUiState(
    val selectedText: String = "",
    val settings: AppSettings = AppSettings(),
    val settingsLoaded: Boolean = false,
    val frameworks: List<PromptFramework> = PromptEngine.DEFAULT_FRAMEWORKS,
    val apiKeys: ProviderApiKeys = ProviderApiKeys(),
    val isEmailMode: Boolean = false,
    val selectedFrameworkId: String = "auto",
    val outputText: String = "",
    val isRunning: Boolean = false,
    val errorMsg: String? = null,
    val hasSensitive: Boolean = false
)

/**
 * Survives configuration changes for [com.example.ProcessTextActivity], waits for persisted
 * settings before evaluating Email mode / initial preview, runs offline compute off the main
 * thread, and tracks/catches streaming job errors cleanly.
 */
class ProcessTextViewModel(
    selectedText: String,
    private val repository: PromptRepository,
    private val providerClient: AiProviderClient = AiProviderClient()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ProcessTextUiState(
            selectedText = selectedText,
            hasSensitive = SecretsGuard.detectSecrets(selectedText).isNotEmpty()
        )
    )
    val uiState: StateFlow<ProcessTextUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null
    private var userToggledMode = false
    private var userTriggeredAction = false

    init {
        viewModelScope.launch {
            try {
                repository.initialize()
                val loadedSettings = repository.getCurrentSettings()
                val loadedFrameworks = repository.frameworks.first()
                val loadedKeys = repository.getApiKeys()
                val detectedEmail = loadedSettings.emailEnabled &&
                    SmartShareDetector.looksLikeEmail(selectedText)

                _uiState.update { current ->
                    val nextEmailMode = if (userToggledMode) current.isEmailMode else detectedEmail
                    current.copy(
                        settings = loadedSettings,
                        settingsLoaded = true,
                        frameworks = loadedFrameworks,
                        apiKeys = loadedKeys,
                        isEmailMode = nextEmailMode
                    )
                }

                if (!userTriggeredAction) {
                    runLocalInstant(if (_uiState.value.isEmailMode) "reply" else null)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize ProcessTextViewModel", e)
                _uiState.update { it.copy(settingsLoaded = true, errorMsg = e.message ?: "Failed to load settings.") }
            }
        }
    }

    fun setEmailMode(emailMode: Boolean) {
        userToggledMode = true
        userTriggeredAction = true
        _uiState.update { it.copy(isEmailMode = emailMode) }
        runLocalInstant(if (emailMode) "reply" else null)
    }

    fun selectFramework(frameworkId: String) {
        userTriggeredAction = true
        _uiState.update { it.copy(selectedFrameworkId = frameworkId) }
        runTransform(null)
    }

    fun cancelActive() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update { it.copy(isRunning = false) }
    }

    fun runLocalInstant(actionId: String? = null) {
        userTriggeredAction = true
        activeJob?.cancel()
        activeJob = null
        _uiState.update { it.copy(isRunning = false, errorMsg = null) }

        val snapshot = _uiState.value
        activeJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                if (snapshot.isEmailMode) {
                    val task = mapEmailTask(actionId)
                    EmailEngine.generateOfflineEmail(
                        task = task,
                        incomingEmail = snapshot.selectedText,
                        notes = "",
                        currentDraft = snapshot.selectedText,
                        stylePreset = EmailEngine.DEFAULT_STYLE_PRESETS.first()
                    )
                } else {
                    PromptEngine.generateOfflineOptimization(
                        request = OptimizationRequest(
                            draft = snapshot.selectedText,
                            frameworkId = snapshot.selectedFrameworkId,
                            quickActionId = actionId
                        ),
                        frameworks = snapshot.frameworks
                    ).first
                }
            }
            _uiState.update { it.copy(outputText = result, isRunning = false) }
        }
    }

    fun runTransform(actionId: String? = null) {
        userTriggeredAction = true
        activeJob?.cancel()
        activeJob = null

        val initialState = _uiState.value
        if (initialState.settingsLoaded && EngineType.fromId(initialState.settings.engineId) == EngineType.OFFLINE) {
            runLocalInstant(actionId)
            return
        }

        _uiState.update {
            it.copy(
                errorMsg = null,
                outputText = "",
                isRunning = true
            )
        }

        activeJob = viewModelScope.launch {
            try {
                val stateAfterLoad = if (!_uiState.value.settingsLoaded) {
                    val loadedSettings = repository.getCurrentSettings()
                    val loadedFrameworks = repository.frameworks.first()
                    val loadedKeys = repository.getApiKeys()
                    _uiState.update {
                        it.copy(
                            settings = loadedSettings,
                            settingsLoaded = true,
                            frameworks = loadedFrameworks,
                            apiKeys = loadedKeys
                        )
                    }
                    _uiState.value
                } else {
                    _uiState.value
                }

                val engine = EngineType.fromId(stateAfterLoad.settings.engineId)
                if (engine == EngineType.OFFLINE) {
                    runLocalInstant(actionId)
                    return@launch
                }

                val (sysPrompt, userMsg) = if (stateAfterLoad.isEmailMode) {
                    val payload = EmailEngine.buildProviderTask(
                        task = mapEmailTask(actionId),
                        incomingEmail = stateAfterLoad.selectedText,
                        notes = "",
                        currentDraft = stateAfterLoad.selectedText,
                        stylePreset = EmailEngine.DEFAULT_STYLE_PRESETS.first()
                    )
                    payload.systemPrompt to payload.userMessage
                } else {
                    val built = PromptEngine.buildProviderPrompts(
                        request = OptimizationRequest(
                            draft = stateAfterLoad.selectedText,
                            frameworkId = stateAfterLoad.selectedFrameworkId,
                            quickActionId = actionId
                        ),
                        frameworks = stateAfterLoad.frameworks
                    )
                    built.first to built.second
                }

                providerClient.generateStream(
                    engine = engine,
                    settings = stateAfterLoad.settings.provider,
                    apiKeys = stateAfterLoad.apiKeys,
                    systemPrompt = sysPrompt,
                    userMessage = userMsg,
                    maskPii = stateAfterLoad.settings.maskPiiBeforeSending
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Chunk -> _uiState.update { it.copy(outputText = event.accumulated) }
                        is StreamEvent.Completed -> _uiState.update {
                            it.copy(outputText = event.finalText, isRunning = false)
                        }
                        is StreamEvent.Error -> _uiState.update {
                            it.copy(isRunning = false, errorMsg = event.message)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "ProcessText stream failed", e)
                _uiState.update {
                    it.copy(
                        isRunning = false,
                        errorMsg = e.message ?: "Request interrupted."
                    )
                }
            }
        }
    }

    private fun mapEmailTask(actionId: String?): EmailTask = when (actionId) {
        "summary" -> EmailTask.SUMMARY
        "shorter" -> EmailTask.SHORTER
        "formal" -> EmailTask.FORMAL
        "friendly" -> EmailTask.FRIENDLY
        else -> EmailTask.REPLY
    }

    companion object {
        private const val TAG = "ProcessTextViewModel"
    }
}
