package io.github.serabin1.tydl.guard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import io.github.serabin1.tydl.data.ObsidianVault
import io.github.serabin1.tydl.data.TydlSettingsStore
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.domain.obsidian.NoteGate
import io.github.serabin1.tydl.domain.obsidian.ObsidianNotes
import io.github.serabin1.tydl.domain.obsidian.TaskDisplay
import io.github.serabin1.tydl.domain.obsidian.TaskReminders
import io.github.serabin1.tydl.log.TydlLog
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/**
 * Fires at a task reminder's exact time. Before notifying it rereads the task from its daily note:
 * done or removed skips, a later reminder time reschedules, and only the expected time notifies.
 */
class TaskReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TASK_REMINDER) return
        val taskText = intent.getStringExtra(EXTRA_TASK) ?: return
        val noteName = intent.getStringExtra(EXTRA_NOTE) ?: return
        val expectedAt = intent.getStringExtra(EXTRA_EXPECTED_AT)
            ?.let { raw -> runCatching { LocalDateTime.parse(raw) }.getOrNull() }
            ?: return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val power = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tydl:task_reminder")
        wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS)

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                handle(appContext, taskText, noteName, expectedAt)
            } catch (e: Exception) {
                TydlLog.w(LogTag.ERROR, "task reminder alarm failed", e)
            } finally {
                if (wakeLock.isHeld) wakeLock.release()
                pendingResult.finish()
            }
        }
    }

    private suspend fun handle(
        context: Context,
        taskText: String,
        noteName: String,
        expectedAt: LocalDateTime,
    ) {
        val alarms = TaskReminderAlarms(context)
        val settings = TydlSettingsStore(context).load()
        if (settings.vaultUri == null) {
            alarms.cancel(taskText)
            TydlLog.i(LogTag.TASKS, "task reminder skipped: vault not configured")
            return
        }
        val vault = ObsidianVault(context)
        val content = NoteGate.mutex.withLock { vault.readNote(noteName) }
        if (content == null) {
            alarms.cancel(taskText)
            TydlLog.i(LogTag.TASKS, "task reminder skipped: note missing")
            return
        }
        val note = ObsidianNotes.parse(content, noteName)
        val tasks = note.routineTasks + note.carryOverTasks
        when (val decision = TaskReminders.decide(
            tasks = tasks,
            taskText = taskText,
            expectedAt = expectedAt,
            now = LocalDateTime.now(),
        )) {
            is TaskReminders.Decision.Notify -> {
                GuardNotifications.taskReminder(
                    context,
                    taskText = taskText,
                    text = TaskDisplay.display(decision.task),
                )
                alarms.markDelivered(taskText)
                TydlLog.i(LogTag.TASKS, "task reminder fired")
            }

            is TaskReminders.Decision.Reschedule -> {
                alarms.schedule(taskText, noteName, decision.at)
                TydlLog.i(LogTag.TASKS, "task reminder rescheduled to a later time")
            }

            is TaskReminders.Decision.Skip -> {
                alarms.cancel(taskText)
                TydlLog.i(LogTag.TASKS, "task reminder skipped: ${decision.reason}")
            }
        }
    }

    companion object {
        const val ACTION_TASK_REMINDER = "io.github.serabin1.tydl.action.TASK_REMINDER"
        const val EXTRA_TASK = "task"
        const val EXTRA_NOTE = "note"
        const val EXTRA_EXPECTED_AT = "expected_at"
        private const val WAKE_LOCK_TIMEOUT_MS = 10_000L
    }
}
