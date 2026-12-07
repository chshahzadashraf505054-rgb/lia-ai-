package com.Lia.assistant

import com.Lia.assistant.action.AppLauncher
import com.Lia.assistant.action.ContactResolver
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.ChatPromptBuilder
import com.Lia.assistant.voice.GeminiTextClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionsAndChatTest {

    @Test
    fun appLauncherFindsExactPrefixAndMultiWordMatchesWithoutTinyFalsePositives() {
        val installed = mapOf(
            "youtube" to "com.google.android.youtube",
            "youtube music" to "com.google.android.apps.youtube.music",
            "whatsapp" to "com.whatsapp",
            "google maps" to "com.google.android.apps.maps",
            "x" to "com.twitter.android",
            "vk" to "com.vkontakte.android"
        )

        assertEquals("com.google.android.youtube", AppLauncher.findApp("YouTube", installed)?.packageName)
        assertEquals("com.google.android.apps.youtube.music", AppLauncher.findApp("you mu", installed)?.packageName)
        assertEquals("com.google.android.apps.maps", AppLauncher.findApp("maps", mapOf("maps" to "com.google.android.apps.maps"))?.packageName)
        assertEquals("com.twitter.android", AppLauncher.findApp("x", installed)?.packageName)
        // Keys < 3 chars ("x", "vk") must not match longer queries via prefix
        assertNull(AppLauncher.findApp("xbox", installed))
        assertNull(AppLauncher.findApp("   ", installed))
    }

    @Test
    fun contactResolverValidatesPhoneNumbersAndRanksCandidates() {
        assertTrue(ContactResolver.looksLikePhoneNumber("+91 98765 43210"))
        assertTrue(ContactResolver.looksLikePhoneNumber("(555) 123-4567"))
        assertFalse(ContactResolver.looksLikePhoneNumber("1234"))
        assertFalse(ContactResolver.looksLikePhoneNumber("Rahul Sharma"))

        val candidates = listOf(
            "Rahul Verma" to "+910002",
            "Aarav Rahul" to "+910003",
            "Rahul" to "+910001"
        )
        assertEquals("Rahul", ContactResolver.rankCandidates("rahul", candidates)?.first)
        assertEquals("Rahul Verma", ContactResolver.rankCandidates("rahul v", candidates)?.first)
        assertNull(ContactResolver.rankCandidates("unknown", emptyList()))
    }

    @Test
    fun geminiTextClientSelectsBestFlashModelAndParsesErrors() {
        val listJson = """
            {
              "models": [
                {"name": "models/gemini-2.5-pro", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash-live-preview", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash-image", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash", "supportedGenerationMethods": ["generateContent"]}
              ]
            }
        """.trimIndent()

        assertEquals("gemini-2.5-flash", GeminiTextClient.pickBestModelFromListJson(listJson))

        val fallbackOnlyJson = """
            {
              "models": [
                {"name": "models/gemini-2.5-pro", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/embedding-001", "supportedGenerationMethods": ["embedContent"]}
              ]
            }
        """.trimIndent()
        assertEquals("gemini-2.5-pro", GeminiTextClient.pickBestModelFromListJson(fallbackOnlyJson))

        val errBody = """{"error":{"code":401,"message":"API key not valid.","status":"INVALID_ARGUMENT"}}"""
        assertEquals("API key not valid.", GeminiTextClient.parseErrorReason(errBody))
        assertEquals("Unknown error", GeminiTextClient.parseErrorReason(""))
    }

    @Test
    fun chatPromptBuilderFormatsVoiceFreeTypedChatInstructions() {
        val prompt = ChatPromptBuilder.build(
            personality = Personality.TEACHER,
            language = LanguagePreference.HINGLISH,
            assistantName = "Lia"
        )
        assertNotNull(prompt)
        assertTrue(prompt.contains("typed chat"))
        assertTrue(prompt.contains("never mention tapping the screen"))
        assertTrue(prompt.contains("Hinglish"))
        assertTrue(prompt.contains(Personality.TEACHER.systemInstruction))
    }
}
