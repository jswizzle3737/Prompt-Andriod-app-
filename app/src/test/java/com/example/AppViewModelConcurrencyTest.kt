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
import com.example.model.EngineType
import com.example.model.PromptWorkflow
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

    @Test
    fun `previewBackupImport analyzes conflicts without mutating Room`() = runBlocking {
        repository.initialize()
        val existing = repository.saveLibraryEntry(title = "Existing Prompt", text = "Original text")
        val exported = repository.exportBackupJson(passphrase = null)

        val vm = createVm()
        val skipPreview = vm.previewBackupImport(exported, BackupConflictStrategy.SKIP, null).getOrThrow()
        assertTrue(skipPreview.totalSkipped >= 1)
        assertTrue(skipPreview.conflictingPromptTitles.contains("Existing Prompt"))

        val overwritePreview = vm.previewBackupImport(exported, BackupConflictStrategy.OVERWRITE, null).getOrThrow()
        assertTrue(overwritePreview.totalOverwrites >= 1)

        // Confirm dry-run preview did not modify existing library entries
        val libAfterPreview = repository.library.first()
        assertEquals(1, libAfterPreview.size)
        assertEquals(existing.id, libAfterPreview.single().id)
    }

    @Test
    fun `selectVersion recomputes diff and score off main thread`() = runBlocking {
        repository.initialize()
        val vm = createVm()
        delay(100)

        vm.updateDraft("Explain Kotlin Flow backpressure clearly.")
        vm.runOptimize(quickActionId = null)  // versions = Original + this run
        waitUntil { vm.studio.value.versions.size == 2 && !vm.studio.value.isOptimizing }

        vm.runOptimize(quickActionId = "shorter")
        waitUntil { vm.studio.value.versions.size == 3 && !vm.studio.value.isOptimizing }

        vm.selectVersion(0)
        waitUntil {
            vm.studio.value.activeVersionIndex == 0 &&
                vm.studio.value.resultText == vm.studio.value.versions[0].text &&
                vm.studio.value.diffSegments.isNotEmpty()
        }
        assertEquals(0, vm.studio.value.activeVersionIndex)
        assertTrue(vm.studio.value.sideBySideRows.isNotEmpty())
    }

    @Test
    fun `custom workflow upsert runs multi-step chain and survives BackupBundleV2 round trip`() = runBlocking {
        repository.initialize()
        val vm = createVm()
        val collector = launch { vm.workflows.collect { } }

        val custom = PromptWorkflow(
            id = "wf-exec-brief",
            name = "Executive Launch Brief",
            steps = listOf("grammar", "improve", "professional"),
            isDefault = false
        )
        vm.upsertCustomWorkflow(custom)
        waitUntil { vm.workflows.value.any { it.id == "wf-exec-brief" } }

        vm.updateDraft("write a short release announcement for our local-first android app")
        vm.runWorkflow("wf-exec-brief")
        waitUntil { vm.studio.value.resultText.isNotBlank() && !vm.studio.value.isOptimizing }
        assertTrue(vm.studio.value.usedEngineLabel.contains("3 steps"))

        val exported = vm.exportBackupJson(passphrase = null)
        assertTrue(exported.contains("Executive Launch Brief"))

        vm.deleteWorkflow("wf-exec-brief")
        waitUntil { vm.workflows.value.none { it.id == "wf-exec-brief" } }

        val preview = vm.previewBackupImport(exported, BackupConflictStrategy.SKIP, null).getOrThrow()
        assertTrue(preview.categories.any { it.label == "Workflows" && it.newCount == 1 })

        val summary = vm.importBackupJson(exported, BackupConflictStrategy.SKIP, null).getOrThrow()
        assertEquals(1, summary.workflowsImported)
        waitUntil { vm.workflows.value.any { it.id == "wf-exec-brief" } }

        collector.cancelAndJoin()
    }

    @Test
    fun `clarify answers reach the optimized prompt`() = runBlocking {
        val vm = createVm()
        delay(100)
        vm.updateDraft("help me write a post")
        vm.requestClarifyingQuestions()
        waitUntil { vm.studio.value.clarifyingQuestions.isNotEmpty() }
        vm.updateClarifyCustomAnswer(vm.studio.value.clarifyingQuestions.first().id, "for beekeepers in Ohio")
        vm.applyClarifyAndOptimize()

        waitUntil { vm.studio.value.resultText.isNotBlank() && !vm.studio.value.isOptimizing }
        assertTrue(vm.studio.value.resultText.contains("for beekeepers in Ohio"))
    }

    @Test
    fun `loading text over existing work clears the old result and can be undone`() = runBlocking {
        val vm = createVm()
        delay(100)
        vm.updateDraft("my unsaved prompt")
        vm.runOptimize()
        waitUntil { vm.studio.value.resultText.isNotBlank() && !vm.studio.value.isOptimizing }
        val oldResult = vm.studio.value.resultText

        vm.loadTextIntoStudio("from library")
        assertEquals("from library", vm.studio.value.draft)
        assertEquals("", vm.studio.value.resultText)
        assertTrue(vm.draftReplaced.value)

        vm.undoClearStudio()
        assertEquals("my unsaved prompt", vm.studio.value.draft)
        assertEquals(oldResult, vm.studio.value.resultText)
    }

    @Test
    fun `cold start share keeps the saved draft available to undo`() = runBlocking {
        repository.saveDraft("draft_studio", "yesterday's draft")
        val vm = createVm()
        vm.handleIncomingShare("shared words")
        waitUntil { vm.studio.value.draft == "shared words" }

        vm.undoClearStudio()
        assertEquals("yesterday's draft", vm.studio.value.draft)
    }

    @Test
    fun `version list keeps Original and unique numbers past the cap`() = runBlocking {
        val vm = createVm()
        delay(100)
        vm.updateDraft("Explain Kotlin Flow")
        repeat(15) {
            vm.runOptimize()
            waitUntil { !vm.studio.value.isOptimizing && vm.studio.value.versions.lastOrNull()?.index == it + 1 }
        }
        val versions = vm.studio.value.versions
        assertEquals(13, versions.size)
        assertEquals("Original", versions.first().label)
        assertEquals(versions.size, versions.map { it.index }.toSet().size)
    }

    @Test
    fun `failed online run keeps the previous result and passes the instruction to the offline fallback`() = runBlocking {
        val vm = createVm()
        val collector = launch { vm.settings.collect { } }
        delay(100)
        vm.updateDraft("Explain Kotlin Flow")
        vm.runOptimize()
        waitUntil { vm.studio.value.resultText.isNotBlank() && !vm.studio.value.isOptimizing }
        val before = vm.studio.value

        // No API key is set, so the request fails before any network call.
        repository.updateSettings { it.copy(engineId = EngineType.OPENAI.id) }
        waitUntil { vm.settings.value.engineId == EngineType.OPENAI.id }
        vm.runOptimize(customInstruction = "Mention cold flows")
        waitUntil { vm.studio.value.canFallbackOffline }
        assertEquals(before.resultText, vm.studio.value.resultText)
        assertEquals(before.score, vm.studio.value.score)

        vm.runOfflineFallback()
        waitUntil { vm.studio.value.resultText.contains("Mention cold flows") }
        collector.cancelAndJoin()
    }
}
