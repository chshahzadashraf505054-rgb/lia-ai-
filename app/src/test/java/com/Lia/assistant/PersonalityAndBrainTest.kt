package com.Lia.assistant

import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.ConversationMemory
import com.Lia.assistant.voice.DetectedLanguage
import com.Lia.assistant.voice.LanguageDetector
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalityAndBrainTest {

    @Test
    fun personalityAndLanguageStoredFallbacksDefaultSafely() {
        assertEquals(Personality.NORMAL, Personality.fromStored(null))
        assertEquals(Personality.NORMAL, Personality.fromStored(""))
        assertEquals(Personality.NORMAL, Personality.fromStored("UNKNOWN_PERSONA"))
        assertEquals(Personality.FUNNY, Personality.fromStored("funny"))
        assertEquals(10, Personality.entries.size)

        assertEquals(LanguagePreference.AUTO, LanguagePreference.fromStored(null))
        assertEquals(LanguagePreference.AUTO, LanguagePreference.fromStored("invalid_lang"))
        assertEquals(LanguagePreference.HINGLISH, LanguagePreference.fromStored("Hinglish"))
    }

    @Test
    fun languageDetectorDetectsDevanagariHinglishEnglishAndBlank() {
        assertEquals(DetectedLanguage.UNKNOWN, LanguageDetector.detect(""))
        assertEquals(DetectedLanguage.UNKNOWN, LanguageDetector.detect("   "))
        assertEquals(DetectedLanguage.HINDI, LanguageDetector.detect("नमस्ते लिया, कैसे हो?"))
        assertEquals(DetectedLanguage.HINGLISH, LanguageDetector.detect("yaar ek cafe website banao"))
        assertEquals(DetectedLanguage.HINGLISH, LanguageDetector.detect("kya haal hai aaj ka"))
        assertEquals(DetectedLanguage.ENGLISH, LanguageDetector.detect("Please schedule a calendar meeting tomorrow morning"))
    }

    @Test
    fun conversationMemoryMergesSameSpeakerBoundsTurnsAndCapsRecap() {
        val mem = ConversationMemory(maxTurns = 4, maxRecapChars = 60)
        assertNull(mem.recap())

        mem.addUserTurn("Hello")
        mem.addUserTurn("Lia")
        assertEquals(1, mem.snapshot().size)
        assertEquals("Hello Lia", mem.snapshot().first().text)

        mem.addAssistantTurn("Hi there!")
        mem.addUserTurn("One")
        mem.addAssistantTurn("Two")
        mem.addUserTurn("Three")
        mem.addAssistantTurn("Four")

        assertEquals(4, mem.snapshot().size)
        val recap = mem.recap()
        assertNotNull(recap)
        assertTrue(recap!!.length <= 60)
        assertTrue(recap.contains("Four"))

        mem.clear()
        assertNull(mem.recap())
    }

    @Test
    fun promptBuilderBuildsEveryPersonalityAndLanguageCombination() {
        for (personality in Personality.entries) {
            for (lang in LanguagePreference.entries) {
                val prompt = PersonalityPromptBuilder.build(
                    personality = personality,
                    language = lang,
                    detectedLanguage = DetectedLanguage.HINGLISH,
                    recap = null,
                    assistantName = ""
                )
                assertTrue(prompt.contains(AssistantBrand.NAME))
                assertTrue(prompt.contains(personality.systemInstruction))
                assertFalse(prompt.contains("Continuing conversation", ignoreCase = true))
            }
        }
    }

    @Test
    fun promptBuilderIncludesRecapAndCustomAssistantName() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.DEVELOPER,
            language = LanguagePreference.AUTO,
            detectedLanguage = DetectedLanguage.ENGLISH,
            recap = "User: Start my workout\nYou: Ready when you are.",
            assistantName = "Aria"
        )
        assertTrue(prompt.contains("You are Aria"))
        assertTrue(prompt.contains("continuing conversation"))
        assertTrue(prompt.contains("Start my workout"))
        assertTrue(prompt.contains("Currently detected user language: english."))
    }
}
