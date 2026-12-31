package io.github.serabin1.tydl.integration

import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.FakeContext
import io.github.serabin1.tydl.domain.SleepTracker
import io.github.serabin1.tydl.domain.TydlDay
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class SleepStatsTest {
    private val zone = ZoneId.systemDefault()
    private val rolloverHour = 4
    private val minSleepGapHours = 3

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int = 0,
    ): Long =
        LocalDateTime
            .of(year, month, day, hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    @Test
    fun `a nights screen events record sleep on the wake day in daily stats`() {
        val store = DailyStatsStore(FakeContext()) { rolloverHour }
        var sleepState = SleepTracker.State()
        val events =
            listOf(
                SleepTracker.ScreenEvent(at(2026, 12, 30, 23, 0), SleepTracker.ScreenState.OFF),
                SleepTracker.ScreenEvent(at(2026, 12, 31, 3, 0), SleepTracker.ScreenState.LOCKED_ON),
                SleepTracker.ScreenEvent(at(2026, 12, 31, 3, 1), SleepTracker.ScreenState.OFF),
                SleepTracker.ScreenEvent(at(2026, 12, 31, 7, 0), SleepTracker.ScreenState.UNLOCKED_ON),
            )

        for (event in events) {
            val step =
                SleepTracker.reduce(
                    sleepState,
                    event,
                    TydlDay.key(event.at, rolloverHour).value,
                    minSleepGapHours,
                )
            sleepState = step.state
            step.sleep?.let { sleep ->
                store.recordSleep(sleep.sleepStart, sleep.wakeTime)
                store.flush()
            }
        }

        val stats = store.load(TydlDay.key(at(2026, 12, 31, 7, 0), rolloverHour))
        assertEquals(at(2026, 12, 30, 23, 0), stats.sleepStart)
        assertEquals(at(2026, 12, 31, 7, 0), stats.wakeTime)
        assertEquals(8.0, stats.sleepDurationHours() ?: 0.0, 0.0)
    }
}
