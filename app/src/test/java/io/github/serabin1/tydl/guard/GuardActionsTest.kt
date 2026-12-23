package io.github.serabin1.tydl.guard

import io.github.serabin1.tydl.data.TydlSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardActionsTest {

    @Test
    fun `a typed reason has no picked task and is a lazy Break session`() {
        val fields = resolveSessionStartFields(taskText = null, taskDisplay = null)

        assertNull(fields.task)
        assertNull(fields.taskDisplay)
        assertEquals(false, fields.lazyExempt)
    }

    @Test
    fun `a picked task is remembered with its display, falling back to the task text`() {
        val withDisplay = resolveSessionStartFields(
            taskText = "[[Tydl]]: check the build",
            taskDisplay = "Tydl: check the build",
        )
        assertEquals("[[Tydl]]: check the build", withDisplay.task)
        assertEquals("Tydl: check the build", withDisplay.taskDisplay)

        val withoutDisplay = resolveSessionStartFields(
            taskText = "Write the design doc",
            taskDisplay = null,
        )
        assertEquals("Write the design doc", withoutDisplay.task)
        assertEquals("Write the design doc", withoutDisplay.taskDisplay)
    }

    @Test
    fun `lockIn and lazyExempt pass through independently`() {
        val exempt = resolveSessionStartFields(
            taskText = null,
            taskDisplay = null,
            lockIn = true,
            lazyExempt = true,
        )
        assertEquals(true, exempt.lockIn)
        assertEquals(true, exempt.lazyExempt)

        val ordinary = resolveSessionStartFields(
            taskText = "Write the design doc",
            taskDisplay = null,
            lockIn = false,
            lazyExempt = false,
        )
        assertEquals(false, ordinary.lockIn)
        assertEquals(false, ordinary.lazyExempt)
    }

    @Test
    fun `the lazy exemption uses the frozen wire key`() {
        assertEquals("lazy_exempt", GuardActions.EXTRA_LAZY_EXEMPT)
    }

    private val defaultSettings = TydlSettings.defaults()

    @Test
    fun `a task session is never gated by lazy time`() {
        val check = checkLazyStart(
            taskText = "Write the design doc",
            requestedMinutes = 15,
            settings = defaultSettings,
            carriedOverMinutes = 0,
            earnedMinutes = 0,
            lazySessionMinutes = 0,
            lazyExempt = false,
        )
        assertTrue(check.allowed)
    }

    @Test
    fun `a lazy session within remaining lazy time is allowed`() {
        val check = checkLazyStart(
            taskText = null,
            requestedMinutes = 5,
            settings = defaultSettings,
            carriedOverMinutes = 0,
            earnedMinutes = 27,
            lazySessionMinutes = 0,
            lazyExempt = false,
        )
        assertTrue(check.allowed)
        // 100 productive * 27% = 27 lazy minutes earned, 0 spent => 27 remaining
        assertEquals(27, check.remainingMinutes)
    }

    @Test
    fun `a lazy session exceeding remaining lazy time is refused`() {
        val check = checkLazyStart(
            taskText = null,
            requestedMinutes = 30,
            settings = defaultSettings,
            carriedOverMinutes = 0,
            earnedMinutes = 27,
            lazySessionMinutes = 0,
            lazyExempt = false,
        )
        assertFalse(check.allowed)
        assertEquals(27, check.remainingMinutes)
    }

    @Test
    fun `a lazy session with no remaining lazy time is refused`() {
        val check = checkLazyStart(
            taskText = null,
            requestedMinutes = 1,
            settings = defaultSettings,
            carriedOverMinutes = 0,
            earnedMinutes = 0,
            lazySessionMinutes = 0,
            lazyExempt = false,
        )
        assertFalse(check.allowed)
        assertEquals(0, check.remainingMinutes)
    }

    @Test
    fun `a lazy-exempt taskless session is never gated`() {
        val check = checkLazyStart(
            taskText = null,
            requestedMinutes = 60,
            settings = defaultSettings,
            carriedOverMinutes = 0,
            earnedMinutes = 0,
            lazySessionMinutes = 0,
            lazyExempt = true,
        )
        assertTrue(check.allowed)
    }

    @Test
    fun `changing the rate setting does not re-rate already earned lazy minutes`() {
        val check = checkLazyStart(
            taskText = null,
            requestedMinutes = 27,
            settings = defaultSettings.copy(lazyTimeRatioPercent = 50),
            carriedOverMinutes = 0,
            earnedMinutes = 27,
            lazySessionMinutes = 0,
            lazyExempt = false,
        )
        assertTrue(check.allowed)
        assertEquals(27, check.remainingMinutes)

        val tooLong = checkLazyStart(
            taskText = null,
            requestedMinutes = 28,
            settings = defaultSettings.copy(lazyTimeRatioPercent = 50),
            carriedOverMinutes = 0,
            earnedMinutes = 27,
            lazySessionMinutes = 0,
            lazyExempt = false,
        )
        assertFalse(tooLong.allowed)
        assertEquals(27, tooLong.remainingMinutes)
    }

    @Test
    fun `lazy time disabled means no gating`() {
        val settings = defaultSettings.copy(lazyTimeEnabled = false)
        val check = checkLazyStart(
            taskText = null,
            requestedMinutes = 60,
            settings = settings,
            carriedOverMinutes = 0,
            earnedMinutes = 0,
            lazySessionMinutes = 0,
            lazyExempt = false,
        )
        assertTrue(check.allowed)
    }

    @Test
    fun `daily stats disabled means no gating`() {
        val settings = defaultSettings.copy(dailyStatsEnabled = false)
        val check = checkLazyStart(
            taskText = null,
            requestedMinutes = 60,
            settings = settings,
            carriedOverMinutes = 0,
            earnedMinutes = 0,
            lazySessionMinutes = 0,
            lazyExempt = false,
        )
        assertTrue(check.allowed)
    }
}
