package com.smarttourism

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Everything that talks to Groq AI lives here:
 * the Destination Guide, the SafarAI Assistant chatbot and the app translation.
 */
object GroqAi {

    // The key is read from local.properties (GROQ_API_KEY=...), which is never uploaded to GitHub.
    // If anything AI-related shows "Invalid API Key", make a new free key at
    // https://console.groq.com/keys and put it in local.properties.
    val API_KEY: String = BuildConfig.GROQ_API_KEY
    const val MODEL = "openai/gpt-oss-120b"
    private const val URL = "https://api.groq.com/openai/v1/chat/completions"

    class GroqException(message: String) : Exception(message)

    private class RawReply(val code: Int, val body: String, val retryAfter: String?)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    /**
     * Sends a conversation to Groq and returns the reply text.
     * messages = list of (role, text). role is "system", "user" or "assistant".
     * quick = true asks the model to think less, which is faster (used for translation).
     */
    suspend fun chat(messages: List<Pair<String, String>>, quick: Boolean = false): String {
        var lowEffort = quick
        for (attempt in 1..6) {
            val reply = withContext(Dispatchers.IO) { send(messages, lowEffort) }
            if (reply.code == 200) {
                return JSONObject(reply.body)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .optString("content", "")
            }
            val message = (try {
                JSONObject(reply.body).optJSONObject("error")?.optString("message")
            } catch (e: Exception) {
                null
            }) ?: "HTTP ${reply.code}"

            when {
                // This model doesn't accept "reasoning_effort": try again without it
                reply.code == 400 && lowEffort -> lowEffort = false
                // Too many requests or Groq busy: wait, then try again
                reply.code == 429 || reply.code >= 500 -> {
                    val waitSeconds = reply.retryAfter?.toDoubleOrNull() ?: (5.0 * attempt)
                    delay((waitSeconds * 1000).toLong().coerceIn(2_000L, 60_000L))
                }
                else -> throw GroqException(message)
            }
        }
        throw GroqException("Groq is busy right now. Please try again in a minute.")
    }

    private fun send(messages: List<Pair<String, String>>, lowEffort: Boolean): RawReply {
        val list = JSONArray()
        for ((role, content) in messages) {
            list.put(JSONObject().put("role", role).put("content", content))
        }
        val body = JSONObject()
            .put("model", MODEL)
            .put("messages", list)
        if (lowEffort) body.put("reasoning_effort", "low")

        val request = Request.Builder()
            .url(URL)
            .addHeader("Authorization", "Bearer $API_KEY")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return client.newCall(request).execute().use { response ->
            RawReply(response.code, response.body?.string() ?: "", response.header("retry-after"))
        }
    }
}
