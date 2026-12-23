package com.example.aivoicekeyboard

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

object GeminiHelper {
    private val client = OkHttpClient()

    suspend fun processText(apiKey: String, text: String, mode: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext text
        val prompt = if (mode == "TRANSLATE") {
            "Translate this Bangla sentence to natural English. Only output the translation:\n$text"
        } else {
            "Clean up this Bangla voice text by removing filler words and adding punctuation. Only output the text:\n$text"
        }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
        val body = JSONObject().put("contents", JSONArray().put(
            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
        ))
        val req = Request.Builder().url(url).post(body.toString().toRequestBody("application/json".toMediaType())).build()
        try {
            val res = client.newCall(req).execute().body?.string() ?: return@withContext text
            JSONObject(res).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim()
        } catch (_: Exception) { text }
    }
}
