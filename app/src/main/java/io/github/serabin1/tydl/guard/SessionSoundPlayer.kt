package io.github.serabin1.tydl.guard

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.PowerManager
import io.github.serabin1.tydl.R
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.GuardEvent
import io.github.serabin1.tydl.domain.SessionEndSound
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
     * Pure decision: whether the session-end sound should play right now.
     *
     * Plays once per expiry episode — once [alreadySounded] is true, stay silent until a new
     * session resets it (caller resets [alreadySounded] to false when a new session starts).
     */
    fun shouldPlay(
        settings: TydlSettings,
        alreadySounded: Boolean,
    ): Boolean = settings.sessionEndSoundEnabled && !alreadySounded

    /**
     * Pure decision: does this event open a new expiry episode (i.e. reset the sounded flag)?
     *
     * A start creates a fresh deadline; an extend moves the deadline later, so the clang must
     * re-arm for the new instant even if the previous deadline already sounded.
     */
    fun startsNewExpiryEpisode(event: GuardEvent): Boolean = event is GuardEvent.Start || event is GuardEvent.Extend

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
