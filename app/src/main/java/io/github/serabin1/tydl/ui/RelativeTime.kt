package io.github.serabin1.tydl.ui

import io.github.serabin1.tydl.domain.DurationFormat

/** Tiny human-readable age used by the "last unlock seen" diagnostic line. */
object RelativeTime {
    fun describe(
        now: Long,
        then: Long,
    ): String {
        if (then <= 0L) return "never"
        val delta = now - then
        return when {
            delta < 60_000L -> "just now"
            delta < 86_400_000L -> "${DurationFormat.minutes(delta / 60_000L)} ago"
            else -> "${delta / 86_400_000L} d ago"
        }
    }
}
