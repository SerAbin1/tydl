package io.github.serabin1.tydl.domain

/**
 * The "just 1 min" escape hatch from R&T: a short pause that shows the prompt again when its
 * deadline arrives, without waiting for the next unlock. Unlike an ordinary pause, it asks for
 * nothing — no reason, no session, no reflection.
 */
object QuickPause {
    const val DEFAULT_MINUTES = 1

    fun until(
        now: Long,
        minutes: Int = DEFAULT_MINUTES,
    ): Long = now + minutes * Session.MINUTE_MS
}
