package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PromptRepository
import com.example.model.AppSettings
import com.example.model.LibraryEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class QuickLibraryUiState(
    val settings: AppSettings = AppSettings(),
    val isInitialized: Boolean = false,
    val query: String = "",
    val results: List<LibraryEntry> = emptyList(),
    val initialPrefillEntry: LibraryEntry? = null
)

/**
 * Unidirectional state holder for [com.example.QuickLibrarySheetActivity].
 * Survives configuration changes, initializes local Room/DataStore persistence off the main thread,
 * and cancels superseded FTS4 search queries cleanly.
 */
class QuickLibraryViewModel(
    private val prefillEntryId: String,
    private val repository: PromptRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickLibraryUiState())
    val uiState: StateFlow<QuickLibraryUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            try {
                repository.initialize()
                val loadedSettings = repository.getCurrentSettings()
                val prefill = if (prefillEntryId.isNotEmpty()) {
                    repository.getLibraryById(prefillEntryId)
                } else {
                    null
                }
                _uiState.update {
                    it.copy(
                        settings = loadedSettings,
                        isInitialized = true,
                        initialPrefillEntry = prefill
                    )
                }
                runSearch(_uiState.value.query)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize QuickLibraryViewModel", e)
                _uiState.update { it.copy(isInitialized = true) }
            }
        }
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query) }
        if (_uiState.value.isInitialized) {
            runSearch(query)
        }
    }

    private fun runSearch(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            try {
                val fetched = repository.searchLibraryFts(query)
                val ordered = if (query.isBlank()) {
                    fetched.sortedByDescending { entry ->
                        entry.labels.any { it.equals("Favorite", ignoreCase = true) }
                    }
                } else {
                    fetched
                }
                _uiState.update { it.copy(results = ordered) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "QuickLibrary FTS search failed", e)
            }
        }
    }

    companion object {
        private const val TAG = "QuickLibraryViewModel"
    }
}
