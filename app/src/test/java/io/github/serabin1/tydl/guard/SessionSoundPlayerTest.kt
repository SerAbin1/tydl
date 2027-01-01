package io.github.serabin1.tydl.guard

import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.GuardEvent
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.PauseEnded
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.domain.SessionEndSound
import io.github.serabin1.tydl.domain.SessionSoundMoment
import io.github.serabin1.tydl.domain.SessionSoundSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionSoundPlayerTest {
    private val t0 = 1_000_000L
    private val minute = 60_000L

    private fun settingsWith(
        moment: SessionSoundMoment,
        sound: SessionEndSound = SessionEndSound.ARPEGGIO,
    ): TydlSettings = TydlSettings().withSound(moment, SessionSoundSetting(enabled = true, sound = sound))

    private fun pauseEnded(
        session: Session?,
        timedOut: Boolean,
        recordReflection: Boolean,
    ) = PauseEnded(
        session = session,
        pauseStartedAt = t0,
        pauseEndedAt = t0 + 5 * minute,
        reason = "coffee",
        recordReflection = recordReflection,
        timedOut = timedOut,
    )

    @Test
    fun `each moment plays its own enabled sound independently`() {
        val settings =
            TydlSettings(
                focusEndSound = SessionSoundSetting(true, SessionEndSound.ARPEGGIO),
                leisureBreakEndSound = SessionSoundSetting(true, SessionEndSound.CHIME),
                lockInEndSound = SessionSoundSetting(false, SessionEndSound.CLANG),
                pauseEndNoSessionSound = SessionSoundSetting(true, SessionEndSound.CLANG),
                pauseEndWithSessionSound = SessionSoundSetting(false, SessionEndSound.CHIME),
            )

        assertEquals(
            SessionEndSound.ARPEGGIO,
            SessionSoundPlayer.soundToPlay(settings, SessionSoundMoment.FOCUS_SESSION_END, alreadySounded = false),
        )
        assertEquals(
            SessionEndSound.CHIME,
            SessionSoundPlayer.soundToPlay(settings, SessionSoundMoment.LEISURE_BREAK_END, alreadySounded = false),
        )
        assertNull(SessionSoundPlayer.soundToPlay(settings, SessionSoundMoment.LOCK_IN_END, alreadySounded = false))
        assertEquals(
            SessionEndSound.CLANG,
            SessionSoundPlayer.soundToPlay(settings, SessionSoundMoment.PAUSE_END_NO_SESSION, alreadySounded = false),
        )
        assertNull(
            SessionSoundPlayer.soundToPlay(settings, SessionSoundMoment.PAUSE_END_WITH_SESSION, alreadySounded = false),
        )
        for (moment in SessionSoundMoment.entries) {
            assertNull(SessionSoundPlayer.soundToPlay(settings, moment, alreadySounded = true))
        }
    }

    @Test
    fun `disabled sounds never play`() {
        val settings = TydlSettings()

        for (moment in SessionSoundMoment.entries) {
            assertNull(SessionSoundPlayer.soundToPlay(settings, moment, alreadySounded = false))
            assertNull(SessionSoundPlayer.soundToPlay(settings, moment, alreadySounded = true))
        }
    }

    @Test
    fun `session alarm uses the live session moment and guards stale or paused alarms`() {
        val focus = Session.start(reason = "Email", minutes = 5, now = t0)
        val focusState = GuardState(session = focus)
        val settings = settingsWith(SessionSoundMoment.FOCUS_SESSION_END, SessionEndSound.CHIME)

        assertEquals(
            SessionEndSound.CHIME,
            SessionSoundPlayer.sessionAlarmSound(focusState, focus.endsAt, settings, alreadySounded = false),
        )
        assertNull(SessionSoundPlayer.sessionAlarmSound(GuardState(), focus.endsAt, settings, alreadySounded = false))
        assertNull(SessionSoundPlayer.sessionAlarmSound(focusState, focus.endsAt + minute, settings, alreadySounded = false))
        assertNull(
            SessionSoundPlayer.sessionAlarmSound(
                focusState.copy(session = focus.paused(t0 + minute)),
                focus.endsAt,
                settings,
                alreadySounded = false,
            ),
        )
        assertNull(SessionSoundPlayer.sessionAlarmSound(focusState, focus.endsAt, settings, alreadySounded = true))
    }

    @Test
    fun `session alarm resolves break and lock-in moments`() {
        val breakSession = Session.start(reason = "Break: rest", minutes = 5, now = t0)
        val breakState = GuardState(session = breakSession)
        val breakSettings = settingsWith(SessionSoundMoment.LEISURE_BREAK_END, SessionEndSound.CLANG)
        assertEquals(
            SessionEndSound.CLANG,
            SessionSoundPlayer.sessionAlarmSound(breakState, breakSession.endsAt, breakSettings, alreadySounded = false),
        )
        assertNull(
            SessionSoundPlayer.sessionAlarmSound(
                breakState,
                breakSession.endsAt,
                settingsWith(SessionSoundMoment.FOCUS_SESSION_END),
                alreadySounded = false,
            ),
        )

        val lockIn = Session.start(reason = "Email", minutes = 5, now = t0, lockIn = true)
        val lockSettings = settingsWith(SessionSoundMoment.LOCK_IN_END, SessionEndSound.ARPEGGIO)
        assertEquals(
            SessionEndSound.ARPEGGIO,
            SessionSoundPlayer.sessionAlarmSound(GuardState(session = lockIn), lockIn.endsAt, lockSettings, false),
        )

        val lockBreak = Session.start(reason = "Break: rest", minutes = 5, now = t0, lockIn = true)
        assertEquals(
            SessionEndSound.ARPEGGIO,
            SessionSoundPlayer.sessionAlarmSound(GuardState(session = lockBreak), lockBreak.endsAt, lockSettings, false),
        )
    }

    @Test
    fun `pause alarm picks the moment from whether a session is live`() {
        val noSession = GuardState(pausedUntil = t0 + 5 * minute)
        val withSession =
            GuardState(
                session = Session.start("Email", 5, t0),
                pausedUntil = t0 + 5 * minute,
            )
        val settings =
            TydlSettings(
                pauseEndNoSessionSound = SessionSoundSetting(true, SessionEndSound.CHIME),
                pauseEndWithSessionSound = SessionSoundSetting(true, SessionEndSound.CLANG),
            )

        assertEquals(
            SessionEndSound.CHIME,
            SessionSoundPlayer.pauseAlarmSound(noSession, noSession.pausedUntil, settings, alreadySounded = false),
        )
        assertEquals(
            SessionEndSound.CLANG,
            SessionSoundPlayer.pauseAlarmSound(withSession, withSession.pausedUntil, settings, alreadySounded = false),
        )
        assertNull(
            SessionSoundPlayer.pauseAlarmSound(
                withSession,
                withSession.pausedUntil + minute,
                settings,
                alreadySounded = false,
            ),
        )
    }

    @Test
    fun `pause alarm skips quick, stale, disabled and already sounded pauses`() {
        val pauseUntil = t0 + 5 * minute
        val manual = GuardState(pausedUntil = pauseUntil)
        val quick = GuardState(pausedUntil = pauseUntil, pauseRecordsReflection = false)
        val settings = settingsWith(SessionSoundMoment.PAUSE_END_NO_SESSION, SessionEndSound.CHIME)

        assertNull(SessionSoundPlayer.pauseAlarmSound(manual, pauseUntil + minute, settings, alreadySounded = false))
        assertNull(SessionSoundPlayer.pauseAlarmSound(quick, pauseUntil, settings, alreadySounded = false))
        assertNull(SessionSoundPlayer.pauseAlarmSound(manual, pauseUntil, TydlSettings(), alreadySounded = false))
        assertNull(SessionSoundPlayer.pauseAlarmSound(manual, pauseUntil, settings, alreadySounded = true))
    }

    @Test
    fun `pause ended sound plays only for a timed-out manual pause`() {
        val settings =
            TydlSettings(
                pauseEndNoSessionSound = SessionSoundSetting(true, SessionEndSound.CHIME),
                pauseEndWithSessionSound = SessionSoundSetting(true, SessionEndSound.CLANG),
            )
        val session = Session.start("Email", 5, t0)

        assertEquals(
            SessionEndSound.CHIME,
            SessionSoundPlayer.pauseEndedSound(settings, pauseEnded(null, timedOut = true, recordReflection = true), false),
        )
        assertEquals(
            SessionEndSound.CLANG,
            SessionSoundPlayer.pauseEndedSound(
                settings,
                pauseEnded(session, timedOut = true, recordReflection = true),
                false,
            ),
        )
        assertNull(
            SessionSoundPlayer.pauseEndedSound(settings, pauseEnded(null, timedOut = false, recordReflection = true), false),
        )
        assertNull(
            SessionSoundPlayer.pauseEndedSound(settings, pauseEnded(null, timedOut = true, recordReflection = false), false),
        )
        assertNull(
            SessionSoundPlayer.pauseEndedSound(settings, pauseEnded(session, timedOut = true, recordReflection = true), true),
        )
    }

    @Test
    fun `starting a session opens a new expiry episode`() {
        assertTrue(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.Start(reason = "x", minutes = 5, now = 0L)))
    }

    @Test
    fun `extending re-arms the clang for the new deadline`() {
        assertTrue(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.Extend(now = 0L, minutes = 3)))
    }

    @Test
    fun `other events do not reset the sounded expiry episode`() {
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.Unlocked(now = 0L)))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.DeadlineReached(now = 0L)))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.ScreenOff(now = 0L)))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.End))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.EndEarly))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.Resume(0)))
        assertFalse(SessionSoundPlayer.startsNewExpiryEpisode(GuardEvent.Paused(now = 0, until = 60_000L)))
    }

    @Test
    fun `a pause opens a new pause-sound episode`() {
        assertTrue(SessionSoundPlayer.startsNewPauseEpisode(GuardEvent.Paused(now = 0L, until = minute)))
        assertFalse(SessionSoundPlayer.startsNewPauseEpisode(GuardEvent.Unlocked(now = 0L)))
        assertFalse(SessionSoundPlayer.startsNewPauseEpisode(GuardEvent.DeadlineReached(now = 0L)))
        assertFalse(SessionSoundPlayer.startsNewPauseEpisode(GuardEvent.ScreenOff(now = 0L)))
        assertFalse(SessionSoundPlayer.startsNewPauseEpisode(GuardEvent.Start(reason = "x", minutes = 5, now = 0L)))
        assertFalse(SessionSoundPlayer.startsNewPauseEpisode(GuardEvent.Extend(now = 0L, minutes = 3)))
        assertFalse(SessionSoundPlayer.startsNewPauseEpisode(GuardEvent.End))
        assertFalse(SessionSoundPlayer.startsNewPauseEpisode(GuardEvent.EndEarly))
        assertFalse(SessionSoundPlayer.startsNewPauseEpisode(GuardEvent.Resume(0)))
    }
}
