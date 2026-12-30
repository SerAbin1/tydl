package io.github.serabin1.tydl.domain

/**
 * Consecutive-day task streak: a day qualifies when it has at least [threshold] checked tasks.
 * [days] is ordered oldest-first and ends with today (see [StatsHistory.window]).
 *
 * Today updates the streak live: meeting the threshold extends the run through yesterday, while
 * being below it keeps the run through yesterday alive until rollover. A saved [Baseline] carries
 * a run through a date across a threshold change: lowering the threshold resets it to zero today,
 * while raising it preserves the streak earned under the old threshold.
 */
object Streak {
    data class Baseline(
        val through: DayKey,
        val count: Int,
    )

    fun compute(
        days: List<DailyStats>,
        threshold: Int,
        baseline: Baseline? = null,
    ): Int {
        if (days.isEmpty()) return 0
        val effectiveThreshold = threshold.coerceAtLeast(1)
        val today = days.last()
        if (baseline != null && baseline.through >= today.date) {
            return baseline.count.coerceAtMost(days.size)
        }
        val runThroughYesterday =
            if (days.size >= 2) {
                runEndingAt(days, days.size - 2, effectiveThreshold, baseline)
            } else {
                val yesterday = DayKey.of(today.date.toLocalDate().minusDays(1))
                if (baseline != null && baseline.through == yesterday) baseline.count else 0
            }
        val todayQualifies = today.checkedTasks >= effectiveThreshold
        val streak = if (todayQualifies) runThroughYesterday + 1 else runThroughYesterday
        return streak.coerceAtMost(days.size)
    }

    /**
     * Baseline to persist after changing the threshold. Lowering resets the streak from tomorrow;
     * raising preserves the run through yesterday so only today and later days use the new number.
     */
    fun baselineAfterThresholdChange(
        days: List<DailyStats>,
        oldThreshold: Int,
        newThreshold: Int,
        oldBaseline: Baseline? = null,
    ): Baseline? {
        if (newThreshold == oldThreshold) return oldBaseline
        val today = days.lastOrNull()?.date ?: return oldBaseline
        if (newThreshold > oldThreshold) {
            val yesterday = DayKey.of(today.toLocalDate().minusDays(1))
            val count = runEndingAt(days, days.size - 2, oldThreshold.coerceAtLeast(1), oldBaseline)
            return Baseline(through = yesterday, count = count)
        }
        return Baseline(through = today, count = 0)
    }

    /** Consecutive qualifying days ending at [endIndex], honouring a preserved [baseline]. */
    private fun runEndingAt(
        days: List<DailyStats>,
        endIndex: Int,
        threshold: Int,
        baseline: Baseline?,
    ): Int {
        if (endIndex < 0) return 0
        var count = 0
        for (i in endIndex downTo 0) {
            val day = days[i]
            if (baseline != null && day.date <= baseline.through) {
                return count + baseline.count
            }
            if (day.checkedTasks < threshold) return count
            count++
        }
        return count
    }
}
