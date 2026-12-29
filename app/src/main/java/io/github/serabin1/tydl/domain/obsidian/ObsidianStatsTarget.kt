package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.domain.DayKey

/**
 * The slice of the daily-stats store that Obsidian reconciliation needs. The Android-backed
 * store in `data` implements this so reconciliation stays in the pure domain.
 */
interface ObsidianStatsTarget {
    fun replaceObsidianStats(
        date: DayKey,
        checkedTasks: Int,
        allSessions: Int,
        focusMinutes: Int,
        extensionsCount: Int,
        extensionsMinutes: Int,
        leisureSessionMinutes: Int,
        taskCheckOffsBySessionHour: Map<Int, Int>,
        leisureEarnedPoints: Int = 0,
    )

    fun dates(): List<DayKey>

    fun clearDates(dates: List<DayKey>)
}
