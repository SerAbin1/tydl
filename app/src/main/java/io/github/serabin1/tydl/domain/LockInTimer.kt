package io.github.serabin1.tydl.domain

/**
 * The whole display state of the lock-in countdown, derived from a session and the clock.
 * The screen renders this and ticks until [finished]; the engine still owns ending the session.
 */
data class LockInTimer(
    val clock: String,
    val finished: Boolean,
) {
    companion object {
        fun of(
            session: Session,
            now: Long,
        ): LockInTimer {
            val seconds = session.remainingSeconds(now)
            return LockInTimer(
                clock = Session.formatClock(seconds),
                finished = seconds <= 0L,
            )
        }
    }
}
