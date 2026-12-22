package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.withTransaction
import com.example.data.db.DraftSnapshotEntity
import com.example.data.db.EmailStyleEntity
import com.example.data.db.FrameworkEntity
import com.example.data.db.HistoryEntity
import com.example.data.db.LibraryEntity
import com.example.data.db.MemoryEntity
import com.example.data.db.MemoryProjectEntity
import com.example.data.db.PromptDatabase
import com.example.domain.EmailEngine
import com.example.domain.PromptEngine
import com.example.domain.SecretsGuard
import com.example.model.AppSettings
import com.example.model.BackupConflictStrategy
import com.example.model.withRetiredModelsReplaced
import com.example.model.EmailStylePreset
import com.example.model.EmailStyleSample
import com.example.model.HistoryEntry
import com.example.model.LibraryEntry
import com.example.model.MemoryEntry
import com.example.model.MemoryProject
import com.example.model.PromptFramework
import com.example.model.PromptWorkflow
import com.example.model.ProviderApiKeys
import com.example.security.SecureKeyVault
import com.example.widget.PromptHomeWidgetProvider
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
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "prompt_optimizer_prefs")

class PromptRepository(
    context: Context,
    private val db: PromptDatabase = PromptDatabase.getInstance(context),
    private val vault: SecureKeyVault = SecureKeyVault(context.applicationContext)
) {

    private val context: Context = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val settingsKey = stringPreferencesKey("app_settings_v1")
    private val customWorkflowsKey = stringPreferencesKey("custom_workflows_v1")

    private val _apiKeys = MutableStateFlow(ProviderApiKeys())
    val apiKeys: StateFlow<ProviderApiKeys> = _apiKeys.asStateFlow()

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val raw = prefs[settingsKey]
        if (raw.isNullOrBlank()) AppSettings()
        else runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
    }

    val workflows: Flow<List<PromptWorkflow>> = context.dataStore.data.map { prefs ->
        val custom = decodeCustomWorkflows(prefs[customWorkflowsKey])
        mergeWorkflows(custom)
    }

    val frameworks: Flow<List<PromptFramework>> = db.frameworkDao().observeAll().map { list ->
        if (list.isEmpty()) PromptEngine.DEFAULT_FRAMEWORKS
        else list.map { it.toModel() }
    }

    val library: Flow<List<LibraryEntry>> = db.libraryDao().observeAll().map { list ->
        list.map { it.toModel() }
    }

    val projects: Flow<List<MemoryProject>> = db.memoryDao().observeProjects().map { list ->
        list.map { it.toModel() }
    }

    val memories: Flow<List<MemoryEntry>> = db.memoryDao().observeMemories().map { list ->
        val now = System.currentTimeMillis()
        list.filter { it.expiresAt == 0L || it.expiresAt > now }.map { it.toModel() }
    }

    val history: Flow<List<HistoryEntry>> = db.historyDao().observeAll().map { list ->
        list.map { it.toModel() }
    }

    val emailStyles: Flow<List<EmailStylePreset>> = db.emailStyleDao().observeAll().map { list ->
        if (list.isEmpty()) EmailEngine.DEFAULT_STYLE_PRESETS
        else list.map { it.toModel() }
    }

    suspend fun initialize() = withContext(Dispatchers.IO) {
        migrateLegacyPlaintextKeysIfNeeded()
        val current = getCurrentSettings()
        val migratedProvider = current.provider.withRetiredModelsReplaced()
        if (migratedProvider != current.provider || current.firstLaunchEpochMs == 0L) {
            val now = System.currentTimeMillis()
            updateSettings {
                it.copy(
                    provider = it.provider.withRetiredModelsReplaced(),
                    firstLaunchEpochMs = if (it.firstLaunchEpochMs == 0L) now else it.firstLaunchEpochMs
                )
            }
        }
        _apiKeys.value = vault.loadKeys()
        migrateLegacyJsonFilesIfNeeded()

        if (db.frameworkDao().getAll().isEmpty()) {
            db.frameworkDao().insertAll(PromptEngine.DEFAULT_FRAMEWORKS.mapIndexed { i, fw -> fw.toEntity(i) })
        }
        if (db.emailStyleDao().getAll().isEmpty()) {
            db.emailStyleDao().insertAll(EmailEngine.DEFAULT_STYLE_PRESETS.map { it.toEntity() })
        }
        db.memoryDao().purgeExpired(System.currentTimeMillis())
    }

    private suspend fun migrateLegacyPlaintextKeysIfNeeded() {
        val raw = context.dataStore.data.first()[settingsKey] ?: return
        val _ = runCatching {
            val root = json.parseToJsonElement(raw).jsonObject
            val prov = root["provider"]?.jsonObject ?: return
            val legacyFree = prov["freeLlmApiKey"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val legacyOpenAi = prov["openAiApiKey"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val legacyAnthropic = prov["anthropicApiKey"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val legacyGemini = prov["geminiApiKey"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val legacyRouter = prov["openRouterApiKey"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val hasAny = listOf(legacyFree, legacyOpenAi, legacyAnthropic, legacyGemini, legacyRouter).any { it.isNotBlank() }
            if (hasAny) {
                val existing = vault.loadKeys()
                vault.saveKeys(
                    ProviderApiKeys(
                        freeLlmApiKey = existing.freeLlmApiKey.ifBlank { legacyFree },
                        openAiApiKey = existing.openAiApiKey.ifBlank { legacyOpenAi },
                        anthropicApiKey = existing.anthropicApiKey.ifBlank { legacyAnthropic },
                        geminiApiKey = existing.geminiApiKey.ifBlank { legacyGemini },
                        openRouterApiKey = existing.openRouterApiKey.ifBlank { legacyRouter }
                    )
                )
                // Re-write clean AppSettings without plaintext API keys
                val clean = json.decodeFromString<AppSettings>(raw)
                context.dataStore.edit { it[settingsKey] = json.encodeToString(clean) }
            }
        }
    }

    private suspend fun migrateLegacyJsonFilesIfNeeded() {
        val legacyDir = File(context.filesDir, "prompt_optimizer")
        if (!legacyDir.exists()) return
        val _ = runCatching {
            File(legacyDir, "library.json").takeIf { it.exists() }?.let { f ->
                val list = json.decodeFromString<List<LibraryEntry>>(f.readText())
                list.forEach { db.libraryDao().insert(it.toEntity()) }
                f.delete()
            }
            File(legacyDir, "memory_projects.json").takeIf { it.exists() }?.let { f ->
                val list = json.decodeFromString<List<MemoryProject>>(f.readText())
                list.forEach { db.memoryDao().insertProject(it.toEntity()) }
                f.delete()
            }
            File(legacyDir, "memory_entries.json").takeIf { it.exists() }?.let { f ->
                val list = json.decodeFromString<List<MemoryEntry>>(f.readText())
                list.forEach { db.memoryDao().insertMemory(it.toEntity()) }
                f.delete()
            }
            File(legacyDir, "history.json").takeIf { it.exists() }?.let { f ->
                val list = json.decodeFromString<List<HistoryEntry>>(f.readText())
                list.forEach { db.historyDao().insert(it.toEntity()) }
                f.delete()
            }
        }
    }

    // --- Settings & Hardware-Backed Keys ---
    suspend fun recordOptimizationCompleted(): AppSettings {
        var updated = AppSettings()
        updateSettings { current ->
            val now = System.currentTimeMillis()
            current.copy(
                firstLaunchEpochMs = if (current.firstLaunchEpochMs == 0L) now else current.firstLaunchEpochMs,
                completedOptimizationsCount = current.completedOptimizationsCount + 1
            ).also { updated = it }
        }
        return updated
    }

    suspend fun recordReviewPromptAttempt(nowMs: Long = System.currentTimeMillis()) {
        updateSettings { current ->
            current.copy(
                lastReviewPromptEpochMs = nowMs,
                reviewPromptCount = current.reviewPromptCount + 1
            )
        }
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

    suspend fun saveApiKeys(keys: ProviderApiKeys) {
        vault.saveKeys(keys)
        _apiKeys.value = keys
    }

    suspend fun getApiKeys(): ProviderApiKeys {
        val loaded = vault.loadKeys()
        _apiKeys.value = loaded
        return loaded
    }

    // --- Sub-20ms Room FTS4 Search off Main Thread ---
    suspend fun searchLibraryFts(query: String, labelFilter: String = ""): List<LibraryEntry> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            val results = if (trimmed.isEmpty()) {
                db.libraryDao().getAll().map { it.toModel() }
            } else {
                val fts = PromptDatabase.buildFtsQuery(trimmed)
                if (fts.isEmpty()) db.libraryDao().getAll().map { it.toModel() }
                else runCatching { db.libraryDao().searchFts(fts).map { it.toModel() } }
                    .getOrElse {
                        val q = trimmed.lowercase()
                        db.libraryDao().getAll().map { it.toModel() }.filter {
                            it.title.lowercase().contains(q) || it.text.lowercase().contains(q) ||
                                it.labels.any { l -> l.lowercase().contains(q) }
                        }
                    }
            }
            val label = labelFilter.trim()
            if (label.isEmpty()) results
            else results.filter { e -> e.labels.any { it.equals(label, ignoreCase = true) } }
        }

    suspend fun searchMemoriesFts(query: String, projectId: String): List<MemoryEntry> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            val now = System.currentTimeMillis()
            val raw = if (trimmed.isEmpty()) {
                db.memoryDao().getAllMemories().filter { projectId.isEmpty() || it.projectId == projectId }
            } else {
                val fts = PromptDatabase.buildFtsQuery(trimmed)
                if (fts.isEmpty()) db.memoryDao().getAllMemories().filter { projectId.isEmpty() || it.projectId == projectId }
                else runCatching { db.memoryDao().searchMemoriesFts(fts, projectId) }
                    .getOrElse {
                        val q = trimmed.lowercase()
                        db.memoryDao().getAllMemories().filter {
                            (projectId.isEmpty() || it.projectId == projectId) &&
                                (it.title.lowercase().contains(q) || it.text.lowercase().contains(q))
                        }
                    }
            }
            raw.filter { it.expiresAt == 0L || it.expiresAt > now }.map { it.toModel() }
        }

    // --- Draft Auto-Save (Process Death Survival) ---
    suspend fun saveDraft(key: String, content: String) = withContext(Dispatchers.IO) {
        db.draftDao().upsert(DraftSnapshotEntity(key, content, System.currentTimeMillis()))
    }

    suspend fun loadDraft(key: String): String = withContext(Dispatchers.IO) {
        db.draftDao().get(key).orEmpty()
    }

    // --- Frameworks ---
    suspend fun upsertFramework(framework: PromptFramework) = withContext(Dispatchers.IO) {
        val count = db.frameworkDao().getAll().size
        db.frameworkDao().insert(framework.toEntity(count))
    }

    suspend fun deleteFramework(id: String) = withContext(Dispatchers.IO) {
        if (db.frameworkDao().getAll().size <= 1) return@withContext
        db.frameworkDao().deleteById(id)
    }

    suspend fun resetFrameworks() = withContext(Dispatchers.IO) {
        db.frameworkDao().clearAll()
        db.frameworkDao().insertAll(PromptEngine.DEFAULT_FRAMEWORKS.mapIndexed { i, fw -> fw.toEntity(i) })
    }

    // --- Library CRUD ---
    suspend fun saveLibraryEntry(
        title: String,
        text: String,
        original: String = "",
        labelsInput: String = "",
        framework: String = "",
        engine: String = ""
    ): LibraryEntry = withContext(Dispatchers.IO) {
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
        db.libraryDao().insert(entry.toEntity())
        PromptHomeWidgetProvider.requestUpdate(context)
        entry
    }

    suspend fun updateLibraryEntry(id: String, title: String, text: String, labelsInput: String) =
        withContext(Dispatchers.IO) {
            val existing = db.libraryDao().getById(id) ?: return@withContext
            val body = text.trim().take(20000)
            val updated = existing.copy(
                title = title.trim().ifBlank { PromptEngine.deriveTitle(body) }.take(120),
                text = body,
                labelsText = PromptEngine.normalizeLabels(labelsInput).joinToString(", "),
                updatedAt = System.currentTimeMillis()
            )
            db.libraryDao().insert(updated)
            PromptHomeWidgetProvider.requestUpdate(context)
        }

    suspend fun toggleFavoriteLibraryEntry(id: String) = withContext(Dispatchers.IO) {
        val existing = db.libraryDao().getById(id) ?: return@withContext
        val labels = PromptEngine.normalizeLabels(existing.labelsText)
        val hasFav = labels.any { it.equals("Favorite", ignoreCase = true) }
        val nextLabels = if (hasFav) labels.filterNot { it.equals("Favorite", ignoreCase = true) }
        else listOf("Favorite") + labels
        db.libraryDao().insert(existing.copy(labelsText = nextLabels.take(10).joinToString(", "), updatedAt = System.currentTimeMillis()))
        PromptHomeWidgetProvider.requestUpdate(context)
    }

    suspend fun deleteLibraryEntry(id: String) = withContext(Dispatchers.IO) {
        db.libraryDao().deleteById(id)
        PromptHomeWidgetProvider.requestUpdate(context)
    }

    suspend fun getAllLibraryTitlesLowercase(): Set<String> = withContext(Dispatchers.IO) {
        db.libraryDao().getAll().map { it.title.lowercase() }.toSet()
    }

    // --- Project Memory CRUD ---
    suspend fun createMemoryProject(name: String): Result<MemoryProject> = withContext(Dispatchers.IO) {
        val cleaned = name.trim().take(70)
        if (cleaned.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Project name cannot be empty."))
        if (SecretsGuard.hasCredentials(cleaned)) {
            return@withContext Result.failure(IllegalArgumentException("Remove possible credentials from the project name."))
        }
        db.withTransaction {
            if (db.memoryDao().getAllProjects().any { it.name.equals(cleaned, ignoreCase = true) }) {
                return@withTransaction Result.failure(IllegalArgumentException("A project with that name already exists."))
            }
            val project = MemoryProject(id = UUID.randomUUID().toString(), name = cleaned)
            db.memoryDao().insertProject(project.toEntity())
            Result.success(project)
        }
    }

    /** Atomically returns an existing project (preferring [defaultName]) or creates [defaultName]. */
    suspend fun getOrCreateDefaultProject(defaultName: String = "General"): Result<MemoryProject> =
        withContext(Dispatchers.IO) {
            val cleaned = defaultName.trim().take(70)
            if (cleaned.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Project name cannot be empty."))
            db.withTransaction {
                val all = db.memoryDao().getAllProjects()
                val existing = all.firstOrNull { it.name.equals(cleaned, ignoreCase = true) }
                    ?: all.firstOrNull()
                if (existing != null) {
                    return@withTransaction Result.success(existing.toModel())
                }
                val project = MemoryProject(id = UUID.randomUUID().toString(), name = cleaned)
                db.memoryDao().insertProject(project.toEntity())
                Result.success(project)
            }
        }

    suspend fun deleteMemoryProject(projectId: String) = withContext(Dispatchers.IO) {
        db.memoryDao().deleteMemoriesByProject(projectId)
        db.memoryDao().deleteProject(projectId)
    }

    suspend fun addMemoryEntry(
        projectId: String,
        title: String,
        text: String,
        type: String,
        isPrivate: Boolean
    ): Result<MemoryEntry> = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().take(140)
        val cleanText = text.trim().take(20000)
        if (cleanTitle.isEmpty() || cleanText.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Title and content are required."))
        }
        if (SecretsGuard.hasCredentials(cleanTitle) || SecretsGuard.hasCredentials(cleanText)) {
            return@withContext Result.failure(IllegalArgumentException("Possible credentials detected. Remove secrets before saving."))
        }
        val entry = MemoryEntry(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            title = cleanTitle,
            text = cleanText,
            type = type,
            isPrivate = isPrivate
        )
        db.memoryDao().insertMemory(entry.toEntity())
        Result.success(entry)
    }

    suspend fun toggleMemoryPrivacy(entryId: String) = withContext(Dispatchers.IO) {
        val existing = db.memoryDao().getMemoryById(entryId) ?: return@withContext
        db.memoryDao().insertMemory(existing.copy(isPrivate = !existing.isPrivate, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteMemoryEntry(entryId: String) = withContext(Dispatchers.IO) {
        db.memoryDao().deleteMemory(entryId)
    }

    // --- History ---
    suspend fun recordHistory(
        original: String,
        optimized: String,
        frameworkId: String,
        frameworkName: String,
        engineId: String,
        score: Int?
    ): HistoryEntry = withContext(Dispatchers.IO) {
        val entry = HistoryEntry(
            id = UUID.randomUUID().toString(),
            original = SecretsGuard.privateHistoryText(original),
            optimized = SecretsGuard.privateHistoryText(optimized),
            frameworkId = frameworkId,
            frameworkName = frameworkName,
            engineId = engineId,
            score = score,
            createdAt = System.currentTimeMillis()
        )
        db.historyDao().insert(entry.toEntity())
        entry
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        db.historyDao().clearAll()
    }

    // --- Email Styles ---
    suspend fun saveEmailStyle(preset: EmailStylePreset) = withContext(Dispatchers.IO) {
        db.emailStyleDao().insert(preset.toEntity())
    }

    suspend fun getLibraryById(id: String): LibraryEntry? = withContext(Dispatchers.IO) {
        db.libraryDao().getById(id)?.toModel()
    }

    suspend fun getMemoryById(id: String): MemoryEntry? = withContext(Dispatchers.IO) {
        db.memoryDao().getMemoryById(id)?.toModel()
    }

    // --- Custom Multi-Step Workflows (DataStore-backed, 100% local-first) ---
    private fun decodeCustomWorkflows(raw: String?): List<PromptWorkflow> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<PromptWorkflow>>(raw).mapNotNull { wf ->
                val cleanName = wf.name.trim()
                val cleanSteps = PromptEngine.sanitizeWorkflowSteps(wf.steps)
                if (cleanName.isEmpty() || cleanSteps.isEmpty()) null
                else wf.copy(name = cleanName, steps = cleanSteps)
            }
        }.getOrDefault(emptyList())
    }

    private fun mergeWorkflows(custom: List<PromptWorkflow>): List<PromptWorkflow> {
        val customById = custom.associateBy { it.id }
        val defaultIds = PromptEngine.DEFAULT_WORKFLOWS.map { it.id }.toSet()
        val defaults = PromptEngine.DEFAULT_WORKFLOWS.map { def ->
            customById[def.id]?.copy(isDefault = true) ?: def
        }
        val extras = custom.filter { it.id !in defaultIds }.map { it.copy(isDefault = false) }
        return defaults + extras
    }

    private suspend fun getCurrentCustomWorkflows(): List<PromptWorkflow> = withContext(Dispatchers.IO) {
        decodeCustomWorkflows(context.dataStore.data.first()[customWorkflowsKey])
    }

    suspend fun upsertWorkflow(workflow: PromptWorkflow): PromptWorkflow = withContext(Dispatchers.IO) {
        val cleanName = workflow.name.trim()
        val cleanSteps = PromptEngine.sanitizeWorkflowSteps(workflow.steps)
        require(cleanName.isNotEmpty()) { "Workflow name is required." }
        require(cleanSteps.isNotEmpty()) { "Add at least one optimization step." }

        val defaultIds = PromptEngine.DEFAULT_WORKFLOWS.map { it.id }.toSet()
        val resolvedId = when {
            workflow.id.isBlank() || workflow.id in defaultIds -> "wf-${UUID.randomUUID().toString().take(8)}"
            else -> workflow.id.trim()
        }
        val normalized = PromptWorkflow(
            id = resolvedId,
            name = cleanName,
            steps = cleanSteps,
            isDefault = false
        )
        context.dataStore.edit { prefs ->
            val current = decodeCustomWorkflows(prefs[customWorkflowsKey]).toMutableList()
            val idx = current.indexOfFirst { it.id == normalized.id }
            if (idx >= 0) current[idx] = normalized else current.add(normalized)
            prefs[customWorkflowsKey] = json.encodeToString(current)
        }
        normalized
    }

    suspend fun deleteWorkflow(id: String) = withContext(Dispatchers.IO) {
        context.dataStore.edit { prefs ->
            val updated = decodeCustomWorkflows(prefs[customWorkflowsKey]).filterNot { it.id == id }
            prefs[customWorkflowsKey] = json.encodeToString(updated)
        }
    }

    suspend fun resetWorkflows() = withContext(Dispatchers.IO) {
        context.dataStore.edit { prefs ->
            prefs.remove(customWorkflowsKey)
        }
    }

    // --- SAF Lossless Backup Export & Import ---
    suspend fun exportBackupJson(passphrase: String? = null): String = withContext(Dispatchers.IO) {
        val bundle = BackupBundleV2(
            schemaVersion = 2,
            exportedAt = System.currentTimeMillis(),
            includesApiKeys = false,
            library = db.libraryDao().getAll().map { it.toModel() },
            frameworks = db.frameworkDao().getAll().map { it.toModel() },
            workflows = getCurrentCustomWorkflows(),
            memoryProjects = db.memoryDao().getAllProjects().map { it.toModel() },
            memoryEntries = db.memoryDao().getAllMemories().map { it.toModel() },
            emailStyles = db.emailStyleDao().getAll().map { it.toModel() },
            history = db.historyDao().getAll().map { it.toModel() }
        )
        BackupManager.exportToJson(bundle, vault, passphrase)
    }

    fun isEncryptedBackup(rawText: String): Boolean = BackupManager.isEncrypted(rawText, vault)

    suspend fun previewBackupImport(
        rawText: String,
        strategy: BackupConflictStrategy,
        passphrase: String? = null
    ): BackupMergePreview = withContext(Dispatchers.IO) {
        val bundle = BackupManager.parseBundle(rawText, vault, passphrase)
        val existingWorkflowIds = (
            PromptEngine.DEFAULT_WORKFLOWS.map { it.id } +
                getCurrentCustomWorkflows().map { it.id }
            ).toSet()
        BackupManager.previewMerge(
            bundle = bundle,
            existingLibraryIds = db.libraryDao().getAll().map { it.id }.toSet(),
            existingProjectIds = db.memoryDao().getAllProjects().map { it.id }.toSet(),
            existingMemoryIds = db.memoryDao().getAllMemories().map { it.id }.toSet(),
            existingFrameworkIds = db.frameworkDao().getAll().map { it.id }.toSet(),
            existingStyleIds = db.emailStyleDao().getAll().map { it.id }.toSet(),
            existingHistoryIds = db.historyDao().getAll().map { it.id }.toSet(),
            strategy = strategy,
            existingWorkflowIds = existingWorkflowIds
        )
    }

    suspend fun importBackupJson(
        rawText: String,
        strategy: BackupConflictStrategy,
        passphrase: String? = null
    ): ImportSummary = withContext(Dispatchers.IO) {
        val bundle = BackupManager.parseBundle(rawText, vault, passphrase)
        // One transaction: a failure mid-import rolls back instead of leaving half a backup applied.
        val dbSummary = db.withTransaction {
            var libCount = 0
            var projCount = 0
            var memCount = 0
            var fwCount = 0
            var styleCount = 0
            var histCount = 0
            var skipped = 0

            val existingLibIds = db.libraryDao().getAll().associateBy { it.id }
            for (entry in bundle.library) {
                val existing = existingLibIds[entry.id]
                val targetId = BackupManager.resolveConflictId(entry.id, existing != null, strategy)
                if (targetId == null) {
                    skipped++
                } else {
                    val entity = entry.copy(id = targetId).toEntity(rowId = if (targetId == existing?.id) existing.rowId else 0)
                    db.libraryDao().insert(entity)
                    libCount++
                }
            }

            val existingProjIds = db.memoryDao().getAllProjects().map { it.id }.toSet()
            val projectIdMap = HashMap<String, String>()
            for (proj in bundle.memoryProjects) {
                val targetId = BackupManager.resolveConflictId(proj.id, proj.id in existingProjIds, strategy)
                if (targetId == null) {
                    projectIdMap[proj.id] = proj.id
                    skipped++
                } else {
                    projectIdMap[proj.id] = targetId
                    db.memoryDao().insertProject(proj.copy(id = targetId).toEntity())
                    projCount++
                }
            }

            val existingMems = db.memoryDao().getAllMemories().associateBy { it.id }
            for (mem in bundle.memoryEntries) {
                val existing = existingMems[mem.id]
                val targetId = BackupManager.resolveConflictId(mem.id, existing != null, strategy)
                val resolvedProject = projectIdMap[mem.projectId] ?: mem.projectId
                // A memory whose project exists nowhere would be saved but never shown.
                if (targetId == null || resolvedProject !in existingProjIds && resolvedProject !in projectIdMap.values) {
                    skipped++
                } else {
                    val entity = mem.copy(id = targetId, projectId = resolvedProject)
                        .toEntity(rowId = if (targetId == existing?.id) existing.rowId else 0)
                    db.memoryDao().insertMemory(entity)
                    memCount++
                }
            }

            val existingFws = db.frameworkDao().getAll().associateBy { it.id }
            var fwOrder = existingFws.size
            for (fw in bundle.frameworks) {
                val exists = existingFws.containsKey(fw.id)
                val targetId = BackupManager.resolveConflictId(fw.id, exists, strategy)
                if (targetId == null) {
                    skipped++
                } else {
                    db.frameworkDao().insert(fw.copy(id = targetId).toEntity(fwOrder++))
                    fwCount++
                }
            }

            val existingStyles = db.emailStyleDao().getAll().associateBy { it.id }
            for (style in bundle.emailStyles) {
                val exists = existingStyles.containsKey(style.id)
                val targetId = BackupManager.resolveConflictId(style.id, exists, strategy)
                if (targetId == null) {
                    skipped++
                } else {
                    db.emailStyleDao().insert(style.copy(id = targetId).toEntity())
                    styleCount++
                }
            }

            val existingHistIds = db.historyDao().getAll().map { it.id }.toSet()
            for (h in bundle.history) {
                val targetId = BackupManager.resolveConflictId(h.id, h.id in existingHistIds, strategy)
                if (targetId == null) skipped++
                else {
                    db.historyDao().insert(h.copy(id = targetId).toEntity())
                    histCount++
                }
            }

            ImportSummary(libCount, projCount, memCount, fwCount, styleCount, histCount, skipped)
        }

        var wfImported = 0
        var wfSkipped = 0
        if (bundle.workflows.isNotEmpty()) {
            val defaultIds = PromptEngine.DEFAULT_WORKFLOWS.map { it.id }.toSet()
            context.dataStore.edit { prefs ->
                val current = decodeCustomWorkflows(prefs[customWorkflowsKey]).toMutableList()
                val existingIds = (defaultIds + current.map { it.id }).toMutableSet()
                for (wf in bundle.workflows) {
                    val cleanName = wf.name.trim()
                    val cleanSteps = PromptEngine.sanitizeWorkflowSteps(wf.steps)
                    if (cleanName.isEmpty() || cleanSteps.isEmpty()) {
                        wfSkipped++
                        continue
                    }
                    val targetId = BackupManager.resolveConflictId(wf.id, wf.id in existingIds, strategy)
                    if (targetId == null) {
                        wfSkipped++
                    } else {
                        val normalized = PromptWorkflow(
                            id = targetId,
                            name = cleanName,
                            steps = cleanSteps,
                            isDefault = targetId in defaultIds
                        )
                        val idx = current.indexOfFirst { it.id == targetId }
                        if (idx >= 0) current[idx] = normalized else current.add(normalized)
                        existingIds.add(targetId)
                        wfImported++
                    }
                }
                prefs[customWorkflowsKey] = json.encodeToString(current)
            }
        }

        val summary = dbSummary.copy(
            skippedCount = dbSummary.skippedCount + wfSkipped,
            workflowsImported = wfImported
        )
        if (summary.libraryImported > 0) {
            PromptHomeWidgetProvider.requestUpdate(context)
        }
        summary
    }

    // --- Entity Mappers ---
    private fun LibraryEntity.toModel() = LibraryEntry(
        id = id, title = title, text = text, original = original,
        labels = PromptEngine.normalizeLabels(labelsText), framework = framework,
        engine = engine, createdAt = createdAt, updatedAt = updatedAt
    )

    private fun LibraryEntry.toEntity(rowId: Long = 0) = LibraryEntity(
        rowId = rowId, id = id, title = title, text = text, original = original,
        labelsText = labels.joinToString(", "), framework = framework, engine = engine,
        createdAt = createdAt, updatedAt = updatedAt
    )

    private fun MemoryProjectEntity.toModel() = MemoryProject(id, name, createdAt, updatedAt)
    private fun MemoryProject.toEntity() = MemoryProjectEntity(id, name, createdAt, updatedAt)

    private fun MemoryEntity.toModel() = MemoryEntry(
        id = id, projectId = projectId, title = title, text = text, type = type,
        source = source, isPrivate = isPrivate, isArchived = isArchived,
        expiresAt = expiresAt, createdAt = createdAt, updatedAt = updatedAt
    )

    private fun MemoryEntry.toEntity(rowId: Long = 0) = MemoryEntity(
        rowId = rowId, id = id, projectId = projectId, title = title, text = text,
        type = type, source = source, isPrivate = isPrivate, isArchived = isArchived,
        expiresAt = expiresAt, createdAt = createdAt, updatedAt = updatedAt
    )

    private fun HistoryEntity.toModel() = HistoryEntry(id, original, optimized, frameworkId, frameworkName, engineId, score, createdAt)
    private fun HistoryEntry.toEntity() = HistoryEntity(id, original, optimized, frameworkId, frameworkName, engineId, score, createdAt)

    private fun FrameworkEntity.toModel() = PromptFramework(id, name, emoji, tagline, systemPrompt, template, isDefault)
    private fun PromptFramework.toEntity(order: Int) = FrameworkEntity(id, name, emoji, tagline, systemPrompt, template, isDefault, order)

    private fun EmailStyleEntity.toModel() = EmailStylePreset(
        id = id,
        name = name,
        instructions = instructions,
        samples = runCatching { json.decodeFromString<List<EmailStyleSample>>(samplesJson) }.getOrDefault(emptyList())
    )

    private fun EmailStylePreset.toEntity() = EmailStyleEntity(
        id = id, name = name, instructions = instructions, samplesJson = json.encodeToString(samples)
    )

    companion object {
        @Volatile
        private var instance: PromptRepository? = null

        fun getInstance(context: Context): PromptRepository =
            instance ?: synchronized(this) {
                instance ?: PromptRepository(context.applicationContext).also { instance = it }
            }
    }
}
