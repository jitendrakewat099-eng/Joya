package com.Lia.assistant

import com.Lia.assistant.agent.core.ActionResult
import com.Lia.assistant.agent.core.CapturedScreen
import com.Lia.assistant.agent.core.DriverResult
import com.Lia.assistant.agent.core.FailureReason
import com.Lia.assistant.agent.core.ScreenDriver
import com.Lia.assistant.agent.core.ScreenObservation
import com.Lia.assistant.agent.core.ScreenObserver
import com.Lia.assistant.agent.core.TargetSpec
import com.Lia.assistant.agent.core.UiActionExecutor
import com.Lia.assistant.agent.core.UiElement
import com.Lia.assistant.agent.social.AgentState
import com.Lia.assistant.agent.social.BlockerDetector
import com.Lia.assistant.agent.social.SocialAgentController
import com.Lia.assistant.agent.social.SocialTaskRequest
import com.Lia.assistant.agent.social.TaskStateMachine
import com.Lia.assistant.BuildConfig
import com.Lia.assistant.license.AccessKeyRules
import com.Lia.assistant.license.LicenseInfo
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeScreenDriver(private var screen: CapturedScreen) : ScreenDriver {
    var tappedLabels = mutableListOf<String>()
    fun updateScreen(next: CapturedScreen) { screen = next }
    override fun capture(): CapturedScreen = screen
    override fun clickElement(obs: ScreenObservation, element: UiElement): DriverResult {
        tappedLabels += element.label
        return DriverResult.OK
    }
    override fun gestureTap(x: Float, y: Float): DriverResult = DriverResult.OK
    override fun setText(obs: ScreenObservation, text: String): DriverResult = DriverResult.OK
    override fun scroll(direction: String): DriverResult = DriverResult.OK
    override fun back(): DriverResult = DriverResult.OK
    override fun home(): DriverResult = DriverResult.OK
}

class DirectAgentAndLicenseTest {

    @Test
    fun stateMachine_enforcesLegalAndTerminalTransitions() {
        val sm = TaskStateMachine()
        sm.moveTo(AgentState.OPENING_APP)
        sm.moveTo(AgentState.OBSERVING)
        sm.moveTo(AgentState.WAITING_FOR_CONFIRMATION)
        sm.moveTo(AgentState.EXECUTING_ACTION)
        sm.moveTo(AgentState.VERIFYING)
        sm.moveTo(AgentState.COMPLETED)

        val threwFromTerminal = runCatching { sm.moveTo(AgentState.OBSERVING) }.isFailure
        assertTrue(threwFromTerminal)

        val illegal = TaskStateMachine()
        assertTrue(runCatching { illegal.moveTo(AgentState.COMPLETED) }.isFailure)
        illegal.moveTo(AgentState.CANCELLED)
        assertEquals(AgentState.CANCELLED, illegal.current)
    }

    @Test
    fun staleObservation_isRejectedAndBlockersDetected() {
        val fake = FakeScreenDriver(
            CapturedScreen(
                packageName = "com.instagram.android",
                windowClass = "Main",
                elements = listOf(
                    UiElement("1", "Log in", isClickable = true),
                    UiElement("2", "Password", isEditable = true)
                ),
                widthPx = 1080,
                heightPx = 2400,
                windowStamp = 1L
            )
        )
        val observer = ScreenObserver(fake)
        val obs1 = observer.observe()!!
        assertNotNull(BlockerDetector.detect(obs1))

        // Take a second observation making obs1 stale
        observer.observe()
        val executor = UiActionExecutor(fake, observer)
        val res = executor.tapTarget(obs1, TargetSpec(listOf("Log in")))
        assertTrue(res is ActionResult.Failed && res.reason == FailureReason.STALE_OBSERVATION)
    }

    @Test
    fun socialRequest_rejectsNonContentUriAndConfirmRequiresYes() {
        val bad = SocialTaskRequest.parse(
            JSONObject()
                .put("platform", "INSTAGRAM")
                .put("action", "CREATE_POST")
                .put("mode", "DRAFT")
                .put("media_uri", "file:///sdcard/secret.jpg")
        )
        assertTrue(bad.isFailure)

        val confirmRefused = kotlinx.coroutines.runBlocking {
            SocialAgentController.controlTask(
                context = null,
                args = JSONObject().put("command", "CONFIRM").put("user_confirmed", false)
            )
        }
        // Either no active task or refused confirmation — never auto-publishes
        assertFalse(confirmRefused.optString("status") == "COMPLETED")
    }

    @Test
    fun accessKeyRules_evaluatesActiveExpiredAndBlocked() {
        val now = 1_000_000L
        assertTrue(AccessKeyRules.evaluate("Pro", now + 50_000L, blocked = false, nowMs = now).active)
        assertFalse(AccessKeyRules.evaluate("Pro", now - 1L, blocked = false, nowMs = now).active)
        val blocked = AccessKeyRules.evaluate("Pro", now + 50_000L, blocked = true, nowMs = now)
        assertFalse(blocked.active)
        assertTrue(blocked.blocked)
    }

    @Test
    fun licenseBypass_allowsDebugAndEnforcesReleaseGate() {
        val unconfigured = LicenseInfo(active = false, statusText = "Licensing not configured")
        // Debug bypass allows voice even without license config
        val bypassed = AccessKeyRules.gateDecision(
            bypassEnabled = true,
            endpointConfigured = false,
            info = unconfigured
        )
        assertTrue(bypassed.allowed)
        assertTrue(BuildConfig.LICENSE_BYPASS)

        // Release mode (bypassEnabled = false) still blocks when unconfigured or inactive
        val releaseUnconfigured = AccessKeyRules.gateDecision(
            bypassEnabled = false,
            endpointConfigured = false,
            info = unconfigured
        )
        assertFalse(releaseUnconfigured.allowed)
        assertEquals("Licensing not configured in this direct build.", releaseUnconfigured.message)

        val releaseActive = AccessKeyRules.gateDecision(
            bypassEnabled = false,
            endpointConfigured = true,
            info = LicenseInfo(active = true, blocked = false)
        )
        assertTrue(releaseActive.allowed)
    }
}
