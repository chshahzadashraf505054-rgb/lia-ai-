package com.Lia.assistant.action

import android.content.Context
import com.Lia.assistant.agent.core.AccessibilityScreenDriver
import com.Lia.assistant.agent.social.ControlCommand
import com.Lia.assistant.agent.social.SocialMediaAgent
import com.Lia.assistant.agent.whatsapp.WhatsAppAgent
import com.Lia.assistant.license.AccessKeyManager
import org.json.JSONArray
import org.json.JSONObject

object ActionExecutor {
    private val driver = AccessibilityScreenDriver()
    private val socialAgent = SocialMediaAgent(driver) { pkg ->
        val intent = appContextOrNull?.packageManager?.getLaunchIntentForPackage(pkg)
        if (intent != null) {
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            appContextOrNull?.startActivity(intent)
            true
        } else {
            false
        }
    }

    @Volatile
    private var appContextOrNull: Context? = null

    suspend fun execute(ctx: Context, toolName: String, args: JSONObject): JSONObject {
        appContextOrNull = ctx.applicationContext
        val gateError = AccessKeyManager.checkToolAccessError(ctx)
        if (gateError != null) {
            return JSONObject().put("error", gateError)
        }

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
                val (launched, result) = CommIntents.launchMessageComposer(ctx, target, message, channel)
                if (!launched) return result
                val service = NovaAccessibilityService.instance
                if (service != null && NovaAccessibilityService.isEnabled(ctx)) {
                    val status = service.autoTapSend(isWhatsApp = channel.equals("whatsapp", ignoreCase = true))
                    JSONObject().put("status", status).put("channel", channel)
                } else {
                    result
                }
            }
            "read_screen" -> {
                val service = NovaAccessibilityService.instance
                if (service == null || !NovaAccessibilityService.isEnabled(ctx)) {
                    return JSONObject().put("status", "accessibility_not_enabled")
                }
                val lines = service.readScreen(maxElements = 40, maxLabelLength = 40)
                JSONObject()
                    .put("status", "ok")
                    .put("elements", JSONArray(lines))
            }
            "tap_text" -> {
                val service = NovaAccessibilityService.instance
                if (service == null || !NovaAccessibilityService.isEnabled(ctx)) {
                    return JSONObject().put("status", "accessibility_not_enabled")
                }
                val targetText = args.optString("text")
                JSONObject().put("status", service.tapText(targetText))
            }
            "type_text" -> {
                val service = NovaAccessibilityService.instance
                if (service == null || !NovaAccessibilityService.isEnabled(ctx)) {
                    return JSONObject().put("status", "accessibility_not_enabled")
                }
                val text = args.optString("text")
                JSONObject().put("status", service.typeText(text))
            }
            "scroll_screen" -> {
                val service = NovaAccessibilityService.instance
                if (service == null || !NovaAccessibilityService.isEnabled(ctx)) {
                    return JSONObject().put("status", "accessibility_not_enabled")
                }
                val direction = args.optString("direction").ifBlank { "down" }
                JSONObject().put("status", service.scrollScreen(direction))
            }
            "go_back" -> {
                val service = NovaAccessibilityService.instance
                if (service == null || !NovaAccessibilityService.isEnabled(ctx)) {
                    return JSONObject().put("status", "accessibility_not_enabled")
                }
                JSONObject().put("status", service.goBackAction())
            }
            "go_home" -> {
                val service = NovaAccessibilityService.instance
                if (service == null || !NovaAccessibilityService.isEnabled(ctx)) {
                    return JSONObject().put("status", "accessibility_not_enabled")
                }
                JSONObject().put("status", service.goHomeAction())
            }
            "execute_social_media_task" -> {
                if (!NovaAccessibilityService.isEnabled(ctx)) {
                    return JSONObject().put("status", "accessibility_not_enabled")
                }
                socialAgent.startTask(args).toJson()
            }
            "social_media_task_control" -> {
                val cmdRaw = args.optString("command").trim().uppercase()
                val cmd = ControlCommand.entries.firstOrNull { it.name == cmdRaw }
                    ?: return JSONObject().put("error", "Unknown command: $cmdRaw")
                val taskId = args.optString("task_id")
                val confirmedByUser = args.optString("confirmed_by_user").equals("true", ignoreCase = true)
                socialAgent.control(cmd, taskId, userConfirmed = confirmedByUser).toJson()
            }
            "execute_whatsapp_task" -> {
                WhatsAppAgent.execute(ctx, args, driver)
            }
            "whatsapp_task_control" -> {
                WhatsAppAgent.control(
                    command = args.optString("command"),
                    taskId = args.optString("task_id")
                )
            }
            else -> JSONObject().put("error", "Unknown tool: $toolName")
        }
    }
}
