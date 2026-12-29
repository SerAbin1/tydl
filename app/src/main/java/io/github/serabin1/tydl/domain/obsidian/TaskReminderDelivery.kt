package io.github.serabin1.tydl.domain.obsidian

import kotlinx.coroutines.sync.Mutex
import java.time.LocalDateTime

/**
 * Resolves a firing reminder against the current `TydlDay` note.
 *
 * Ensures today's note exists and has had rollover applied first, so a reminder-task that has
 * not yet been carried over is still found. The note lock is passed through so the read and any
 * rollover write cannot land inside another note write's truncate window.
 */
object TaskReminderDelivery {
    sealed interface Resolution {
        data class Decided(
            val noteName: String,
            val decision: TaskReminders.Decision,
        ) : Resolution

        data class MissingNote(
            val result: RolloverResult,
        ) : Resolution
    }

    suspend fun resolve(
        vault: DailyNoteVault,
        now: LocalDateTime,
        taskText: String,
        expectedAt: LocalDateTime,
        lock: Mutex = NoteGate.mutex,
    ): Resolution {
        val snapshot = DailyNoteRollover(vault, lock).ensureTodaySnapshot(now)
        val content =
            snapshot.content
                ?: return Resolution.MissingNote(snapshot.result)
        val noteName = snapshot.fileName ?: vault.noteNameFor(now)
        val note = ObsidianNotes.parse(content, noteName)
        val tasks = note.routineTasks + note.carryOverTasks
        return Resolution.Decided(
            noteName = noteName,
            decision = TaskReminders.decide(tasks, taskText, expectedAt, now),
        )
    }
}
