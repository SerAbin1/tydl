package io.github.serabin1.tydl.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import io.github.serabin1.tydl.data.GuardStore
import io.github.serabin1.tydl.data.TydlSettingsStore
import io.github.serabin1.tydl.domain.SessionEndSound
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog

/**
 * Fires at the exact session-end or pause-end instant (set via
 * [android.app.AlarmManager.setExactAndAllowWhileIdle] from [GuardService]) and plays the
 * configured sound for that moment — even when the phone is off or dozing.
 *
 * A partial WakeLock is held for the duration of playback so the CPU doesn't drop back to sleep
 * mid-clang, and [goAsync] keeps the broadcast active until playback finishes. The receiver is
 * registered in the manifest so it works while the service is not running.
 */
class SessionSoundAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            ACTION_SESSION_END_ALARM -> handleSessionEnd(context, intent)
            ACTION_PAUSE_END_ALARM -> handlePauseEnd(context, intent)
            else -> return
        }
    }

    private fun handleSessionEnd(
        context: Context,
        intent: Intent,
    ) {
        val scheduledAt = intent.getLongExtra(EXTRA_SCHEDULED_AT, 0L)
        TydlLog.i(LogTag.SESSION, "session-end alarm received${lateness(scheduledAt)}")
        val settingsStore = TydlSettingsStore(context)
        val settings = settingsStore.load()
        val state = GuardStore(context).load()
        val alreadySounded = settingsStore.isSessionEndSounded()
        val sound = SessionSoundPlayer.sessionAlarmSound(state, scheduledAt, settings, alreadySounded)
        if (sound == null) {
            TydlLog.i(LogTag.SESSION, "session-end alarm skipped")
            return
        }
        playWakefully(context, sound) {
            settingsStore.markSessionEndSounded()
            TydlLog.i(LogTag.SESSION, "session-end alarm sounded at exact expiry")
        }
    }

    private fun handlePauseEnd(
        context: Context,
        intent: Intent,
    ) {
        val scheduledUntil = intent.getLongExtra(EXTRA_SCHEDULED_AT, 0L)
        TydlLog.i(LogTag.SESSION, "pause-end alarm received${lateness(scheduledUntil)}")
        val settingsStore = TydlSettingsStore(context)
        val settings = settingsStore.load()
        val state = GuardStore(context).load()
        val alreadySounded = settingsStore.isPauseEndSounded()
        val sound = SessionSoundPlayer.pauseAlarmSound(state, scheduledUntil, settings, alreadySounded)
        if (sound == null) {
            TydlLog.i(LogTag.SESSION, "pause-end alarm skipped")
            return
        }
        playWakefully(context, sound) {
            settingsStore.markPauseEndSounded()
            TydlLog.i(LogTag.SESSION, "pause-end alarm sounded at exact pause end")
        }
    }

    private fun lateness(scheduledAt: Long): String {
        if (scheduledAt <= 0L) return ""
        val now = System.currentTimeMillis()
        return " (scheduled=$scheduledAt, ${now - scheduledAt}ms late)"
    }

    private fun playWakefully(
        context: Context,
        sound: SessionEndSound,
        onStarted: () -> Unit,
    ) {
        val pendingResult = goAsync()
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
        // Safety-net timeout; normally released as soon as playback finishes.
        wakeLock.acquire(PLAYBACK_TIMEOUT_MS)

        var finished = false

        fun finish() {
            if (finished) return
            finished = true
            if (wakeLock.isHeld) wakeLock.release()
            pendingResult.finish()
        }

        try {
            val started = SessionSoundPlayer.play(context, sound) { finish() }
            if (started) {
                onStarted()
            } else {
                finish()
            }
        } catch (e: Exception) {
            TydlLog.w(LogTag.ERROR, "session sound alarm failed", e)
            finish()
        }
    }

    companion object {
        const val ACTION_SESSION_END_ALARM = "io.github.serabin1.tydl.action.SESSION_END_ALARM"
        const val ACTION_PAUSE_END_ALARM = "io.github.serabin1.tydl.action.PAUSE_END_ALARM"
        const val EXTRA_SCHEDULED_AT = "scheduled_at"
        private const val WAKE_LOCK_TAG = "tydl:session_sound"
        private const val PLAYBACK_TIMEOUT_MS = 10_000L
    }
}
