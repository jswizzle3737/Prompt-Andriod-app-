package com.example

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.PromptRepository
import com.example.data.db.PromptDatabase
import com.example.model.AppSettings
import com.example.viewmodel.QuickLibraryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuickLibraryViewModelTest {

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

    private fun createVm(prefillEntryId: String = ""): QuickLibraryViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                QuickLibraryViewModel(prefillEntryId, repository) as T
        }
        return ViewModelProvider(viewModelStore, factory)[QuickLibraryViewModel::class.java]
    }

    private suspend fun waitUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            delay(20)
        }
        assertTrue("Condition was not met within ${timeoutMs}ms", predicate())
    }

    @Test
    fun `orders Favorite prompts first when search query is blank and filters via FTS`() = runBlocking {
        repository.initialize()
        repository.saveLibraryEntry(
            title = "Regular Prompt",
            text = "Draft a release announcement for Android users",
            labelsInput = "Release"
        )
        repository.saveLibraryEntry(
            title = "Pinned Checklist",
            text = "Review Kotlin coroutines and Compose state hoisting",
            labelsInput = "Favorite, Android"
        )

        val vm = createVm()
        waitUntil { vm.uiState.value.isInitialized && vm.uiState.value.results.size == 2 }

        assertEquals("Pinned Checklist", vm.uiState.value.results.first().title)

        vm.updateQuery("coroutines")
        waitUntil { vm.uiState.value.results.size == 1 }
        assertEquals("Pinned Checklist", vm.uiState.value.results.single().title)
    }

    @Test
    fun `loads initialPrefillEntry when prefillEntryId is provided`() = runBlocking {
        repository.initialize()
        val saved = repository.saveLibraryEntry(
            title = "Bug Template",
            text = "Investigate {{issue_id}} in {{module}}",
            labelsInput = "Favorite"
        )

        val vm = createVm(prefillEntryId = saved.id)
        waitUntil { vm.uiState.value.isInitialized && vm.uiState.value.initialPrefillEntry != null }

        assertNotNull(vm.uiState.value.initialPrefillEntry)
        assertEquals(saved.id, vm.uiState.value.initialPrefillEntry?.id)
        assertEquals("Bug Template", vm.uiState.value.initialPrefillEntry?.title)
    }
}
