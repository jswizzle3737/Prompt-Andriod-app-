package com.example.network

import com.example.domain.SecretsGuard
import com.example.model.EngineType
import com.example.model.ProviderApiKeys
import com.example.model.ProviderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class ProviderResult {
    data class Success(val text: String, val maskedCount: Boolean = false) : ProviderResult()
    data class Error(val message: String) : ProviderResult()
}

sealed class StreamEvent {
    data class Chunk(val accumulated: String) : StreamEvent()
    data class Completed(val finalText: String, val maskedPii: Boolean) : StreamEvent()
    data class Error(val message: String) : StreamEvent()
}

/**
 * Strict pre-flight OkHttp Interceptor that guarantees recognized credentials are never
 * transmitted in outgoing request payloads when PII redaction is enabled.
 */
private class PiiRedactionInterceptor(
    private val enforceRedaction: Boolean,
    private val json: Json
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!enforceRedaction || request.body == null) {
            return chain.proceed(request)
        }
        val buffer = Buffer()
        request.body!!.writeTo(buffer)
        val rawBody = buffer.readUtf8()
        val sanitizedBody = redactJsonSafely(rawBody)
        val finalRequest = if (sanitizedBody != rawBody) {
            request.newBuilder()
                .method(request.method, sanitizedBody.toRequestBody(request.body!!.contentType()))
                .build()
        } else {
            request
        }
        return chain.proceed(finalRequest)
    }

    private fun redactJsonSafely(raw: String): String {
        val parsed = runCatching { json.parseToJsonElement(raw) }.getOrNull()
            ?: return SecretsGuard.redactCredentials(raw)
        val sanitized = sanitizeElement(parsed)
        return json.encodeToString(JsonElement.serializer(), sanitized)
    }

    private fun sanitizeElement(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(element.mapValues { (_, v) -> sanitizeElement(v) })
        is JsonArray -> JsonArray(element.map { sanitizeElement(it) })
        is JsonPrimitive -> if (element.isString) {
            val redacted = SecretsGuard.redactCredentials(element.content)
            if (redacted != element.content) JsonPrimitive(redacted) else element
        } else {
            element
        }
    }
}

class AiProviderClient {

    private val json = Json { ignoreUnknownKeys = true }
    private val mediaType = "application/json; charset=utf-8".toMediaType()
    private val baseClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private fun buildClient(timeoutSec: Int, enforcePiiRedaction: Boolean): OkHttpClient {
        val clamped = timeoutSec.coerceIn(10, 120).toLong()
        return baseClient.newBuilder()
            .addInterceptor(PiiRedactionInterceptor(enforcePiiRedaction, json))
            .connectTimeout(clamped, TimeUnit.SECONDS)
            .readTimeout(clamped, TimeUnit.SECONDS)
            .writeTimeout(clamped, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Streams live SSE tokens from OpenAI, OpenRouter, FreeLLMAPI, Anthropic, or Gemini.
     * Cancelling the collecting coroutine immediately cancels the underlying OkHttp Call.
     */
    fun generateStream(
        engine: EngineType,
        settings: ProviderSettings,
        apiKeys: ProviderApiKeys,
        systemPrompt: String,
        userMessage: String,
        maskPii: Boolean
    ): Flow<StreamEvent> = callbackFlow {
        if (engine == EngineType.OFFLINE) {
            trySend(StreamEvent.Error("Offline engine does not call network."))
            close()
            return@callbackFlow
        }

        // Pre-flight PII & credential masking covers both prompt and attached Project Memory XML
        val payload = if (maskPii) SecretsGuard.maskSensitive(userMessage) else null
        val safeUserMessage = payload?.text ?: userMessage
        val safeSystemPrompt = if (maskPii) SecretsGuard.redactCredentials(systemPrompt) else systemPrompt
        val maskedChanged = payload?.changed == true

        val request = try {
            buildStreamingRequest(engine, settings, apiKeys, safeSystemPrompt, safeUserMessage)
        } catch (e: Exception) {
            trySend(StreamEvent.Error(e.message ?: "Invalid provider configuration."))
            close()
            return@callbackFlow
        }

        val call = buildClient(settings.timeoutSeconds, maskPii).newCall(request)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!call.isCanceled()) {
                    trySend(StreamEvent.Error(e.message ?: "Network error"))
                }
                close()
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        val rawErr = res.body?.string().orEmpty()
                        trySend(StreamEvent.Error("HTTP ${res.code}: ${extractErrorMessage(rawErr)}"))
                        close()
                        return
                    }

                    val body = res.body
                    if (body == null) {
                        trySend(StreamEvent.Error("Provider returned an empty stream."))
                        close()
                        return
                    }

                    val contentType = res.header("Content-Type").orEmpty()
                    val accumulated = StringBuilder()

                    try {
                        if (contentType.contains("text/event-stream", ignoreCase = true)) {
                            val source = body.source()
                            while (!source.exhausted() && !call.isCanceled()) {
                                val line = source.readUtf8Line() ?: break
                                if (!line.startsWith("data:")) continue
                                val data = line.removePrefix("data:").trim()
                                if (data.isEmpty() || data == "[DONE]") continue
                                val delta = extractSseDelta(engine, data)
                                if (!delta.isNullOrEmpty()) {
                                    accumulated.append(delta)
                                    val liveDisplay = payload?.restore?.invoke(accumulated.toString())
                                        ?: accumulated.toString()
                                    trySend(StreamEvent.Chunk(liveDisplay))
                                }
                            }
                        } else {
                            // Graceful non-SSE JSON fallback if a local gateway ignores stream=true
                            val raw = body.string()
                            val full = extractFullJsonText(engine, raw)
                            accumulated.append(full)
                        }

                        if (!call.isCanceled()) {
                            val finalText = (payload?.restore?.invoke(accumulated.toString())
                                ?: accumulated.toString()).trim()
                            if (finalText.isEmpty()) {
                                trySend(StreamEvent.Error("Provider returned empty text."))
                            } else {
                                trySend(StreamEvent.Completed(finalText, maskedChanged))
                            }
                        }
                    } catch (e: Exception) {
                        if (!call.isCanceled()) {
                            trySend(StreamEvent.Error(e.message ?: "Stream interrupted"))
                        }
                    } finally {
                        close()
                    }
                }
            }
        })

        awaitClose {
            if (!call.isCanceled()) call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun generateOnce(
        engine: EngineType,
        settings: ProviderSettings,
        apiKeys: ProviderApiKeys,
        systemPrompt: String,
        userMessage: String,
        maskPii: Boolean
    ): ProviderResult = withContext(Dispatchers.IO) {
        if (engine == EngineType.OFFLINE) {
            return@withContext ProviderResult.Error("Offline engine does not call network.")
        }
        val payload = if (maskPii) SecretsGuard.maskSensitive(userMessage) else null
        val safeUserMessage = payload?.text ?: userMessage
        val safeSystemPrompt = if (maskPii) SecretsGuard.redactCredentials(systemPrompt) else systemPrompt
        val maskedChanged = payload?.changed == true
        try {
            val req = buildNonStreamingRequest(
                engine = engine,
                settings = settings,
                apiKeys = apiKeys,
                systemPrompt = safeSystemPrompt,
                userMessage = safeUserMessage
            )
            buildClient(settings.timeoutSeconds, maskPii).newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext ProviderResult.Error("HTTP ${res.code}: ${extractErrorMessage(raw)}")
                }
                val text = (payload?.restore?.invoke(extractFullJsonText(engine, raw))
                    ?: extractFullJsonText(engine, raw)).trim()
                if (text.isEmpty()) ProviderResult.Error("Provider returned empty text.")
                else ProviderResult.Success(text, maskedChanged)
            }
        } catch (e: Exception) {
            ProviderResult.Error(e.message ?: "Request failed.")
        }
    }

    suspend fun testConnection(
        engine: EngineType,
        settings: ProviderSettings,
        apiKeys: ProviderApiKeys
    ): ProviderResult = withContext(Dispatchers.IO) {
        if (engine == EngineType.OFFLINE) {
            return@withContext ProviderResult.Success("Offline engine ready (no API key needed).")
        }
        try {
            val req = buildNonStreamingRequest(
                engine = engine,
                settings = settings,
                apiKeys = apiKeys,
                systemPrompt = "Reply with OK only.",
                userMessage = "Connection test."
            )
            buildClient(settings.timeoutSeconds.coerceAtMost(20), true).newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext ProviderResult.Error("HTTP ${res.code}: ${extractErrorMessage(raw)}")
                }
                val text = extractFullJsonText(engine, raw)
                ProviderResult.Success(text.ifBlank { "OK" })
            }
        } catch (e: Exception) {
            ProviderResult.Error(e.message ?: "Connection failed.")
        }
    }

    internal fun resolveGatewayChatUrl(baseUrl: String): String {
        val cleaned = baseUrl.trim().trimEnd('/')
        val parsed = cleaned.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Gateway URL must be a valid http(s) URL.")
        val localHosts = setOf("localhost", "127.0.0.1", "10.0.2.2")
        if (parsed.scheme != "https" && parsed.host.lowercase() !in localHosts) {
            throw IllegalArgumentException("Remote gateways must use HTTPS (HTTP is only allowed for localhost).")
        }
        return when {
            cleaned.endsWith("/v1/chat/completions", ignoreCase = true) -> cleaned
            cleaned.endsWith("/v1", ignoreCase = true) -> "$cleaned/chat/completions"
            else -> "$cleaned/v1/chat/completions"
        }
    }

    private fun buildStreamingRequest(
        engine: EngineType,
        settings: ProviderSettings,
        apiKeys: ProviderApiKeys,
        systemPrompt: String,
        userMessage: String
    ): Request = when (engine) {
        EngineType.FREELMAPI -> openAiRequest(
            url = resolveGatewayChatUrl(settings.freeLlmApiUrl),
            apiKey = SecretsGuard.cleanGatewayKey(apiKeys.freeLlmApiKey),
            model = settings.freeLlmApiModel.ifBlank { "auto" },
            systemPrompt = systemPrompt,
            userMessage = userMessage,
            stream = true,
            isKeyRequired = false
        )
        EngineType.OPENAI -> openAiRequest(
            url = "https://api.openai.com/v1/chat/completions",
            apiKey = SecretsGuard.cleanGatewayKey(apiKeys.openAiApiKey),
            model = settings.openAiModel.ifBlank { "gpt-4o-mini" },
            systemPrompt = systemPrompt,
            userMessage = userMessage,
            stream = true
        )
        EngineType.OPENROUTER -> openAiRequest(
            url = "https://openrouter.ai/api/v1/chat/completions",
            apiKey = SecretsGuard.cleanGatewayKey(apiKeys.openRouterApiKey),
            model = settings.openRouterModel.ifBlank { "openrouter/auto" },
            systemPrompt = systemPrompt,
            userMessage = userMessage,
            stream = true,
            extraHeaders = mapOf("X-Title" to "PromptOptimizer Android")
        )
        EngineType.ANTHROPIC -> anthropicRequest(
            apiKey = SecretsGuard.cleanGatewayKey(apiKeys.anthropicApiKey),
            model = settings.anthropicModel.ifBlank { "claude-3-5-sonnet-20241022" },
            systemPrompt = systemPrompt,
            userMessage = userMessage,
            stream = true
        )
        EngineType.GEMINI -> geminiRequest(
            apiKey = SecretsGuard.cleanGatewayKey(apiKeys.geminiApiKey),
            model = settings.geminiModel.ifBlank { "gemini-2.5-flash" },
            systemPrompt = systemPrompt,
            userMessage = userMessage,
            stream = true
        )
        EngineType.OFFLINE -> throw IllegalStateException("Offline engine")
    }

    private fun buildNonStreamingRequest(
        engine: EngineType,
        settings: ProviderSettings,
        apiKeys: ProviderApiKeys,
        systemPrompt: String,
        userMessage: String
    ): Request = when (engine) {
        EngineType.FREELMAPI -> openAiRequest(
            url = resolveGatewayChatUrl(settings.freeLlmApiUrl),
            apiKey = SecretsGuard.cleanGatewayKey(apiKeys.freeLlmApiKey),
            model = settings.freeLlmApiModel.ifBlank { "auto" },
            systemPrompt = systemPrompt,
            userMessage = userMessage,
            stream = false,
            isKeyRequired = false
        )
        EngineType.OPENAI -> openAiRequest(
            url = "https://api.openai.com/v1/chat/completions",
            apiKey = SecretsGuard.cleanGatewayKey(apiKeys.openAiApiKey),
            model = settings.openAiModel.ifBlank { "gpt-4o-mini" },
            systemPrompt = systemPrompt,
            userMessage = userMessage,
            stream = false
        )
        EngineType.OPENROUTER -> openAiRequest(
            url = "https://openrouter.ai/api/v1/chat/completions",
            apiKey = SecretsGuard.cleanGatewayKey(apiKeys.openRouterApiKey),
            model = settings.openRouterModel.ifBlank { "openrouter/auto" },
            systemPrompt = systemPrompt,
            userMessage = userMessage,
            stream = false,
            extraHeaders = mapOf("X-Title" to "PromptOptimizer Android")
        )
        EngineType.ANTHROPIC -> anthropicRequest(
            apiKey = SecretsGuard.cleanGatewayKey(apiKeys.anthropicApiKey),
            model = settings.anthropicModel.ifBlank { "claude-3-5-sonnet-20241022" },
            systemPrompt = systemPrompt,
            userMessage = userMessage,
            stream = false
        )
        EngineType.GEMINI -> geminiRequest(
            apiKey = SecretsGuard.cleanGatewayKey(apiKeys.geminiApiKey),
            model = settings.geminiModel.ifBlank { "gemini-2.5-flash" },
            systemPrompt = systemPrompt,
            userMessage = userMessage,
            stream = false
        )
        EngineType.OFFLINE -> throw IllegalStateException("Offline engine")
    }

    private fun openAiRequest(
        url: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String,
        stream: Boolean,
        extraHeaders: Map<String, String> = emptyMap(),
        isKeyRequired: Boolean = true
    ): Request {
        if (isKeyRequired && apiKey.isBlank()) throw IllegalStateException("API key is empty. Configure it in Settings.")
        val bodyObj = buildJsonObject {
            put("model", JsonPrimitive(model))
            put("stream", JsonPrimitive(stream))
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("system"))
                    put("content", JsonPrimitive(systemPrompt))
                })
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("content", JsonPrimitive(userMessage))
                })
            })
        }
        val builder = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .post(bodyObj.toString().toRequestBody(mediaType))
        if (apiKey.isNotBlank()) {
            builder.addHeader("Authorization", "Bearer $apiKey")
        }
        if (stream) builder.addHeader("Accept", "text/event-stream")
        extraHeaders.forEach { (k, v) -> builder.addHeader(k, v) }
        return builder.build()
    }

    private fun anthropicRequest(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String,
        stream: Boolean
    ): Request {
        if (apiKey.isBlank()) throw IllegalStateException("Anthropic API key is empty. Configure it in Settings.")
        val bodyObj = buildJsonObject {
            put("model", JsonPrimitive(model))
            put("max_tokens", JsonPrimitive(2048))
            put("stream", JsonPrimitive(stream))
            put("system", JsonPrimitive(systemPrompt))
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("content", JsonPrimitive(userMessage))
                })
            })
        }
        val builder = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(bodyObj.toString().toRequestBody(mediaType))
        if (stream) builder.addHeader("Accept", "text/event-stream")
        return builder.build()
    }

    private fun geminiRequest(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String,
        stream: Boolean
    ): Request {
        if (apiKey.isBlank()) throw IllegalStateException("Gemini API key is empty. Configure it in Settings.")
        val cleanModel = model.trim()
        if (!Regex("^[A-Za-z0-9._-]{1,100}$").matches(cleanModel)) {
            throw IllegalArgumentException("Invalid Gemini model ID.")
        }
        val endpoint = if (stream) "streamGenerateContent?alt=sse" else "generateContent"
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:$endpoint"
        val bodyObj = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", JsonPrimitive(systemPrompt)) })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", JsonPrimitive(userMessage)) })
                    })
                })
            })
        }
        val builder = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyObj.toString().toRequestBody(mediaType))
        if (stream) builder.addHeader("Accept", "text/event-stream")
        return builder.build()
    }

    private fun extractSseDelta(engine: EngineType, dataJson: String): String? {
        return runCatching {
            val root = json.parseToJsonElement(dataJson).jsonObject
            when (engine) {
                EngineType.FREELMAPI, EngineType.OPENAI, EngineType.OPENROUTER -> {
                    root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("delta")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
                }
                EngineType.ANTHROPIC -> {
                    val type = root["type"]?.jsonPrimitive?.contentOrNull
                    if (type == "content_block_delta") {
                        root["delta"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                    } else null
                }
                EngineType.GEMINI -> {
                    root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                        ?.get("content")?.jsonObject?.get("parts")?.jsonArray
                        ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                        ?.joinToString("")
                }
                EngineType.OFFLINE -> null
            }
        }.getOrNull()
    }

    private fun extractFullJsonText(engine: EngineType, raw: String): String {
        val root = json.parseToJsonElement(raw).jsonObject
        return when (engine) {
            EngineType.FREELMAPI, EngineType.OPENAI, EngineType.OPENROUTER -> {
                root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
            }
            EngineType.ANTHROPIC -> {
                root["content"]?.jsonArray
                    ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                    ?.joinToString("").orEmpty()
            }
            EngineType.GEMINI -> {
                root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject?.get("parts")?.jsonArray
                    ?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                    ?.joinToString("").orEmpty()
            }
            EngineType.OFFLINE -> ""
        }
    }

    private fun extractErrorMessage(raw: String): String {
        return try {
            val elem = json.parseToJsonElement(raw)
            when (elem) {
                is JsonObject -> {
                    val err = elem["error"]
                    when (err) {
                        is JsonObject -> err["message"]?.jsonPrimitive?.contentOrNull ?: raw.take(180)
                        is JsonPrimitive -> err.contentOrNull ?: raw.take(180)
                        else -> elem["message"]?.jsonPrimitive?.contentOrNull ?: raw.take(180)
                    }
                }
                is JsonArray -> raw.take(180)
                else -> raw.take(180)
            }
        } catch (_: Exception) {
            raw.take(180).ifBlank { "Request failed" }
        }
    }
}
