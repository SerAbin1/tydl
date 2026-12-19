package io.github.serabin1.tydl.domain.obsidian

import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Today's note as read for the unlock prompt, kept with its name so the shell can log it. */
data class TodayTasksSnapshot(
    val fileName: String,
    val content: String?,
    val tasks: List<Task>,
)

/**
 * Reads today's pending tasks for the unlock prompt.
 *
 * A rollover started by the same unlock is tracked here so the read waits for it: the first
 * unlock after the rollover hour must see the tasks carried into today's note, not the fresh
 * template. The read then takes the shared [lock] so it cannot land inside another note write's
 * truncate window.
 */
class TodayTasks(
    private val vault: DailyNoteVault,
    private val lock: Mutex = NoteGate.mutex,
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
) {
    private var rollover: Deferred<RolloverSnapshot>? = null

    /** Starts (or reuses) the rollover for this unlock and returns its deferred. */
    fun startRollover(
        scope: CoroutineScope,
        block: suspend () -> RolloverSnapshot,
    ): Deferred<RolloverSnapshot> {
        rollover?.let { if (it.isActive) return it }
        return scope.async(Dispatchers.IO) { block() }.also { rollover = it }
    }

    /** Pending tasks from today's note, after any in-flight rollover has landed. */
    suspend fun pendingTasks(): TodayTasksSnapshot {
        rollover?.join()
        return lock.withLock {
            val today = vault.noteNameFor(now())
            val content = vault.readNote(today)
            TodayTasksSnapshot(
                fileName = today,
                content = content,
                tasks = content?.let { ObsidianNotes.parse(it, today).pendingTasks }.orEmpty(),
            )
        }
    }
}
