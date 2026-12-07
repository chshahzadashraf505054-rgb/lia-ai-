package com.Lia.assistant.voice

object LiaCapabilityPrompts {
    fun toolInstruction(assistantName: String): String {
        return """
            Capabilities & limits:
            - You can open installed apps (open_app), start phone calls (call_contact), prefill SMS/WhatsApp composers for the user to tap Send (message_contact), and build interactive 3D websites in the Website Forge (build_website).
            - You CANNOT read the device screen, tap, type, scroll, send messages silently without the user tapping Send, or post to Instagram or Facebook on this edition. Never claim you can control the screen or post to social apps.
        """.trimIndent()
    }
}
