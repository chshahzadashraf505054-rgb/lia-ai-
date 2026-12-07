package com.Lia.assistant.voice

import org.json.JSONArray

object LiaToolCatalog {
    fun declarations(): JSONArray {
        return JSONArray().apply {
            put(
                functionDecl(
                    name = "open_app",
                    description = "Open an installed app by its app name.",
                    params = mapOf("app_name" to "Name of the app to open, e.g. YouTube or Spotify"),
                    required = listOf("app_name")
                )
            )
            put(
                functionDecl(
                    name = "call_contact",
                    description = "Place a phone call or open the dialer for a contact name or phone number.",
                    params = mapOf("contact" to "Contact name or phone number to call"),
                    required = listOf("contact")
                )
            )
            put(
                functionDecl(
                    name = "message_contact",
                    description = "Open the SMS or WhatsApp message composer prefilled for a contact so the user can review and tap Send.",
                    params = mapOf(
                        "contact" to "Contact name or phone number",
                        "message" to "Message text to prefill",
                        "channel" to "Messaging channel: sms or whatsapp"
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
        }
    }
}
