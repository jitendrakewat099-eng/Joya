package com.Lia.assistant

import com.Lia.assistant.action.IncomingCallAnnouncer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingCallAnnouncerTest {

    @Test
    fun blankFirstBroadcastDoesNotSwallowRealCallerNumber() {
        assertTrue(
            IncomingCallAnnouncer.shouldAnnounce(
                nowMs = 1_000L,
                newLabel = "अनजान नंबर",
                prevMs = 0L,
                prevLabel = ""
            )
        )
        assertTrue(
            IncomingCallAnnouncer.shouldAnnounce(
                nowMs = 1_400L,
                newLabel = "मम्मी",
                prevMs = 1_000L,
                prevLabel = "अनजान नंबर"
            )
        )
    }

    @Test
    fun duplicateIdenticalCallerWithinWindowIsSuppressed() {
        assertFalse(
            IncomingCallAnnouncer.shouldAnnounce(
                nowMs = 2_500L,
                newLabel = "मम्मी",
                prevMs = 1_000L,
                prevLabel = "मम्मी"
            )
        )
        assertTrue(
            IncomingCallAnnouncer.shouldAnnounce(
                nowMs = 7_000L,
                newLabel = "मम्मी",
                prevMs = 1_000L,
                prevLabel = "मम्मी"
            )
        )
    }
}
