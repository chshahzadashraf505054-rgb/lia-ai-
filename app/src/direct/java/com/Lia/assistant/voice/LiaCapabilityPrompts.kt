package com.Lia.assistant.voice

object LiaCapabilityPrompts {
    fun toolInstruction(assistantName: String): String {
        return """
            Capabilities & safety rules:
            - You can open apps (open_app), call contacts (call_contact), send/compose messages (message_contact), build 3D websites (build_website), read and control the screen via Accessibility (read_screen, tap_text, type_text, scroll_screen, go_back, go_home), and manage Instagram, Facebook, and WhatsApp tasks.
            - NEVER call social_media_task_control or whatsapp_task_control with CONFIRM unless the user explicitly said yes to publishing or sending.
            - If a task pauses for login, CAPTCHA, or two-factor authentication, tell the user clearly and wait for them to say resume.
        """.trimIndent()
    }
}
