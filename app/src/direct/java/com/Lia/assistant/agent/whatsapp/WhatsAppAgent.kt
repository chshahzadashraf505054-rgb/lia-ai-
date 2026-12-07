package com.Lia.assistant.agent.whatsapp

import android.content.Context
import com.Lia.assistant.action.CommIntents
import com.Lia.assistant.action.ContactResolver
import com.Lia.assistant.action.NovaAccessibilityService
import com.Lia.assistant.agent.core.ScreenDriver
import com.Lia.assistant.agent.core.TargetResolver
import com.Lia.assistant.agent.core.TargetSpec
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

enum class WhatsAppAction {
    READ_UNREAD,
    SEND_MESSAGE,
    READ_CHAT,
    SEARCH_CHAT,
    MUTE_CHAT,
    UNMUTE_CHAT,
    MARK_READ
}

object WhatsAppAgent {
    private val pendingTasks = ConcurrentHashMap<String, JSONObject>()

    fun disambiguateContact(
        query: String,
        matches: List<Pair<String, String>>
    ): ContactDisambiguation {
        val distinctNames = matches.map { it.first.trim() to it.second.trim() }
            .distinctBy { it.first.lowercase() }
        if (distinctNames.isEmpty()) return ContactDisambiguation.NotFound
        val exact = distinctNames.filter { it.first.equals(query.trim(), ignoreCase = true) }
        if (exact.size == 1) return ContactDisambiguation.Unique(exact.first().first, exact.first().second)
        if (distinctNames.size > 1) return ContactDisambiguation.Ambiguous(distinctNames.map { it.first })
        return ContactDisambiguation.Unique(distinctNames.first().first, distinctNames.first().second)
    }

    sealed class ContactDisambiguation {
        data class Unique(val name: String, val number: String) : ContactDisambiguation()
        data class Ambiguous(val candidates: List<String>) : ContactDisambiguation()
        object NotFound : ContactDisambiguation()
    }

    suspend fun execute(ctx: Context, args: JSONObject, driver: ScreenDriver): JSONObject {
        val actionRaw = args.optString("action").trim().uppercase()
        val action = WhatsAppAction.entries.firstOrNull { it.name == actionRaw }
            ?: return JSONObject().put("error", "Unknown WhatsApp action: $actionRaw")

        return when (action) {
            WhatsAppAction.READ_UNREAD -> {
                // Always reads via notification listener, never opens WhatsApp
                val unread = UnreadWhatsAppStore.getAll()
                val arr = JSONArray()
                unread.forEach {
                    arr.put(
                        JSONObject()
                            .put("sender", it.sender)
                            .put("message", it.message)
                            .put("timestamp", it.timestampMs)
                    )
                }
                JSONObject()
                    .put("status", "ok")
                    .put("count", unread.size)
                    .put("messages", arr)
            }
            WhatsAppAction.MARK_READ -> {
                val contact = args.optString("contact").ifBlank { null }
                UnreadWhatsAppStore.markRead(contact)
                JSONObject().put("status", "marked_read")
            }
            WhatsAppAction.SEND_MESSAGE -> {
                val contact = args.optString("contact").trim()
                val message = args.optString("message").trim()
                if (contact.isEmpty() || message.isEmpty()) {
                    return JSONObject().put("error", "contact and message are required")
                }
                val candidates = ContactResolver.lookupAll(ctx, contact)
                when (val disambig = disambiguateContact(contact, candidates)) {
                    is ContactDisambiguation.Ambiguous -> {
                        return JSONObject()
                            .put("error", "contact_ambiguous")
                            .put("candidates", JSONArray(disambig.candidates))
                    }
                    ContactDisambiguation.NotFound -> {
                        return JSONObject().put("error", "contact_not_found")
                    }
                    is ContactDisambiguation.Unique -> {
                        val (launched, res) = CommIntents.launchMessageComposer(
                            ctx,
                            disambig.number,
                            message,
                            "whatsapp"
                        )
                        if (!launched) return res
                        val service = NovaAccessibilityService.instance
                        if (service == null || !NovaAccessibilityService.isEnabled(ctx)) {
                            return res.put("note", "accessibility_not_enabled")
                        }
                        val status = service.autoTapSend(isWhatsApp = true)
                        return JSONObject().put("status", status).put("contact", disambig.name)
                    }
                }
            }
            WhatsAppAction.READ_CHAT, WhatsAppAction.SEARCH_CHAT,
            WhatsAppAction.MUTE_CHAT, WhatsAppAction.UNMUTE_CHAT -> {
                val contact = args.optString("contact").trim()
                if (contact.isEmpty()) {
                    return JSONObject().put("error", "contact is required")
                }
                val service = NovaAccessibilityService.instance
                if (service == null || !NovaAccessibilityService.isEnabled(ctx)) {
                    return JSONObject().put("error", "accessibility_not_enabled")
                }
                val obs = driver.capture()
                    ?: return JSONObject().put("error", "screen_unavailable")
                if (action == WhatsAppAction.READ_CHAT) {
                    val lines = service.readScreen(40, 80)
                    return JSONObject().put("status", "ok").put("lines", JSONArray(lines))
                }
                val targetLabel = when (action) {
                    WhatsAppAction.MUTE_CHAT -> "Mute"
                    WhatsAppAction.UNMUTE_CHAT -> "Unmute"
                    else -> contact
                }
                val node = TargetResolver.resolve(obs, TargetSpec(listOf(targetLabel)))
                if (node == null) {
                    return JSONObject().put("error", "element_not_found")
                }
                driver.clickElement(obs, node)
                JSONObject().put("status", "ok").put("action", action.name)
            }
        }
    }

    fun control(command: String, taskId: String): JSONObject {
        return when (command.uppercase()) {
            "CANCEL", "REJECT" -> {
                pendingTasks.remove(taskId)
                JSONObject().put("status", "cancelled").put("task_id", taskId)
            }
            "STATUS" -> pendingTasks[taskId] ?: JSONObject().put("status", "idle")
            else -> JSONObject().put("status", "ok").put("command", command)
        }
    }
}
