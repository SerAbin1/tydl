package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SleepTrackerTest {
    private val hour = 60 * 60 * 1000L
    private val minute = 60 * 1000L
    private val bedtime = at(23, 0)

    private fun off(at: Long) = SleepTracker.ScreenEvent(at, SleepTracker.ScreenState.OFF)

    private fun lockedOn(at: Long) = SleepTracker.ScreenEvent(at, SleepTracker.ScreenState.LOCKED_ON)

    private fun unlockedOn(at: Long) = SleepTracker.ScreenEvent(at, SleepTracker.ScreenState.UNLOCKED_ON)

    /** Threads events through the active `SleepTracker.reduce`, as GuardService does. */
    private fun simulate(vararg events: SleepTracker.ScreenEvent): SleepTracker.SleepPeriod? {
        var state = SleepTracker.State()
        var sleep: SleepTracker.SleepPeriod? = null
        for (event in events) {
            // 4 = default rollover hour; GuardService passes settings.rolloverHour.
            val step = SleepTracker.reduce(state, event, TydlDay.key(event.at, 4).value)
            state = step.state
            step.sleep?.let { sleep = it }
        }
        return sleep
    }

    private fun at(
        hourOfDay: Int,
        minuteOfHour: Int = 0,
    ): Long =
        ZonedDateTime
            .of(2026, 1, 1, hourOfDay, minuteOfHour, 0, 0, ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    @Test
    fun `no events means no sleep`() {
        assertNull(SleepTracker.computeSleep(emptyList()))
    }

    @Test
    fun `screen on alone means no sleep`() {
        assertNull(SleepTracker.computeSleep(listOf(unlockedOn(bedtime))))
    }

    @Test
    fun `screen off alone means no sleep`() {
        assertNull(SleepTracker.computeSleep(listOf(off(bedtime))))
    }

    @Test
    fun `short screen-off gap is not sleep`() {
        assertNull(
            SleepTracker.computeSleep(
                listOf(
                    off(bedtime),
                    unlockedOn(bedtime + 2 * hour), // 2 h < 3 h
                ),
            ),
        )
    }

    // Literal 3h (not MIN_SLEEP_GAP_MS): the spec is three hours, so the
    // oracle must not move if the constant ever changes.
    private val threeHoursMs = 3L * 60 * 60 * 1000

    @Test
    fun `three-hour screen-off gap is sleep`() {
        val sleep =
            SleepTracker.computeSleep(
                listOf(
                    off(bedtime),
                    unlockedOn(bedtime + threeHoursMs),
                ),
            )

        assertEquals(
            SleepTracker.SleepPeriod(bedtime, bedtime + threeHoursMs),
            sleep,
        )
    }

    @Test
    fun `a gap one millisecond short of three hours is not sleep`() {
        assertNull(
            SleepTracker.computeSleep(
                listOf(
                    off(bedtime),
                    unlockedOn(bedtime + threeHoursMs - 1),
                ),
            ),
        )
    }

    @Test
    fun `a gap starting at exactly 2000 is inside the night window`() {
        val start = at(20, 0)
        val sleep =
            SleepTracker.computeSleep(
                listOf(
                    off(start),
                    unlockedOn(start + threeHoursMs + hour), // 00:00 next day
                ),
            )

        assertEquals(SleepTracker.SleepPeriod(start, start + threeHoursMs + hour), sleep)
    }

    @Test
    fun `a gap starting at 1959 is outside the night window`() {
        assertNull(
            SleepTracker.computeSleep(
                listOf(
                    off(at(19, 59)),
                    unlockedOn(at(19, 59) + 4 * hour),
                ),
            ),
        )
    }

    @Test
    fun `a gap starting at 0759 is inside the night window`() {
        val start = at(7, 59)
        val sleep =
            SleepTracker.computeSleep(
                listOf(
                    off(start),
                    unlockedOn(start + 3 * hour),
                ),
            )

        assertEquals(SleepTracker.SleepPeriod(start, start + 3 * hour), sleep)
    }

    @Test
    fun `a gap starting at exactly 0800 is outside the night window`() {
        assertNull(
            SleepTracker.computeSleep(
                listOf(
                    off(at(8, 0)),
                    unlockedOn(at(8, 0) + 4 * hour),
                ),
            ),
        )
    }

    @Test
    fun `when two gaps tie for longest the first one wins`() {
        val sleep =
            SleepTracker.computeSleep(
                listOf(
                    off(bedtime),
                    unlockedOn(bedtime + 4 * hour),
                    off(bedtime + 5 * hour),
                    unlockedOn(bedtime + 9 * hour),
                ),
            )

        assertEquals(SleepTracker.SleepPeriod(bedtime, bedtime + 4 * hour), sleep)
    }

    @Test
    fun `reducer - a second sleep on the same wake day is not reported again`() {
        // Thread manually (simulate() only returns the last sleep): the
        // lastSleepWakeDay dedupe must suppress the second night's report
        // when the caller passes the same wake day again.
        val wakeDay = "2026-01-02"
        var state = SleepTracker.State()

        fun step(event: SleepTracker.ScreenEvent): SleepTracker.Step = SleepTracker.reduce(state, event, wakeDay).also { state = it.state }

        step(unlockedOn(bedtime - hour))
        step(off(bedtime))
        val first = step(unlockedOn(bedtime + 8 * hour))
        assertEquals(SleepTracker.SleepPeriod(bedtime, bedtime + 8 * hour), first.sleep)
        assertEquals(wakeDay, state.lastSleepWakeDay)

        step(off(bedtime + 24 * hour))
        val second = step(unlockedOn(bedtime + 32 * hour))
        assertNull(second.sleep)
    }

    @Test
    fun `longest qualifying gap is chosen as sleep`() {
        val sleep =
            SleepTracker.computeSleep(
                listOf(
                    off(bedtime),
                    unlockedOn(bedtime + 4 * hour), // 4 h
                    off(bedtime + 5 * hour), // still within the night window
                    unlockedOn(bedtime + 12 * hour), // 7 h — longest
                ),
            )

        assertEquals(bedtime + 5 * hour, sleep!!.sleepStart)
        assertEquals(bedtime + 12 * hour, sleep.wakeTime)
    }

    @Test
    fun `events out of order are sorted`() {
        val sleep =
            SleepTracker.computeSleep(
                listOf(
                    unlockedOn(bedtime + 4 * hour),
                    off(bedtime),
                ),
            )

        assertEquals(SleepTracker.SleepPeriod(bedtime, bedtime + 4 * hour), sleep)
    }

    @Test
    fun `duplicate screen-offs do not move the sleep start`() {
        val sleep =
            SleepTracker.computeSleep(
                listOf(
                    off(bedtime),
                    off(bedtime + hour),
                    unlockedOn(bedtime + 4 * hour),
                ),
            )

        assertEquals(bedtime, sleep!!.sleepStart)
        assertEquals(bedtime + 4 * hour, sleep.wakeTime)
    }

    @Test
    fun `consecutive wake events after an off pair with the first wake`() {
        val sleep =
            SleepTracker.computeSleep(
                listOf(
                    off(bedtime),
                    unlockedOn(bedtime + 4 * hour),
                    unlockedOn(bedtime + 5 * hour),
                ),
            )

        assertEquals(SleepTracker.SleepPeriod(bedtime, bedtime + 4 * hour), sleep)
    }

    @Test
    fun `daytime screen-off gap is not sleep`() {
        assertNull(
            SleepTracker.computeSleep(
                listOf(
                    off(at(9, 30)),
                    unlockedOn(at(16, 30)),
                ),
            ),
        )
    }

    @Test
    fun `locked screen-on from an alarm does not end sleep`() {
        val sleep =
            SleepTracker.computeSleep(
                listOf(
                    off(bedtime),
                    lockedOn(bedtime + hour), // alarm lights the screen while the keyguard stays locked
                    unlockedOn(bedtime + 8 * hour),
                ),
            )

        assertEquals(SleepTracker.SleepPeriod(bedtime, bedtime + 8 * hour), sleep)
    }

    @Test
    fun `screen-off after a locked alarm on keeps the original sleep start`() {
        val sleep =
            SleepTracker.computeSleep(
                listOf(
                    off(bedtime),
                    lockedOn(bedtime + 4 * hour), // 03:00 alarm
                    off(bedtime + 4 * hour + minute), // alarm dismissed / screen timed out
                    unlockedOn(bedtime + 8 * hour), // 07:00 wake
                ),
            )

        assertEquals(SleepTracker.SleepPeriod(bedtime, bedtime + 8 * hour), sleep)
    }

    @Test
    fun `USER_PRESENT ends sleep even without a screen-on event`() {
        val sleep =
            SleepTracker.computeSleep(
                listOf(
                    off(bedtime),
                    lockedOn(bedtime + 4 * hour),
                    off(bedtime + 4 * hour + minute),
                    unlockedOn(bedtime + 7 * hour), // ACTION_USER_PRESENT arrives on the already-lit screen
                ),
            )

        assertEquals(SleepTracker.SleepPeriod(bedtime, bedtime + 7 * hour), sleep)
    }

    @Test
    fun `locked screen-ons alone never form sleep`() {
        assertNull(
            SleepTracker.computeSleep(
                listOf(
                    lockedOn(bedtime),
                    off(bedtime + 4 * hour),
                    lockedOn(bedtime + 8 * hour),
                ),
            ),
        )
    }

    @Test
    fun `reducer - three-hour gap after an unlocked session is sleep`() {
        val sleep =
            simulate(
                unlockedOn(bedtime - hour),
                off(bedtime),
                unlockedOn(bedtime + threeHoursMs),
            )

        assertEquals(
            SleepTracker.SleepPeriod(bedtime, bedtime + threeHoursMs),
            sleep,
        )
    }

    @Test
    fun `reducer - locked screen-on from an alarm does not end sleep`() {
        val sleep =
            simulate(
                unlockedOn(bedtime - hour),
                off(bedtime),
                lockedOn(bedtime + hour), // alarm lights the screen while the keyguard stays locked
                unlockedOn(bedtime + 8 * hour),
            )

        assertEquals(SleepTracker.SleepPeriod(bedtime, bedtime + 8 * hour), sleep)
    }

    @Test
    fun `reducer - duplicate screen-offs do not move the sleep start`() {
        val sleep =
            simulate(
                unlockedOn(bedtime - hour),
                off(bedtime),
                off(bedtime + hour),
                unlockedOn(bedtime + 4 * hour),
            )

        assertEquals(bedtime, sleep!!.sleepStart)
        assertEquals(bedtime + 4 * hour, sleep.wakeTime)
    }

    @Test
    fun `reducer - screen-off after a locked alarm on keeps the original sleep start`() {
        val sleep =
            simulate(
                unlockedOn(bedtime - hour),
                off(bedtime),
                lockedOn(bedtime + 4 * hour), // 03:00 alarm
                off(bedtime + 4 * hour + minute), // alarm dismissed / screen timed out
                unlockedOn(bedtime + 8 * hour), // 07:00 wake
            )

        assertEquals(SleepTracker.SleepPeriod(bedtime, bedtime + 8 * hour), sleep)
    }

    @Test
    fun `reducer - first observed screen-off opens the sleep gap`() {
        // A recreated service can miss the unlock that preceded bedtime; the
        // first screen-off it sees must still open the overnight gap.
        val sleep =
            simulate(
                off(bedtime),
                lockedOn(bedtime + 8 * hour),
                off(bedtime + 8 * hour + minute),
                unlockedOn(bedtime + 9 * hour),
            )

        assertEquals(SleepTracker.SleepPeriod(bedtime, bedtime + 9 * hour), sleep)
    }

    @Test
    fun `reducer - 10 Dec 2026 locked glances do not move the sleep start`() {
        // Exact screen-event sequence from logs.md for the night of 9-10 Dec 2026:
        // unlocked 00:24:35, off 01:51:24, locked glances at 09:00:03 and 09:15:01
        // (each followed by a screen-off), then the real wake unlock at 09:17:13.
        fun atDec10(
            hourOfDay: Int,
            minuteOfHour: Int,
            secondOfMinute: Int,
        ): Long =
            ZonedDateTime
                .of(2026, 12, 10, hourOfDay, minuteOfHour, secondOfMinute, 0, ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()

        val sleep =
            simulate(
                unlockedOn(atDec10(0, 24, 35)),
                off(atDec10(1, 51, 24)),
                lockedOn(atDec10(9, 0, 3)),
                off(atDec10(9, 2, 51)),
                lockedOn(atDec10(9, 15, 1)),
                off(atDec10(9, 15, 49)),
                unlockedOn(atDec10(9, 17, 13)),
            )

        assertEquals(
            SleepTracker.SleepPeriod(atDec10(1, 51, 24), atDec10(9, 17, 13)),
            sleep,
        )
    }
}
