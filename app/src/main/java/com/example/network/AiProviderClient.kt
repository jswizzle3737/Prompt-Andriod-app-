package com.example.network

import com.example.domain.SecretsGuard
import com.example.model.EngineType
import com.example.model.ProviderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

sealed class ProviderResult {
    data class Success(val text: String, val maskedCount: Boolean = false) : ProviderResult()
    data class Error(val message: String) : ProviderResult()
}

class AiProviderClient {

    private val json = Json { ignoreUnknownKeys = true }
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildClient(timeoutSec: Int): OkHttpClient {
        val clamped = timeoutSec.coerceIn(10, 120).toLong()
        return OkHttpClient.Builder()
            .connectTimeout(clamped, TimeUnit.SECONDS)
            .readTimeout(clamped, TimeUnit.SECONDS)
            .writeTimeout(clamped, TimeUnit.SECONDS)
            .build()
    }

    suspend fun generate(
        engine: EngineType,
        settings: ProviderSettings,
        systemPrompt: String,
        userMessage: String,
        maskPii: Boolean
    ): ProviderResult = withContext(Dispatchers.IO) {
        val payload = if (maskPii) SecretsGuard.maskSensitive(userMessage) else null
        val safeUserMessage = payload?.text ?: userMessage
        val maskedChanged = payload?.changed == true

        try {
            val rawOutput = when (engine) {
                EngineType.OFFLINE -> return@withContext ProviderResult.Error("Offline engine does not call network.")
                EngineType.FREELMAPI -> callOpenAiCompatible(
                    baseUrl = settings.freeLlmApiUrl.trimEnd('/') + "/v1/chat/completions",
                    apiKey = SecretsGuard.cleanGatewayKey(settings.freeLlmApiKey),
                    model = settings.freeLlmApiModel.ifBlank { "auto" },
                    systemPrompt = systemPrompt,
                    userMessage = safeUserMessage,
                    timeoutSec = settings.timeoutSeconds
                )
                EngineType.OPENAI -> callOpenAiCompatible(
                    baseUrl = "https://api.openai.com/v1/chat/completions",
                    apiKey = SecretsGuard.cleanGatewayKey(settings.openAiApiKey),
                    model = settings.openAiModel.ifBlank { "gpt-4o-mini" },
                    systemPrompt = systemPrompt,
                    userMessage = safeUserMessage,
                    timeoutSec = settings.timeoutSeconds
                )
                EngineType.OPENROUTER -> callOpenAiCompatible(
                    baseUrl = "https://openrouter.ai/api/v1/chat/completions",
                    apiKey = SecretsGuard.cleanGatewayKey(settings.openRouterApiKey),
                    model = settings.openRouterModel.ifBlank { "openrouter/auto" },
                    systemPrompt = systemPrompt,
                    userMessage = safeUserMessage,
                    timeoutSec = settings.timeoutSeconds,
                    extraHeaders = mapOf("X-Title" to "PromptOptimizer Android")
                )
                EngineType.ANTHROPIC -> callAnthropic(
                    apiKey = SecretsGuard.cleanGatewayKey(settings.anthropicApiKey),
                    model = settings.anthropicModel.ifBlank { "claude-3-5-sonnet-latest" },
                    systemPrompt = systemPrompt,
                    userMessage = safeUserMessage,
                    timeoutSec = settings.timeoutSeconds
                )
                EngineType.GEMINI -> callGemini(
                    apiKey = SecretsGuard.cleanGatewayKey(settings.geminiApiKey),
                    model = settings.geminiModel.ifBlank { "gemini-2.5-flash" },
                    systemPrompt = systemPrompt,
                    userMessage = safeUserMessage,
                    timeoutSec = settings.timeoutSeconds
                )
            }
            val restored = payload?.restore?.invoke(rawOutput) ?: rawOutput
            ProviderResult.Success(restored.trim(), maskedChanged)
        } catch (e: Exception) {
            ProviderResult.Error(e.message ?: "Provider request failed.")
        }
    }

    suspend fun testConnection(engine: EngineType, settings: ProviderSettings): ProviderResult {
        if (engine == EngineType.OFFLINE) {
            return ProviderResult.Success("Offline engine ready (no API key needed).")
        }
        return generate(
            engine = engine,
            settings = settings,
            systemPrompt = "Reply with OK only.",
            userMessage = "Connection test.",
            maskPii = false
        )
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String,
        timeoutSec: Int,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        if (apiKey.isBlank()) throw IllegalStateException("API key is empty. Configure it in Settings.")
        val bodyObj = buildJsonObject {
            put("model", JsonPrimitive(model))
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
        val reqBuilder = Request.Builder()
            .url(baseUrl)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(bodyObj.toString().toRequestBody(mediaType))
        extraHeaders.forEach { (k, v) -> reqBuilder.addHeader(k, v) }

        buildClient(timeoutSec).newCall(reqBuilder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}: ${extractErrorMessage(raw)}")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val choices = root["choices"]?.jsonArray
            val content = choices?.firstOrNull()?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
            return content?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("Provider returned empty text.")
        }
    }

    private fun callAnthropic(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String,
        timeoutSec: Int
    ): String {
        if (apiKey.isBlank()) throw IllegalStateException("Anthropic API key is empty. Configure it in Settings.")
        val bodyObj = buildJsonObject {
            put("model", JsonPrimitive(model))
            put("max_tokens", JsonPrimitive(2048))
            put("system", JsonPrimitive(systemPrompt))
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("content", JsonPrimitive(userMessage))
                })
            })
        }
        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(bodyObj.toString().toRequestBody(mediaType))
            .build()

        buildClient(timeoutSec).newCall(req).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}: ${extractErrorMessage(raw)}")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val contentArray = root["content"]?.jsonArray
            val text = contentArray?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }?.joinToString("")
            return text?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("Anthropic returned empty text.")
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String,
        timeoutSec: Int
    ): String {
        if (apiKey.isBlank()) throw IllegalStateException("Gemini API key is empty. Configure it in Settings.")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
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
        val req = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyObj.toString().toRequestBody(mediaType))
            .build()

        buildClient(timeoutSec).newCall(req).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}: ${extractErrorMessage(raw)}")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val parts = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject?.get("parts")?.jsonArray
            val text = parts?.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }?.joinToString("")
            return text?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("Gemini returned empty text.")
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
