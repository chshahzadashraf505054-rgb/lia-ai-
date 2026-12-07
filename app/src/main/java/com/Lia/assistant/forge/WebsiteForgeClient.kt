package com.Lia.assistant.forge

import android.util.Log
import com.Lia.assistant.voice.GeminiTextClient
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class ForgeStreamEvent {
    data class Chunk(val text: String) : ForgeStreamEvent()
    data class Finished(val finishReason: String?) : ForgeStreamEvent()
    data class Failed(val message: String, val isOverloaded: Boolean = false) : ForgeStreamEvent()
}

object WebsiteForgeClient {
    private const val TAG = "WebsiteForgeClient"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"

    private val streamClient = GeminiTextClient.httpClient.newBuilder()
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    fun mapFriendlyError(statusCode: Int?, rawMessage: String?): Pair<String, Boolean> {
        val msg = rawMessage.orEmpty()
        val overloaded = statusCode == 503 ||
            msg.contains("UNAVAILABLE", ignoreCase = true) ||
            msg.contains("overloaded", ignoreCase = true)
        if (overloaded) {
            return "Gemini is temporarily overloaded. Please try again in a moment." to true
        }
        val friendly = when (statusCode) {
            400, 401, 403 -> "API key rejected by Gemini. Check your key in Settings."
            429 -> "Rate limit reached on Gemini. Wait a few seconds and retry."
            else -> if (msg.isNotBlank()) msg else "Couldn't stream from Gemini."
        }
        return friendly to false
    }

    fun streamHtml(apiKey: String, systemAndUserPrompt: String): Flow<ForgeStreamEvent> = callbackFlow {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            trySend(ForgeStreamEvent.Failed("Add your Gemini API key in Settings first."))
            close()
            return@callbackFlow
        }

        val modelId = GeminiTextClient.resolveModel(cleanKey)
        if (modelId == null) {
            trySend(ForgeStreamEvent.Failed("Couldn't reach Gemini to resolve an available model."))
            close()
            return@callbackFlow
        }

        val generationConfig = JSONObject()
            .put("temperature", 0.7)
        if (modelId.contains("2.5")) {
            generationConfig.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        }

        val payload = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", systemAndUserPrompt)))
                )
            )
            .put("generationConfig", generationConfig)

        val request = Request.Builder()
            .url("$BASE_URL/models/$modelId:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", cleanKey)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val call: Call = streamClient.newCall(request)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!call.isCanceled()) {
                    trySend(ForgeStreamEvent.Failed("Network error while building website."))
                }
                close()
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = resp.body?.string().orEmpty()
                        val reason = GeminiTextClient.parseErrorReason(errBody)
                        val (friendly, overloaded) = mapFriendlyError(resp.code, reason)
                        Log.w(TAG, "Forge HTTP ${resp.code}: $reason")
                        trySend(ForgeStreamEvent.Failed(friendly, overloaded))
                        close()
                        return
                    }

                    val source = resp.body?.source()
                    if (source == null) {
                        trySend(ForgeStreamEvent.Failed("Empty response stream from Gemini."))
                        close()
                        return
                    }

                    var lastFinishReason: String? = null
                    try {
                        while (!source.exhausted() && !call.isCanceled()) {
                            val line = source.readUtf8Line() ?: break
                            if (!line.startsWith("data:")) continue
                            val data = line.removePrefix("data:").trim()
                            if (data == "[DONE]") break

                            val err = SseParser.extractError(data)
                            if (err != null) {
                                val (friendly, overloaded) = mapFriendlyError(null, err)
                                trySend(ForgeStreamEvent.Failed(friendly, overloaded))
                                close()
                                return
                            }

                            SseParser.extractFinishReason(data)?.let { fr ->
                                lastFinishReason = fr
                                if (fr != "STOP") {
                                    Log.w(TAG, "Forge stream finishReason=$fr")
                                }
                            }

                            SseParser.extractText(data)?.let { chunk ->
                                trySend(ForgeStreamEvent.Chunk(chunk))
                            }
                        }
                        trySend(ForgeStreamEvent.Finished(lastFinishReason))
                    } catch (e: IOException) {
                        if (!call.isCanceled()) {
                            trySend(ForgeStreamEvent.Failed("Connection dropped during website stream."))
                        }
                    } finally {
                        close()
                    }
                }
            }
        })

        awaitClose {
            call.cancel()
        }
    }
}
