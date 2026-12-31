package io.github.serabin1.tydl.guard

import io.github.serabin1.tydl.domain.GuardEvent
import io.github.serabin1.tydl.domain.GuardStep
import io.github.serabin1.tydl.domain.Session

/**
 * Owns session-related reflection writes so the Android service does not decide where each line
 * goes. Every method is called from the shell's event handling.
 */
class SessionNotes(
    private val writer: NoteWriter,
) {
    fun sessionStarted(session: Session) {
        writer.appendSessionStarted(session.startedAt, session.reason)
    }

    fun sessionDone(
        reflection: String,
        session: Session?,
        endedAt: Long,
    ) {
        writer.appendSessionDone(reflection, session, endedAt)
    }

    fun onGuardEvent(
        event: GuardEvent,
        step: GuardStep,
    ) {
        if (event is GuardEvent.Paused) return
        val pauseEnded = step.pauseEnded ?: return
        if (!pauseEnded.recordReflection) return
        val session = pauseEnded.session
        if (session != null) {
            writer.appendPauseNested(session, pauseEnded.pausedMinutes, pauseEnded.reason)
        } else {
            writer.appendPauseTopLevel(pauseEnded.pausedMinutes, pauseEnded.reason)
        }
    }
}
