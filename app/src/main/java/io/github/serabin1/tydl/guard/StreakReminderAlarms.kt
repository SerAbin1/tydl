package io.github.serabin1.tydl.guard

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.StreakReminder
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Schedules the single optional daily streak-reminder alarm. */
class StreakReminderAlarms(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Ensures the alarm matches the current settings, cancelling it when disabled. */
    fun sync(settings: TydlSettings) {
        if (!settings.streakEnabled || !settings.streakReminderEnabled) {
            cancel()
            return
        }
        val at = StreakReminder.nextReminderAt(LocalDateTime.now(), settings.streakReminderHour)
        val triggerAt = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pending =
            PendingIntent.getBroadcast(
                appContext,
                REQUEST_CODE,
                reminderIntent(),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
        TydlLog.i(LogTag.SETTINGS, "streak reminder scheduled ${at.format(LOG_TIME)}")
    }

    /** Reschedules after a firing; [sync] always picks the next strictly future occurrence. */
    fun scheduleNext(settings: TydlSettings) = sync(settings)

    fun cancel() {
        val pending =
            PendingIntent.getBroadcast(
                appContext,
                REQUEST_CODE,
                reminderIntent(),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            ) ?: return
        alarmManager.cancel(pending)
        pending.cancel()
    }

    private fun reminderIntent(): Intent =
        Intent(appContext, StreakReminderReceiver::class.java).apply {
            action = StreakReminderReceiver.ACTION_STREAK_REMINDER
        }

    private companion object {
        const val REQUEST_CODE = 44
        val LOG_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm", Locale.ROOT)
    }
}
