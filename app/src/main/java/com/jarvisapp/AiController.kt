package com.jarvisapp

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ApiKeyEntry(val key: String, val model: String, val url: String)
enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }
data class ApiResult(val success: Boolean, val content: String, val error: String? = null)

object AiController {
    val connection = MutableStateFlow(ConnectionState.DISCONNECTED)
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun verifyApiKey(key: ApiKeyEntry): Boolean = withContext(Dispatchers.IO) {
        connection.value = ConnectionState.CONNECTING
        try {
            val json = JSONObject()
            json.put("model", key.model)
            json.put("messages", org.json.JSONArray().put(JSONObject().put("role", "user").put("content", "ping")))
            json.put("max_tokens", 1)
            val request = Request.Builder().url(key.url)
                .addHeader("Authorization", "Bearer ${key.key}")
                .addHeader("Content-Type", "application/json")
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { r ->
                val ok = r.isSuccessful
                connection.value = if (ok) ConnectionState.CONNECTED else ConnectionState.DISCONNECTED
                ok
            }
        } catch (e: Exception) {
            connection.value = ConnectionState.DISCONNECTED
            false
        }
    }

    suspend fun sendChat(key: ApiKeyEntry, systemPrompt: String, userPrompt: String, maxTokens: Int = 512, temperature: Float = 0.3f): ApiResult = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject()
            body.put("model", key.model)
            val msgs = org.json.JSONArray()
            msgs.put(JSONObject().put("role", "system").put("content", systemPrompt))
            msgs.put(JSONObject().put("role", "user").put("content", userPrompt))
            body.put("messages", msgs)
            body.put("max_tokens", maxTokens)
            body.put("temperature", temperature)
            val req = Request.Builder()
                .url(key.url)
                .addHeader("Authorization", "Bearer ${key.key}")
                .addHeader("Content-Type", "application/json")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string()
                if (!resp.isSuccessful) return@withContext ApiResult(false, "", "HTTP ${resp.code}: ${raw?.take(200) ?: "unknown"}")
                if (raw.isNullOrBlank()) return@withContext ApiResult(false, "", "Empty response from server")
                try {
                    val json = JSONObject(raw)
                    val choices = json.optJSONArray("choices")
                    if (choices == null || choices.length() == 0) return@withContext ApiResult(false, "", "No choices in response")
                    val content = choices.getJSONObject(0).optJSONObject("message")?.optString("content") ?: ""
                    if (content.isBlank()) return@withContext ApiResult(false, "", "Empty content")
                    ApiResult(true, content)
                } catch (e: Exception) {
                    ApiResult(false, "", "JSON parse error: ${e.message}")
                }
            }
        } catch (e: Exception) {
            ApiResult(false, "", e.message ?: "Network error")
        }
    }
}