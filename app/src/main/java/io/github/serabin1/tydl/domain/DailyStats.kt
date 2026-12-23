package io.github.serabin1.tydl.domain

/**
 * One day's worth of Tydl usage stats. Updated on events (session start, extension, task done,
 * unlock, sleep computed) — never parsed from Obsidian notes — so it survives deleted weekly notes.
 *
 * [date] is an ISO day key so it can be a SharedPreferences key without being confused with a
 * filename-formatted date.
 */
data class DailyStats(
    val date: DayKey,
    val checkedTasks: Int = 0,
    val allSessions: Int = 0,
    val focusMinutes: Int = 0,
    val extensionsCount: Int = 0,
    val extensionsMinutes: Int = 0,
    val unlocks: Int = 0,
    val taskCheckOffsBySessionHour: Map<Int, Int> = emptyMap(),
    val sleepStart: Long? = null,
    val wakeTime: Long? = null,
    /** Taskless (lazy/Break) session minutes today; productive time is [focusMinutes]. */
    val lazySessionMinutes: Int = 0,
    /** Earned lazy credit today as minute-percent points (`minutes * session rate`). */
    val lazyEarnedPoints: Int = 0,
) {
    val lazyEarnedMinutes: Int
        get() = LazyTime.earnedMinutesFromPoints(lazyEarnedPoints)

    fun withSessionStarted(
        minutes: Int,
        lazyRatePercent: Int? = null,
    ) = copy(
        allSessions = allSessions + 1,
        focusMinutes = focusMinutes + minutes,
        lazyEarnedPoints = lazyEarnedPoints +
            (lazyRatePercent?.let { LazyTime.earnedPoints(minutes, it) } ?: 0),
    )

    fun withLazySessionEnded(minutes: Int) = copy(
        allSessions = allSessions + 1,
        lazySessionMinutes = lazySessionMinutes + minutes,
    )

    fun withExtensionAdded(minutes: Int) = copy(
        extensionsCount = extensionsCount + 1,
        extensionsMinutes = extensionsMinutes + minutes,
    )

    fun withTaskDone() = copy(checkedTasks = checkedTasks + 1)

    fun withTaskDoneAtHour(hour: Int): DailyStats {
        val updated = HashMap<Int, Int>(taskCheckOffsBySessionHour)
        updated[hour] = (updated[hour] ?: 0) + 1
        return copy(taskCheckOffsBySessionHour = updated)
    }

    fun taskDoneCountAtHour(hour: Int): Int = taskCheckOffsBySessionHour[hour] ?: 0

    fun withUnlock() = copy(unlocks = unlocks + 1)

    fun withSleep(sleepStart: Long, wakeTime: Long) = copy(
        sleepStart = sleepStart,
        wakeTime = wakeTime,
    )

    fun withSleepCleared() = copy(
        sleepStart = null,
        wakeTime = null,
    )

    fun sleepDurationMs(): Long? {
        val start = sleepStart ?: return null
        val wake = wakeTime ?: return null
        val d = wake - start
        return if (d >= 0) d else null
    }

    fun sleepDurationHours(): Double? = sleepDurationMs()?.let { it / (60.0 * 60.0 * 1000.0) }

    companion object {
        fun forDate(date: DayKey): DailyStats = DailyStats(date = date)
    }
}
