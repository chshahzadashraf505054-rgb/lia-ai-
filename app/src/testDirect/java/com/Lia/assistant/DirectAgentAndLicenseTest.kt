package com.Lia.assistant

import com.Lia.assistant.agent.core.DriverResult
import com.Lia.assistant.agent.core.RectBounds
import com.Lia.assistant.agent.core.ScreenDriver
import com.Lia.assistant.agent.core.ScreenObservation
import com.Lia.assistant.agent.core.UiElement
import com.Lia.assistant.agent.social.ControlCommand
import com.Lia.assistant.agent.social.SocialMediaAgent
import com.Lia.assistant.agent.social.TaskState
import com.Lia.assistant.agent.social.TaskStateMachine
import com.Lia.assistant.agent.social.TaskStatus
import com.Lia.assistant.agent.whatsapp.WhatsAppAgent
import com.Lia.assistant.license.AccessKeyRules
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeScreenDriver(
    private val queue: ArrayDeque<ScreenObservation>,
    private val clickResultProvider: (ScreenObservation, UiElement) -> DriverResult = { _, _ -> DriverResult.OK },
    private val setTextResultProvider: (ScreenObservation, UiElement?, String) -> DriverResult = { _, _, _ -> DriverResult.OK }
) : ScreenDriver {
    val clickedLabels = mutableListOf<String>()

    override suspend fun capture(): ScreenObservation? =
        if (queue.isNotEmpty()) queue.removeFirst() else null

    override suspend fun clickElement(obs: ScreenObservation, element: UiElement): DriverResult {
        clickedLabels += element.primaryLabel
        return clickResultProvider(obs, element)
    }

    override suspend fun gestureTap(x: Int, y: Int): DriverResult = DriverResult.OK

    override suspend fun setText(obs: ScreenObservation, element: UiElement?, text: String): DriverResult =
        setTextResultProvider(obs, element, text)

    override suspend fun scroll(forward: Boolean): DriverResult = DriverResult.OK
    override suspend fun back(): DriverResult = DriverResult.OK
    override suspend fun home(): DriverResult = DriverResult.OK
}

class DirectAgentAndLicenseTest {

    private fun obs(
        id: Long,
        elements: List<UiElement>,
        stamp: Long = id * 100L
    ): ScreenObservation = ScreenObservation(
        observationId = id,
        packageName = "com.instagram.android",
        windowClass = "MainActivity",
        elements = elements,
        screenWidth = 1080,
        screenHeight = 2400,
        windowStamp = stamp
    )

    @Test
    fun taskStateMachineEnforcesAllowedAndTerminalTransitions() {
        val sm = TaskStateMachine()
        assertTrue(sm.canMoveTo(TaskState.OPENING_APP))
        assertFalse(sm.canMoveTo(TaskState.COMPLETED))
        sm.moveTo(TaskState.OPENING_APP)
        sm.moveTo(TaskState.OBSERVING)
        sm.moveTo(TaskState.COMPLETED)
        assertTrue(sm.currentState.isTerminal)
        assertFalse(sm.canMoveTo(TaskState.OBSERVING))
        assertFalse(sm.canMoveTo(TaskState.FAILED))
    }

    @Test
    fun socialAgentPausesOnBlockerAndResumesToConfirmBeforePublish() = runTest {
        val frames = ArrayDeque<ScreenObservation>().apply {
            // 1. Login blocker
            addLast(obs(1L, listOf(UiElement("btn1", text = "Log in"))))
            // 2. After user logs in -> Create button
            addLast(obs(2L, listOf(UiElement("create", text = "Create", isClickable = true, bounds = RectBounds(10, 10, 100, 100)))))
            // 3. After click Create -> Reel / Post format screen
            addLast(obs(3L, listOf(UiElement("post", text = "Post", isClickable = true))))
            // 4. Select format step observes format screen
            addLast(obs(4L, listOf(UiElement("post2", text = "Post", isClickable = true))))
            // 5. After click Post -> Caption screen
            addLast(obs(5L, listOf(UiElement("cap", text = "Write a caption", isEditable = true))))
            // 6. Enter caption step observes caption screen
            addLast(obs(6L, listOf(UiElement("cap2", text = "Write a caption", isEditable = true))))
            // 7. Verified caption text on screen
            addLast(obs(7L, listOf(UiElement("cap3", text = "Sunset coffee", isEditable = true))))
            // 8. Publish step sees Share button -> pauses for WAITING_CONFIRMATION
            addLast(obs(8L, listOf(UiElement("share", text = "Share", isClickable = true))))
            // 9. After user confirms -> capture before publish click
            addLast(obs(9L, listOf(UiElement("share2", text = "Share", isClickable = true))))
            // 10. Post-publish verification sees "Shared"
            addLast(obs(10L, listOf(UiElement("done", text = "Shared"))))
        }
        val driver = FakeScreenDriver(frames)
        val agent = SocialMediaAgent(driver = driver, appOpener = { true })

        val args = JSONObject()
            .put("platform", "INSTAGRAM")
            .put("action", "CREATE_POST")
            .put("caption", "Sunset coffee")
            .put("mode", "PUBLISH")

        val blockerReport = agent.startTask(args)
        assertEquals(TaskStatus.WAITING_USER, blockerReport.status)

        val confirmReport = agent.control(ControlCommand.RESUME, blockerReport.taskId)
        assertEquals(TaskStatus.WAITING_CONFIRMATION, confirmReport.status)
        assertFalse(driver.clickedLabels.contains("Share"))

        // Refused without prior explicit user yes
        val refused = agent.control(ControlCommand.CONFIRM, confirmReport.taskId, userConfirmed = false)
        assertEquals(TaskStatus.WAITING_CONFIRMATION, refused.status)

        val doneReport = agent.control(ControlCommand.CONFIRM, confirmReport.taskId, userConfirmed = true)
        assertEquals(TaskStatus.COMPLETED, doneReport.status)
        assertTrue(driver.clickedLabels.contains("Share"))
    }

    @Test
    fun socialAgentDraftModeSavesDraftWithoutPublishingAndDetectsStaleOrUnverified() = runTest {
        val draftFrames = ArrayDeque<ScreenObservation>().apply {
            addLast(obs(1L, listOf(UiElement("c", text = "Create", isClickable = true))))
            addLast(obs(2L, listOf(UiElement("p", text = "Post", isClickable = true))))
            addLast(obs(3L, listOf(UiElement("p", text = "Post", isClickable = true))))
            addLast(obs(4L, listOf(UiElement("d", text = "Drafts"))))
            addLast(obs(5L, listOf(UiElement("sd", text = "Save draft", isClickable = true))))
            addLast(obs(6L, listOf(UiElement("saved", text = "Draft saved"))))
        }
        val draftAgent = SocialMediaAgent(FakeScreenDriver(draftFrames), appOpener = { true })
        val draftReport = draftAgent.startTask(
            JSONObject()
                .put("platform", "INSTAGRAM")
                .put("action", "CREATE_POST")
                .put("mode", "DRAFT")
        )
        assertEquals(TaskStatus.DRAFT_SAVED, draftReport.status)

        // Stale observation fails cleanly
        val staleFrames = ArrayDeque<ScreenObservation>().apply {
            addLast(obs(1L, listOf(UiElement("c", text = "Create", isClickable = true))))
        }
        val staleAgent = SocialMediaAgent(
            FakeScreenDriver(staleFrames, clickResultProvider = { _, _ -> DriverResult.STALE }),
            appOpener = { true }
        )
        val staleReport = staleAgent.startTask(
            JSONObject().put("platform", "INSTAGRAM").put("action", "CREATE_POST")
        )
        assertEquals(TaskStatus.FAILED, staleReport.status)
        assertTrue(staleReport.message.contains("stale", ignoreCase = true))

        // Unverified publish maps to SUBMITTED_UNVERIFIED instead of false success
        val unverifiedFrames = ArrayDeque<ScreenObservation>().apply {
            addLast(obs(1L, listOf(UiElement("c", text = "Create", isClickable = true))))
            addLast(obs(2L, listOf(UiElement("p", text = "Post", isClickable = true))))
            addLast(obs(3L, listOf(UiElement("p", text = "Post", isClickable = true))))
            addLast(obs(4L, listOf(UiElement("s", text = "Share", isClickable = true))))
            addLast(obs(5L, listOf(UiElement("s", text = "Share", isClickable = true))))
            addLast(obs(6L, listOf(UiElement("s", text = "Share", isClickable = true))))
            addLast(obs(7L, listOf(UiElement("still_here", text = "Posting..."))))
        }
        val unverifiedAgent = SocialMediaAgent(FakeScreenDriver(unverifiedFrames), appOpener = { true })
        val waitConfirm = unverifiedAgent.startTask(
            JSONObject().put("platform", "INSTAGRAM").put("action", "CREATE_POST")
        )
        assertEquals(TaskStatus.WAITING_CONFIRMATION, waitConfirm.status)
        val submitReport = unverifiedAgent.control(ControlCommand.CONFIRM, waitConfirm.taskId, userConfirmed = true)
        assertEquals(TaskStatus.SUBMITTED_UNVERIFIED, submitReport.status)
    }

    @Test
    fun whatsAppAgentDisambiguatesContactsCorrectly() {
        val ambiguous = WhatsAppAgent.disambiguateContact(
            "Rahul",
            listOf("Rahul Sharma" to "+9111", "Rahul Verma" to "+9122")
        )
        assertTrue(ambiguous is WhatsAppAgent.ContactDisambiguation.Ambiguous)

        val unique = WhatsAppAgent.disambiguateContact(
            "Mom",
            listOf("Mom" to "+9199")
        )
        assertTrue(unique is WhatsAppAgent.ContactDisambiguation.Unique)

        val missing = WhatsAppAgent.disambiguateContact("Ghost", emptyList())
        assertTrue(missing is WhatsAppAgent.ContactDisambiguation.NotFound)
    }

    @Test
    fun accessKeyRulesEvaluateAllLicenseStates() {
        assertFalse(AccessKeyRules.evaluate(hasKey = false, plan = "", expiresAtMs = 0L, blocked = false, configured = false, nowMs = 100L).isActive)
        assertFalse(AccessKeyRules.evaluate(hasKey = false, plan = "", expiresAtMs = 0L, blocked = false, configured = true, nowMs = 100L).isActive)
        assertFalse(AccessKeyRules.evaluate(hasKey = true, plan = "Pro", expiresAtMs = 9999L, blocked = true, configured = true, nowMs = 100L).isActive)
        val expired = AccessKeyRules.evaluate(hasKey = true, plan = "Pro", expiresAtMs = 50L, blocked = false, configured = true, nowMs = 100L)
        assertFalse(expired.isActive)
        assertTrue(expired.isExpired)
        val active = AccessKeyRules.evaluate(hasKey = true, plan = "Direct Pro", expiresAtMs = 5000L, blocked = false, configured = true, nowMs = 100L)
        assertTrue(active.isActive)
        assertTrue(active.statusText.contains("Direct Pro"))
    }
}
