package io.github.serabin1.tydl.domain.obsidian

import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Today's note as read for the unlock prompt, kept with its name and timing so the shell can log it. */
data class TodayTasksSnapshot(
    val fileName: String,
    val content: String?,
    val tasks: List<Task>,
    val readMethod: String = "SAF",
    val readStartMs: Long = 0L,
    val readEndMs: Long = 0L,
    val parseDoneMs: Long = 0L,
)

/**
 * Reads today's pending tasks for the unlock prompt.
 *
 * A rollover started by the same unlock is tracked here so the read waits for it: the first
 * unlock after the rollover hour must see the tasks carried into today's note, not the fresh
 * template. The read then takes the shared [lock] so it cannot land inside another note write's
 * truncate window. [clockMs] is the elapsed-realtime clock used for the unlock timing
 * checkpoints (read start, read end, parse done).
 */
class TodayTasks(
    private val vault: DailyNoteVault,
    private val lock: Mutex = NoteGate.mutex,
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
    private val clockMs: () -> Long = { 0L },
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
    suspend fun pendingTasks(
        onReadStart: (fileName: String, method: String, atMs: Long) -> Unit = { _, _, _ -> },
    ): TodayTasksSnapshot {
        rollover?.join()
        return lock.withLock {
            val today = vault.noteNameFor(now())
            val method = vault.readMethod()
            val readStartMs = clockMs()
            onReadStart(today, method, readStartMs)
            val content = vault.readNote(today)
            val readEndMs = clockMs()
            val tasks = content?.let { ObsidianNotes.parse(it, today).pendingTasks }.orEmpty()
            val parseDoneMs = clockMs()
            TodayTasksSnapshot(
                fileName = today,
                content = content,
                tasks = tasks,
                readMethod = method,
                readStartMs = readStartMs,
                readEndMs = readEndMs,
                parseDoneMs = parseDoneMs,
            )
        }
    }
}
