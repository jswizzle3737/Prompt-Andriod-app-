package com.example.data.db

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "library_entries")
data class LibraryEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val id: String,
    val title: String,
    val text: String,
    val original: String,
    val labelsText: String,
    val framework: String,
    val engine: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Fts4(contentEntity = LibraryEntity::class)
@Entity(tableName = "library_entries_fts")
data class LibraryFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Long,
    val title: String,
    val text: String,
    val labelsText: String
)

@Entity(tableName = "memory_projects")
data class MemoryProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "memory_entries")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val id: String,
    val projectId: String,
    val title: String,
    val text: String,
    val type: String,
    val source: String,
    val isPrivate: Boolean,
    val isArchived: Boolean,
    val expiresAt: Long,
    val createdAt: Long,
    val updatedAt: Long
)

@Fts4(contentEntity = MemoryEntity::class)
@Entity(tableName = "memory_entries_fts")
data class MemoryFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowId: Long,
    val title: String,
    val text: String,
    val type: String
)

@Entity(tableName = "history_entries")
data class HistoryEntity(
    @PrimaryKey val id: String,
    val original: String,
    val optimized: String,
    val frameworkId: String,
    val frameworkName: String,
    val engineId: String,
    val score: Int?,
    val createdAt: Long
)

@Entity(tableName = "custom_frameworks")
data class FrameworkEntity(
    @PrimaryKey val id: String,
    val name: String,
    val emoji: String,
    val tagline: String,
    val systemPrompt: String,
    val template: String,
    val isDefault: Boolean,
    val sortOrder: Int
)

@Entity(tableName = "email_styles")
data class EmailStyleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val instructions: String,
    val samplesJson: String
)

@Entity(tableName = "draft_snapshots")
data class DraftSnapshotEntity(
    @PrimaryKey val key: String,
    val content: String,
    val updatedAt: Long
)

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_entries ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<LibraryEntity>>

    @Query("SELECT * FROM library_entries ORDER BY updatedAt DESC")
    suspend fun getAll(): List<LibraryEntity>

    @Query("SELECT * FROM library_entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LibraryEntity?

    @Query(
        """
        SELECT library_entries.* FROM library_entries
        JOIN library_entries_fts ON library_entries.rowId = library_entries_fts.rowid
        WHERE library_entries_fts MATCH :ftsQuery
        ORDER BY library_entries.updatedAt DESC
        """
    )
    suspend fun searchFts(ftsQuery: String): List<LibraryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LibraryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<LibraryEntity>)

    @Query("DELETE FROM library_entries WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<MemoryProjectEntity>>

    @Query("SELECT * FROM memory_projects ORDER BY updatedAt DESC")
    suspend fun getAllProjects(): List<MemoryProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: MemoryProjectEntity)

    @Query("DELETE FROM memory_projects WHERE id = :projectId")
    suspend fun deleteProject(projectId: String)

    @Query("SELECT * FROM memory_entries ORDER BY updatedAt DESC")
    fun observeMemories(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memory_entries ORDER BY updatedAt DESC")
    suspend fun getAllMemories(): List<MemoryEntity>

    @Query("SELECT * FROM memory_entries WHERE id = :id LIMIT 1")
    suspend fun getMemoryById(id: String): MemoryEntity?

    @Query(
        """
        SELECT memory_entries.* FROM memory_entries
        JOIN memory_entries_fts ON memory_entries.rowId = memory_entries_fts.rowid
        WHERE memory_entries_fts MATCH :ftsQuery
        AND (:projectId = '' OR memory_entries.projectId = :projectId)
        ORDER BY memory_entries.updatedAt DESC
        """
    )
    suspend fun searchMemoriesFts(ftsQuery: String, projectId: String): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(entry: MemoryEntity)

    @Query("DELETE FROM memory_entries WHERE id = :entryId")
    suspend fun deleteMemory(entryId: String)

    @Query("DELETE FROM memory_entries WHERE projectId = :projectId")
    suspend fun deleteMemoriesByProject(projectId: String)

    @Query("DELETE FROM memory_entries WHERE expiresAt > 0 AND expiresAt <= :now")
    suspend fun purgeExpired(now: Long)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_entries ORDER BY createdAt DESC LIMIT 100")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history_entries ORDER BY createdAt DESC LIMIT 100")
    suspend fun getAll(): List<HistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: HistoryEntity)

    @Query("DELETE FROM history_entries")
    suspend fun clearAll()
}

@Dao
interface FrameworkDao {
    @Query("SELECT * FROM custom_frameworks ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<FrameworkEntity>>

    @Query("SELECT * FROM custom_frameworks ORDER BY sortOrder ASC")
    suspend fun getAll(): List<FrameworkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: FrameworkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<FrameworkEntity>)

    @Query("DELETE FROM custom_frameworks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM custom_frameworks")
    suspend fun clearAll()
}

@Dao
interface EmailStyleDao {
    @Query("SELECT * FROM email_styles")
    fun observeAll(): Flow<List<EmailStyleEntity>>

    @Query("SELECT * FROM email_styles")
    suspend fun getAll(): List<EmailStyleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: EmailStyleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<EmailStyleEntity>)
}

@Dao
interface DraftDao {
    @Query("SELECT * FROM draft_snapshots")
    suspend fun getAll(): List<DraftSnapshotEntity>

    @Query("SELECT content FROM draft_snapshots WHERE `key` = :key LIMIT 1")
    suspend fun get(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: DraftSnapshotEntity)

    @Query("DELETE FROM draft_snapshots WHERE `key` = :key")
    suspend fun delete(key: String)
}

@Database(
    entities = [
        LibraryEntity::class,
        LibraryFtsEntity::class,
        MemoryProjectEntity::class,
        MemoryEntity::class,
        MemoryFtsEntity::class,
        HistoryEntity::class,
        FrameworkEntity::class,
        EmailStyleEntity::class,
        DraftSnapshotEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class PromptDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun memoryDao(): MemoryDao
    abstract fun historyDao(): HistoryDao
    abstract fun frameworkDao(): FrameworkDao
    abstract fun emailStyleDao(): EmailStyleDao
    abstract fun draftDao(): DraftDao

    companion object {
        @Volatile
        private var INSTANCE: PromptDatabase? = null

        fun getInstance(context: Context): PromptDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PromptDatabase::class.java,
                    "prompt_optimizer_v1.db"
                )
                    // Upgrades need a real Migration so user data is never wiped; only downgrades reset.
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        /**
         * Builds a safe FTS4 prefix query so partial words match cleanly without syntax errors.
         */
        fun buildFtsQuery(raw: String): String {
            val tokens = Regex("[\\p{L}\\p{N}_]+").findAll(raw.trim()).map { "${it.value}*" }.toList()
            return tokens.joinToString(" ")
        }
    }
}
