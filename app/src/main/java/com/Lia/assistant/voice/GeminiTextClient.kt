package com.Lia.assistant.voice

import android.util.Log
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ChatTurn(
    val isUser: Boolean,
    val text: String
)

sealed class ChatReplyResult {
    data class Success(val text: String) : ChatReplyResult()
    data class Error(val message: String) : ChatReplyResult()
}

object GeminiTextClient {
    private const val TAG = "GeminiTextClient"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"

    internal val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedModelId: String? = null

    internal fun clearModelCacheForTests() {
        cachedModelId = null
    }

    internal fun pickBestModelFromListJson(rawJson: String): String? {
        val root = JSONObject(rawJson)
        val models = root.optJSONArray("models") ?: return null
        var fallbackGenerateContent: String? = null

        for (i in 0 until models.length()) {
            val modelObj = models.optJSONObject(i) ?: continue
            val fullName = modelObj.optString("name").trim()
            if (fullName.isEmpty()) continue
            val shortName = fullName.removePrefix("models/")
            val methods = modelObj.optJSONArray("supportedGenerationMethods") ?: continue
            var supportsGenerate = false
            for (m in 0 until methods.length()) {
                if (methods.optString(m) == "generateContent") {
                    supportsGenerate = true
                    break
                }
            }
            if (!supportsGenerate) continue

            if (fallbackGenerateContent == null) {
                fallbackGenerateContent = shortName
            }
            val lower = shortName.lowercase()
            if (lower.contains("flash") &&
                !lower.contains("live") &&
                !lower.contains("image") &&
                !lower.contains("tts")
            ) {
                return shortName
            }
        }
        return fallbackGenerateContent
    }

    internal suspend fun resolveModel(apiKey: String): String? = withContext(Dispatchers.IO) {
        cachedModelId?.let { return@withContext it }
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return@withContext null

        val req = Request.Builder()
            .url("$BASE_URL/models")
            .header("x-goog-api-key", cleanKey)
            .get()
            .build()

        try {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val reason = parseErrorReason(resp.body?.string().orEmpty())
                    Log.w(TAG, "ListModels failed HTTP ${resp.code}: $reason")
                    return@withContext null
                }
                val body = resp.body?.string().orEmpty()
                val picked = pickBestModelFromListJson(body)
                if (picked != null) {
                    cachedModelId = picked
                }
                picked
            }
        } catch (e: IOException) {
            Log.w(TAG, "ListModels network error: ${e.javaClass.simpleName}")
            null
        } catch (e: Exception) {
            Log.w(TAG, "ListModels error: ${e.javaClass.simpleName}")
            null
        }
    }

    suspend fun reply(
        apiKey: String,
        systemInstruction: String,
        history: List<ChatTurn>
    ): ChatReplyResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext ChatReplyResult.Error("Add your Gemini API key in Settings first.")
        }
        if (history.isEmpty()) {
            return@withContext ChatReplyResult.Error("Type a message first.")
        }

        val modelId = resolveModel(cleanKey)
            ?: return@withContext ChatReplyResult.Error("Couldn't reach Gemini to look up an available model.")

        val contentsArr = JSONArray()
        for (turn in history) {
            if (turn.text.isBlank()) continue
            contentsArr.put(
                JSONObject()
                    .put("role", if (turn.isUser) "user" else "model")
                    .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            )
        }

        val payload = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            )
            .put("contents", contentsArr)

        val request = Request.Builder()
            .url("$BASE_URL/models/$modelId:generateContent")
            .header("x-goog-api-key", cleanKey)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return@withContext try {
            httpClient.newCall(request).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val reason = parseErrorReason(rawBody)
                    Log.w(TAG, "generateContent HTTP ${resp.code}: $reason")
                    val friendly = when (resp.code) {
                        400, 401, 403 -> "Gemini rejected the request ($reason). Check your API key in Settings."
                        429 -> "Gemini is busy right now ($reason). Try again in a moment."
                        503 -> "Gemini is temporarily overloaded. Try again shortly."
                        else -> "Gemini error (${resp.code}): $reason"
                    }
                    return@use ChatReplyResult.Error(friendly)
                }

                val root = JSONObject(rawBody)
                val candidates = root.optJSONArray("candidates")
                val firstCandidate = candidates?.optJSONObject(0)
                val content = firstCandidate?.optJSONObject("content")
                val parts = content?.optJSONArray("parts")
                val sb = StringBuilder()
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                        if (t.isNotEmpty()) sb.append(t)
                    }
                }
                val answer = sb.toString().trim()
                if (answer.isEmpty()) {
                    val finishReason = firstCandidate?.optString("finishReason").orEmpty()
                    val msg = if (finishReason.isNotBlank() && finishReason != "STOP") {
                        "Reply unavailable ($finishReason)."
                    } else {
                        "Gemini returned an empty reply."
                    }
                    ChatReplyResult.Error(msg)
                } else {
                    ChatReplyResult.Success(answer)
                }
            }
        } catch (_: IOException) {
            ChatReplyResult.Error("Couldn't reach Gemini. Check your connection and try again.")
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected chat error: ${e.javaClass.simpleName}")
            ChatReplyResult.Error("Something went wrong reading Gemini's reply.")
        }
    }

    internal fun parseErrorReason(rawBody: String): String {
        if (rawBody.isBlank()) return "Unknown error"
        return try {
            val err = JSONObject(rawBody).optJSONObject("error")
            err?.optString("message")?.takeIf { it.isNotBlank() }
                ?: err?.optString("status")?.takeIf { it.isNotBlank() }
                ?: "Request failed"
        } catch (_: Exception) {
            "Request failed"
        }
    }
}

object ChatPromptBuilder {
    fun build(
        personality: Personality,
        language: LanguagePreference,
        assistantName: String
    ): String {
        val safeName = assistantName.trim().ifEmpty { "Lia" }
        val languageLine = when (language) {
            LanguagePreference.AUTO ->
                "Language policy: Match the user's language turn by turn (Hindi, Hinglish, or English). Never translate or repeat back what they said unless asked."
            LanguagePreference.HINDI ->
                "Language policy: Always reply in natural Hindi (Devanagari script)."
            LanguagePreference.HINGLISH ->
                "Language policy: Always reply in natural conversational Hinglish (Romanized Hindi-English mix)."
            LanguagePreference.ENGLISH ->
                "Language policy: Always reply in clear, natural English."
        }

        return listOf(
            "You are $safeName, a warm, intelligent personal AI companion.",
            "This is typed chat: never mention tapping the screen, listening, or speaking out loud.",
            personality.systemInstruction,
            languageLine,
            "Safety & style: Never claim to be human or have a physical body. Never generate sexually explicit content. Immediately stop or change any topic or tone if asked. Vary your phrasing naturally."
        ).joinToString("\n\n")
    }
}
