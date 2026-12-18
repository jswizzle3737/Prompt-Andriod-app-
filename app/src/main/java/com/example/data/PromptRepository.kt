package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.EmailEngine
import com.example.domain.PromptEngine
import com.example.domain.SecretsGuard
import com.example.model.AppSettings
import com.example.model.EmailStylePreset
import com.example.model.HistoryEntry
import com.example.model.LibraryEntry
import com.example.model.MemoryEntry
import com.example.model.MemoryProject
import com.example.model.PromptFramework
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "prompt_optimizer_prefs")

class PromptRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val settingsKey = stringPreferencesKey("app_settings_v1")
    private val storeDir: File get() = File(context.filesDir, "prompt_optimizer").apply { mkdirs() }

    private val _frameworks = MutableStateFlow(PromptEngine.DEFAULT_FRAMEWORKS)
    val frameworks: StateFlow<List<PromptFramework>> = _frameworks.asStateFlow()

    private val _library = MutableStateFlow<List<LibraryEntry>>(emptyList())
    val library: StateFlow<List<LibraryEntry>> = _library.asStateFlow()

    private val _projects = MutableStateFlow<List<MemoryProject>>(emptyList())
    val projects: StateFlow<List<MemoryProject>> = _projects.asStateFlow()

    private val _memories = MutableStateFlow<List<MemoryEntry>>(emptyList())
    val memories: StateFlow<List<MemoryEntry>> = _memories.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    private val _emailStyles = MutableStateFlow(EmailEngine.DEFAULT_STYLE_PRESETS)
    val emailStyles: StateFlow<List<EmailStylePreset>> = _emailStyles.asStateFlow()

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val raw = prefs[settingsKey]
        if (raw.isNullOrBlank()) AppSettings()
        else runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
    }

    suspend fun loadAll() = withContext(Dispatchers.IO) {
        _frameworks.value = readJsonFile<List<PromptFramework>>("frameworks.json")
            ?.takeIf { it.isNotEmpty() } ?: PromptEngine.DEFAULT_FRAMEWORKS
        _library.value = readJsonFile<List<LibraryEntry>>("library.json")
            ?.sortedByDescending { it.updatedAt } ?: emptyList()
        _projects.value = readJsonFile<List<MemoryProject>>("memory_projects.json") ?: emptyList()
        val now = System.currentTimeMillis()
        _memories.value = (readJsonFile<List<MemoryEntry>>("memory_entries.json") ?: emptyList())
            .filter { it.expiresAt == 0L || it.expiresAt > now }
        _history.value = readJsonFile<List<HistoryEntry>>("history.json")
            ?.sortedByDescending { it.createdAt } ?: emptyList()
        _emailStyles.value = readJsonFile<List<EmailStylePreset>>("email_styles.json")
            ?.takeIf { it.isNotEmpty() } ?: EmailEngine.DEFAULT_STYLE_PRESETS
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = prefs[settingsKey]
                ?.let { runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull() }
                ?: AppSettings()
            prefs[settingsKey] = json.encodeToString(transform(current))
        }
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    // --- Frameworks ---
    suspend fun upsertFramework(framework: PromptFramework) {
        val current = _frameworks.value.toMutableList()
        val idx = current.indexOfFirst { it.id == framework.id }
        if (idx >= 0) current[idx] = framework else current.add(framework)
        _frameworks.value = current
        writeJsonFile("frameworks.json", current)
    }

    suspend fun deleteFramework(id: String) {
        val updated = _frameworks.value.filterNot { it.id == id }
        if (updated.isEmpty()) return
        _frameworks.value = updated
        writeJsonFile("frameworks.json", updated)
    }

    suspend fun resetFrameworks() {
        _frameworks.value = PromptEngine.DEFAULT_FRAMEWORKS
        writeJsonFile("frameworks.json", PromptEngine.DEFAULT_FRAMEWORKS)
    }

    // --- Prompt Library ---
    suspend fun saveLibraryEntry(
        title: String,
        text: String,
        original: String = "",
        labelsInput: String = "",
        framework: String = "",
        engine: String = ""
    ): LibraryEntry {
        val body = text.trim().take(20000)
        val now = System.currentTimeMillis()
        val entry = LibraryEntry(
            id = "lib_${UUID.randomUUID().toString().take(10)}",
            title = title.trim().ifBlank { PromptEngine.deriveTitle(body) }.take(120),
            text = body,
            original = original.trim().take(20000),
            labels = PromptEngine.normalizeLabels(labelsInput),
            framework = framework,
            engine = engine,
            createdAt = now,
            updatedAt = now
        )
        val updated = (listOf(entry) + _library.value).take(500)
        _library.value = updated
        writeJsonFile("library.json", updated)
        return entry
    }

    suspend fun updateLibraryEntry(id: String, title: String, text: String, labelsInput: String) {
        val now = System.currentTimeMillis()
        val updated = _library.value.map { entry ->
            if (entry.id == id) {
                val body = text.trim().take(20000)
                entry.copy(
                    title = title.trim().ifBlank { PromptEngine.deriveTitle(body) }.take(120),
                    text = body,
                    labels = PromptEngine.normalizeLabels(labelsInput),
                    updatedAt = now
                )
            } else entry
        }.sortedByDescending { it.updatedAt }
        _library.value = updated
        writeJsonFile("library.json", updated)
    }

    suspend fun toggleFavoriteLibraryEntry(id: String) {
        val now = System.currentTimeMillis()
        val updated = _library.value.map { entry ->
            if (entry.id == id) {
                val hasFav = entry.labels.any { it.equals("Favorite", ignoreCase = true) }
                val newLabels = if (hasFav) {
                    entry.labels.filterNot { it.equals("Favorite", ignoreCase = true) }
                } else {
                    listOf("Favorite") + entry.labels
                }
                entry.copy(labels = newLabels.take(10), updatedAt = now)
            } else entry
        }
        _library.value = updated
        writeJsonFile("library.json", updated)
    }

    suspend fun deleteLibraryEntry(id: String) {
        val updated = _library.value.filterNot { it.id == id }
        _library.value = updated
        writeJsonFile("library.json", updated)
    }

    // --- Project Memory ---
    suspend fun createMemoryProject(name: String): Result<MemoryProject> {
        val cleaned = name.trim().take(70)
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Project name cannot be empty."))
        if (SecretsGuard.hasCredentials(cleaned)) {
            return Result.failure(IllegalArgumentException("Remove possible credentials from the project name."))
        }
        if (_projects.value.any { it.name.equals(cleaned, ignoreCase = true) }) {
            return Result.failure(IllegalArgumentException("A project with that name already exists."))
        }
        val project = MemoryProject(id = UUID.randomUUID().toString(), name = cleaned)
        val updated = listOf(project) + _projects.value
        _projects.value = updated
        writeJsonFile("memory_projects.json", updated)
        return Result.success(project)
    }

    suspend fun deleteMemoryProject(projectId: String) {
        val updatedProjects = _projects.value.filterNot { it.id == projectId }
        val updatedMemories = _memories.value.filterNot { it.projectId == projectId }
        _projects.value = updatedProjects
        _memories.value = updatedMemories
        writeJsonFile("memory_projects.json", updatedProjects)
        writeJsonFile("memory_entries.json", updatedMemories)
    }

    suspend fun addMemoryEntry(
        projectId: String,
        title: String,
        text: String,
        type: String,
        isPrivate: Boolean
    ): Result<MemoryEntry> {
        val cleanTitle = title.trim().take(140)
        val cleanText = text.trim().take(20000)
        if (cleanTitle.isEmpty() || cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Title and content are required."))
        }
        if (SecretsGuard.hasCredentials(cleanTitle) || SecretsGuard.hasCredentials(cleanText)) {
            return Result.failure(IllegalArgumentException("Possible credentials detected. Remove secrets before saving to memory."))
        }
        val entry = MemoryEntry(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            title = cleanTitle,
            text = cleanText,
            type = type,
            isPrivate = isPrivate
        )
        val updated = listOf(entry) + _memories.value
        _memories.value = updated
        writeJsonFile("memory_entries.json", updated)
        return Result.success(entry)
    }

    suspend fun toggleMemoryPrivacy(entryId: String) {
        val updated = _memories.value.map { e ->
            if (e.id == entryId) e.copy(isPrivate = !e.isPrivate, updatedAt = System.currentTimeMillis()) else e
        }
        _memories.value = updated
        writeJsonFile("memory_entries.json", updated)
    }

    suspend fun deleteMemoryEntry(entryId: String) {
        val updated = _memories.value.filterNot { it.id == entryId }
        _memories.value = updated
        writeJsonFile("memory_entries.json", updated)
    }

    // --- History (with PII redaction) ---
    suspend fun recordHistory(
        original: String,
        optimized: String,
        frameworkId: String,
        frameworkName: String,
        engineId: String,
        score: Int?
    ) {
        val entry = HistoryEntry(
            id = UUID.randomUUID().toString(),
            original = SecretsGuard.privateHistoryText(original),
            optimized = SecretsGuard.privateHistoryText(optimized),
            frameworkId = frameworkId,
            frameworkName = frameworkName,
            engineId = engineId,
            score = score
        )
        val updated = (listOf(entry) + _history.value).take(100)
        _history.value = updated
        writeJsonFile("history.json", updated)
    }

    suspend fun clearHistory() {
        _history.value = emptyList()
        writeJsonFile("history.json", emptyList<HistoryEntry>())
    }

    // --- Email Writing Styles ---
    suspend fun saveEmailStyle(preset: EmailStylePreset) {
        val updated = _emailStyles.value.map { if (it.id == preset.id) preset else it }
        _emailStyles.value = updated
        writeJsonFile("email_styles.json", updated)
    }

    private suspend inline fun <reified T> readJsonFile(name: String): T? = withContext(Dispatchers.IO) {
        val file = File(storeDir, name)
        if (!file.exists()) return@withContext null
        runCatching { json.decodeFromString<T>(file.readText()) }.getOrNull()
    }

    private suspend inline fun <reified T> writeJsonFile(name: String, data: T) = withContext(Dispatchers.IO) {
        val target = File(storeDir, name)
        val tmp = File(storeDir, "$name.tmp")
        tmp.writeText(json.encodeToString(data))
        tmp.renameTo(target)
    }
}
