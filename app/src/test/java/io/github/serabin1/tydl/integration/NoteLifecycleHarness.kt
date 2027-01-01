package io.github.serabin1.tydl.integration

import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.FakeContext
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.GuardEngine
import io.github.serabin1.tydl.domain.GuardEvent
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.GuardStep
import io.github.serabin1.tydl.domain.PickedTask
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.domain.obsidian.NoteMutations
import io.github.serabin1.tydl.guard.FakeNoteStore
import io.github.serabin1.tydl.guard.NoteWriter
import io.github.serabin1.tydl.guard.SessionNotes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import java.time.LocalDateTime

/**
 * Drives the session lifecycle the way GuardService does: engine events through the reducer, and
 * the resulting state through [SessionNotes]/[NoteWriter] to today's note (and daily stats).
 */
internal class NoteLifecycleHarness(
    initialNote: String,
    var settings: TydlSettings = TydlSettings.defaults().copy(dailyStatsEnabled = false),
    rolloverHour: Int = 4,
) {
    val store = FakeNoteStore(initialNote)
    val context = FakeContext()
    val stats = DailyStatsStore(context) { rolloverHour }
    var state = GuardState()
    var clock: Long = 0L

    private val writer =
        NoteWriter(
            vault = store,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            dailyStatsStore = stats,
            settingsLoader = { settings },
            now = { clock },
            lock = Mutex(),
            ioDispatcher = Dispatchers.Unconfined,
            log = { _, _ -> },
        )
    val notes = SessionNotes(writer)

    fun startSession(
        enteredReason: String,
        minutes: Int,
        at: Long,
        pickedTask: String? = null,
        leisureRatePercent: Int = 27,
    ): GuardStep {
        clock = at
        val task = pickedTask?.let { PickedTask(raw = it, display = it) }
        val sessionReason =
            NoteMutations.sessionReason(pickedTask, enteredReason).ifBlank { "Break: Unspecified" }
        val step =
            drive(
                GuardEvent.Start(
                    reason = sessionReason,
                    minutes = minutes,
                    now = at,
                    task = task,
                    leisureRatePercent = leisureRatePercent,
                ),
            )
        step.state.session?.let { notes.sessionStarted(it) }
        return step
    }

    fun extendSession(
        reason: String,
        minutes: Int,
        at: Long,
    ) {
        clock = at
        writer.extendSession(
            reason = reason,
            minutes = minutes,
            sessionBefore = state.session,
            applyExtend = { safe -> drive(GuardEvent.Extend(at, safe, reason)) },
            sessionAfter = { state.session },
        )
    }

    fun pause(
        reason: String,
        minutes: Int,
        at: Long,
        recordReflection: Boolean = true,
    ): GuardStep {
        clock = at
        return drive(
            GuardEvent.Paused(
                now = at,
                until = at + minutes * Session.MINUTE_MS,
                recordReflection = recordReflection,
                reason = reason,
                minutes = minutes,
            ),
        )
    }

    fun resume(at: Long): GuardStep {
        clock = at
        return drive(GuardEvent.Resume(at))
    }

    fun deadline(at: Long): GuardStep {
        clock = at
        return drive(GuardEvent.DeadlineReached(at))
    }

    fun sessionDone(
        reflection: String,
        at: Long,
    ) {
        clock = at
        notes.sessionDone(reflection, state.session ?: state.completedSession, at)
    }

    fun completeTask(
        taskText: String,
        at: Long,
    ) {
        clock = at
        writer.completeTask(taskText)
    }

    suspend fun addTask(text: String): Boolean = writer.addTask(text)

    suspend fun setTaskReminder(
        taskText: String,
        reminder: LocalDateTime?,
    ): Boolean = writer.setTaskReminder(taskText, reminder)

    fun drive(event: GuardEvent): GuardStep {
        val step = GuardEngine.reduce(state, event, settings.extensionReasonMinWords, settings.maxExtensions)
        state = step.state
        notes.onGuardEvent(event, step)
        return step
    }
}
