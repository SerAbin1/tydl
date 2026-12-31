package io.github.serabin1.tydl.domain

/**
 * Everything the guard needs to decide what to do. Small enough to persist as one string and
 * to test without Android.
 */
data class GuardState(
    val session: Session? = null,
    val completedSession: Session? = null,
    val pausedUntil: Long = 0L,
    /** A "Just 1 min" pause prompts when it ends; an ordinary pause stays silent until unlock. */
    val promptOnPauseEnd: Boolean = false,
    /** The task this session was started for, if any; set by task picks, cleared when done. */
    val selectedTask: PickedTask? = null,
    /** User's reason for the current manual pause, kept until the pause ends for its reflection. */
    val pauseReason: String = "",
    /** When the current pause began, kept even without a session so its reflection has a duration. */
    val pauseStartedAt: Long = 0L,
) {
    fun isPaused(now: Long): Boolean = now < pausedUntil
}

sealed interface GuardEvent {
    /** The device was unlocked. */
    data class Unlocked(
        val now: Long,
    ) : GuardEvent

    /**
     * A moment the guard itself scheduled via [GuardEngine.nextWakeAt] has arrived.
     *
     * Not a heartbeat: the shell arms one timer for the next instant that matters and sends this
     * exactly then, or not at all. It may arrive late (the process was killed, the device dozed)
     * or stale (queued before an extend), so the reducer re-checks the clock instead of trusting
     * the caller.
     */
    data class DeadlineReached(
        val now: Long,
    ) : GuardEvent

    data class Start(
        val reason: String,
        val minutes: Int,
        val now: Long,
        val task: PickedTask? = null,
        /** Timer-only session: the overlay skips the usual prompts and just counts down. */
        val lockIn: Boolean = false,
        /** Leisure earn rate active when this session starts; persisted with the session. */
        val leisureRatePercent: Int = LeisureTime.DEFAULT_RATIO_PERCENT,
    ) : GuardEvent

    /** Closes a live session early and opens the how-it-went (done) flow, like the app's button. */
    data object EndEarly : GuardEvent

    data object End : GuardEvent

    /**
     * A live session adds time; [reason] is the user's sentence for it and is appended to today's
     * REFLECTION slot by the shell when the extend is applied.
     */
    data class Extend(
        val now: Long,
        val minutes: Int,
        val reason: String = "",
    ) : GuardEvent

    /** Manual pause/resume leaves [promptOnPauseEnd] false; the quick 1-minute pause sets it. */
    data class Paused(
        val now: Long,
        val until: Long,
        val promptOnPauseEnd: Boolean = false,
        val reason: String = "",
        val minutes: Int = 0,
    ) : GuardEvent

    /** Resumes the guard after a manual pause. Replaces the old `Paused(until = 0)` sentinel. */
    data class Resume(
        val now: Long,
    ) : GuardEvent

    data class ScreenOff(
        val now: Long,
    ) : GuardEvent
}

sealed interface GuardEffect {
    data object None : GuardEffect

    data object ShowReasonTime : GuardEffect

    data object ShowExpiry : GuardEffect

    data object ShowDone : GuardEffect

    /** A lock-in session started or was extended: the shell shows its timer overlay. */
    data object ShowLockInTimer : GuardEffect
}

/**
 * A manual pause that ended, reported so the shell can write its reflection once using the actual
 * duration. [session] is the session that was active during the pause, or null for a guard-only pause.
 */
data class PauseEnded(
    val session: Session?,
    val pauseStartedAt: Long,
    val pauseEndedAt: Long,
    val reason: String,
    val recordReflection: Boolean,
) {
    val pausedMs: Long get() = (pauseEndedAt - pauseStartedAt).coerceAtLeast(0L)

    /** Rounded to the nearest whole minute so milliseconds of intent-delivery skew never drop a minute. */
    val pausedMinutes: Int get() = ((pausedMs + Session.MINUTE_MS / 2) / Session.MINUTE_MS).toInt()
}

data class GuardStep(
    val state: GuardState,
    val effect: GuardEffect,
    val pauseEnded: PauseEnded? = null,
)

/**
 * The whole v0.1 policy, as a pure function of state + event.
 *
 * Rules:
 * - No session + unlock => ask for a reason.
 * - Live session + unlock => nothing (a locked phone does not restart the ritual).
 * - Overrun session => show the expiry overlay. The unlock is the nag: every unlock while the
 *   session is overrun shows it again. There is no timer for it, because the overlay cannot be
 *   dismissed and the ongoing notification already counts the overrun live.
 * - Paused => silent, and a live session's clock freezes. A quick pause is the one exception to
 *   silence: it asks for the reason again as soon as its deadline arrives, not on the next unlock.
 *
 * The guard never polls. [nextWakeAt] answers "when does the clock next matter?"; the shell arms
 * a single timer for that instant and sends [GuardEvent.DeadlineReached].
 */
object GuardEngine {
    /**
     * The next instant the guard needs to look at the clock, or null when nothing is pending.
     *
     * Both branches are a deadline the reducer acts on, never a heartbeat: a live session ends at
     * [Session.endsAt], and a pause ends at [GuardState.pausedUntil]. An overrun session schedules
     * nothing: it was already surfaced when its deadline fired, and every unlock surfaces it again.
     */
    fun nextWakeAt(
        state: GuardState,
        now: Long,
    ): Long? {
        if (state.isPaused(now)) return state.pausedUntil
        val session = state.session ?: return null
        return if (session.isOverrun(now)) null else session.endsAt
    }

    fun reduce(
        state: GuardState,
        event: GuardEvent,
        extensionReasonMinWords: Int = Reasons.DEFAULT_MIN_WORDS,
        maxExtensions: Int = Session.MAX_EXTENSIONS,
    ): GuardStep {
        val (base, expiredPause) = settleExpiredPause(state, event)
        val step =
            when (event) {
                is GuardEvent.Unlocked -> {
                    onUnlocked(base, event.now)
                }

                is GuardEvent.DeadlineReached -> {
                    onDeadlineReached(base, event.now)
                }

                is GuardEvent.Start -> {
                    GuardStep(
                        base.copy(
                            session =
                                Session.start(
                                    reason = event.reason,
                                    minutes = event.minutes,
                                    now = event.now,
                                    lockIn = event.lockIn,
                                    leisureRatePercent = event.leisureRatePercent,
                                ),
                            selectedTask = event.task,
                            promptOnPauseEnd = false,
                            pausedUntil = 0L,
                            pauseReason = "",
                            pauseStartedAt = 0L,
                            completedSession = null,
                        ),
                        if (event.lockIn) GuardEffect.ShowLockInTimer else GuardEffect.None,
                    )
                }

                GuardEvent.EndEarly -> {
                    val session = base.session
                    if (session == null) {
                        GuardStep(base, GuardEffect.None)
                    } else {
                        // The session closed on the user's terms; the how-it-went flow takes over.
                        GuardStep(
                            base.copy(
                                session = null,
                                completedSession = session,
                                promptOnPauseEnd = false,
                                pauseReason = "",
                                pauseStartedAt = 0L,
                            ),
                            GuardEffect.ShowDone,
                        )
                    }
                }

                GuardEvent.End -> {
                    GuardStep(
                        base.copy(
                            session = null,
                            completedSession = null,
                            selectedTask = null,
                            promptOnPauseEnd = false,
                            pausedUntil = 0L,
                            pauseReason = "",
                            pauseStartedAt = 0L,
                        ),
                        GuardEffect.None,
                    )
                }

                // An overrun session stays in state: the overlay cannot show over the keyguard, so the
                // expiry is rebuilt from this session on the next unlock ([onUnlocked]).
                is GuardEvent.ScreenOff -> {
                    GuardStep(base, GuardEffect.None)
                }

                is GuardEvent.Extend -> {
                    onExtend(base, event, extensionReasonMinWords, maxExtensions)
                }

                is GuardEvent.Paused -> {
                    GuardStep(
                        base.copy(
                            session = base.session?.paused(event.now),
                            pausedUntil = event.until,
                            promptOnPauseEnd = event.promptOnPauseEnd,
                            pauseReason = event.reason,
                            pauseStartedAt = event.now,
                        ),
                        GuardEffect.None,
                    )
                }

                is GuardEvent.Resume -> {
                    val (resumed, ended) = endPause(base, event.now, clearPrompt = true)
                    GuardStep(resumed, GuardEffect.None, ended)
                }
            }
        return if (expiredPause != null && step.pauseEnded == null) {
            step.copy(pauseEnded = expiredPause)
        } else {
            step
        }
    }

    private fun onExtend(
        state: GuardState,
        event: GuardEvent.Extend,
        extensionReasonMinWords: Int,
        maxExtensions: Int,
    ): GuardStep {
        val session = state.session ?: return GuardStep(state, GuardEffect.None)
        if (state.isPaused(event.now)) return GuardStep(state, GuardEffect.None)
        if (!session.canExtend(maxExtensions)) return GuardStep(state, GuardEffect.None)
        if (Reasons.typed(event.reason, extensionReasonMinWords) == null) return GuardStep(state, GuardEffect.None)
        val safeMinutes = event.minutes.coerceIn(Session.MIN_MINUTES, Session.MAX_MINUTES_PER_GRANT)
        return GuardStep(
            state.copy(session = session.extend(event.now, safeMinutes)),
            // A lock-in session's interface is its timer overlay (dismissed when the expiry
            // showed), so extending one brings the timer back to the new end.
            if (session.lockIn) GuardEffect.ShowLockInTimer else GuardEffect.None,
        )
    }

    /** Ends a pause that has already reached [GuardState.pausedUntil] on any event carrying time. */
    private fun settleExpiredPause(
        state: GuardState,
        event: GuardEvent,
    ): Pair<GuardState, PauseEnded?> {
        val now =
            when (event) {
                is GuardEvent.Unlocked -> event.now
                is GuardEvent.DeadlineReached -> event.now
                is GuardEvent.Start -> event.now
                is GuardEvent.Extend -> event.now
                is GuardEvent.ScreenOff -> event.now
                is GuardEvent.Paused, is GuardEvent.Resume, GuardEvent.EndEarly, GuardEvent.End -> return state to null
            }
        if (state.pausedUntil == 0L || now < state.pausedUntil) return state to null
        return endPause(state, state.pausedUntil, clearPrompt = false)
    }

    /**
     * Unfreezes any live session at [at] (capped to the pause's own deadline if the event arrived
     * late). A session-less quick pause keeps [GuardState.promptOnPauseEnd] for its prompt; an
     * explicit resume clears it.
     */
    private fun endPause(
        state: GuardState,
        at: Long,
        clearPrompt: Boolean,
    ): Pair<GuardState, PauseEnded?> {
        val session = state.session
        val pausedAt = session?.pausedAt ?: state.pauseStartedAt.takeIf { it > 0L }
        val resumeAt = if (state.pausedUntil > 0L) minOf(at, state.pausedUntil) else at
        val settled = if (session != null && pausedAt != null) session.resumed(resumeAt) else session
        val ended =
            if (pausedAt != null) {
                PauseEnded(
                    session = session,
                    pauseStartedAt = pausedAt,
                    pauseEndedAt = resumeAt,
                    reason = state.pauseReason,
                    recordReflection = !state.promptOnPauseEnd,
                )
            } else {
                null
            }
        val next =
            state.copy(
                session = settled,
                pausedUntil = 0L,
                promptOnPauseEnd = if (clearPrompt) false else state.promptOnPauseEnd,
                pauseReason = "",
                pauseStartedAt = 0L,
            )
        return next to ended
    }

    private fun onUnlocked(
        state: GuardState,
        now: Long,
    ): GuardStep {
        if (state.isPaused(now)) return GuardStep(state, GuardEffect.None)
        if (state.promptOnPauseEnd && state.session == null) {
            return GuardStep(state.copy(promptOnPauseEnd = false), GuardEffect.ShowReasonTime)
        }
        if (state.completedSession != null) {
            return GuardStep(state, GuardEffect.ShowDone)
        }
        val session = state.session ?: return GuardStep(state, GuardEffect.ShowReasonTime)
        return if (session.isOverrun(now)) {
            GuardStep(state, GuardEffect.ShowExpiry)
        } else {
            GuardStep(state, GuardEffect.None)
        }
    }

    private fun onDeadlineReached(
        state: GuardState,
        now: Long,
    ): GuardStep {
        if (state.isPaused(now)) return GuardStep(state, GuardEffect.None)
        if (state.promptOnPauseEnd) {
            val cleared = state.copy(promptOnPauseEnd = false)
            return GuardStep(
                cleared,
                if (cleared.session == null) GuardEffect.ShowReasonTime else GuardEffect.None,
            )
        }
        val session = state.session ?: return GuardStep(state, GuardEffect.None)
        return if (session.isOverrun(now)) {
            GuardStep(state, GuardEffect.ShowExpiry)
        } else {
            GuardStep(state, GuardEffect.None)
        }
    }
}
