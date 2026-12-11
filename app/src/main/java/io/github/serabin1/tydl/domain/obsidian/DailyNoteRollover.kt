package io.github.serabin1.tydl.domain.obsidian

import java.time.LocalDateTime
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The slice of the vault a rollover needs. The SAF-backed vault implements this; tests use an
 * in-memory fake, so the rollout rules stay free of Android.
 */
interface DailyNoteVault {
    fun isConfigured(): Boolean
    fun noteNameFor(now: LocalDateTime): String

    /** Ensures [name] exists with the template contents. Idempotent. */
    fun createFromTemplate(name: String): Boolean
    fun readNote(name: String): String?
    fun writeNote(name: String, content: String): Boolean
    fun listNoteNames(): List<String>
    fun filenameFormat(): String
    fun deleteNote(name: String): Boolean
}

/** What a rollover attempt actually did. Logging/diagnostics only: nothing is memoized. */
sealed interface RolloverResult {
    data class Carried(val count: Int, val from: String) : RolloverResult
    data class AlreadyCarried(val count: Int) : RolloverResult
    data object NothingToCarry : RolloverResult
    data object NotConfigured : RolloverResult
    data class Failed(val reason: String) : RolloverResult
}

/**
 * One rollover pass plus the today's note, so a caller that also reads the today note
 * (suggestions, stats reconciliation) needs no extra SAF read.
 */
data class RolloverSnapshot(
    val result: RolloverResult,
    val fileName: String?,
    val content: String?,
)

/**
 * Idempotent daily-note rollover. Every call re-derives the answer from the vault's actual state,
 * so a deleted note, a missed day, or an earlier empty carry-over is repaired on the next trigger.
 *
 * Deliberately has no "already ran today" flag: a flag that survived an attempt which carried
 * nothing is what silently skipped rollover for the rest of the day.
 */
class DailyNoteRollover(private val vault: DailyNoteVault) {

    suspend fun ensureToday(now: LocalDateTime = LocalDateTime.now()): RolloverResult =
        ensureTodaySnapshot(now).result

    /**
     * One pass plus the today's note (when the pass left one readable). Callers that also read
     * the today note (suggestions, stats reconciliation) need no extra SAF read.
     */
    suspend fun ensureTodaySnapshot(now: LocalDateTime = LocalDateTime.now()): RolloverSnapshot {
        return mutex.withLock {
            if (!vault.isConfigured()) return@withLock RolloverSnapshot(RolloverResult.NotConfigured, null, null)

            val todayName = vault.noteNameFor(now)
            if (!vault.createFromTemplate(todayName)) {
                return@withLock RolloverSnapshot(
                    RolloverResult.Failed("cannot create $todayName from template"),
                    null,
                    null,
                )
            }
            val todayContent = vault.readNote(todayName)
                ?: return@withLock RolloverSnapshot(RolloverResult.Failed("cannot read $todayName"), null, null)
            val today = ObsidianNotes.parse(todayContent, todayName)
            if (today.carryOverTasks.isNotEmpty()) {
                return@withLock RolloverSnapshot(
                    RolloverResult.AlreadyCarried(today.carryOverTasks.size),
                    todayName,
                    todayContent,
                )
            }

            val previousName = DailyNoteNames.latestEarlierDailyNote(
                vault.listNoteNames(),
                todayName,
                vault.filenameFormat(),
            ) ?: return@withLock RolloverSnapshot(RolloverResult.NothingToCarry, todayName, todayContent)
            val previousContent = vault.readNote(previousName)
                ?: return@withLock RolloverSnapshot(
                    RolloverResult.Failed("cannot read $previousName"),
                    todayName,
                    todayContent,
                )
            val plan = NoteMutations.planRollover(todayContent, previousContent)
                ?: return@withLock RolloverSnapshot(RolloverResult.NothingToCarry, todayName, todayContent)

            if (!vault.writeNote(todayName, plan.updatedToday)) {
                return@withLock RolloverSnapshot(
                    RolloverResult.Failed("cannot write $todayName"),
                    todayName,
                    todayContent,
                )
            }
            val verify = vault.readNote(todayName)
                ?: return@withLock RolloverSnapshot(
                    RolloverResult.Failed("cannot verify $todayName"),
                    todayName,
                    todayContent,
                )
            if (ObsidianNotes.parse(verify).carryOverTasks.size < plan.carriedTasks.size) {
                return@withLock RolloverSnapshot(
                    RolloverResult.Failed("verify failed for $todayName"),
                    todayName,
                    todayContent,
                )
            }
            if (!vault.writeNote(previousName, plan.updatedPrevious)) {
                return@withLock RolloverSnapshot(
                    RolloverResult.Failed("cannot write $previousName"),
                    todayName,
                    todayContent,
                )
            }
            val finalContent = vault.readNote(todayName)
                ?: return@withLock RolloverSnapshot(
                    RolloverResult.Failed("cannot read $todayName"),
                    todayName,
                    null,
                )
            RolloverSnapshot(RolloverResult.Carried(plan.carriedTasks.size, previousName), todayName, finalContent)
        }
    }

    private companion object {
        /** Tile and guard share the process; one lock keeps their note writes from interleaving. */
        val mutex = Mutex()
    }
}
