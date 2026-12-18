package io.github.serabin1.tydl.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import io.github.serabin1.tydl.data.TydlSettingsStore
import io.github.serabin1.tydl.log.TydlLog
import io.github.serabin1.tydl.domain.log.LogTag

/**
 * Fires at the exact session-expiry instant (set via [AlarmManager.setExactAndAllowWhileIdle]
 * from [GuardService]) and plays the session-end tick/cling — even when the phone is off or
 * dozing.
 *
 * A partial WakeLock is held for the duration of playback so the CPU doesn't drop back to sleep
 * mid-clang. The receiver is registered in the manifest so it works while the service is not
 * running.
 */
class SessionEndAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "io.github.serabin1.tydl.action.SESSION_END_ALARM") return

        val settings = TydlSettingsStore(context).load()
        if (!settings.sessionEndSoundEnabled) {
            // User turned the sound off after scheduling; skip.
            return
        }
        if (TydlSettingsStore(context).isSessionEndSounded()) {
            // The deadline path already clanged for this expiry episode; skip to avoid a double clang.
            return
        }

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tydl:session_end_sound")
        wakeLock.acquire(5_000L) // ~5 s is far more than the ~300 ms sound

        try {
            SessionSoundPlayer.play(context)
            TydlSettingsStore(context).markSessionEndSounded()
            TydlLog.i(LogTag.SESSION, "session-end alarm clanged at exact expiry")
        } catch (e: Exception) {
            TydlLog.w(LogTag.ERROR, "session-end alarm failed", e)
        } finally {
            wakeLock.release()
        }
    }
}
