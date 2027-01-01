package io.github.serabin1.tydl.domain

/**
 * The five independent moments the user can configure a session-end sound for.
 * Keys and labels live in the pure domain; the shell maps moments to playback and storage.
 */
enum class SessionSoundMoment(
    val key: String,
    val label: String,
) {
    FOCUS_SESSION_END("focus_session_end", "Focus session ends"),
    LEISURE_BREAK_END("leisure_break_end", "Leisure break ends"),
    LOCK_IN_END("lock_in_end", "Lock-in session ends"),
    PAUSE_END_NO_SESSION("pause_end_no_session", "Pause ends (no session)"),
    PAUSE_END_WITH_SESSION("pause_end_with_session", "Pause ends (session active)"),
    ;

    companion object {
        fun fromKey(key: String?): SessionSoundMoment? = entries.firstOrNull { it.key == key }

        /** Lock-in wins over break/focus; taskless sessions are leisure breaks. */
        fun forSession(session: Session): SessionSoundMoment =
            when {
                session.lockIn -> LOCK_IN_END
                session.isBreakSession -> LEISURE_BREAK_END
                else -> FOCUS_SESSION_END
            }

        /** Pause-end sounds split on whether a session was live during the pause. */
        fun forPauseEnd(withSession: Boolean): SessionSoundMoment = if (withSession) PAUSE_END_WITH_SESSION else PAUSE_END_NO_SESSION
    }
}

/** The user's per-moment choice: off by default, with the default sound pre-picked. */
data class SessionSoundSetting(
    val enabled: Boolean = false,
    val sound: SessionEndSound = SessionEndSound.DEFAULT,
)
