package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReasonTimeDraftTest {

    @Test
    fun `minReasonWords zero lets both task and lazy start with no reason`() {
        val task = ReasonTimeDraft(
            reasonText = "",
            minutesText = "5",
            minReasonWords = 0,
        )
        val lazy = ReasonTimeDraft(
            reasonText = "",
            minutesText = "5",
            minReasonWords = 0,
            lazyRemainingMinutes = 10,
        )

        assertEquals("", task.reason)
        assertEquals("", lazy.reason)
        assertTrue(task.canStart)
        assertTrue(lazy.canStart)
    }

    @Test
    fun `minReasonWords four rejects a short reason for both task and lazy`() {
        val task = ReasonTimeDraft(
            reasonText = "call mom",
            minutesText = "5",
            minReasonWords = 4,
        )
        val lazy = ReasonTimeDraft(
            reasonText = "call mom",
            minutesText = "5",
            minReasonWords = 4,
            lazyRemainingMinutes = 10,
        )

        assertNull(task.reason)
        assertNull(lazy.reason)
        assertFalse(task.canStart)
        assertFalse(lazy.canStart)
    }

    @Test
    fun `a pre-filled task reason stays accepted while minReasonWords is four`() {
        val task = ReasonTimeDraft(
            reasonText = "Email",
            minutesText = "5",
            preFilledReason = true,
            minReasonWords = 4,
        )

        assertEquals("Email", task.reason)
        assertTrue(task.canStart)
    }

    @Test
    fun `lazy minutes over the remaining balance are refused`() {
        val lazy = ReasonTimeDraft(
            reasonText = "",
            minutesText = "30",
            minReasonWords = 0,
            lazyRemainingMinutes = 27,
        )

        assertEquals(30, lazy.minutes)
        assertTrue(lazy.exceedsLazy)
        assertFalse(lazy.canStart)
    }

    @Test
    fun `a lazy session with no remaining time cannot start`() {
        val zero = ReasonTimeDraft(
            reasonText = "",
            minutesText = "5",
            minReasonWords = 0,
            lazyRemainingMinutes = 0,
        )
        val debt = ReasonTimeDraft(
            reasonText = "",
            minutesText = "5",
            minReasonWords = 0,
            lazyRemainingMinutes = -12,
        )

        assertFalse(zero.canStart)
        assertTrue(zero.noLazyLeft)
        assertEquals(0, debt.remainingMinutes)
        assertFalse(debt.canStart)
    }

    @Test
    fun `lazy balance does not cap a task session`() {
        val task = ReasonTimeDraft(
            reasonText = "Email",
            minutesText = "30",
            preFilledReason = true,
        )

        assertEquals(30, task.minutes)
        assertFalse(task.exceedsLazy)
        assertFalse(task.noLazyLeft)
        assertTrue(task.canStart)
    }
}
