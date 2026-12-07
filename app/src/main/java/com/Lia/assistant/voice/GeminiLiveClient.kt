package com.Lia.assistant.voice

import android.util.Base64
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ToolCallDeduplicator(private val maxSize: Int = 256) {
    private val seen = LinkedHashSet<String>()

    @Synchronized
    fun shouldProcess(callId: String): Boolean {
        if (callId.isBlank()) return true
        if (seen.contains(callId)) return false
        seen.add(callId)
        while (seen.size > maxSize) {
            val iterator = seen.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            } else {
                break
            }
        }
        return true
    }

    @Synchronized
    fun clear() {
        seen.clear()
    }
}

class GeminiLiveClient(
    private val apiKey: String,
    private val listener: Listener
) {
    companion object {
        private const val TAG = "GeminiLiveClient"
        const val MODEL = "models/gemini-3.1-flash-live-preview"
        private const val WS_BASE =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    }

    interface Listener {
        fun onSetupComplete()
        fun onAudioChunk(bytes: ByteArray)
        fun onInputTranscript(text: String)
        fun onOutputTranscript(text: String)
        fun onToolCall(id: String, name: String, args: JSONObject)
        fun onTurnComplete()
        fun onInterrupted()
        fun onError(message: String)
        fun onClosed()
    }

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val deduplicator = ToolCallDeduplicator()
    @Volatile
    private var webSocket: WebSocket? = null
    @Volatile
    private var closedByClient = false

    fun connect(systemInstruction: String, voiceName: String = "Aoede") {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            listener.onError("Missing Gemini API key")
            return
        }
        closedByClient = false
        deduplicator.clear()

        val request = Request.Builder()
            .url("$WS_BASE?key=$cleanKey")
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val setupPayload = buildSetupJson(systemInstruction, voiceName)
                webSocket.send(setupPayload.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerPayload(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handleServerPayload(bytes.utf8())
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (closedByClient) return
                val code = response?.code
                val msg = if (code != null) {
                    "Live connection failed (HTTP $code)"
                } else {
                    "Live connection error: ${t.javaClass.simpleName}"
                }
                Log.w(TAG, msg)
                listener.onError(msg)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!closedByClient) {
                    listener.onClosed()
                }
            }
        })
    }

    private fun buildSetupJson(systemInstruction: String, voiceName: String): JSONObject {
        val resolvedVoice = voiceName.ifBlank { "Aoede" }
        val setup = JSONObject()
            .put("model", MODEL)
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", resolvedVoice)
                            )
                        )
                    )
            )
            .put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())

        val declarations = LiaToolCatalog.declarations()
        if (declarations.length() > 0) {
            setup.put(
                "tools",
                JSONArray().put(
                    JSONObject().put("functionDeclarations", declarations)
                )
            )
        }
        return JSONObject().put("setup", setup)
    }

    internal fun handleServerPayload(raw: String) {
        try {
            val root = JSONObject(raw)

            if (root.has("setupComplete")) {
                listener.onSetupComplete()
            }

            if (root.has("sessionResumptionUpdate") || root.has("goAway")) {
                // Ignored silently per Live API session lifecycle
            }

            val toolCall = root.optJSONObject("toolCall")
            if (toolCall != null) {
                val calls = toolCall.optJSONArray("functionCalls")
                if (calls != null) {
                    for (i in 0 until calls.length()) {
                        val call = calls.optJSONObject(i) ?: continue
                        val id = call.optString("id")
                        val name = call.optString("name")
                        if (name.isBlank()) continue
                        if (!deduplicator.shouldProcess(id)) continue
                        val args = call.optJSONObject("args") ?: JSONObject()
                        listener.onToolCall(id, name, args)
                    }
                }
            }

            val serverContent = root.optJSONObject("serverContent") ?: return

            if (serverContent.optBoolean("interrupted", false)) {
                listener.onInterrupted()
            }

            val modelTurn = serverContent.optJSONObject("modelTurn")
            if (modelTurn != null) {
                val parts = modelTurn.optJSONArray("parts")
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val part = parts.optJSONObject(i) ?: continue
                        val inlineData = part.optJSONObject("inlineData") ?: continue
                        val mimeType = inlineData.optString("mimeType")
                        if (mimeType.startsWith("audio/pcm", ignoreCase = true) ||
                            mimeType.startsWith("audio/", ignoreCase = true)
                        ) {
                            val b64 = inlineData.optString("data")
                            if (b64.isNotEmpty()) {
                                val decoded = Base64.decode(b64, Base64.DEFAULT)
                                if (decoded.isNotEmpty()) {
                                    listener.onAudioChunk(decoded)
                                }
                            }
                        }
                    }
                }
            }

            val inputTranscript = serverContent.optJSONObject("inputTranscription")?.optString("text")
            if (!inputTranscript.isNullOrBlank()) {
                listener.onInputTranscript(inputTranscript)
            }

            val outputTranscript = serverContent.optJSONObject("outputTranscription")?.optString("text")
            if (!outputTranscript.isNullOrBlank()) {
                listener.onOutputTranscript(outputTranscript)
            }

            if (serverContent.optBoolean("turnComplete", false)) {
                listener.onTurnComplete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Malformed Live frame ignored: ${e.javaClass.simpleName}")
        }
    }

    fun sendAudio(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty()) return
        val ws = webSocket ?: return
        val encoded = Base64.encodeToString(pcmBytes, Base64.NO_WRAP)
        val payload = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "audio",
                JSONObject()
                    .put("mimeType", "audio/pcm;rate=16000")
                    .put("data", encoded)
            )
        )
        ws.send(payload.toString())
    }

    fun sendToolResponse(id: String, name: String, resultJson: JSONObject) {
        val ws = webSocket ?: return
        val responseObj = JSONObject()
            .put("id", id)
            .put("name", name)
            .put("response", resultJson)

        val payload = JSONObject().put(
            "toolResponse",
            JSONObject().put(
                "functionResponses",
                JSONArray().put(responseObj)
            )
        )
        ws.send(payload.toString())
    }

    fun disconnect() {
        closedByClient = true
        val ws = webSocket
        webSocket = null
        try {
            ws?.close(1000, "Normal closure")
        } catch (_: Exception) {
        }
    }
}
