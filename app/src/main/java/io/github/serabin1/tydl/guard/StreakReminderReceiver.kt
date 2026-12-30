package io.github.serabin1.tydl.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.TydlSettingsStore
import io.github.serabin1.tydl.domain.StreakReminder
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog

/** Fires at the configured clock hour and warns when today has not reached the streak threshold. */
class StreakReminderReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != ACTION_STREAK_REMINDER) return
        val appContext = context.applicationContext
        val settings = TydlSettingsStore(appContext).load()
        val alarms = StreakReminderAlarms(appContext)
        if (!settings.streakEnabled || !settings.streakReminderEnabled) {
            alarms.cancel()
            return
        }
        val today = DailyStatsStore(appContext) { settings.rolloverHour }.loadToday()
        val reminder = StreakReminder.decide(today.checkedTasks, settings.streakThreshold)
        if (reminder == null) {
            TydlLog.i(LogTag.SUMMARY, "streak reminder skipped: threshold met")
        } else {
            GuardNotifications.ensureChannels(appContext)
            GuardNotifications.reminder(
                appContext,
                title = "Streak reminder",
                text = reminder.text,
            )
            TydlLog.i(LogTag.SUMMARY, "streak reminder fired: remaining=${reminder.remainingTasks}")
        }
        alarms.scheduleNext(settings)
    }

    companion object {
        const val ACTION_STREAK_REMINDER = "io.github.serabin1.tydl.action.STREAK_REMINDER"
    }
}
