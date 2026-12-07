package com.Lia.assistant

import com.Lia.assistant.forge.ForgeHtml
import com.Lia.assistant.forge.ForgeIntent
import com.Lia.assistant.forge.ForgeStage
import com.Lia.assistant.forge.ForgeStageDetector
import com.Lia.assistant.forge.SseParser
import com.Lia.assistant.forge.WebsiteForgeClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebsiteForgeTest {

    @Test
    fun sseParserExtractsTextFinishReasonAndError() {
        val chunkPayload = """
            {
              "candidates": [
                {
                  "content": {"parts": [{"text": "<!DOCTYPE html>"}, {"text": "<html>"}]},
                  "finishReason": "STOP"
                }
              ]
            }
        """.trimIndent()
        assertEquals("<!DOCTYPE html><html>", SseParser.extractText(chunkPayload))
        assertEquals("STOP", SseParser.extractFinishReason(chunkPayload))
        assertNull(SseParser.extractError(chunkPayload))

        val errPayload = """{"error":{"message":"Model overloaded","status":"UNAVAILABLE"}}"""
        assertEquals("Model overloaded", SseParser.extractError(errPayload))
        assertNull(SseParser.extractText("[DONE]"))
    }

    @Test
    fun forgeHtmlStripsFencesRepairsTruncatedAndInjectsSafetyNetIdempotently() {
        val fenced = "```html\n<!DOCTYPE html><html><body><div>Hello</div></body></html>\n```"
        val stripped = ForgeHtml.stripFences(fenced)
        assertTrue(ForgeHtml.looksLikeHtml(stripped))
        assertTrue(ForgeHtml.hasClosingHtml(stripped))
        assertFalse(stripped.contains("```"))

        val broken = "<!DOCTYPE html><html><body><section>Hero</section><script>console.log(1)"
        val repaired = ForgeHtml.repairTruncated(broken)
        assertTrue(repaired.contains("</script>"))
        assertTrue(repaired.contains("</body>"))
        assertTrue(repaired.contains("</html>"))

        val withNet = ForgeHtml.withSafetyNet(stripped)
        assertTrue(withNet.contains("data-lia-safety-net=\"1\""))
        assertEquals(withNet, ForgeHtml.withSafetyNet(withNet))
    }

    @Test
    fun forgeStageDetectorProgressesThroughStagesAndExtractsSections() {
        assertEquals(ForgeStage.CONCEIVING, ForgeStageDetector.detect("<head><title>App</title></head>").stage)

        val bodyStart = "<html><body><header><h1>Roast</h1></header><main></main>"
        assertEquals(ForgeStage.STRUCTURE, ForgeStageDetector.detect(bodyStart).stage)

        val styled = "<html><style>.card{color:#fff}</style><body><header><h1>Roast</h1></header>" +
            "<section id=\"menu-list\"><h2>Menu</h2></section>" +
            "<section id=\"hours-info\"><h2>Hours</h2></section>" +
            "x".repeat(1300)
        val styledDet = ForgeStageDetector.detect(styled)
        assertEquals(ForgeStage.STYLING, styledDet.stage)
        assertTrue(styledDet.sections.contains("Hero Header"))
        assertTrue(styledDet.sections.contains("Menu List"))

        val visuals = "$styled<canvas id=\"bg\"></canvas>"
        assertEquals(ForgeStage.VISUALS, ForgeStageDetector.detect(visuals).stage)

        val motion = "$visuals<script>requestAnimationFrame(loop)</script>"
        assertEquals(ForgeStage.MOTION, ForgeStageDetector.detect(motion).stage)

        val done = "$motion</body></html>"
        val doneDet = ForgeStageDetector.detect(done)
        assertEquals(ForgeStage.POLISH, doneDet.stage)
        assertEquals(1f, doneDet.progress, 0.001f)
    }

    @Test
    fun websiteForgeClientMapsOverloadedAndAuthErrors() {
        val (overloadedMsg, isOverloaded) = WebsiteForgeClient.mapFriendlyError(503, "UNAVAILABLE")
        assertTrue(isOverloaded)
        assertTrue(overloadedMsg.contains("overloaded", ignoreCase = true))

        val (authMsg, isAuthOverloaded) = WebsiteForgeClient.mapFriendlyError(403, "PERMISSION_DENIED")
        assertFalse(isAuthOverloaded)
        assertTrue(authMsg.contains("API key"))
    }

    @Test
    fun forgeIntentDetectsBuildRequestsAndRejectsQuestions() {
        assertNotNull(ForgeIntent.extract("Build a cafe website for me"))
        assertNotNull(ForgeIntent.extract("Ek portfolio site banao dark theme mein"))
        assertNull(ForgeIntent.extract("What is a website?"))
        assertNull(ForgeIntent.extract("How do websites work?"))
        assertNull(ForgeIntent.extract("Open YouTube"))
    }
}
