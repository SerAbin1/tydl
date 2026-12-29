package io.github.serabin1.tydl.domain

import java.util.Locale

/**
 * A single declared session: the user said why they unlocked the phone and for how long.
 */
data class Session(
    val reason: String,
    val startedAt: Long,
    val endsAt: Long,
    val requestedMinutes: Int = 5,
    val extensionsUsed: Int = 0,
    val lockIn: Boolean = false,
    /** The leisure earn rate captured at session start; later setting changes never alter it. */
    val leisureRatePercent: Int = LeisureTime.DEFAULT_RATIO_PERCENT,
) {
    val isBreakSession: Boolean get() = reason.startsWith("Break:", ignoreCase = true)

    fun isOverrun(now: Long): Boolean = now >= endsAt

    fun canExtend(maxExtensions: Int = MAX_EXTENSIONS): Boolean = extensionsUsed < maxExtensions

    fun remainingMinutes(now: Long): Int = ((endsAt - now).coerceAtLeast(0L) / MINUTE_MS).toInt()

    fun elapsedMinutes(now: Long): Int = ((now - startedAt).coerceAtLeast(0L) / MINUTE_MS).toInt()

    /**
     * Whole seconds left on the clock, floored and never negative. The lock-in timer displays
     * this; it is the same end time as [remainingMinutes], just at second resolution.
     */
    fun remainingSeconds(now: Long): Long = (endsAt - now).coerceAtLeast(0L) / 1000L

    /**
     * Extension time is added from the current end, or from now when the session has already
     * overrun, so extending an expired session always buys the full extension length.
     */
    fun extend(
        now: Long,
        minutes: Int,
    ): Session {
        if (!canExtend()) return this
        val safeMinutes = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES_PER_GRANT)
        return copy(
            endsAt = maxOf(endsAt, now) + safeMinutes * MINUTE_MS,
            extensionsUsed = extensionsUsed + 1,
        )
    }

    companion object {
        const val MINUTE_MS = 60_000L
        const val MIN_MINUTES = 1

        /** Absolute maximum minutes per grant for validation (3 hours). */
        const val MAX_MINUTES_PER_GRANT = 180
        const val MAX_EXTENSIONS = 2

        fun start(
            reason: String,
            minutes: Int,
            now: Long,
            lockIn: Boolean = false,
            leisureRatePercent: Int = LeisureTime.DEFAULT_RATIO_PERCENT,
        ): Session {
            val safeMinutes = minutes.coerceIn(MIN_MINUTES, MAX_MINUTES_PER_GRANT)
            return Session(
                reason = reason,
                startedAt = now,
                endsAt = now + safeMinutes * MINUTE_MS,
                requestedMinutes = safeMinutes,
                lockIn = lockIn,
                leisureRatePercent =
                    leisureRatePercent.coerceIn(
                        LeisureTime.MIN_RATIO_PERCENT,
                        LeisureTime.MAX_RATIO_PERCENT,
                    ),
            )
        }

        /**
         * Parses minutes typed on a prompt screen, or null when the text is not a whole
         * number inside the grant range ([MIN_MINUTES]..[maxMinutes]).
         */
        fun promptMinutes(
            text: String,
            maxMinutes: Int = MAX_MINUTES_PER_GRANT,
        ): Int? = text.toIntOrNull()?.takeIf { it in MIN_MINUTES..maxMinutes }

        /** `MM:SS` countdown text for a duration in whole seconds: 3600 -> "60:00", 59 -> "00:59". */
        fun formatClock(seconds: Long): String {
            val clamped = seconds.coerceAtLeast(0L)
            val minutes = clamped / 60
            val rest = clamped % 60
            return String.format(Locale.ROOT, "%02d:%02d", minutes, rest)
        }
    }
}
