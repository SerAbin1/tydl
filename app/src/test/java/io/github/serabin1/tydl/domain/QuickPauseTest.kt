package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class QuickPauseTest {
    private val t0 = 1_000_000L

    @Test
    fun `a quick pause lasts exactly one minute`() {
        assertEquals(t0 + 1 * Session.MINUTE_MS, QuickPause.until(t0))
    }

    @Test
    fun `the guard wakes when the quick pause ends`() {
        val paused =
            GuardEngine
                .reduce(
                    GuardState(),
                    GuardEvent.Paused(now = t0, until = QuickPause.until(t0), recordReflection = false),
                ).state

        assertEquals(QuickPause.until(t0), GuardEngine.nextWakeAt(paused, t0))
    }

    @Test
    fun `a quick pause records no reflection`() {
        val paused =
            GuardEngine
                .reduce(
                    GuardState(),
                    GuardEvent.Paused(now = t0, until = QuickPause.until(t0), recordReflection = false),
                ).state

        assertFalse(paused.pauseRecordsReflection)
    }
}
