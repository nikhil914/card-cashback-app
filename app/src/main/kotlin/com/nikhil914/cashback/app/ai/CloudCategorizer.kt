package com.nikhil914.cashback.app.ai

import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.parser.smart.AiPrompts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks Gemini (with the user's own API key) to place merchants nothing on the phone could place.
 * Only merchant names are sent: no amounts, cards, dates or SMS text. Each merchant is asked about once,
 * then its label is kept on the phone.
 */
@Singleton
class CloudCategorizer @Inject constructor() {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun categorise(merchants: List<String>, apiKey: String): Map<String, Category> {
        if (merchants.isEmpty() || apiKey.isBlank()) return emptyMap()
        val text = ask(AiPrompts.categoryPrompt(merchants), apiKey) ?: return emptyMap()
        return AiPrompts.parseCategories(text, merchants)
    }

    /** Sends one prompt and returns the reply text, or null on any failure. Also used by the key check. */
    suspend fun ask(prompt: String, apiKey: String): String? = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("contents", buildJsonArray { add(buildJsonObject { put("parts", buildJsonArray { add(buildJsonObject { put("text", prompt) }) }) }) })
            put("generationConfig", buildJsonObject { put("temperature", 0.1) })
        }.toString()
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent")
            .header("x-goog-api-key", apiKey.trim())
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        runCatching {
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@use null
                val root = json.parseToJsonElement(r.body?.string().orEmpty()) as? JsonObject ?: return@use null
                root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject?.get("parts")?.jsonArray
                    ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }
            }
        }.getOrNull()
    }

    companion object {
        /** Google's alias for its current Flash model, so the app keeps working when versions change. */
        const val MODEL = "gemini-flash-latest"
    }
}
