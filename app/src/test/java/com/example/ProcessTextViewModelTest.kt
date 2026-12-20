package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.example.data.PromptRepository
import com.example.data.db.PromptDatabase
import com.example.model.AppSettings
import com.example.model.EngineType
import com.example.model.ProviderSettings
import com.example.viewmodel.ProcessTextViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProcessTextViewModelTest {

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

    private fun createVm(selectedText: String): ProcessTextViewModel {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ProcessTextViewModel(selectedText, repository) as T
        }
        return ViewModelProvider(viewModelStore, factory)[ProcessTextViewModel::class.java]
    }

    private suspend fun waitUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            delay(20)
        }
        assertTrue("Condition was not met within ${timeoutMs}ms", predicate())
    }

    @Test
    fun `initializes email mode after persisted emailEnabled loads`() = runBlocking {
        repository.updateSettings { it.copy(emailEnabled = true) }

        val emailText = "Subject: Project Kickoff\n\nHi Jordan,\nCould we meet tomorrow at 2pm to align on milestones?\n\nThanks,\nSam"
        val vm = createVm(emailText)

        waitUntil { vm.uiState.value.settingsLoaded && vm.uiState.value.outputText.isNotBlank() }
        assertTrue("Expected email mode enabled after persisted settings load", vm.uiState.value.isEmailMode)
        assertFalse(vm.uiState.value.isRunning)
    }

    @Test
    fun `switching from active online stream to runLocalInstant clears isRunning`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse.Builder()
                    .code(200)
                    .headersDelay(2, TimeUnit.SECONDS)
                    .body("data: [DONE]\n\n")
                    .build()
            )
            repository.updateSettings {
                it.copy(
                    engineId = EngineType.FREELMAPI.id,
                    provider = ProviderSettings(freeLlmApiUrl = server.url("/v1/chat/completions").toString())
                )
            }

            val vm = createVm("Summarize quarterly launch risks")
            waitUntil { vm.uiState.value.settingsLoaded && vm.uiState.value.outputText.isNotBlank() }

            vm.runTransform("shorter")
            assertTrue(vm.uiState.value.isRunning)

            vm.runLocalInstant("shorter")
            waitUntil { !vm.uiState.value.isRunning && vm.uiState.value.outputText.isNotBlank() }

            assertFalse("isRunning must be false after switching to local instant", vm.uiState.value.isRunning)
            assertEquals(null, vm.uiState.value.errorMsg)
        } finally {
            server.close()
        }
    }

    @Test
    fun `runTransform surfaces provider HTTP errors cleanly and clears isRunning`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse.Builder()
                    .code(500)
                    .body("""{"error":{"message":"Upstream overloaded"}}""")
                    .build()
            )
            repository.updateSettings {
                it.copy(
                    engineId = EngineType.FREELMAPI.id,
                    provider = ProviderSettings(freeLlmApiUrl = server.url("/v1/chat/completions").toString())
                )
            }

            val vm = createVm("Draft a release note for version 3.2")
            waitUntil { vm.uiState.value.settingsLoaded }

            vm.runTransform(null)
            waitUntil { !vm.uiState.value.isRunning && vm.uiState.value.errorMsg != null }

            assertFalse(vm.uiState.value.isRunning)
            assertNotNull(vm.uiState.value.errorMsg)
            assertTrue(vm.uiState.value.errorMsg!!.contains("Upstream overloaded"))
        } finally {
            server.close()
        }
    }
}
