package com.Lia.assistant.forge

import org.json.JSONObject

object SseParser {
    fun extractText(dataPayload: String): String? {
        val trimmed = dataPayload.trim()
        if (trimmed.isEmpty() || trimmed == "[DONE]") return null
        return try {
            val root = JSONObject(trimmed)
            val candidates = root.optJSONArray("candidates") ?: return null
            val first = candidates.optJSONObject(0) ?: return null
            val content = first.optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val text = part.optString("text")
                if (text.isNotEmpty()) sb.append(text)
            }
            if (sb.isEmpty()) null else sb.toString()
        } catch (_: Exception) {
            null
        }
    }

    fun extractError(dataPayload: String): String? {
        val trimmed = dataPayload.trim()
        if (trimmed.isEmpty() || trimmed == "[DONE]") return null
        return try {
            val root = JSONObject(trimmed)
            val err = root.optJSONObject("error") ?: return null
            val msg = err.optString("message").trim()
            val status = err.optString("status").trim()
            when {
                msg.isNotEmpty() -> msg
                status.isNotEmpty() -> status
                else -> "Stream error"
            }
        } catch (_: Exception) {
            null
        }
    }

    fun extractFinishReason(dataPayload: String): String? {
        val trimmed = dataPayload.trim()
        if (trimmed.isEmpty() || trimmed == "[DONE]") return null
        return try {
            val root = JSONObject(trimmed)
            val candidates = root.optJSONArray("candidates") ?: return null
            val first = candidates.optJSONObject(0) ?: return null
            first.optString("finishReason").trim().ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }
}
