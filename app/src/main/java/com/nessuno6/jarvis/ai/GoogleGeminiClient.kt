package com.nessuno6.jarvis.ai

import android.content.Context
import com.nessuno6.jarvis.data.GeminiModelOption
import com.nessuno6.jarvis.data.JarvisPreferences
import com.nessuno6.jarvis.data.ThinkingLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL

/**
 * Direct Google Gemini API client for Jarvis using the modern Gemini Interactions API
 * (`POST https://generativelanguage.googleapis.com/v1/interactions`) with strict privacy:
 * - Always sends `"store": false` so Google does NOT retain server-side interaction state.
 * - Multi-key round-robin & automatic failover rotation backed by Android Keystore AES-256-GCM.
 * - Uses current Gemini 4 / Helium / 3.5-Flash-Lite / Gemma 4 models only (never deprecated 1.5/2.0/2.5).
 */
class GoogleGeminiClient(private val context: Context) {

    private val keyStore = EncryptedApiKeyStore(context)
    private val prefs = JarvisPreferences(context)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun hasEnabledKeys(): Boolean = keyStore.loadKeys().any { it.enabled && it.apiKey.isNotBlank() }

    fun activeKeyCount(): Int = keyStore.loadKeys().count { it.enabled && it.apiKey.isNotBlank() }

    suspend fun testApiKey(apiKey: String, model: String = prefs.geminiModel): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanKey = apiKey.trim()
                val cleanModel = model.trim().ifBlank { DEFAULT_MODEL }
                val testThinking = if (supportsMinimalThinking(cleanModel)) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
                val payload = buildInteractionPayload(
                    model = cleanModel,
                    systemInstruction = "You are Jarvis. Reply with OK.",
                    input = "Connection test.",
                    thinking = testThinking,
                    maxOutputTokens = 1024,
                )
                executeInteractionRequest(cleanKey, payload).ifBlank { "Connected" }
            }
        }

    suspend fun fetchAvailableModels(): Result<List<String>> = withContext(Dispatchers.IO) {
        val activeKey = keyStore.loadKeys().firstOrNull { it.enabled && it.apiKey.isNotBlank() }?.apiKey?.trim()
            ?: return@withContext Result.failure(IllegalStateException("Add a Google Gemini API key first"))
        runCatching {
            val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("x-goog-api-key", activeKey)
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            val modelsArray = json.parseToJsonElement(body).jsonObject["models"]?.jsonArray
                ?: return@runCatching emptyList()
            modelsArray.mapNotNull { el ->
                val obj = el.jsonObject
                val rawName = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                rawName.removePrefix("models/").takeIf { id ->
                    id.isNotBlank() &&
                        (id.startsWith("gemini-helium") || id.startsWith("gemini-4-") || id.startsWith("gemini-3.") || id.startsWith("gemma-4")) &&
                        !id.contains("embedding") &&
                        !id.contains("tts") &&
                        !id.contains("image") &&
                        !id.contains("transcribe") &&
                        !id.contains("live") &&
                        !id.contains("decision")
                }
            }.distinct().sortedDescending()
        }
    }

    /**
     * Calls the Google Gemini Interactions API with `"store": false` (strict zero-retention).
     */
    suspend fun generateReply(
        systemInstruction: String,
        input: String,
        maxOutputTokens: Int? = 2048,
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        val allKeys = keyStore.loadKeys().toMutableList()
        val enabledIndices = allKeys.indices.filter { allKeys[it].enabled && allKeys[it].apiKey.isNotBlank() }
        if (enabledIndices.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("No Google Gemini API key configured in Jarvis. Add one in the Privacy tab or link System Intelligence."),
            )
        }

        val model = prefs.geminiModel
        val thinking = prefs.getThinkingLevel(model)
        val payload = buildInteractionPayload(
            model = model,
            systemInstruction = systemInstruction,
            input = input,
            thinking = thinking,
            maxOutputTokens = maxOutputTokens,
        )

        val startOffset = prefs.activeKeyCursor % enabledIndices.size
        var lastError: Throwable = IllegalStateException("Gemini request failed")

        for (step in enabledIndices.indices) {
            val listIdx = enabledIndices[(startOffset + step) % enabledIndices.size]
            val entry = allKeys[listIdx]
            try {
                val reply = executeInteractionRequest(entry.apiKey.trim(), payload)
                allKeys[listIdx] = entry.copy(lastError = "", lastUsedMs = System.currentTimeMillis())
                keyStore.saveKeys(allKeys)
                prefs.activeKeyCursor = (startOffset + step + 1) % enabledIndices.size
                return@withContext Result.success(reply to displayNameFor(model))
            } catch (t: Throwable) {
                lastError = t
                allKeys[listIdx] = entry.copy(
                    lastError = (t.message ?: "Request failed").take(140),
                    lastUsedMs = System.currentTimeMillis(),
                )
                keyStore.saveKeys(allKeys)
            }
        }
        Result.failure(lastError)
    }

    private fun buildInteractionPayload(
        model: String,
        systemInstruction: String,
        input: String,
        thinking: ThinkingLevel,
        maxOutputTokens: Int?,
    ): String {
        val genConfig = buildGenerationConfig(model, thinking, maxOutputTokens)
        return buildJsonObject {
            put("model", model)
            put("store", false) // Strict privacy: zero server-side interaction retention
            if (systemInstruction.isNotBlank()) {
                put("system_instruction", systemInstruction)
            }
            put("input", input)
            if (genConfig.isNotEmpty()) {
                put("generation_config", genConfig)
            }
        }.toString()
    }

    private fun buildGenerationConfig(
        model: String,
        thinking: ThinkingLevel,
        maxOutputTokens: Int?,
    ): JsonObject = buildJsonObject {
        val thinkingCapable = supportsThinking(model)
        if (maxOutputTokens != null && maxOutputTokens > 0) {
            val effectiveMax = if (thinkingCapable) maxOutputTokens.coerceAtLeast(2048) else maxOutputTokens
            put("max_output_tokens", effectiveMax)
        }
        val effectiveThinking = sanitizeThinking(model, thinking)
        val apiValue = effectiveThinking.apiValue
        if (apiValue != null && thinkingCapable) {
            put("thinking_level", apiValue)
        }
    }

    private fun executeInteractionRequest(apiKey: String, requestBody: String): String {
        // Interactions API is stable on v1
        val endpoint = "https://generativelanguage.googleapis.com/v1/interactions"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 50_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        conn.outputStream.use { it.write(requestBody.toByteArray(Charsets.UTF_8)) }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val apiMsg = runCatching {
                json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            throw IllegalStateException(apiMsg ?: "Gemini HTTP $code")
        }

        val root = json.parseToJsonElement(body).jsonObject
        // Parse modern Interactions API steps schema: trailing model_output text parts
        val steps = root["steps"]?.jsonArray
        val stepTexts = mutableListOf<String>()
        if (steps != null) {
            for (stepEl in steps) {
                val step = stepEl.jsonObject
                if (step["type"]?.jsonPrimitive?.contentOrNull == "model_output") {
                    val content = step["content"]?.jsonArray ?: continue
                    for (partEl in content) {
                        val part = partEl.jsonObject
                        if (part["type"]?.jsonPrimitive?.contentOrNull == "text") {
                            part["text"]?.jsonPrimitive?.contentOrNull?.let { stepTexts.add(it) }
                        }
                    }
                }
            }
        }

        // Also tolerate outputs[] or output_text if returned
        val outputText = stepTexts.joinToString("\n").trim().ifBlank {
            root["output_text"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
        }
        if (outputText.isBlank()) {
            val status = root["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
            throw IllegalStateException(
                if (status.isNotBlank()) "Gemini returned no text ($status)" else "Gemini returned an empty response",
            )
        }
        return outputText
    }

    private fun supportsThinking(model: String): Boolean {
        val m = model.lowercase()
        if (m.startsWith("gemma-")) return false
        return MODEL_CATALOG.firstOrNull { it.id.equals(model, ignoreCase = true) }?.supportsThinking ?: true
    }

    private fun supportsMinimalThinking(model: String): Boolean {
        val opt = MODEL_CATALOG.firstOrNull { it.id.equals(model, ignoreCase = true) }
        if (opt != null) return opt.supportsMinimal
        return model.lowercase().contains("flash-lite")
    }

    private fun supportsXHighThinking(model: String): Boolean {
        val opt = MODEL_CATALOG.firstOrNull { it.id.equals(model, ignoreCase = true) }
        if (opt != null) return opt.supportsXHigh
        val m = model.lowercase()
        return m.contains("helium") || m.contains("neon") || m.contains("hydrogen")
    }

    private fun sanitizeThinking(model: String, requested: ThinkingLevel): ThinkingLevel = when (requested) {
        ThinkingLevel.MINIMAL -> if (supportsMinimalThinking(model)) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
        ThinkingLevel.XHIGH -> if (supportsXHighThinking(model)) ThinkingLevel.XHIGH else ThinkingLevel.HIGH
        else -> requested
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-helium"

        val MODEL_CATALOG = listOf(
            GeminiModelOption(
                id = "gemini-helium",
                displayName = "Gemini Helium",
                tier = "Default · Fast",
                supportsThinking = true,
                supportsMinimal = false,
                supportsXHigh = true,
                defaultThinking = ThinkingLevel.MEDIUM,
            ),
            GeminiModelOption(
                id = "gemini-4-neon",
                displayName = "Gemini 4 Neon",
                tier = "Frontier · Balanced",
                supportsThinking = true,
                supportsMinimal = false,
                supportsXHigh = true,
                defaultThinking = ThinkingLevel.HIGH,
            ),
            GeminiModelOption(
                id = "gemini-4-carbon",
                displayName = "Gemini 4 Carbon",
                tier = "Deep Reasoning",
                supportsThinking = true,
                supportsMinimal = false,
                supportsXHigh = false,
                defaultThinking = ThinkingLevel.MEDIUM,
            ),
            GeminiModelOption(
                id = "gemini-3.5-flash-lite",
                displayName = "Gemini 3.5 Flash-Lite",
                tier = "Ultra Fast · Lite",
                supportsThinking = true,
                supportsMinimal = true,
                supportsXHigh = false,
                defaultThinking = ThinkingLevel.MINIMAL,
            ),
            GeminiModelOption(
                id = "gemma-4-31b-it",
                displayName = "Gemma 4 31B",
                tier = "Open Weights",
                supportsThinking = false,
                supportsMinimal = false,
                supportsXHigh = false,
                defaultThinking = ThinkingLevel.AUTO,
            ),
        )

        fun displayNameFor(modelId: String): String =
            MODEL_CATALOG.firstOrNull { it.id == modelId }?.displayName ?: modelId
    }
}
