package io.github.serabin1.tydl.guard

import android.content.Context
import android.media.MediaPlayer
import io.github.serabin1.tydl.R
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.log.TydlLog
import io.github.serabin1.tydl.domain.log.LogTag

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
    fun shouldPlay(settings: TydlSettings, alreadySounded: Boolean): Boolean =
        settings.sessionEndSoundEnabled && !alreadySounded

    /** Plays the session-end sound once. Safe to call from any thread; swallows failures. */
    fun play(context: Context) {
        var player: MediaPlayer? = null
        try {
            player = MediaPlayer.create(context, R.raw.session_end)
            player?.setOnCompletionListener { it.release() }
            player?.start()
            // If completion never fires (process killed mid-play), release on GC via the
            // listener above; fire-and-forget is fine for a one-shot UI sound.
        } catch (e: Exception) {
            player?.release()
            TydlLog.w(LogTag.ERROR, "session end sound failed to play", e)
        }
    }
}
