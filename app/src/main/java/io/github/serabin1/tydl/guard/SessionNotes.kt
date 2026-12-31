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
        if (event is GuardEvent.Paused && !event.promptOnPauseEnd) {
            writer.appendPauseTopLevel(event.minutes, event.reason)
        }
        val pauseEnded = step.pauseEnded
        if (pauseEnded != null && pauseEnded.recordReflection) {
            writer.appendPauseNested(pauseEnded.session, pauseEnded.pausedMinutes, pauseEnded.reason)
        }
    }
}
