package com.Lia.assistant.voice

import org.json.JSONArray

object LiaToolCatalog {
    fun declarations(): JSONArray {
        return JSONArray().apply {
            put(
                functionDecl(
                    name = "open_app",
                    description = "Open an installed app by its app name.",
                    params = mapOf("app_name" to "Name of the app to open"),
                    required = listOf("app_name")
                )
            )
            put(
                functionDecl(
                    name = "call_contact",
                    description = "Place a phone call or open the dialer for a contact name or number.",
                    params = mapOf("contact" to "Contact name or phone number"),
                    required = listOf("contact")
                )
            )
            put(
                functionDecl(
                    name = "message_contact",
                    description = "Compose and optionally send an SMS or WhatsApp message to a contact.",
                    params = mapOf(
                        "contact" to "Contact name or phone number",
                        "message" to "Message text",
                        "channel" to "sms or whatsapp"
                    ),
                    required = listOf("contact", "message")
                )
            )
            put(
                functionDecl(
                    name = "build_website",
                    description = "Open the 3D Website Forge and generate a complete interactive website from a prompt.",
                    params = mapOf("prompt" to "Detailed description of the website to build"),
                    required = listOf("prompt")
                )
            )
            put(
                functionDecl(
                    name = "read_screen",
                    description = "Read visible UI elements on the current screen via Accessibility.",
                    params = emptyMap()
                )
            )
            put(
                functionDecl(
                    name = "tap_text",
                    description = "Tap an element matching the visible text or content description.",
                    params = mapOf("text" to "Visible label or button text to tap"),
                    required = listOf("text")
                )
            )
            put(
                functionDecl(
                    name = "type_text",
                    description = "Type text into the currently focused input field.",
                    params = mapOf("text" to "Text to type"),
                    required = listOf("text")
                )
            )
            put(
                functionDecl(
                    name = "scroll_screen",
                    description = "Scroll the current screen up or down.",
                    params = mapOf("direction" to "down or up"),
                    required = listOf("direction")
                )
            )
            put(
                functionDecl(
                    name = "go_back",
                    description = "Press the Android Back navigation button.",
                    params = emptyMap()
                )
            )
            put(
                functionDecl(
                    name = "go_home",
                    description = "Navigate to the Android Home screen.",
                    params = emptyMap()
                )
            )
            put(
                functionDecl(
                    name = "execute_social_media_task",
                    description = "Start an Instagram or Facebook post/reel/story task. Always pauses for user confirmation before publishing.",
                    params = mapOf(
                        "platform" to "INSTAGRAM or FACEBOOK",
                        "action" to "CREATE_POST, CREATE_REEL, CREATE_STORY, or TEXT_POST",
                        "media_uri" to "Optional content:// URI shared to Lia",
                        "caption" to "Caption or post text",
                        "mode" to "PUBLISH or DRAFT",
                        "target_account" to "Optional account handle"
                    ),
                    required = listOf("platform", "action", "mode")
                )
            )
            put(
                functionDecl(
                    name = "social_media_task_control",
                    description = "Control an active social media task. Only call confirm after the user explicitly said yes.",
                    params = mapOf(
                        "command" to "CONFIRM, REJECT, RESUME, CANCEL, or STATUS",
                        "task_id" to "Active task id",
                        "confirmed_by_user" to "true only after the user explicitly said yes"
                    ),
                    required = listOf("command", "task_id")
                )
            )
            put(
                functionDecl(
                    name = "execute_whatsapp_task",
                    description = "Run a WhatsApp action: READ_UNREAD, SEND_MESSAGE, READ_CHAT, SEARCH_CHAT, MUTE_CHAT, UNMUTE_CHAT, or MARK_READ.",
                    params = mapOf(
                        "action" to "READ_UNREAD, SEND_MESSAGE, READ_CHAT, SEARCH_CHAT, MUTE_CHAT, UNMUTE_CHAT, or MARK_READ",
                        "contact" to "Contact name or phone number",
                        "message" to "Message text for SEND_MESSAGE"
                    ),
                    required = listOf("action")
                )
            )
            put(
                functionDecl(
                    name = "whatsapp_task_control",
                    description = "Control an active WhatsApp task. Only call confirm after the user explicitly said yes.",
                    params = mapOf(
                        "command" to "CONFIRM, REJECT, CANCEL, or STATUS",
                        "task_id" to "Active task id"
                    ),
                    required = listOf("command", "task_id")
                )
            )
        }
    }
}
