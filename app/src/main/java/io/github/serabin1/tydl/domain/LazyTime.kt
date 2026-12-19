package io.github.serabin1.tydl.domain

/**
 * The "earn your lazy time" policy: taskless (lazy) minutes are earned at a configurable
 * percentage of the day's productive (task-session) minutes. Pure arithmetic over a day's
 * [DailyStats]; no Android, no settings-store types — callers pass the percent in.
 *
 * Earned is computed from the day's *total* productive minutes, so fractions carry within
 * the day (3 min earns 0, but the next 7 reach 2) and a mid-day ratio change applies to
 * the whole day retroactively. Overrun lazy minutes are still recorded as spent, so the
 * excess must be out-earned before new lazy time unlocks that day.
 */
object LazyTime {

    /** Default earn rate: 27 lazy minutes per 100 productive minutes (×0.27). */
    const val DEFAULT_RATIO_PERCENT = 27

    const val MIN_RATIO_PERCENT = 0
    const val MAX_RATIO_PERCENT = 200

    fun earnedMinutes(productiveMinutes: Int, ratioPercent: Int): Int {
        val productive = productiveMinutes.coerceAtLeast(0)
        val percent = ratioPercent.coerceIn(MIN_RATIO_PERCENT, MAX_RATIO_PERCENT)
        return (productive.toLong() * percent / 100L).toInt()
    }

    /**
     * Today's lazy-time balance including carry-over from prior Tydl days.
     * Positive = credit (minutes available to spend), negative = debt (overrun that must be earned back).
     * Zero = exactly at the limit.
     *
     * This is the single canonical number. Callers derive display values from it:
     * - [remainingMinutes] for "X left" UI (floors at 0)
     * - [extensionAvailable] for extension gate (floors at 0 after reserving elapsed session time)
     * - direct display of this value shows debt as negative (e.g. "-48m")
     */
    fun lazyTime(
        carriedOverMinutes: Int,
        productiveMinutes: Int,
        lazySessionMinutes: Int,
        ratioPercent: Int,
    ): Int {
        val spent = lazySessionMinutes.coerceAtLeast(0)
        val earned = earnedMinutes(productiveMinutes, ratioPercent)
        return carriedOverMinutes + earned - spent
    }

    /**
     * Today's lazy minutes available to start a new session (no carry-over).
     * Floors at 0 — callers use this for per-day trend charts where carry-over doesn't apply.
     */
    fun remainingMinutes(productiveMinutes: Int, lazySessionMinutes: Int, ratioPercent: Int): Int =
        (earnedMinutes(productiveMinutes, ratioPercent) - lazySessionMinutes.coerceAtLeast(0))
            .coerceAtLeast(0)

    /** A new lazy session (or extension) of [requestedMinutes] fits iff it is positive and within [remainingMinutes]. */
    fun canAfford(remainingMinutes: Int, requestedMinutes: Int): Boolean =
        requestedMinutes > 0 && requestedMinutes <= remainingMinutes

    /** Parses a Settings percent field, or null when the text is not an in-range integer. */
    fun parseRatioPercent(text: String): Int? =
        text.trim().toIntOrNull()?.takeIf { it in MIN_RATIO_PERCENT..MAX_RATIO_PERCENT }
}