package com.example.aivoicekeyboard

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class AIMode {
    NORMAL,
    REFINE,
    TRANSLATE
}

object GeminiHelper {

    private const val MODEL_NAME = "gemini-2.5-flash"
    private const val ENDPOINT_URL =
        "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_NAME:generateContent"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Calls Gemini REST API (gemini-2.5-flash generateContent) using the user's saved API key.
     * Supports REFINE (cleanup Bangla dictation) and TRANSLATE (Bangla -> natural English).
     * Returns [originalText] unchanged when mode is NORMAL, key/text is blank, or any error occurs.
     */
    suspend fun processText(
        originalText: String,
        mode: AIMode,
        apiKey: String
    ): String = withContext(Dispatchers.IO) {
        val trimmedInput = originalText.trim()
        val trimmedKey = apiKey.trim()

        if (mode == AIMode.NORMAL || trimmedInput.isEmpty() || trimmedKey.isEmpty()) {
            return@withContext originalText
        }

        val instruction = when (mode) {
            AIMode.REFINE ->
                "Clean up the following spoken Bangla text. Remove speech fillers (like উম, আহ, মানে, আচ্ছা, তো when used as hesitation), " +
                    "fix minor transcription errors, preserve the exact original meaning, and add proper Bangla punctuation (।, comma, ?). " +
                    "Return only the cleaned Bangla text with no explanation or quotes."

            AIMode.TRANSLATE ->
                "Translate the following spoken Bangla text into natural, idiomatic English. " +
                    "Remove spoken hesitation fillers and add proper English punctuation. " +
                    "Return only the English translation with no explanation or quotes."

            AIMode.NORMAL -> return@withContext originalText
        }

        try {
            val partObject = JSONObject().put("text", trimmedInput)
            val contentObject = JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(partObject))

            val systemInstruction = JSONObject().put(
                "parts",
                JSONArray().put(JSONObject().put("text", instruction))
            )

            val generationConfig = JSONObject()
                .put("temperature", 0.2)
                .put("maxOutputTokens", 512)

            val payload = JSONObject()
                .put("system_instruction", systemInstruction)
                .put("contents", JSONArray().put(contentObject))
                .put("generationConfig", generationConfig)

            val request = Request.Builder()
                .url(ENDPOINT_URL)
                .addHeader("x-goog-api-key", trimmedKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext originalText
                }

                val bodyString = response.body?.string().orEmpty()
                if (bodyString.isBlank()) {
                    return@withContext originalText
                }

                extractGeneratedText(bodyString) ?: originalText
            }
        } catch (_: Exception) {
            originalText
        }
    }

    private fun extractGeneratedText(responseJson: String): String? {
        return try {
            val root = JSONObject(responseJson)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null

            val content = candidates.getJSONObject(0).optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null
            if (parts.length() == 0) return null

            val result = StringBuilder()
            for (i in 0 until parts.length()) {
                val text = parts.getJSONObject(i).optString("text", "")
                if (text.isNotEmpty()) {
                    result.append(text)
                }
            }
            val cleaned = result.toString().trim()
            cleaned.ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }
}
