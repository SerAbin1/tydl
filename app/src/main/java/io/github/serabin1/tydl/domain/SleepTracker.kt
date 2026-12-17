package io.github.serabin1.tydl.domain

import java.time.Instant
import java.time.ZoneId

/**
 * Pure sleep detection from screen and keyguard events.
 *
 * Sleep is the longest screen-off gap of at least [minSleepGapMs] (default 3 h) whose start time falls
 * in the night window 20:00–08:00. A long screen-off during the day (class, work, travel) is not
 * sleep, so its start must be at night. Short gaps — like a 3 AM phone check — are ignored so
 * they can't corrupt the night's sleep.
 *
 * Only an unlocked screen ends a gap: an alarm can light the screen while the keyguard stays
 * locked ([ScreenState.LOCKED_ON]), and the screen-off that follows must not move the sleep start
 * or split the night. [ScreenState.UNLOCKED_ON] covers both ACTION_SCREEN_ON with an unlocked
 * keyguard and ACTION_USER_PRESENT.
 *
 * No polling: the events come from the existing broadcasts the guard already receives. The period
 * is reported as-is; the caller picks the day it belongs to. Tydl stores it under the wake day so
 * it appears as "last night" on that day's screens.
 */
object SleepTracker {

    /** Default minimum screen-off gap to count as sleep: 3 hours. */
    const val DEFAULT_MIN_SLEEP_GAP_HOURS = 3

    private const val MINUTE_MS = 60_000L

    /** The screen/keyguard state observed at one moment. */
    enum class ScreenState {
        OFF,
        LOCKED_ON,
        UNLOCKED_ON,
    }

    /** One observed screen state change. */
    data class ScreenEvent(val at: Long, val state: ScreenState)

    /** The detected sleep period, if any. */
    data class SleepPeriod(val sleepStart: Long, val wakeTime: Long)

    /**
     * Streaming sleep-tracking state: the variables the guard holds between screen events.
     * [screenOffAt] is when the current candidate gap opened, [wasUnlocked] whether the screen
     * was last fully unlocked (so the next screen-off ends a genuine unlocked session), and
     * [lastSleepWakeDay] the wake day sleep was last recorded for (one sleep per wake day).
     */
    data class State(
        val screenOffAt: Long? = null,
        val wasUnlocked: Boolean = false,
        val lastSleepWakeDay: String? = null,
    )

    /** Outcome of one [reduce]: the next [State] and the sleep this event completed, if any. */
    data class Step(val state: State, val sleep: SleepPeriod? = null)

    /**
     * One screen/keyguard event against [state]. [wakeDay] is the caller's Tydl day for the
     * event (the guard passes `TydlDay.key(at, rolloverHour)`); it only matters when an
     * unlocked screen-on closes a candidate gap, which [computeSleep] then evaluates on the
     * off/wake pair. A wake day already recorded short-circuits before that evaluation, so
     * repeated complete unlocks on the same wake day never recompute.
     */
    fun reduce(state: State, event: ScreenEvent, wakeDay: String, minSleepGapHours: Int = DEFAULT_MIN_SLEEP_GAP_HOURS): Step = when (event.state) {
        ScreenState.OFF -> Step(
            state.copy(
                screenOffAt = if (state.wasUnlocked) event.at else state.screenOffAt,
                wasUnlocked = false,
            ),
        )
        ScreenState.LOCKED_ON -> Step(state.copy(wasUnlocked = false)) // Alarm glow; ignore.
        ScreenState.UNLOCKED_ON -> {
            val off = state.screenOffAt
            val cleared = state.copy(screenOffAt = null, wasUnlocked = true)
            val sleep = if (off != null && wakeDay != state.lastSleepWakeDay) {
                computeSleep(listOf(ScreenEvent(off, ScreenState.OFF), event), minSleepGapHours)
            } else {
                null
            }
            if (sleep != null) {
                Step(cleared.copy(lastSleepWakeDay = wakeDay), sleep)
            } else {
                Step(cleared)
            }
        }
    }

    /**
     * Finds the longest qualifying screen-off gap among [events].
     *
     * Events are sorted by time. The first screen-off opens a candidate gap; locked screen-ons and
     * further screen-offs leave it open; the first unlocked screen-on or USER_PRESENT closes it.
     * Gaps shorter than [minSleepGapHours], or starting outside 20:00–08:00, are discarded.
     */
    fun computeSleep(events: List<ScreenEvent>, minSleepGapHours: Int = DEFAULT_MIN_SLEEP_GAP_HOURS): SleepPeriod? {
        val zone = ZoneId.systemDefault()
        val minSleepGapMs = minSleepGapHours.toLong() * 60 * 60 * 1000
        val gaps = mutableListOf<SleepPeriod>()
        var offAt: Long? = null

        for (event in events.sortedBy { it.at }) {
            when (event.state) {
                ScreenState.OFF -> if (offAt == null) offAt = event.at
                ScreenState.LOCKED_ON -> Unit // Alarm glow; the user has not woken up.
                ScreenState.UNLOCKED_ON -> {
                    offAt?.let { start ->
                        val gapMs = event.at - start
                        val startHour = Instant.ofEpochMilli(start).atZone(zone).hour
                        // Night window: 20:00 (inclusive) .. 08:00 (exclusive).
                        val nightStart = startHour >= 20 || startHour < 8
                        if (gapMs >= minSleepGapMs && nightStart) {
                            gaps += SleepPeriod(start, event.at)
                        }
                    }
                    offAt = null
                }
            }
        }

        return gaps.maxByOrNull { it.wakeTime - it.sleepStart }
    }

    /** Human-readable duration, e.g. `7h 5m`, `8h`, or `45m`. */
    fun formatDuration(durationMs: Long): String {
        val totalMinutes = (durationMs / MINUTE_MS).coerceAtLeast(0L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }
}