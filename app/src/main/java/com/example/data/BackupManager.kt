package com.example.data

import com.example.domain.PromptEngine
import com.example.model.BackupConflictStrategy
import com.example.model.EmailStylePreset
import com.example.model.HistoryEntry
import com.example.model.LibraryEntry
import com.example.model.MemoryEntry
import com.example.model.MemoryProject
import com.example.model.PromptFramework
import com.example.security.SecureKeyVault
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID

/** A Library item in the Chrome extension's own `{ "version": 1, "entries": [...] }` shape. */
@Serializable
data class ExtensionLibraryItem(
    val title: String = "",
    val text: String = "",
    val original: String = "",
    val labels: List<String> = emptyList(),
    val framework: String = "",
    val engine: String = ""
)

/** A custom framework in the Chrome extension's own `{ "version": 1, "frameworks": [...] }` shape. */
@Serializable
data class ExtensionFrameworkItem(
    val id: String = "",
    val name: String = "",
    val tagline: String = "",
    val icon: String = "",
    val systemPrompt: String = "",
    val template: String = ""
)

@Serializable
data class BackupBundleV2(
    val schemaVersion: Int = 2,
    val app: String = "PromptOptimizer",
    val exportedAt: Long = System.currentTimeMillis(),
    val includesApiKeys: Boolean = false,
    @SerialName("promptcraft_library") val library: List<LibraryEntry> = emptyList(),
    @SerialName("promptcraft_frameworks") val frameworks: List<PromptFramework> = emptyList(),
    val memoryProjects: List<MemoryProject> = emptyList(),
    val memoryEntries: List<MemoryEntry> = emptyList(),
    val emailStyles: List<EmailStylePreset> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    // Copies in the Chrome extension's own import shapes, so the extension's Library and
    // Frameworks importers can read an Android backup file. Android ignores them on import.
    @SerialName("entries") val extensionEntries: List<ExtensionLibraryItem> = emptyList(),
    @SerialName("frameworks") val extensionFrameworks: List<ExtensionFrameworkItem> = emptyList()
)

data class ImportSummary(
    val libraryImported: Int,
    val memoryProjectsImported: Int,
    val memoryEntriesImported: Int,
    val frameworksImported: Int,
    val emailStylesImported: Int,
    val historyImported: Int,
    val skippedCount: Int
)

object BackupManager {

    private const val EXTENSION_MEMORY_FORMAT = "PromptOptimizer.memory.1"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun exportToJson(
        bundle: BackupBundleV2,
        vault: SecureKeyVault,
        passphrase: String? = null
    ): String {
        val raw = toPortableJson(bundle)
        return if (!passphrase.isNullOrBlank()) {
            vault.encryptWithPassphrase(raw, passphrase)
        } else {
            raw
        }
    }

    /** Android bundle JSON plus copies in the Chrome extension's Library/Frameworks import shapes. */
    internal fun toPortableJson(bundle: BackupBundleV2): String {
        val portable = bundle.copy(
            extensionEntries = bundle.library.map {
                ExtensionLibraryItem(it.title, it.text, it.original, it.labels, it.framework, it.engine)
            },
            // Built-in frameworks are left out so they never overwrite the extension's own defaults.
            extensionFrameworks = bundle.frameworks.filterNot { it.isDefault }.map {
                ExtensionFrameworkItem(it.id, it.name, it.tagline, it.emoji, it.systemPrompt, it.template)
            }
        )
        return json.encodeToString(portable)
    }

    fun isEncrypted(raw: String, vault: SecureKeyVault): Boolean = vault.isEncryptedEnvelope(raw)

    /**
     * Parses both native Android BackupBundleV2 JSON and Chrome browser extension JSON exports
     * (supporting `promptcraft_library`, `library`, `entries`, bare arrays, `promptcraft_frameworks`, `frameworks`,
     * `PromptOptimizer.memory.1` project files,
     * `memoryProjects`, `projects`, `memoryEntries`, `memories`, `emailStyles`, `emailStyle`, `history`).
     */
    fun parseBundle(rawText: String, vault: SecureKeyVault, passphrase: String? = null): BackupBundleV2 {
        val plain = if (vault.isEncryptedEnvelope(rawText)) {
            if (passphrase.isNullOrBlank()) {
                throw IllegalStateException("This backup is encrypted. Enter the passphrase to unlock it.")
            }
            vault.decryptWithPassphrase(rawText, passphrase)
        } else {
            rawText
        }
        return parsePlainBundle(plain)
    }

    /** Parses an already-decrypted backup. Pure JSON logic, so it is unit-testable on the JVM. */
    internal fun parsePlainBundle(plain: String): BackupBundleV2 {
        // Try direct v2 decode first; failure falls through to the extension parser.
        val _ = runCatching {
            val decoded = json.decodeFromString<BackupBundleV2>(plain)
            if (decoded.library.isNotEmpty() || decoded.memoryProjects.isNotEmpty() ||
                decoded.memoryEntries.isNotEmpty() || decoded.frameworks.isNotEmpty() ||
                decoded.emailStyles.isNotEmpty() || decoded.history.isNotEmpty()
            ) {
                return decoded
            }
        }

        // Browser extension compatibility parser
        val root: JsonObject = when (val rootElement = json.parseToJsonElement(plain)) {
            // The extension's Library and Frameworks importers also accept a bare JSON array.
            is JsonArray -> {
                val first = rootElement.firstOrNull() as? JsonObject
                val looksLikeFrameworks = first != null && "name" in first && "text" !in first &&
                    ("systemPrompt" in first || "template" in first)
                JsonObject(mapOf((if (looksLikeFrameworks) "frameworks" else "entries") to rootElement))
            }
            else -> rootElement.jsonObject
        }
        if (root["format"]?.jsonPrimitive?.contentOrNull == EXTENSION_MEMORY_FORMAT) {
            return parseExtensionMemory(root)
        }
        // Extension Library export: { "version": 1, "entries": [...] }
        val libraryArr = root["promptcraft_library"]?.jsonArray ?: root["library"]?.jsonArray
            ?: root["entries"]?.jsonArray
        val parsedLibrary = libraryArr?.mapNotNull { elem ->
            runCatching {
                val obj = elem.jsonObject
                val text = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (text.isEmpty()) return@mapNotNull null
                val labels = labelsOf(obj["labels"])
                LibraryEntry(
                    id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "ext_${UUID.randomUUID().toString().take(8)}",
                    title = obj["title"]?.jsonPrimitive?.contentOrNull?.ifBlank { PromptEngine.deriveTitle(text) }
                        ?: PromptEngine.deriveTitle(text),
                    text = text,
                    original = obj["original"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    labels = labels,
                    framework = obj["framework"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    engine = obj["engine"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis(),
                    updatedAt = obj["updatedAt"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
                )
            }.getOrNull()
        } ?: emptyList()

        val fwArr = root["promptcraft_frameworks"]?.jsonArray ?: root["frameworks"]?.jsonArray
        val parsedFrameworks = fwArr?.mapNotNull { elem ->
            runCatching {
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                PromptFramework(
                    id = id,
                    name = name,
                    emoji = obj["icon"]?.jsonPrimitive?.contentOrNull
                        ?: obj["emoji"]?.jsonPrimitive?.contentOrNull ?: "🧩",
                    tagline = obj["tagline"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    systemPrompt = obj["systemPrompt"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    template = obj["template"]?.jsonPrimitive?.contentOrNull ?: "{{prompt}}",
                    isDefault = obj["isDefault"]?.jsonPrimitive?.booleanOrNull == true
                )
            }.getOrNull()
        } ?: emptyList()

        val projectsArr = root["memoryProjects"]?.jsonArray ?: root["projects"]?.jsonArray
        val parsedProjects = projectsArr?.mapNotNull { elem ->
            runCatching {
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: UUID.randomUUID().toString()
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (name.isEmpty()) return@mapNotNull null
                MemoryProject(id = id, name = name)
            }.getOrNull()
        } ?: emptyList()

        val memArr = root["memoryEntries"]?.jsonArray ?: root["memories"]?.jsonArray
        val parsedMemories = memArr?.mapNotNull { elem ->
            runCatching {
                val obj = elem.jsonObject
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val text = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isEmpty() || text.isEmpty()) return@mapNotNull null
                MemoryEntry(
                    id = obj["id"]?.jsonPrimitive?.contentOrNull ?: UUID.randomUUID().toString(),
                    projectId = obj["projectId"]?.jsonPrimitive?.contentOrNull
                        ?: obj["project"]?.jsonPrimitive?.contentOrNull
                        ?: parsedProjects.firstOrNull()?.id.orEmpty(),
                    title = title,
                    text = text,
                    type = obj["type"]?.jsonPrimitive?.contentOrNull ?: "Note",
                    source = obj["source"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    isPrivate = obj["isPrivate"]?.jsonPrimitive?.booleanOrNull
                        ?: obj["private"]?.jsonPrimitive?.booleanOrNull ?: true,
                    isArchived = obj["isArchived"]?.jsonPrimitive?.booleanOrNull
                        ?: obj["archived"]?.jsonPrimitive?.booleanOrNull ?: false,
                    expiresAt = obj["expiresAt"]?.jsonPrimitive?.longOrNull
                        ?: obj["expires"]?.jsonPrimitive?.longOrNull ?: 0L
                )
            }.getOrNull()
        } ?: emptyList()

        val styles = mutableListOf<EmailStylePreset>()
        root["emailStyles"]?.jsonArray?.forEach { elem ->
            runCatching { json.decodeFromString<EmailStylePreset>(elem.toString()) }.getOrNull()?.let { styles.add(it) }
        }
        (root["emailStyle"] as? JsonObject)?.let { single ->
            val inst = single["instructions"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (inst.isNotBlank()) {
                styles.add(EmailStylePreset(id = "professional", name = "Professional", instructions = inst))
            }
        }

        return BackupBundleV2(
            library = parsedLibrary,
            frameworks = parsedFrameworks,
            memoryProjects = parsedProjects,
            memoryEntries = parsedMemories,
            emailStyles = styles
        )
    }

    /** Labels arrive as a JSON array, or as one comma-separated string in older exports. */
    private fun labelsOf(element: JsonElement?): List<String> = when (element) {
        is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }
        is JsonPrimitive -> element.contentOrNull.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        else -> emptyList()
    }

    /**
     * The extension's Project Memory export: one project per file,
     * `{ "format": "PromptOptimizer.memory.1", "name": ..., "entries": [{ title, text, type, expires, private, archived }] }`.
     * Like the extension, expired entries are skipped and imported entries start private.
     */
    private fun parseExtensionMemory(root: JsonObject): BackupBundleV2 {
        val name = root["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            .ifBlank { "Imported memory" }.take(120)
        // Derived from the name, so importing the same project file again maps to the same project.
        val projectId = "ext_" + name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "memory" }
        val now = System.currentTimeMillis()
        val entries = root["entries"]?.jsonArray.orEmpty().mapNotNull { elem ->
            runCatching {
                val obj = elem.jsonObject
                val text = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val expires = obj["expires"]?.jsonPrimitive?.longOrNull ?: 0L
                if (text.isEmpty() || expires in 1..now) return@mapNotNull null
                MemoryEntry(
                    id = "ext_mem_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    projectId = projectId,
                    title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        .ifBlank { PromptEngine.deriveTitle(text) }.take(140),
                    text = text,
                    type = obj["type"]?.jsonPrimitive?.contentOrNull ?: "Note",
                    source = obj["source"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    isPrivate = true,
                    isArchived = obj["archived"]?.jsonPrimitive?.booleanOrNull ?: false,
                    expiresAt = expires
                )
            }.getOrNull()
        }
        return BackupBundleV2(
            memoryProjects = listOf(MemoryProject(id = projectId, name = name)),
            memoryEntries = entries
        )
    }

    fun resolveConflictId(
        incomingId: String,
        exists: Boolean,
        strategy: BackupConflictStrategy
    ): String? {
        if (!exists) return incomingId
        return when (strategy) {
            BackupConflictStrategy.SKIP -> null
            BackupConflictStrategy.OVERWRITE -> incomingId
            BackupConflictStrategy.KEEP_BOTH -> "${incomingId}_${UUID.randomUUID().toString().take(6)}"
        }
    }
}
