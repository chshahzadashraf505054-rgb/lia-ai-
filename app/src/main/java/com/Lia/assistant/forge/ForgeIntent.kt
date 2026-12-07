package com.Lia.assistant.forge

object ForgeIntent {
    private val SUBJECT_WORDS = listOf(
        "website", "web site", "web page", "webpage", "landing page", "portfolio site", "site"
    )
    private val BUILD_VERBS = listOf(
        "build", "create", "make", "design", "generate", "forge", "develop",
        "bana", "banao", "banado", "bana do", "banade", "bana de", "bna", "bnao"
    )
    private val QUESTION_STARTERS = listOf(
        "what ", "what's ", "why ", "how ", "when ", "where ", "who ", "which ",
        "explain ", "define ", "tell me about ", "kya ", "kaise ", "kyun ", "kyon "
    )

    fun extract(rawText: String): String? {
        val text = rawText.trim()
        if (text.length < 6) return null
        val lower = text.lowercase()

        // Ignore informational questions
        if (QUESTION_STARTERS.any { lower.startsWith(it) }) return null
        if (lower.endsWith("?") && !BUILD_VERBS.any { lower.contains(it) }) return null

        val hasSubject = SUBJECT_WORDS.any { subj ->
            Regex("\\b${Regex.escape(subj)}\\b").containsMatchIn(lower)
        }
        if (!hasSubject) return null

        val hasVerb = BUILD_VERBS.any { verb ->
            Regex("\\b${Regex.escape(verb)}\\b").containsMatchIn(lower)
        }
        if (!hasVerb) return null

        return text
    }
}
