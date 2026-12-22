package com.example

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.PromptRepository
import com.example.data.db.PromptDatabase
import com.example.domain.StarterPromptPack
import com.example.domain.StarterPromptTemplate
import com.example.model.AppSettings
import com.example.model.BackupConflictStrategy
import com.example.viewmodel.AppViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppViewModelConcurrencyTest {

    private lateinit var context: Context
    private lateinit var db: PromptDatabase
    private lateinit var repository: PromptRepository
    private lateinit var viewModelStore: ViewModelStore

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(Dispatchers.Unconfined)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PromptDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PromptRepository(context, db)
        repository.updateSettings { AppSettings() }
        viewModelStore = ViewModelStore()
    }

    @After
    fun tearDown() {
        viewModelStore.clear()
        Dispatchers.resetMain()
        db.close()
    }

    private fun createVm(): AppViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(repository, SavedStateHandle()) as T
        }
        return ViewModelProvider(viewModelStore, factory)[AppViewModel::class.java]
    }

    private suspend fun waitUntil(timeoutMs: Long = 3_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            delay(20)
        }
        assertTrue("Condition was not met within ${timeoutMs}ms", predicate())
    }

    @Test
    fun `cold start handleIncomingShare honors persisted emailEnabled`() = runBlocking {
        repository.updateSettings { it.copy(emailEnabled = true) }
        val vm = createVm()

        // Immediately invoke before settings StateFlow has been collected
        vm.handleIncomingShare(
            text = "Hi team,\n\nPlease review the attached Q3 budget proposal before Friday.\n\nBest regards,\nAlex",
            subject = "Re: Q3 Budget Proposal"
        )

        waitUntil { vm.pendingNavRoute.value == AppViewModel.ROUTE_EMAIL }
        assertEquals(AppViewModel.ROUTE_EMAIL, vm.pendingNavRoute.value)
        assertTrue(vm.smartShareBanner.value?.detectedAsEmail == true)
        assertTrue(vm.email.value.incomingEmail.contains("Q3 Budget Proposal"))
    }

    @Test
    fun `cold start openRouteFromShortcut honors persisted emailEnabled`() = runBlocking {
        repository.updateSettings { it.copy(emailEnabled = true) }
        val vm = createVm()

        vm.openRouteFromShortcut(AppViewModel.ROUTE_EMAIL)

        waitUntil { vm.pendingNavRoute.value == AppViewModel.ROUTE_EMAIL }
        assertEquals(AppViewModel.ROUTE_EMAIL, vm.pendingNavRoute.value)
    }

    @Test
    fun `init restoration does not overwrite early user studio option selection`() = runBlocking {
        repository.updateSettings { it.copy(defaultFrameworkId = "rtf") }
        val vm = createVm()

        vm.selectFramework("concise")
        delay(250)

        assertEquals("concise", vm.studio.value.selectedFrameworkId)
    }

    @Test
    fun `clearStudio cancels debounced draft save and resets clarify and variant states`() = runBlocking {
        val vm = createVm()
        delay(100)

        vm.updateDraft("help me write")
        assertTrue(vm.studio.value.showClarifyHint)

        // Clear well within the 450ms debounce window
        vm.clearStudio()

        assertEquals("", vm.studio.value.draft)
        assertFalse(vm.studio.value.showClarifyHint)
        assertTrue(vm.studio.value.clarifyingQuestions.isEmpty())
        assertTrue(vm.studio.value.variants.isEmpty())
        assertFalse(vm.studio.value.isLoadingClarify)
        assertFalse(vm.studio.value.isLoadingVariants)

        // Wait past the 450ms debounce delay to ensure Room still holds empty string
        delay(650)
        assertEquals("", repository.loadDraft("draft_studio"))
    }

    @Test
    fun `clearEmailWorkspace cancels debounced email draft save`() = runBlocking {
        val vm = createVm()
        delay(100)

        vm.updateEmailIncoming("Hello from Alice")
        vm.updateEmailNotes("Say yes")
        vm.clearEmailWorkspace()

        delay(650)
        assertEquals("", repository.loadDraft("draft_email_incoming"))
        assertEquals("", repository.loadDraft("draft_email_notes"))
        assertEquals("", repository.loadDraft("draft_email_output"))
    }

    @Test
    fun `runWorkflow includes attached non-private memory notes`() = runBlocking {
        repository.initialize()
        val project = repository.getOrCreateDefaultProject("General").getOrThrow()
        val mem = repository.addMemoryEntry(
            projectId = project.id,
            title = "Brand Voice",
            text = "Keep tone crisp and avoid marketing buzzwords.",
            type = "Note",
            isPrivate = false
        ).getOrThrow()
        val privateMem = repository.addMemoryEntry(
            projectId = project.id,
            title = "Private Secret",
            text = "Internal only note.",
            type = "Note",
            isPrivate = true
        ).getOrThrow()

        val vm = createVm()
        // Collect memories briefly so the StateFlow warms up from Room
        val collector = launch { vm.memories.collect { } }
        waitUntil { vm.memories.value.size >= 2 }

        vm.updateDraft("Write a product launch announcement for our new CLI tool.")
        vm.toggleAttachedMemory(mem.id)
        vm.toggleAttachedMemory(privateMem.id)
        vm.runWorkflow("brief")

        waitUntil { vm.studio.value.resultText.isNotBlank() && !vm.studio.value.isOptimizing }
        val result = vm.studio.value.resultText
        assertTrue("Expected attached non-private memory in workflow output", result.contains("Brand Voice"))
        assertFalse("Private memory must not be attached", result.contains("Private Secret"))
        collector.cancelAndJoin()
    }

    @Test
    fun `results built with notes stay private after detaching and skip history`() = runBlocking {
        repository.initialize()
        val project = repository.getOrCreateDefaultProject("General").getOrThrow()
        val mem = repository.addMemoryEntry(
            projectId = project.id,
            title = "Brand Voice",
            text = "Keep tone crisp and avoid marketing buzzwords.",
            type = "Note",
            isPrivate = false
        ).getOrThrow()
        val vm = createVm()
        val collector = launch { vm.memories.collect { } }
        waitUntil { vm.memories.value.isNotEmpty() }
        vm.updateDraft("Write a product launch announcement for our new CLI tool.")

        // Without notes: history is recorded.
        vm.runWorkflow("brief")
        waitUntil { vm.studio.value.resultText.isNotBlank() && !vm.studio.value.isOptimizing }
        assertFalse(vm.studio.value.containsMemory)
        waitUntil { repository.history.first().size == 1 }

        // With a note: flagged, still flagged after detaching, and not added to history.
        vm.toggleAttachedMemory(mem.id)
        vm.runWorkflow("brief")
        waitUntil { vm.studio.value.versions.size == 3 && !vm.studio.value.isOptimizing }
        vm.toggleAttachedMemory(mem.id)
        assertTrue(vm.studio.value.attachedMemoryIds.isEmpty())
        assertTrue(vm.studio.value.containsMemory)
        delay(200)
        assertEquals(1, repository.history.first().size)

        // Accepted draft keeps the flag across process death (fresh VM, same DB).
        vm.acceptOptimizedResult()
        delay(800) // draft save is debounced 450ms
        val restoredStore = ViewModelStore()
        val restored = ViewModelProvider(restoredStore, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(repository, SavedStateHandle()) as T
        })[AppViewModel::class.java]
        waitUntil { restored.studio.value.draft.isNotBlank() }
        assertTrue(restored.studio.value.containsMemory)
        restoredStore.clear()

        vm.clearStudio()
        assertFalse(vm.studio.value.containsMemory)
        collector.cancelAndJoin()
    }

    @Test
    fun `concurrent quickAddAndAttachMemory calls succeed without duplicate project error`() = runBlocking {
        repository.initialize()
        val vm = createVm()
        delay(100)

        val errors = mutableListOf<String>()
        var successes = 0

        vm.quickAddAndAttachMemory(
            projectId = null,
            title = "Note One",
            text = "First background context note.",
            onSuccess = { successes++ },
            onError = { errors.add(it) }
        )
        vm.quickAddAndAttachMemory(
            projectId = null,
            title = "Note Two",
            text = "Second background context note.",
            onSuccess = { successes++ },
            onError = { errors.add(it) }
        )

        waitUntil { successes + errors.size == 2 }
        assertTrue("Unexpected errors: $errors", errors.isEmpty())
        assertEquals(2, successes)
        assertEquals(2, vm.studio.value.attachedMemoryIds.size)
        assertEquals(1, repository.projects.first().size)
    }

    @Test
    fun `importStarterPack deduplicates against Room even when library StateFlow is uncollected`() = runBlocking {
        repository.initialize()
        repository.saveLibraryEntry(title = "Bug Triage", text = "Existing prompt body")

        val vm = createVm()
        val pack = StarterPromptPack(
            id = "test_pack",
            title = "Test Pack",
            subtitle = "Testing",
            categoryLabel = "Testing",
            templates = listOf(
                StarterPromptTemplate("t1", "Bug Triage", "Triage bugs", "Duplicate body", listOf("Eng")),
                StarterPromptTemplate("t2", "Release Notes", "Draft notes", "New template body", listOf("Eng"))
            )
        )

        vm.importStarterPack(pack)

        waitUntil { repository.getAllLibraryTitlesLowercase().contains("release notes") }
        val all = repository.library.first()
        assertEquals(2, all.size)
        assertEquals(1, all.count { it.title.equals("Bug Triage", ignoreCase = true) })
    }

    @Test
    fun `importBackupJson propagates CancellationException instead of returning Result failure`() = runBlocking {
        val vm = createVm()

        var caughtCancellation = false
        val job = launch(Dispatchers.Default) {
            kotlinx.coroutines.currentCoroutineContext().let { ctx ->
                ctx[kotlinx.coroutines.Job]?.cancel(CancellationException("pre-cancelled"))
            }
            try {
                vm.importBackupJson("{}", BackupConflictStrategy.SKIP, null)
            } catch (ce: CancellationException) {
                caughtCancellation = true
                throw ce
            }
        }
        job.join()
        assertTrue("Expected CancellationException to propagate from importBackupJson", caughtCancellation)

        // Verify valid failure still returns Result.failure rather than throwing
        val badResult = vm.importBackupJson("not valid json", BackupConflictStrategy.SKIP, null)
        assertTrue(badResult.isFailure)
    }
}
