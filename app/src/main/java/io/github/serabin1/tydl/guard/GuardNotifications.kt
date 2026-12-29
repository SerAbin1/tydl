package io.github.serabin1.tydl.guard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.ui.MainActivity

object GuardNotifications {
    const val CHANNEL_GUARD = "guard"
    const val CHANNEL_ALERTS = "alerts"
    const val ID_GUARD = 1
    const val ID_ALERT = 2
    const val ID_REMINDER = 3
    const val EXTRA_SHOW_REMINDER = "show_reminder"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_GUARD,
                "Guard",
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = "Ongoing state of the Tydl guard" },
        )
        val alertsChannel =
            NotificationChannel(
                CHANNEL_ALERTS,
                "Reminders",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = "Warnings when Tydl needs your attention" }
        alertsChannel.enableVibration(true)
        alertsChannel.vibrationPattern = longArrayOf(0, 250, 250, 250)
        manager.createNotificationChannel(alertsChannel)
    }

    fun guard(
        context: Context,
        state: GuardState,
    ): Notification {
        val now = System.currentTimeMillis()
        val session = state.session
        val builder =
            NotificationCompat
                .Builder(context, CHANNEL_GUARD)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setContentIntent(openMain(context))

        when {
            state.isPaused(now) -> {
                builder
                    .setContentTitle("Tydl is paused")
                    .setContentText("Back at ${clock(context, state.pausedUntil)}")
            }

            session == null -> {
                builder
                    .setContentTitle("Tydl is guarding")
                    .setContentText("State your reason when you next unlock.")
            }

            // Everything below is a static string plus a chronometer. Never put a snapshot of
            // "minutes left" in the text: the notification is only rebuilt on state changes, so
            // it would freeze while the chronometer kept counting, and the two would disagree.
            session.isOverrun(now) -> {
                builder
                    .setContentTitle("Time's up")
                    .setContentText("\u201C${session.reason}\u201D")
                    .setWhen(session.endsAt)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(false)
            }

            else -> {
                builder
                    .setContentTitle(session.reason)
                    .setContentText("Until ${clock(context, session.endsAt)}")
                    .setWhen(session.endsAt)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
            }
        }
        return builder.build()
    }

    fun alert(
        context: Context,
        title: String,
        text: String,
        target: Class<*>,
        extra: String? = null,
    ): Notification {
        val intent =
            Intent(context, target)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (extra != null) intent.putExtra(extra, true)
        val pending =
            PendingIntent.getActivity(
                context,
                (target.hashCode() * 31) + (extra?.hashCode() ?: 0),
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        return NotificationCompat
            .Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
    }

    /** A non-blocking warning, e.g. when "I'm done" could not lock the screen. */
    fun warn(
        context: Context,
        title: String,
        text: String,
    ) {
        context
            .getSystemService(NotificationManager::class.java)
            .notify(ID_ALERT, alert(context, title, text, MainActivity::class.java))
    }

    /** A v3.0.0 productivity reminder: day summary. */
    fun reminder(
        context: Context,
        title: String,
        text: String,
    ) {
        context
            .getSystemService(NotificationManager::class.java)
            .notify(ID_REMINDER, alert(context, title, text, MainActivity::class.java, EXTRA_SHOW_REMINDER))
    }

    /** An exact-time task reminder; one notification ID per task so two do not overwrite each other. */
    fun taskReminder(
        context: Context,
        taskText: String,
        text: String,
    ) {
        val id = 1_000 + (taskText.hashCode() and 0x0FFF_FFFF)
        context
            .getSystemService(NotificationManager::class.java)
            .notify(id, alert(context, "Reminder", text, MainActivity::class.java, EXTRA_SHOW_REMINDER))
    }

    private fun clock(
        context: Context,
        at: Long,
    ): String = DateFormat.getTimeFormat(context).format(at)

    private fun openMain(context: Context): PendingIntent {
        val intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
