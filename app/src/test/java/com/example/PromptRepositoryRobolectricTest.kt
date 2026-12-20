package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.PromptRepository
import com.example.data.db.PromptDatabase
import com.example.model.AppSettings
import com.example.model.BackupConflictStrategy
import com.example.model.EmailStylePreset
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PromptRepositoryRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: PromptDatabase
    private lateinit var repository: PromptRepository

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PromptDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PromptRepository(context, db)
        repository.updateSettings { AppSettings() }
        repository.initialize()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `FTS4 search finds library prompts and memory entries`() = runBlocking {
        repository.saveLibraryEntry(
            title = "SQL Query Optimizer",
            text = "Analyze PostgreSQL execution plans and suggest composite indexes.",
            labelsInput = "Database, Engineering"
        )
        repository.saveLibraryEntry(
            title = "Weekly Newsletter",
            text = "Draft a friendly summary of product updates.",
            labelsInput = "Marketing"
        )

        val libMatches = repository.searchLibraryFts("PostgreSQL", labelFilter = "Database")
        assertEquals(1, libMatches.size)
        assertEquals("SQL Query Optimizer", libMatches.first().title)

        val project = repository.getOrCreateDefaultProject("General").getOrThrow()
        val _ = repository.addMemoryEntry(
            projectId = project.id,
            title = "API Pagination Rules",
            text = "All list endpoints use cursor-based pagination.",
            type = "Note",
            isPrivate = false
        ).getOrThrow()

        val memMatches = repository.searchMemoriesFts("cursor", project.id)
        assertEquals(1, memMatches.size)
        assertEquals("API Pagination Rules", memMatches.first().title)
    }

    @Test
    fun `getOrCreateDefaultProject is atomic across concurrent callers`() = runBlocking {
        val results = (1..5).map {
            async { repository.getOrCreateDefaultProject("General") }
        }.awaitAll()

        assertTrue(results.all { it.isSuccess })
        val ids = results.map { it.getOrThrow().id }.toSet()
        assertEquals(1, ids.size)
        assertEquals(1, repository.projects.first().size)
    }

    @Test
    fun `repeated KEEP_BOTH backup imports assign unique email style IDs without overwriting`() = runBlocking {
        val customStyle = EmailStylePreset(
            id = "exec_brief",
            name = "Exec Brief",
            instructions = "Lead with the decision in one sentence."
        )
        repository.saveEmailStyle(customStyle)

        val backupJson = repository.exportBackupJson(passphrase = null)
        val initialCount = repository.emailStyles.first().size

        val firstImport = repository.importBackupJson(backupJson, BackupConflictStrategy.KEEP_BOTH, null)
        val afterFirst = repository.emailStyles.first().size

        val secondImport = repository.importBackupJson(backupJson, BackupConflictStrategy.KEEP_BOTH, null)
        val afterSecond = repository.emailStyles.first().size

        assertTrue(firstImport.emailStylesImported > 0)
        assertTrue(secondImport.emailStylesImported > 0)
        assertTrue("First KEEP_BOTH import should add new style copies", afterFirst > initialCount)
        assertTrue(
            "Second KEEP_BOTH import should create distinct IDs instead of clobbering _imported",
            afterSecond > afterFirst
        )
    }
}
