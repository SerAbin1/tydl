package io.github.serabin1.tydl.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import io.github.serabin1.tydl.data.TydlSettingsStore
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog

/**
 * Fires at the exact session-expiry instant (set via [AlarmManager.setExactAndAllowWhileIdle]
 * from [GuardService]) and plays the session-end tick/cling — even when the phone is off or
 * dozing.
 *
 * A partial WakeLock is held for the duration of playback so the CPU doesn't drop back to sleep
 * mid-clang, and [goAsync] keeps the broadcast active until playback finishes. The receiver is
 * registered in the manifest so it works while the service is not running.
 */
class SessionEndAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != ACTION_SESSION_END_ALARM) return

        val now = System.currentTimeMillis()
        val scheduledAt = intent.getLongExtra(EXTRA_ENDS_AT, 0L)
        val lateness = if (scheduledAt > 0L) " (scheduled=$scheduledAt, ${now - scheduledAt}ms late)" else ""
        TydlLog.i(LogTag.SESSION, "session-end alarm received$lateness")

        val settingsStore = TydlSettingsStore(context)
        val settings = settingsStore.load()
        val alreadySounded = settingsStore.isSessionEndSounded()
        if (!SessionSoundPlayer.shouldPlay(settings, alreadySounded)) {
            val why = if (!settings.sessionEndSoundEnabled) "sound disabled" else "already sounded"
            TydlLog.i(LogTag.SESSION, "session-end alarm skipped: $why")
            return
        }

        val pendingResult = goAsync()
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tydl:session_end_sound")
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
            val started = SessionSoundPlayer.play(context, settings.sessionEndSound) { finish() }
            if (started) {
                settingsStore.markSessionEndSounded()
                TydlLog.i(LogTag.SESSION, "session-end alarm clanged at exact expiry")
            } else {
                finish()
            }
        } catch (e: Exception) {
            TydlLog.w(LogTag.ERROR, "session-end alarm failed", e)
            finish()
        }
    }

    companion object {
        const val ACTION_SESSION_END_ALARM = "io.github.serabin1.tydl.action.SESSION_END_ALARM"
        const val EXTRA_ENDS_AT = "ends_at"
        private const val PLAYBACK_TIMEOUT_MS = 10_000L
    }
}
