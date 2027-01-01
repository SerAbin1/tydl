package io.github.serabin1.tydl.guard

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.PowerManager
import io.github.serabin1.tydl.R
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.GuardEvent
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.PauseEnded
import io.github.serabin1.tydl.domain.SessionEndSound
import io.github.serabin1.tydl.domain.SessionSoundMoment
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog

/**
 * One-shot playback of the session-end tick/cling.
 *
 * Creates a fresh [MediaPlayer] per play, releases it when done, and never holds a reference
 * across the service lifecycle — so there is nothing to leak whether the phone is on, off,
 * or dozing when the session timer ends.
 */
object SessionSoundPlayer {
    /**
     * Pure decision: the sound to play for [moment] right now, or null when disabled or this
     * episode already sounded.
     */
    fun soundToPlay(
        settings: TydlSettings,
        moment: SessionSoundMoment,
        alreadySounded: Boolean,
    ): SessionEndSound? {
        if (alreadySounded) return null
        val setting = settings.soundFor(moment)
        return setting.sound.takeIf { setting.enabled }
    }

    /**
     * Pure decision: the sound to play when the exact session-end alarm fires. Rejects a missing
     * or paused session and a stale alarm whose scheduled end no longer matches the live session.
     */
    fun sessionAlarmSound(
        state: GuardState,
        scheduledEndsAt: Long,
        settings: TydlSettings,
        alreadySounded: Boolean,
    ): SessionEndSound? {
        val session = state.session ?: return null
        if (session.isPaused || session.endsAt != scheduledEndsAt) return null
        return soundToPlay(settings, SessionSoundMoment.forSession(session), alreadySounded)
    }

    /**
     * Pure decision: the sound to play when the exact pause-end alarm fires. Rejects stale
     * pauses, quick pauses (no reflection) and an already-sounded episode.
     */
    fun pauseAlarmSound(
        state: GuardState,
        scheduledUntil: Long,
        settings: TydlSettings,
        alreadySounded: Boolean,
    ): SessionEndSound? {
        if (state.pausedUntil != scheduledUntil) return null
        if (!state.pauseRecordsReflection) return null
        val moment = SessionSoundMoment.forPauseEnd(withSession = state.session != null)
        return soundToPlay(settings, moment, alreadySounded)
    }

    /** Pure decision: the sound to play when the service settles a paused-ended step. */
    fun pauseEndedSound(
        settings: TydlSettings,
        pauseEnded: PauseEnded,
        alreadySounded: Boolean,
    ): SessionEndSound? {
        if (!pauseEnded.timedOut || !pauseEnded.recordReflection) return null
        val moment = SessionSoundMoment.forPauseEnd(withSession = pauseEnded.session != null)
        return soundToPlay(settings, moment, alreadySounded)
    }

    /**
     * Pure decision: does this event open a new expiry episode (i.e. reset the sounded flag)?
     *
     * A start creates a fresh deadline; an extend moves the deadline later, so the clang must
     * re-arm for the new instant even if the previous deadline already sounded.
     */
    fun startsNewExpiryEpisode(event: GuardEvent): Boolean = event is GuardEvent.Start || event is GuardEvent.Extend

    /** Every pause arms a fresh pause-end sound episode. */
    fun startsNewPauseEpisode(event: GuardEvent): Boolean = event is GuardEvent.Paused

    /** Shell mapping: the picked sound's raw audio resource. */
    fun rawResFor(sound: SessionEndSound): Int =
        when (sound) {
            SessionEndSound.ARPEGGIO -> R.raw.session_end
            SessionEndSound.CHIME -> R.raw.session_end_chime
            SessionEndSound.CLANG -> R.raw.session_end_clang
        }

    /**
     * Plays the session-end sound once. Safe to call from any thread.
     *
     * Holds a partial wake lock via [MediaPlayer.setWakeMode] for the duration of playback so
     * the CPU stays awake with the screen off. [onFinished] is invoked exactly once: when
     * playback completes, on playback error, or immediately if playback could not start.
     *
     * @return true only if playback actually started; false if loading or starting failed.
     */
    fun play(
        context: Context,
        sound: SessionEndSound = SessionEndSound.DEFAULT,
        onFinished: () -> Unit = {},
    ): Boolean {
        var finished = false

        fun finish() {
            if (finished) return
            finished = true
            onFinished()
        }

        val attributes =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

        var player: MediaPlayer? = null
        try {
            player = MediaPlayer.create(context, rawResFor(sound), attributes, 0)
            if (player == null) {
                TydlLog.w(LogTag.ERROR, "session end sound failed to load")
                finish()
                return false
            }
            player.setWakeMode(context.applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            player.setOnCompletionListener {
                it.release()
                finish()
            }
            player.setOnErrorListener { mp, what, extra ->
                mp.release()
                TydlLog.w(LogTag.ERROR, "session end sound failed during playback: $what/$extra")
                finish()
                true
            }
            player.start()
            return true
        } catch (e: Exception) {
            player?.release()
            TydlLog.w(LogTag.ERROR, "session end sound failed to play", e)
            finish()
            return false
        }
    }
}
