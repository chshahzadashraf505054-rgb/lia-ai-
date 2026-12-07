package com.Lia.assistant.action

import android.content.Context
import org.json.JSONObject

object ActionExecutor {
    suspend fun execute(ctx: Context, toolName: String, args: JSONObject): JSONObject {
        return when (toolName) {
            "open_app" -> {
                val appName = args.optString("app_name").ifBlank { args.optString("app") }
                AppLauncher.openApp(ctx, appName)
            }
            "call_contact" -> {
                val target = args.optString("contact").ifBlank { args.optString("name_or_number") }
                CommIntents.callContact(ctx, target)
            }
            "message_contact" -> {
                val target = args.optString("contact").ifBlank { args.optString("name_or_number") }
                val message = args.optString("message")
                val channel = args.optString("channel").ifBlank { "sms" }
                val (_, result) = CommIntents.launchMessageComposer(ctx, target, message, channel)
                result
            }
            else -> JSONObject().put("error", "Unknown tool: $toolName")
        }
    }
}
