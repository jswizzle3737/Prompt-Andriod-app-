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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID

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
    val history: List<HistoryEntry> = emptyList()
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
        val raw = json.encodeToString(bundle)
        return if (!passphrase.isNullOrBlank()) {
            vault.encryptWithPassphrase(raw, passphrase)
        } else {
            raw
        }
    }

    fun isEncrypted(raw: String, vault: SecureKeyVault): Boolean = vault.isEncryptedEnvelope(raw)

    /**
     * Parses both native Android BackupBundleV2 JSON and Chrome browser extension JSON exports
     * (supporting `promptcraft_library`, `library`, `promptcraft_frameworks`, `frameworks`,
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
        val root = json.parseToJsonElement(plain).jsonObject
        val libraryArr = root["promptcraft_library"]?.jsonArray ?: root["library"]?.jsonArray
        val parsedLibrary = libraryArr?.mapNotNull { elem ->
            runCatching {
                val obj = elem.jsonObject
                val text = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (text.isEmpty()) return@mapNotNull null
                val labels = obj["labels"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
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
