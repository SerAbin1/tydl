package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IdleReminderTest {

    @Test
    fun `no idle reminder fires while taskless minutes are under the threshold`() {
        assertNull(IdleReminder.nextMilestone(tasklessMinutes = 59, thresholdMinutes = 60, intervalMinutes = 60, remindersFired = 0))
        assertEquals(0, IdleReminder.milestonesConsumed(tasklessMinutes = 59, thresholdMinutes = 60, intervalMinutes = 60))
    }

    @Test
    fun `first idle reminder fires once taskless minutes reach the threshold`() {
        assertEquals(60, IdleReminder.nextMilestone(tasklessMinutes = 60, thresholdMinutes = 60, intervalMinutes = 60, remindersFired = 0))
        assertEquals(1, IdleReminder.milestonesConsumed(tasklessMinutes = 60, thresholdMinutes = 60, intervalMinutes = 60))
    }

    @Test
    fun `idle reminders repeat every interval of taskless minutes`() {
        // First fired at 60; the next milestone is 60 + 60 = 120 taskless minutes.
        assertEquals(120, IdleReminder.nextMilestone(tasklessMinutes = 120, thresholdMinutes = 60, intervalMinutes = 60, remindersFired = 1))
        assertEquals(2, IdleReminder.milestonesConsumed(tasklessMinutes = 120, thresholdMinutes = 60, intervalMinutes = 60))
        assertEquals(180, IdleReminder.nextMilestone(tasklessMinutes = 180, thresholdMinutes = 60, intervalMinutes = 60, remindersFired = 2))
    }

    @Test
    fun `milestones keep advancing with taskless minutes`() {
        // Taskless minutes only accrue during taskless sessions; a task session resets the count.
        assertEquals(null, IdleReminder.nextMilestone(tasklessMinutes = 30, thresholdMinutes = 60, intervalMinutes = 60, remindersFired = 0))
        assertEquals(60, IdleReminder.nextMilestone(tasklessMinutes = 61, thresholdMinutes = 60, intervalMinutes = 60, remindersFired = 0))
    }
}
