package io.github.serabin1.tydl.domain

import io.github.serabin1.tydl.domain.obsidian.RolloverResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardDescriptionsTest {

    @Test
    fun `describes every event`() {
        assertEquals("Unlocked", GuardEvent.Unlocked(0).describe())
        assertEquals("DeadlineReached", GuardEvent.DeadlineReached(0).describe())
        assertEquals("Start(minutes=5, task=no, lockIn=false, taskless=true)", GuardEvent.Start("secret", 5, 0).describe())
        assertEquals(
            "Start(minutes=5, task=yes, lockIn=false, taskless=true)",
            GuardEvent.Start("secret", 5, 0, task = PickedTask(raw = "private task", display = "private task")).describe(),
        )
        assertEquals("EndEarly", GuardEvent.EndEarly.describe())
        assertEquals("End", GuardEvent.End.describe())
        assertEquals("Extend(minutes=5)", GuardEvent.Extend(0, reason = "still writing the notes").describe())
        assertEquals("Paused", GuardEvent.Paused(1).describe())
        assertEquals("Paused(quick)", GuardEvent.Paused(1, promptOnPauseEnd = true).describe())
        assertEquals("Resume", GuardEvent.Resume.describe())
        assertEquals("ScreenOff", GuardEvent.ScreenOff(0).describe())
    }

    @Test
    fun `start never leaks the reason or task text`() {
        val text = GuardEvent.Start("secret reason", 5, 0, task = PickedTask(raw = "secret task", display = "secret task")).describe()

        assertFalse(text.contains("secret"))
        assertTrue(text.contains("task=yes"))
        assertTrue(text.contains("taskless=true"))
    }

    @Test
    fun `describes every effect`() {
        assertEquals("None", GuardEffect.None.describe())
        assertEquals("ShowReasonTime", GuardEffect.ShowReasonTime.describe())
        assertEquals("ShowExpiry", GuardEffect.ShowExpiry.describe())
        assertEquals("ShowDone", GuardEffect.ShowDone.describe())
        assertEquals("ShowLockInTimer", GuardEffect.ShowLockInTimer.describe())
    }

    @Test
    fun `describes every rollover result`() {
        assertEquals(
            "carried 2 from 23-11-2026.md",
            RolloverResult.Carried(2, "23-11-2026.md").describe(),
        )
        assertEquals("already carried (2)", RolloverResult.AlreadyCarried(2).describe())
        assertEquals("nothing to carry", RolloverResult.NothingToCarry.describe())
        assertEquals("vault not configured", RolloverResult.NotConfigured.describe())
        assertEquals("failed: nope", RolloverResult.Failed("nope").describe())
    }
}
