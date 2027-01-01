package io.github.serabin1.tydl.guard

import io.github.serabin1.tydl.data.TydlSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardActionsTest {
    @Test
    fun `a typed reason has no picked task and is a leisure Break session`() {
        val fields = resolveSessionStartFields(taskText = null, taskDisplay = null)

        assertNull(fields.task)
        assertNull(fields.taskDisplay)
        assertEquals(false, fields.leisureExempt)
    }

    @Test
    fun `a picked task is remembered with its display, falling back to the task text`() {
        val withDisplay =
            resolveSessionStartFields(
                taskText = "[[Tydl]]: check the build",
                taskDisplay = "Tydl: check the build",
            )
        assertEquals("[[Tydl]]: check the build", withDisplay.task)
        assertEquals("Tydl: check the build", withDisplay.taskDisplay)

        val withoutDisplay =
            resolveSessionStartFields(
                taskText = "Write the design doc",
                taskDisplay = null,
            )
        assertEquals("Write the design doc", withoutDisplay.task)
        assertEquals("Write the design doc", withoutDisplay.taskDisplay)
    }

    @Test
    fun `lockIn and leisureExempt pass through independently`() {
        val exempt =
            resolveSessionStartFields(
                taskText = null,
                taskDisplay = null,
                lockIn = true,
                leisureExempt = true,
            )
        assertEquals(true, exempt.lockIn)
        assertEquals(true, exempt.leisureExempt)

        val ordinary =
            resolveSessionStartFields(
                taskText = "Write the design doc",
                taskDisplay = null,
                lockIn = false,
                leisureExempt = false,
            )
        assertEquals(false, ordinary.lockIn)
        assertEquals(false, ordinary.leisureExempt)
    }

    @Test
    fun `the leisure exemption uses the frozen wire key`() {
        assertEquals("leisure_exempt", GuardActions.EXTRA_LEISURE_EXEMPT)
    }

    private val defaultSettings = TydlSettings.defaults()

    @Test
    fun `a task session is never gated by leisure time`() {
        val check =
            checkLeisureStart(
                taskText = "Write the design doc",
                requestedMinutes = 15,
                settings = defaultSettings,
                carriedOverMinutes = 0,
                earnedMinutes = 0,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertTrue(check.allowed)
    }

    @Test
    fun `a leisure session within remaining leisure time is allowed`() {
        val check =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 5,
                settings = defaultSettings,
                carriedOverMinutes = 0,
                earnedMinutes = 27,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertTrue(check.allowed)
        // 100 productive * 27% = 27 leisure minutes earned, 0 spent => 27 remaining
        assertEquals(27, check.remainingMinutes)
    }

    @Test
    fun `a leisure session exceeding remaining leisure time is refused`() {
        val check =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 30,
                settings = defaultSettings,
                carriedOverMinutes = 0,
                earnedMinutes = 27,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertFalse(check.allowed)
        assertEquals(27, check.remainingMinutes)
    }

    @Test
    fun `a leisure session with no remaining leisure time is refused`() {
        val check =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 1,
                settings = defaultSettings,
                carriedOverMinutes = 0,
                earnedMinutes = 0,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertFalse(check.allowed)
        assertEquals(0, check.remainingMinutes)
    }

    @Test
    fun `a leisure-exempt taskless session is never gated`() {
        val check =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 60,
                settings = defaultSettings,
                carriedOverMinutes = 0,
                earnedMinutes = 0,
                leisureSessionMinutes = 0,
                leisureExempt = true,
            )
        assertTrue(check.allowed)
    }

    @Test
    fun `changing the rate setting does not re-rate already earned leisure minutes`() {
        val check =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 27,
                settings = defaultSettings.copy(leisureTimeRatioPercent = 50),
                carriedOverMinutes = 0,
                earnedMinutes = 27,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertTrue(check.allowed)
        assertEquals(27, check.remainingMinutes)

        val tooLong =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 28,
                settings = defaultSettings.copy(leisureTimeRatioPercent = 50),
                carriedOverMinutes = 0,
                earnedMinutes = 27,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertFalse(tooLong.allowed)
        assertEquals(27, tooLong.remainingMinutes)
    }

    @Test
    fun `leisure time disabled means no gating`() {
        val settings = defaultSettings.copy(leisureTimeEnabled = false)
        val check =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 60,
                settings = settings,
                carriedOverMinutes = 0,
                earnedMinutes = 0,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertTrue(check.allowed)
    }

    @Test
    fun `carry over disabled ignores carried credit when gating a leisure session`() {
        val check =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 5,
                settings = defaultSettings.copy(leisureCarryOverEnabled = false),
                carriedOverMinutes = 30,
                earnedMinutes = 0,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertFalse(check.allowed)
        assertEquals(0, check.remainingMinutes)
    }

    @Test
    fun `carry over disabled ignores carried debt when gating a leisure session`() {
        val check =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 27,
                settings = defaultSettings.copy(leisureCarryOverEnabled = false),
                carriedOverMinutes = -30,
                earnedMinutes = 27,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertTrue(check.allowed)
        assertEquals(27, check.remainingMinutes)
    }

    @Test
    fun `carry over enabled allows a leisure session using carried credit`() {
        val check =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 17,
                settings = defaultSettings,
                carriedOverMinutes = 17,
                earnedMinutes = 0,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertTrue(check.allowed)
        assertEquals(17, check.remainingMinutes)
    }

    @Test
    fun `carry over enabled limits a leisure session by carried debt`() {
        val check =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 10,
                settings = defaultSettings,
                carriedOverMinutes = -20,
                earnedMinutes = 27,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertFalse(check.allowed)
        assertEquals(7, check.remainingMinutes)
    }

    @Test
    fun `daily stats disabled means no gating`() {
        val settings = defaultSettings.copy(dailyStatsEnabled = false)
        val check =
            checkLeisureStart(
                taskText = null,
                requestedMinutes = 60,
                settings = settings,
                carriedOverMinutes = 0,
                earnedMinutes = 0,
                leisureSessionMinutes = 0,
                leisureExempt = false,
            )
        assertTrue(check.allowed)
    }
}
