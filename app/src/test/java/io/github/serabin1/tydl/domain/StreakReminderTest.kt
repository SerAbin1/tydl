package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class StreakReminderTest {
    @Test
    fun `below threshold reports remaining tasks and reminder text`() {
        val reminder = StreakReminder.decide(checkedTasks = 2, threshold = 5)

        assertEquals(3, reminder?.remainingTasks)
        assertEquals("Do 3 more to maintain your streak", reminder?.text)
    }

    @Test
    fun `zero tasks asks for the full threshold`() {
        val reminder = StreakReminder.decide(checkedTasks = 0, threshold = 4)

        assertEquals(4, reminder?.remainingTasks)
        assertEquals("Do 4 more to maintain your streak", reminder?.text)
    }

    @Test
    fun `one task remaining keeps singular wording`() {
        val reminder = StreakReminder.decide(checkedTasks = 4, threshold = 5)

        assertEquals(1, reminder?.remainingTasks)
        assertEquals("Do 1 more to maintain your streak", reminder?.text)
    }

    @Test
    fun `meeting threshold sends no reminder`() {
        assertNull(StreakReminder.decide(checkedTasks = 5, threshold = 5))
    }

    @Test
    fun `exceeding threshold sends no reminder`() {
        assertNull(StreakReminder.decide(checkedTasks = 8, threshold = 5))
    }

    @Test
    fun `non-positive threshold sends no reminder`() {
        assertNull(StreakReminder.decide(checkedTasks = 0, threshold = 0))
        assertNull(StreakReminder.decide(checkedTasks = 2, threshold = -1))
    }

    @Test
    fun `next reminder is today when the hour is still ahead`() {
        val now = LocalDateTime.of(2026, 11, 23, 20, 59)

        assertEquals(
            LocalDateTime.of(2026, 11, 23, 21, 0),
            StreakReminder.nextReminderAt(now, reminderHour = 21),
        )
    }

    @Test
    fun `next reminder is tomorrow when the hour is now or already past`() {
        assertEquals(
            LocalDateTime.of(2026, 11, 24, 21, 0),
            StreakReminder.nextReminderAt(LocalDateTime.of(2026, 11, 23, 21, 0), reminderHour = 21),
        )
        assertEquals(
            LocalDateTime.of(2026, 11, 24, 21, 0),
            StreakReminder.nextReminderAt(LocalDateTime.of(2026, 11, 23, 21, 1), reminderHour = 21),
        )
    }
}
