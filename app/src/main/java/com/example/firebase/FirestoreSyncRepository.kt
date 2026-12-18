package com.example.firebase

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.model.EmailStylePreset
import com.example.model.HistoryEntry
import com.example.model.LibraryEntry
import com.example.model.MemoryEntry
import com.example.model.MemoryProject
import com.example.model.PromptFramework
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class LibraryPromptDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val text: String = "",
    val original: String = "",
    val labels: List<String> = emptyList(),
    val framework: String = "",
    val engine: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryProjectDoc(
    @DocumentId val id: String = "",
    val name: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemoryNoteDoc(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val title: String = "",
    val text: String = "",
    val type: String = "Note",
    val source: String = "",
    val privateOnly: Boolean = true,
    val archived: Boolean = false,
    val expiresAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomFrameworkDoc(
    @DocumentId val id: String = "",
    val name: String = "",
    val emoji: String = "🧩",
    val tagline: String = "",
    val systemPrompt: String = "",
    val template: String = "",
    val builtIn: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmailStyleDoc(
    @DocumentId val id: String = "",
    val name: String = "",
    val instructions: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PromptHistoryDoc(
    @DocumentId val id: String = "",
    val original: String = "",
    val optimized: String = "",
    val frameworkId: String = "",
    val frameworkName: String = "",
    val engineId: String = "",
    val score: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

/**
 * Authenticated Firestore repository targeting the provisioned Enterprise database
 * (`R.string.firestore_database_id`) with 1:1 parity against `firestore.rules`.
 * Raw API keys are NEVER written to Firestore — they stay encrypted in Android Keystore.
 */
class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return cleaned.ifBlank { "doc_${System.currentTimeMillis()}" }
    }

    private fun <T> Flow<T>.withFirestoreErrorLogging(uid: String, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, OperationType.LIST, path)
            }
            throw error
        }

    // --- Real-Time Observation Streams (ServerTimestampBehavior.ESTIMATE) ---
    fun observeLibrary(userId: String): Flow<List<LibraryEntry>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/library"
        emitAll(
            db.collection("users").document(userId).collection("library")
                .snapshots()
                .map { snap ->
                    snap.toObjects(LibraryPromptDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { doc ->
                            LibraryEntry(
                                id = doc.id,
                                title = doc.title,
                                text = doc.text,
                                original = doc.original,
                                labels = doc.labels,
                                framework = doc.framework,
                                engine = doc.engine,
                                createdAt = (doc.createdAt?.toDate()?.time) ?: 0L,
                                updatedAt = (doc.updatedAt?.toDate()?.time) ?: 0L
                            )
                        }
                        .sortedByDescending { it.updatedAt }
                }
                .withFirestoreErrorLogging(userId, path)
        )
    }

    fun observeMemoryProjects(userId: String): Flow<List<MemoryProject>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/memoryProjects"
        emitAll(
            db.collection("users").document(userId).collection("memoryProjects")
                .snapshots()
                .map { snap ->
                    snap.toObjects(MemoryProjectDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { doc ->
                            MemoryProject(
                                id = doc.id,
                                name = doc.name,
                                createdAt = (doc.createdAt?.toDate()?.time) ?: 0L,
                                updatedAt = (doc.updatedAt?.toDate()?.time) ?: 0L
                            )
                        }
                        .sortedByDescending { it.updatedAt }
                }
                .withFirestoreErrorLogging(userId, path)
        )
    }

    fun observeMemoryEntries(userId: String): Flow<List<MemoryEntry>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/memoryEntries"
        emitAll(
            db.collection("users").document(userId).collection("memoryEntries")
                .snapshots()
                .map { snap ->
                    snap.toObjects(MemoryNoteDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { doc ->
                            MemoryEntry(
                                id = doc.id,
                                projectId = doc.projectId,
                                title = doc.title,
                                text = doc.text,
                                type = doc.type,
                                source = doc.source,
                                isPrivate = doc.privateOnly,
                                isArchived = doc.archived,
                                expiresAt = doc.expiresAt,
                                createdAt = (doc.createdAt?.toDate()?.time) ?: 0L,
                                updatedAt = (doc.updatedAt?.toDate()?.time) ?: 0L
                            )
                        }
                        .sortedByDescending { it.updatedAt }
                }
                .withFirestoreErrorLogging(userId, path)
        )
    }

    fun observeFrameworks(userId: String): Flow<List<PromptFramework>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/frameworks"
        emitAll(
            db.collection("users").document(userId).collection("frameworks")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CustomFrameworkDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { doc ->
                            PromptFramework(
                                id = doc.id,
                                name = doc.name,
                                emoji = doc.emoji,
                                tagline = doc.tagline,
                                systemPrompt = doc.systemPrompt,
                                template = doc.template,
                                isDefault = doc.builtIn
                            )
                        }
                }
                .withFirestoreErrorLogging(userId, path)
        )
    }

    fun observeEmailStyles(userId: String): Flow<List<EmailStylePreset>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/emailStyles"
        emitAll(
            db.collection("users").document(userId).collection("emailStyles")
                .snapshots()
                .map { snap ->
                    snap.toObjects(EmailStyleDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { doc ->
                            EmailStylePreset(
                                id = doc.id,
                                name = doc.name,
                                instructions = doc.instructions
                            )
                        }
                }
                .withFirestoreErrorLogging(userId, path)
        )
    }

    fun observeHistory(userId: String): Flow<List<HistoryEntry>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/history"
        emitAll(
            db.collection("users").document(userId).collection("history")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PromptHistoryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { doc ->
                            HistoryEntry(
                                id = doc.id,
                                original = doc.original,
                                optimized = doc.optimized,
                                frameworkId = doc.frameworkId,
                                frameworkName = doc.frameworkName,
                                engineId = doc.engineId,
                                score = doc.score?.toInt(),
                                createdAt = (doc.createdAt?.toDate()?.time) ?: 0L
                            )
                        }
                        .sortedByDescending { it.createdAt }
                        .take(100)
                }
                .withFirestoreErrorLogging(userId, path)
        )
    }

    // --- Authenticated Write Operations (1:1 parity with firestore.rules, returning Result<Unit>) ---
    suspend fun createLibraryEntry(entry: LibraryEntry): Result<Unit> {
        val docId = sanitizeDocId(entry.id)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/library/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("library").document(docId)
            path = ref.path
            val payload = mapOf(
                "title" to entry.title.trim().take(120).ifBlank { "Untitled Prompt" },
                "text" to entry.text.trim().take(20000),
                "original" to entry.original.trim().take(20000),
                "labels" to entry.labels.take(10),
                "framework" to entry.framework.take(80),
                "engine" to entry.engine.take(80),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLibraryEntry(id: String, title: String, text: String, labels: List<String>): Result<Unit> {
        val docId = sanitizeDocId(id)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/library/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("library").document(docId)
            path = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "title" to title.trim().take(120).ifBlank { "Untitled Prompt" },
                        "text" to text.trim().take(20000),
                        "labels" to labels.take(10),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "title" to title.trim().take(120).ifBlank { "Untitled Prompt" },
                        "text" to text.trim().take(20000),
                        "original" to "",
                        "labels" to labels.take(10),
                        "framework" to "",
                        "engine" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLibraryEntry(id: String): Result<Unit> {
        val docId = sanitizeDocId(id)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/library/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("library").document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createMemoryProject(project: MemoryProject): Result<Unit> {
        val docId = sanitizeDocId(project.id)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memoryProjects/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("memoryProjects").document(docId)
            path = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "name" to project.name.trim().take(70),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "name" to project.name.trim().take(70),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemoryProject(projectId: String, childEntryIds: List<String>): Result<Unit> {
        val docId = sanitizeDocId(projectId)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memoryProjects/$docId"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            childEntryIds.forEach { childId ->
                userDoc.collection("memoryEntries").document(sanitizeDocId(childId)).delete().await()
            }
            val ref = userDoc.collection("memoryProjects").document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createMemoryEntry(entry: MemoryEntry): Result<Unit> {
        val docId = sanitizeDocId(entry.id)
        val projectDocId = sanitizeDocId(entry.projectId)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memoryEntries/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("memoryEntries").document(docId)
            path = ref.path
            ref.set(
                mapOf(
                    "projectId" to projectDocId,
                    "title" to entry.title.trim().take(140),
                    "text" to entry.text.trim().take(20000),
                    "type" to entry.type.trim().take(40).ifBlank { "Note" },
                    "source" to entry.source.trim().take(200),
                    "privateOnly" to entry.isPrivate,
                    "archived" to entry.isArchived,
                    "expiresAt" to entry.expiresAt.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemoryPrivacy(entryId: String, isPrivate: Boolean): Result<Unit> {
        val docId = sanitizeDocId(entryId)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memoryEntries/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("memoryEntries").document(docId)
            path = ref.path
            ref.update(
                mapOf(
                    "privateOnly" to isPrivate,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemoryEntry(entryId: String): Result<Unit> {
        val docId = sanitizeDocId(entryId)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/memoryEntries/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("memoryEntries").document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertFramework(framework: PromptFramework): Result<Unit> {
        val docId = sanitizeDocId(framework.id)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/frameworks/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("frameworks").document(docId)
            path = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "name" to framework.name.trim().take(80),
                        "emoji" to framework.emoji.take(12),
                        "tagline" to framework.tagline.take(200),
                        "systemPrompt" to framework.systemPrompt.take(6000),
                        "template" to framework.template.take(10000),
                        "builtIn" to framework.isDefault,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "name" to framework.name.trim().take(80),
                        "emoji" to framework.emoji.take(12),
                        "tagline" to framework.tagline.take(200),
                        "systemPrompt" to framework.systemPrompt.take(6000),
                        "template" to framework.template.take(10000),
                        "builtIn" to framework.isDefault,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteFramework(id: String): Result<Unit> {
        val docId = sanitizeDocId(id)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/frameworks/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("frameworks").document(docId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertEmailStyle(preset: EmailStylePreset): Result<Unit> {
        val docId = sanitizeDocId(preset.id)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/emailStyles/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("emailStyles").document(docId)
            path = ref.path
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "name" to preset.name.trim().take(80),
                        "instructions" to preset.instructions.trim().take(3000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "name" to preset.name.trim().take(80),
                        "instructions" to preset.instructions.trim().take(3000),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordHistory(entry: HistoryEntry): Result<Unit> {
        val docId = sanitizeDocId(entry.id)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/history/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("history").document(docId)
            path = ref.path
            val payload = mutableMapOf<String, Any?>(
                "original" to entry.original.take(20000),
                "optimized" to entry.optimized.take(20000).ifBlank { "(empty)" },
                "frameworkId" to entry.frameworkId.take(80),
                "frameworkName" to entry.frameworkName.take(80),
                "engineId" to entry.engineId.take(80),
                "score" to entry.score?.coerceIn(0, 100)?.toLong(),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearHistory(historyIds: List<String>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/history"
        return try {
            val col = db.collection("users").document(uid).collection("history")
            historyIds.forEach { id ->
                col.document(sanitizeDocId(id)).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
