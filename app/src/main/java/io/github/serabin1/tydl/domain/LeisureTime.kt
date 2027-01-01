package io.github.serabin1.tydl.domain

/**
 * The "earn your leisure time" policy: productive sessions contribute
 * `durationMinutes × the rate captured when that session started` as minute-percent
 * points. A day floors its accumulated points once to whole earned minutes, so
 * fractions carry across sessions within the day without letting a later rate
 * setting re-value work that was already done.
 *
 * Balance is then carried-over minutes + stored daily earned minutes − leisure spend.
 * Pure arithmetic over domain values; no Android or settings-store types.
 */
object LeisureTime {
    /** Default earn rate: 27 leisure minutes per 100 productive minutes (×0.27). */
    const val DEFAULT_RATIO_PERCENT = 27

    const val MIN_RATIO_PERCENT = 0
    const val MAX_RATIO_PERCENT = 200

    /** Minute-percent points: e.g. 45m at 27% = 1215 points. */
    fun earnedPoints(
        minutes: Int,
        ratioPercent: Int,
    ): Int {
        val safeMinutes = minutes.coerceAtLeast(0)
        val percent = ratioPercent.coerceIn(MIN_RATIO_PERCENT, MAX_RATIO_PERCENT)
        return (safeMinutes.toLong() * percent).toInt()
    }

    fun earnedMinutesFromPoints(points: Int): Int = points.coerceAtLeast(0) / 100

    /** One-rate convenience used when a single rate covers the whole productive quantity. */
    fun earnedMinutes(
        productiveMinutes: Int,
        ratioPercent: Int,
    ): Int = earnedMinutesFromPoints(earnedPoints(productiveMinutes, ratioPercent))

    /**
     * Today's signed leisure-time balance including carry-over from prior Tydl days.
     * Positive = credit (minutes available to spend), negative = debt (overrun that must
     * be earned back). Zero = exactly at the limit.
     *
     * [earnedMinutes] is the stored daily credit from session rates, never recomputed
     * from today's setting. When [carryOverEnabled] is false the carried balance is
     * ignored for this day only; stored history is left untouched.
     */
    fun leisureTime(
        carriedOverMinutes: Int,
        earnedMinutes: Int,
        leisureSessionMinutes: Int,
        carryOverEnabled: Boolean = true,
    ): Int {
        val carried = if (carryOverEnabled) carriedOverMinutes else 0
        val spent = leisureSessionMinutes.coerceAtLeast(0)
        val earned = earnedMinutes.coerceAtLeast(0)
        return carried + earned - spent
    }

    /**
     * A day's leisure minutes available to start a new session (no carry-over).
     * Floors at 0 — callers use this for per-day trend charts where carry-over doesn't apply.
     */
    fun remainingMinutes(
        earnedMinutes: Int,
        leisureSessionMinutes: Int,
    ): Int =
        (earnedMinutes.coerceAtLeast(0) - leisureSessionMinutes.coerceAtLeast(0))
            .coerceAtLeast(0)

    /** A new leisure session (or extension) of [requestedMinutes] fits iff it is positive and within [remainingMinutes]. */
    fun canAfford(
        remainingMinutes: Int,
        requestedMinutes: Int,
    ): Boolean = requestedMinutes > 0 && requestedMinutes <= remainingMinutes

    /** Parses a Settings percent field, or null when the text is not an in-range integer. */
    fun parseRatioPercent(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in MIN_RATIO_PERCENT..MAX_RATIO_PERCENT }
}
