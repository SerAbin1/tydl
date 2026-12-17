package io.github.serabin1.tydl.domain

/**
 * The "earn your lazy time" policy: taskless (lazy) minutes are earned at a configurable
 * percentage of the day's productive (task-session) minutes. Pure arithmetic over a day's
 * [DailyStats]; no Android, no settings-store types — callers pass the percent in.
 *
 * Earned is computed from the day's *total* productive minutes, so fractions carry within
 * the day (3 min earns 0, but the next 7 reach 2) and a mid-day ratio change applies to
 * the whole day retroactively. Remaining never goes negative when displayed: overrun lazy
 * minutes are still recorded as spent, so the excess must be out-earned before new lazy
 * time unlocks that day.
 */
object LazyTime {

    /** Default earn rate: 27 lazy minutes per 100 productive minutes (×0.27). */
    const val DEFAULT_RATIO_PERCENT = 27

    const val MIN_RATIO_PERCENT = 0
    const val MAX_RATIO_PERCENT = 200

    /**
     * One day's lazy-time position. [remainingMinutes] floors at 0 for gating/display counts;
     * [signedRemainingMinutes] is the same balance unfloored, so overrun debt shows negative
     * instead of an unexplained 0.
     */
    data class Balance(
        val earnedMinutes: Int,
        val spentMinutes: Int,
        val remainingMinutes: Int,
    ) {
        val signedRemainingMinutes: Int get() = earnedMinutes - spentMinutes
    }

    fun earnedMinutes(productiveMinutes: Int, ratioPercent: Int): Int {
        val productive = productiveMinutes.coerceAtLeast(0)
        val percent = ratioPercent.coerceIn(MIN_RATIO_PERCENT, MAX_RATIO_PERCENT)
        return (productive.toLong() * percent / 100L).toInt()
    }

    fun remainingMinutes(productiveMinutes: Int, lazyMinutes: Int, ratioPercent: Int): Int =
        (earnedMinutes(productiveMinutes, ratioPercent) - lazyMinutes.coerceAtLeast(0))
            .coerceAtLeast(0)

    /**
     * Earned minus spent, unfloored: negative while the day is in lazy debt (spent beyond
     * earned, e.g. an overrun break). Display only — gating uses [remainingMinutes].
     */
    fun signedRemainingMinutes(productiveMinutes: Int, lazyMinutes: Int, ratioPercent: Int): Int =
        earnedMinutes(productiveMinutes, ratioPercent) - lazyMinutes.coerceAtLeast(0)

    /**
     * Lazy-time position for a day including [carriedOverMinutes] — the signed balance carried
     * from earlier Tydl days. [carriedOverMinutes] may be negative (carried debt) or positive
     * (carried credit). This is the building block for lazy time that does not reset at a new
     * Tydl day.
     */
    fun signedRemainingMinutesWithCarryOver(
        carriedOverMinutes: Int,
        productiveMinutes: Int,
        lazyMinutes: Int,
        ratioPercent: Int,
    ): Int =
        carriedOverMinutes + earnedMinutes(productiveMinutes, ratioPercent) - lazyMinutes.coerceAtLeast(0)

    /**
     * Same as [signedRemainingMinutesWithCarryOver] but floored at 0 for gating/display.
     */
    fun remainingMinutesWithCarryOver(
        carriedOverMinutes: Int,
        productiveMinutes: Int,
        lazyMinutes: Int,
        ratioPercent: Int,
    ): Int =
        signedRemainingMinutesWithCarryOver(carriedOverMinutes, productiveMinutes, lazyMinutes, ratioPercent)
            .coerceAtLeast(0)

    /**
     * Lazy minutes still available to extend a running session by, including [carriedOverMinutes]
     * from earlier Tydl days and reserving [elapsedMinutes] of the running session. Never negative.
     */
    fun extensionAvailableMinutesWithCarryOver(
        carriedOverMinutes: Int,
        productiveMinutes: Int,
        lazyMinutes: Int,
        ratioPercent: Int,
        elapsedMinutes: Int,
    ): Int =
        (signedRemainingMinutesWithCarryOver(carriedOverMinutes, productiveMinutes, lazyMinutes, ratioPercent) -
            elapsedMinutes.coerceAtLeast(0)).coerceAtLeast(0)

    fun balance(stats: DailyStats, ratioPercent: Int): Balance = Balance(
        earnedMinutes = earnedMinutes(stats.totalMinutes, ratioPercent),
        spentMinutes = stats.lazyMinutes.coerceAtLeast(0),
        remainingMinutes = remainingMinutes(stats.totalMinutes, stats.lazyMinutes, ratioPercent),
    )

    /** A new lazy session (or extension) of [requestedMinutes] fits iff it is positive and within [remainingMinutes]. */
    fun canAfford(remainingMinutes: Int, requestedMinutes: Int): Boolean =
        requestedMinutes > 0 && requestedMinutes <= remainingMinutes

    /**
     * Lazy minutes still available to extend a running session by, given the day's totals
     * and how much of the running session has already elapsed (not yet recorded as spent).
     * Elapsed time is reserved against the remaining balance; never negative.
     */
    fun extensionAvailableMinutes(
        productiveMinutes: Int,
        lazyMinutes: Int,
        ratioPercent: Int,
        elapsedMinutes: Int,
    ): Int =
        (remainingMinutes(productiveMinutes, lazyMinutes, ratioPercent) -
            elapsedMinutes.coerceAtLeast(0)).coerceAtLeast(0)

    /**
     * Whether a running lazy session may extend by [extensionMinutes]: the request must fit
     * within [extensionAvailableMinutes].
     */
    fun canAffordExtension(
        productiveMinutes: Int,
        lazyMinutes: Int,
        ratioPercent: Int,
        elapsedMinutes: Int,
        extensionMinutes: Int,
    ): Boolean = canAfford(
        extensionAvailableMinutes(productiveMinutes, lazyMinutes, ratioPercent, elapsedMinutes),
        extensionMinutes,
    )

    /** Parses a Settings percent field, or null when the text is not an in-range integer. */
    fun parseRatioPercent(text: String): Int? =
        text.trim().toIntOrNull()?.takeIf { it in MIN_RATIO_PERCENT..MAX_RATIO_PERCENT }
}
