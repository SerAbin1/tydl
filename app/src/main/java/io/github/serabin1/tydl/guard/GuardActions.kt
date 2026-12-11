package io.github.serabin1.tydl.guard

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import io.github.serabin1.tydl.domain.DoneOutcome
import io.github.serabin1.tydl.domain.QuickPause
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.domain.obsidian.NoteMutations
import io.github.serabin1.tydl.domain.obsidian.TaskDisplay
import io.github.serabin1.tydl.domain.obsidian.Task
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog

/**
 * The intent command surface for [GuardService]: what other components (the
 * activity, the boot receiver, and the service's own overlay content) call. Keeping it here,
 * out of the service class, leaves [GuardService] as pure lifecycle + event handling.
 */
object GuardActions {
    @Volatile
    internal var running = false

    /** Same process as the activity, so this is cheaper and more reliable than dumpsys. */
    fun isRunning(): Boolean = running

    internal const val ACTION_START = "io.github.serabin1.tydl.action.START"
    internal const val ACTION_END = "io.github.serabin1.tydl.action.END"
    internal const val ACTION_EXTEND = "io.github.serabin1.tydl.action.EXTEND"
    internal const val ACTION_PAUSE = "io.github.serabin1.tydl.action.PAUSE"
    internal const val ACTION_RESUME = "io.github.serabin1.tydl.action.RESUME"
    internal const val ACTION_UNLOCK = "io.github.serabin1.tydl.action.UNLOCK"
    internal const val EXTRA_LOCK_IN = "lock_in"
    internal const val ACTION_COMPLETE_TASK = "io.github.serabin1.tydl.action.COMPLETE_TASK"
    internal const val ACTION_APPEND_REFLECTION = "io.github.serabin1.tydl.action.APPEND_REFLECTION"
    internal const val ACTION_APPEND_SESSION_DONE = "io.github.serabin1.tydl.action.APPEND_SESSION_DONE"
    internal const val EXTRA_REFLECTION = "reflection"
    internal const val EXTRA_REASON = "reason"
    internal const val EXTRA_MINUTES = "minutes"
    internal const val EXTRA_UNTIL = "until"
    internal const val EXTRA_PROMPT_ON_END = "prompt_on_end"
    internal const val EXTRA_TASK = "task"
    internal const val EXTRA_TASK_DISPLAY = "task_display"
    internal const val EXTRA_ADD_AS_TASK = "add_as_task"
    const val EXTRA_SHOW_REASON_TIME = "show_prompt"
    const val EXTRA_SHOW_EXPIRY = "show_expiry"

    fun start(context: Context) {
        send(context, Intent(context, GuardService::class.java))
    }

    fun startSession(
        context: Context,
        reason: String,
        minutes: Int,
        taskText: String? = null,
        taskDisplay: String? = null,
        addAsTask: Boolean = false,
        lockIn: Boolean = false,
    ) {
        // A picked task is already in the backlog; never write its reason back as a second task.
        val reasonAsTask = addAsTask && taskText == null
        val resolvedTask = NoteMutations.sessionTask(taskText, reason, reasonAsTask)
        send(
            context,
            base(context)
                .setAction(ACTION_START)
                .putExtra(EXTRA_REASON, reason)
                .putExtra(EXTRA_MINUTES, minutes)
                .putExtra(EXTRA_TASK, resolvedTask)
                .putExtra(EXTRA_TASK_DISPLAY, taskDisplay ?: resolvedTask)
                .putExtra(EXTRA_ADD_AS_TASK, reasonAsTask)
                .putExtra(EXTRA_LOCK_IN, lockIn),
        )
    }

    /** Starts a session for a suggested task; the task text is remembered for completion. */
    fun startTask(context: Context, task: Task) = startSession(
        context,
        TaskDisplay.display(task),
        Session.DEFAULT_MINUTES,
        task.text,
        TaskDisplay.display(task),
    )

    fun end(context: Context) = send(context, base(context).setAction(ACTION_END))

    /** Ends the session and warns if the screen could not be locked. */
    fun endAndLock(context: Context) {
        end(context)
        val warning = DoneOutcome.warning(LockAdminReceiver.lockScreen(context))
        if (warning != null) {
            GuardNotifications.warn(context, "Couldn't lock the screen", warning)
        }
    }

    fun extend(
        context: Context,
        reason: String,
        minutes: Int = Session.EXTENSION_MINUTES,
    ) = send(
        context,
        base(context)
            .setAction(ACTION_EXTEND)
            .putExtra(EXTRA_MINUTES, minutes.coerceIn(Session.MIN_MINUTES, Session.MAX_MINUTES_PER_GRANT))
            .putExtra(EXTRA_REASON, reason),
    )

    fun pause(context: Context, minutes: Int) = send(
        context,
        base(context).setAction(ACTION_PAUSE).putExtra(
            EXTRA_UNTIL,
            System.currentTimeMillis() + minutes * 60_000L,
        ),
    )

    fun resume(context: Context) = send(
        context,
        base(context).setAction(ACTION_RESUME),
    )

    /** The R&T escape hatch: two quiet minutes, then the prompt comes back on its own. */
    fun quickPause(context: Context) = send(
        context,
        base(context)
            .setAction(ACTION_PAUSE)
            .putExtra(EXTRA_UNTIL, QuickPause.until(System.currentTimeMillis()))
            .putExtra(EXTRA_PROMPT_ON_END, true),
    )

    /** Diagnostics: run the unlock path without locking the phone. */
    fun simulateUnlock(context: Context) = send(
        context,
        base(context).setAction(ACTION_UNLOCK),
    )

    /** Checks the picked task off in today's note via the running service (mutex + rollover). */
    fun completeTask(context: Context) = send(context, base(context).setAction(ACTION_COMPLETE_TASK))

    /** Appends the how-it-went reflection via the running service (mutex + rollover). */
    fun appendReflection(context: Context, reflection: String) = send(
        context,
        base(context).setAction(ACTION_APPEND_REFLECTION).putExtra(EXTRA_REFLECTION, reflection),
    )

    /** Appends the end-of-session reflection (start→end total + done text) via the running service. */
    fun appendSessionDone(context: Context, reflection: String) = send(
        context,
        base(context).setAction(ACTION_APPEND_SESSION_DONE).putExtra(EXTRA_REFLECTION, reflection),
    )

    private fun base(context: Context) = Intent(context, GuardService::class.java)

    private fun send(context: Context, intent: Intent) {
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            TydlLog.w(LogTag.ERROR, "could not start the guard", e)
        }
    }
}
