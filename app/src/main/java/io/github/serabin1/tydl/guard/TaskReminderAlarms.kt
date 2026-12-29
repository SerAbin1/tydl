package io.github.serabin1.tydl.guard

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.edit
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.domain.obsidian.Task
import io.github.serabin1.tydl.domain.obsidian.TaskReminders
import io.github.serabin1.tydl.log.TydlLog
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Schedules and cancels exact task-reminder alarms in [AlarmManager].
 *
 * Alarms are keyed by the clean task text via the PendingIntent data URI, so editing a reminder
 * replaces the same alarm instead of stacking another. Scheduled keys are remembered so a
 * resync from the overlay can cancel alarms for tasks that were removed or completed.
 */
class TaskReminderAlarms(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Reconciles all future pending task reminders with the tasks the overlay just read. */
    fun sync(tasks: List<Task>) {
        val desired = TaskReminders.syncPlan(tasks, LocalDateTime.now())
        val desiredKeys = desired.map { it.taskText }.toSet()
        val scheduled = prefs.getStringSet(KEY_SCHEDULED, emptySet()).orEmpty().toSet()
        (scheduled - desiredKeys).forEach { key ->
            cancelPendingIntent(key)
            removeScheduled(key)
            TydlLog.i(LogTag.TASKS, "task reminder alarm cancelled: task changed or removed")
        }
        desired.forEach { spec ->
            schedule(spec.taskText, spec.at)
        }
    }

    /** Schedules (or replaces) the exact alarm for one task. */
    fun schedule(
        taskText: String,
        at: LocalDateTime,
    ): Boolean {
        if (!canScheduleExact()) {
            TydlLog.w(LogTag.TASKS, "exact-alarm permission missing; task reminder NOT scheduled")
            return false
        }
        val triggerAt = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pending =
            PendingIntent.getBroadcast(
                appContext,
                REQUEST_CODE,
                reminderIntent(taskText).apply {
                    putExtra(TaskReminderReceiver.EXTRA_EXPECTED_AT, at.toString())
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        addScheduled(taskText)
        TydlLog.i(LogTag.TASKS, "task reminder scheduled ${at.format(LOG_TIME)}")
        return true
    }

    /** Cancels the alarm for a task, e.g. when its reminder is removed or the task is checked off. */
    fun cancel(taskText: String) {
        val hadAlarm = cancelPendingIntent(taskText)
        removeScheduled(taskText)
        if (hadAlarm) TydlLog.i(LogTag.TASKS, "task reminder cancelled")
    }

    /** The alarm already fired and was handled (notified); stop tracking it. */
    fun markDelivered(taskText: String) {
        removeScheduled(taskText)
    }

    private fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun cancelPendingIntent(taskText: String): Boolean {
        val pending =
            PendingIntent.getBroadcast(
                appContext,
                REQUEST_CODE,
                reminderIntent(taskText),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            ) ?: return false
        alarmManager.cancel(pending)
        pending.cancel()
        return true
    }

    private fun reminderIntent(taskText: String): Intent =
        Intent(appContext, TaskReminderReceiver::class.java).apply {
            action = TaskReminderReceiver.ACTION_TASK_REMINDER
            data =
                Uri
                    .Builder()
                    .scheme("tydl")
                    .authority("task-reminder")
                    .appendPath(taskText)
                    .build()
            putExtra(TaskReminderReceiver.EXTRA_TASK, taskText)
        }

    private fun addScheduled(taskText: String) {
        val updated = prefs.getStringSet(KEY_SCHEDULED, emptySet()).orEmpty().toMutableSet()
        if (updated.add(taskText)) {
            prefs.edit { putStringSet(KEY_SCHEDULED, updated) }
        }
    }

    private fun removeScheduled(taskText: String) {
        val current = prefs.getStringSet(KEY_SCHEDULED, emptySet()).orEmpty()
        if (taskText !in current) return
        val updated = current.toMutableSet().apply { remove(taskText) }
        prefs.edit { putStringSet(KEY_SCHEDULED, updated) }
    }

    private companion object {
        const val PREFS = "tydl_task_reminders"
        const val KEY_SCHEDULED = "scheduled_task_reminders"
        const val REQUEST_CODE = 43
        val LOG_TIME: DateTimeFormatter =
            DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm", Locale.ROOT)
    }
}
