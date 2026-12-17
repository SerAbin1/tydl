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
     * The complete lazy-time position for today, computed from a single source of truth:
     * [carriedOverMinutes] (signed balance carried from earlier Tydl days) plus today's own
     * earned/spent stats, reserving [elapsedMinutes] of any running session.
     *
     * Every caller derives every lazy number it needs (can-afford gate, extension availability,
     * TasksScreen, StatsDashboard, expiry notice) from this one object so the guard, the app,
     * and the logs can never disagree. All fields are whole minutes; only [signedRemaining]
     * may be negative (debt); [remainingMinutes] and [extensionAvailable] floor at 0.
     */
    data class LazyPosition(
        /** Signed balance carried from earlier Tydl days (negative = debt, positive = credit). */
        val carriedOverMinutes: Int,
        /** Productive (task-session) minutes earned against today. */
        val earnedMinutes: Int,
        /** Taskless (lazy/Break) minutes already spent today. */
        val spentMinutes: Int,
        /** Minutes already elapsed in the running session, reserved against the balance. */
        val elapsedMinutes: Int,
        /** carryOver + earned − spent; may be negative (in debt). */
        val signedRemaining: Int,
        /** signedRemaining floored at 0: lazy minutes left to spend/start with. */
        val remainingMinutes: Int,
        /** signedRemaining − elapsed, floored at 0: lazy minutes still available to extend by. */
        val extensionAvailable: Int,
    )

    /**
     * The single source of truth for today's lazy-time position. [carriedOverMinutes] may be
     * negative (carried debt) or positive (carried credit). [elapsedMinutes] is reserved against
     * the balance so a running session can't extend past what's left.
     */
    fun lazyPosition(
        carriedOverMinutes: Int,
        productiveMinutes: Int,
        lazyMinutes: Int,
        ratioPercent: Int,
        elapsedMinutes: Int = 0,
    ): LazyPosition {
        val spent = lazyMinutes.coerceAtLeast(0)
        val earned = earnedMinutes(productiveMinutes, ratioPercent)
        val signedRemaining = carriedOverMinutes + earned - spent
        return LazyPosition(
            carriedOverMinutes = carriedOverMinutes,
            earnedMinutes = earned,
            spentMinutes = spent,
            elapsedMinutes = elapsedMinutes.coerceAtLeast(0),
            signedRemaining = signedRemaining,
            remainingMinutes = signedRemaining.coerceAtLeast(0),
            extensionAvailable = (signedRemaining - elapsedMinutes.coerceAtLeast(0)).coerceAtLeast(0),
        )
    }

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
