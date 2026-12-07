package com.Lia.assistant

import com.Lia.assistant.ui.navigation.FlavorRoutes
import com.Lia.assistant.voice.LiaCapabilityPrompts
import com.Lia.assistant.voice.LiaToolCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayFlavorTest {

    @Test
    fun playFlavorExposesOnlySafeToolsAndExcludesAccessibility() {
        assertFalse(FlavorRoutes.hasDirectAccessibilityFeature)

        val decls = LiaToolCatalog.declarations()
        val names = buildList {
            for (i in 0 until decls.length()) {
                add(decls.getJSONObject(i).getString("name"))
            }
        }
        assertEquals(
            setOf("open_app", "call_contact", "message_contact", "build_website"),
            names.toSet()
        )
        assertFalse(names.contains("screen_control"))
        assertFalse(names.contains("whatsapp"))
        assertFalse(names.contains("social_media_task"))

        val instruction = LiaCapabilityPrompts.toolInstruction("Lia")
        assertTrue(instruction.contains("CANNOT read the device screen"))
        assertTrue(instruction.contains("tap Send"))
    }
}
