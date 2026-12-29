package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReasonTimeDraftTest {
    @Test
    fun `minReasonWords zero lets both task and leisure start with no reason`() {
        val task =
            ReasonTimeDraft(
                reasonText = "",
                minutesText = "5",
                minReasonWords = 0,
            )
        val leisure =
            ReasonTimeDraft(
                reasonText = "",
                minutesText = "5",
                minReasonWords = 0,
                leisureRemainingMinutes = 10,
            )

        assertEquals("", task.reason)
        assertEquals("", leisure.reason)
        assertTrue(task.canStart)
        assertTrue(leisure.canStart)
    }

    @Test
    fun `minReasonWords four rejects a short reason for both task and leisure`() {
        val task =
            ReasonTimeDraft(
                reasonText = "call mom",
                minutesText = "5",
                minReasonWords = 4,
            )
        val leisure =
            ReasonTimeDraft(
                reasonText = "call mom",
                minutesText = "5",
                minReasonWords = 4,
                leisureRemainingMinutes = 10,
            )

        assertNull(task.reason)
        assertNull(leisure.reason)
        assertFalse(task.canStart)
        assertFalse(leisure.canStart)
    }

    @Test
    fun `a pre-filled task reason stays accepted while minReasonWords is four`() {
        val task =
            ReasonTimeDraft(
                reasonText = "Email",
                minutesText = "5",
                preFilledReason = true,
                minReasonWords = 4,
            )

        assertEquals("Email", task.reason)
        assertTrue(task.canStart)
    }

    @Test
    fun `leisure minutes over the remaining balance are refused`() {
        val leisure =
            ReasonTimeDraft(
                reasonText = "",
                minutesText = "30",
                minReasonWords = 0,
                leisureRemainingMinutes = 27,
            )

        assertEquals(30, leisure.minutes)
        assertTrue(leisure.exceedsLeisure)
        assertFalse(leisure.canStart)
    }

    @Test
    fun `a leisure session with no remaining time cannot start`() {
        val zero =
            ReasonTimeDraft(
                reasonText = "",
                minutesText = "5",
                minReasonWords = 0,
                leisureRemainingMinutes = 0,
            )
        val debt =
            ReasonTimeDraft(
                reasonText = "",
                minutesText = "5",
                minReasonWords = 0,
                leisureRemainingMinutes = -12,
            )

        assertFalse(zero.canStart)
        assertTrue(zero.noLeisureLeft)
        assertEquals(0, debt.remainingMinutes)
        assertFalse(debt.canStart)
    }

    @Test
    fun `leisure balance does not cap a task session`() {
        val task =
            ReasonTimeDraft(
                reasonText = "Email",
                minutesText = "30",
                preFilledReason = true,
            )

        assertEquals(30, task.minutes)
        assertFalse(task.exceedsLeisure)
        assertFalse(task.noLeisureLeft)
        assertTrue(task.canStart)
    }
}
