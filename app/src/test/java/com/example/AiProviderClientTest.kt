package com.example

import com.example.model.EngineType
import com.example.model.ProviderApiKeys
import com.example.model.ProviderSettings
import com.example.network.AiProviderClient
import com.example.network.ProviderResult
import com.example.network.StreamEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class AiProviderClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: AiProviderClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = AiProviderClient()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun gatewaySettings() = ProviderSettings(
        freeLlmApiUrl = server.url("/v1/chat/completions").toString(),
        freeLlmApiModel = "test-model",
        timeoutSeconds = 5
    )

    @Test
    fun `generateOnce parses response and masks then restores PII`() = runBlocking {
        var capturedWireBody = ""
        server.dispatcher = object : mockwebserver3.Dispatcher() {
            override fun dispatch(request: mockwebserver3.RecordedRequest): MockResponse {
                capturedWireBody = request.body?.utf8().orEmpty()
                val token = Regex("PO_[0-9a-f]{12}_\\d+_END").find(capturedWireBody)?.value.orEmpty()
                return MockResponse.Builder()
                    .code(200)
                    .addHeader("Content-Type", "application/json")
                    .body("""{"choices":[{"message":{"content":"Contact $token for details."}}]}""")
                    .build()
            }
        }

        val result = client.generateOnce(
            engine = EngineType.FREELMAPI,
            settings = gatewaySettings(),
            apiKeys = ProviderApiKeys(),
            systemPrompt = "Rewrite clearly.",
            userMessage = "Email alice@example.com about the schedule.",
            maskPii = true
        )

        assertFalse("Raw email should be redacted before sending", capturedWireBody.contains("alice@example.com"))
        assertTrue("Expected masked PII token on the wire", capturedWireBody.contains("PO_"))
        assertTrue(result is ProviderResult.Success)
        val success = result as ProviderResult.Success
        assertTrue("Restored output should contain original email", success.text.contains("alice@example.com"))
        assertTrue(success.maskedCount)
    }

    @Test
    fun `generateOnce returns structured error on HTTP 500`() = runBlocking {
        server.enqueue(
            MockResponse.Builder()
                .code(500)
                .body("""{"error":{"message":"Quota exceeded"}}""")
                .build()
        )

        val result = client.generateOnce(
            engine = EngineType.FREELMAPI,
            settings = gatewaySettings(),
            apiKeys = ProviderApiKeys(),
            systemPrompt = "System",
            userMessage = "Hello",
            maskPii = false
        )

        assertTrue(result is ProviderResult.Error)
        assertTrue((result as ProviderResult.Error).message.contains("Quota exceeded"))
    }

    @Test
    fun `generateStream emits chunks and completed event`() = runBlocking {
        val sseBody = buildString {
            append("data: {\"choices\":[{\"delta\":{\"content\":\"Hello \"}}]}\n\n")
            append("data: {\"choices\":[{\"delta\":{\"content\":\"world!\"}}]}\n\n")
            append("data: [DONE]\n\n")
        }
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "text/event-stream")
                .body(sseBody)
                .build()
        )

        val events = client.generateStream(
            engine = EngineType.FREELMAPI,
            settings = gatewaySettings(),
            apiKeys = ProviderApiKeys(),
            systemPrompt = "System",
            userMessage = "Say hello",
            maskPii = false
        ).toList()

        assertTrue(events.any { it is StreamEvent.Chunk })
        val completed = events.last()
        assertTrue(completed is StreamEvent.Completed)
        assertEquals("Hello world!", (completed as StreamEvent.Completed).finalText)
    }

    @Test
    fun `generateOnce propagates CancellationException when cancelled`() = runBlocking {
        server.enqueue(
            MockResponse.Builder()
                .code(200)
                .headersDelay(3, TimeUnit.SECONDS)
                .body("""{"choices":[{"message":{"content":"Delayed"}}]}""")
                .build()
        )

        var returnedResult: ProviderResult? = null
        var sawCancellation = false

        val job = launch {
            try {
                returnedResult = client.generateOnce(
                    engine = EngineType.FREELMAPI,
                    settings = gatewaySettings(),
                    apiKeys = ProviderApiKeys(),
                    systemPrompt = "System",
                    userMessage = "Wait",
                    maskPii = false
                )
            } catch (ce: CancellationException) {
                sawCancellation = true
                throw ce
            }
        }

        delay(100)
        job.cancel()
        job.join()

        assertTrue("CancellationException must propagate instead of returning ProviderResult.Error", sawCancellation)
        assertEquals(null, returnedResult)
    }
}
