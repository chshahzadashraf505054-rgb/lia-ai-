package com.Lia.assistant.voice

import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality

enum class DetectedLanguage {
    HINDI,
    HINGLISH,
    ENGLISH,
    UNKNOWN
}

object LanguageDetector {
    private val HINGLISH_MARKERS = setOf(
        "hai", "hain", "ho", "hun", "hoon", "kya", "kyun", "kyon", "kyunki",
        "kaise", "kaisa", "kaisi", "nahi", "nhi", "haan", "ha", "mujhe", "mujhko",
        "tumhe", "tumko", "tum", "tu", "aap", "aapko", "tera", "teri", "tere",
        "mera", "meri", "mere", "hamara", "hum", "yaar", "bhai", "dost", "accha",
        "acha", "achha", "theek", "thik", "matlab", "karna", "karo", "karke",
        "kar", "raha", "rahi", "rahe", "chahiye", "batao", "bata", "suno",
        "dekho", "abhi", "phir", "fir", "lekin", "bahut", "bohot", "thoda",
        "kuch", "sab", "wala", "wali", "wale", "aur", "bhi", "toh", "par",
        "mein", "ko", "ka", "ki", "ke", "ek", "yeh", "ye", "woh", "wo",
        "bana", "banao", "banado", "kholo", "bhejo", "samjho", "lagta", "pata",
        "kaam", "bol", "bolo", "haal", "chalo", "chal", "ruko", "sun", "dekh"
    )

    private val WORD_SPLIT_REGEX = Regex("[^a-zA-Z']+")

    fun detect(text: String): DetectedLanguage {
        if (text.isBlank()) return DetectedLanguage.UNKNOWN
        if (text.any { it in '\u0900'..'\u097F' }) {
            return DetectedLanguage.HINDI
        }

        val words = text.lowercase()
            .split(WORD_SPLIT_REGEX)
            .filter { it.isNotBlank() }

        if (words.isEmpty()) return DetectedLanguage.UNKNOWN

        val hits = words.count { it in HINGLISH_MARKERS }
        val isHinglish = if (words.size <= 4) {
            hits >= 1
        } else {
            hits >= 2 || (hits.toDouble() / words.size.toDouble()) >= 0.15
        }
        return if (isHinglish) DetectedLanguage.HINGLISH else DetectedLanguage.ENGLISH
    }
}

class ConversationMemory(private val maxTurns: Int = 12, private val maxRecapChars: Int = 1600) {
    enum class Role { USER, ASSISTANT }

    data class Turn(val role: Role, val text: String)

    private val lock = Any()
    private val turns = ArrayDeque<Turn>()

    fun addUserTurn(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        synchronized(lock) {
            appendMergedOrNew(Role.USER, clean)
        }
    }

    fun addAssistantTurn(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        synchronized(lock) {
            appendMergedOrNew(Role.ASSISTANT, clean)
        }
    }

    private fun appendMergedOrNew(role: Role, clean: String) {
        val last = turns.lastOrNull()
        if (last != null && last.role == role) {
            turns.removeLast()
            turns.addLast(Turn(role, "${last.text} $clean".trim()))
        } else {
            turns.addLast(Turn(role, clean))
            while (turns.size > maxTurns) {
                turns.removeFirst()
            }
        }
    }

    fun snapshot(): List<Turn> = synchronized(lock) { turns.toList() }

    fun clear() {
        synchronized(lock) { turns.clear() }
    }

    fun recap(): String? = synchronized(lock) {
        if (turns.isEmpty()) return null
        val full = turns.joinToString("\n") { turn ->
            val prefix = if (turn.role == Role.USER) "User" else "You"
            "$prefix: ${turn.text}"
        }
        if (full.length <= maxRecapChars) full else full.takeLast(maxRecapChars)
    }
}

object PersonalityPromptBuilder {
    fun build(
        personality: Personality,
        language: LanguagePreference,
        detectedLanguage: DetectedLanguage,
        recap: String?,
        assistantName: String
    ): String {
        val safeName = assistantName.trim().ifEmpty { "Lia" }
        val parts = mutableListOf<String>()

        parts += "You are $safeName, a persistent personal voice assistant living on the user's phone. Keep replies short and conversational, like spoken conversation."

        val toolInstruction = LiaCapabilityPrompts.toolInstruction(safeName).trim()
        if (toolInstruction.isNotEmpty()) {
            parts += toolInstruction
        }

        parts += personality.systemInstruction

        val languagePolicy = when (language) {
            LanguagePreference.AUTO -> buildString {
                append("Language policy: Match the user's language turn by turn (Hindi, Hinglish, or English). Never translate or repeat back what the user said unless asked.")
                if (detectedLanguage != DetectedLanguage.UNKNOWN) {
                    append(" Currently detected user language: ${detectedLanguage.name.lowercase()}.")
                }
            }
            LanguagePreference.HINDI -> "Language policy: Always reply in natural spoken Hindi (Devanagari script for transcripts)."
            LanguagePreference.HINGLISH -> "Language policy: Always reply in natural conversational Hinglish (Romanized Hindi mixed naturally with English)."
            LanguagePreference.ENGLISH -> "Language policy: Always reply in natural, clear English."
        }
        parts += languagePolicy

        parts += "Safety & style: Never claim to be human or have a physical body. Never generate sexually explicit content. Immediately stop or change any topic or tone if the user asks. Vary your phrasing naturally."

        if (!recap.isNullOrBlank()) {
            parts += "This is a continuing conversation — do not greet again. Recap:\n$recap"
        }

        return parts.joinToString("\n\n")
    }
}
