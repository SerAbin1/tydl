package io.github.serabin1.tydl.domain.obsidian

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime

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

    fun writeNote(
        name: String,
        content: String,
    ): Boolean

    fun listNoteNames(): List<String>

    fun filenameFormat(): String

    fun deleteNote(name: String): Boolean
}

/** What a rollover attempt actually did. Logging/diagnostics only: nothing is memoized. */
sealed interface RolloverResult {
    data class Carried(
        val count: Int,
        val from: String,
    ) : RolloverResult

    data class AlreadyCarried(
        val count: Int,
    ) : RolloverResult

    data object NothingToCarry : RolloverResult

    data object NotConfigured : RolloverResult

    data class Failed(
        val reason: String,
    ) : RolloverResult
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
class DailyNoteRollover(
    private val vault: DailyNoteVault,
    private val lock: Mutex = NoteGate.mutex,
) {
    suspend fun ensureToday(now: LocalDateTime = LocalDateTime.now()): RolloverResult = ensureTodaySnapshot(now).result

    /**
     * One pass plus the today's note (when the pass left one readable). Callers that also read
     * the today note (suggestions, stats reconciliation) need no extra SAF read.
     */
    suspend fun ensureTodaySnapshot(now: LocalDateTime = LocalDateTime.now()): RolloverSnapshot = lock.withLock { rolloverLocked(now) }

    private fun rolloverLocked(now: LocalDateTime): RolloverSnapshot {
        if (!vault.isConfigured()) return RolloverSnapshot(RolloverResult.NotConfigured, null, null)

        val todayName = vault.noteNameFor(now)
        if (!vault.createFromTemplate(todayName)) {
            return RolloverSnapshot(
                RolloverResult.Failed("cannot create $todayName from template"),
                null,
                null,
            )
        }
        val todayContent =
            vault.readNote(todayName)
                ?: return RolloverSnapshot(RolloverResult.Failed("cannot read $todayName"), null, null)
        val today = ObsidianNotes.parse(todayContent, todayName)
        if (today.carryOverTasks.isNotEmpty()) {
            return RolloverSnapshot(
                RolloverResult.AlreadyCarried(today.carryOverTasks.size),
                todayName,
                todayContent,
            )
        }

        return carryBacklog(todayName, todayContent)
    }

    private fun carryBacklog(
        todayName: String,
        todayContent: String,
    ): RolloverSnapshot {
        val previousName =
            DailyNoteNames.latestEarlierDailyNote(
                vault.listNoteNames(),
                todayName,
                vault.filenameFormat(),
            ) ?: return RolloverSnapshot(RolloverResult.NothingToCarry, todayName, todayContent)
        val previousContent =
            vault.readNote(previousName)
                ?: return RolloverSnapshot(
                    RolloverResult.Failed("cannot read $previousName"),
                    todayName,
                    todayContent,
                )
        val plan =
            NoteMutations.planRollover(todayContent, previousContent)
                ?: return RolloverSnapshot(RolloverResult.NothingToCarry, todayName, todayContent)

        return applyPlan(todayName, todayContent, previousName, plan)
    }

    private fun applyPlan(
        todayName: String,
        todayContent: String,
        previousName: String,
        plan: NoteMutations.RolloverPlan,
    ): RolloverSnapshot {
        if (!vault.writeNote(todayName, plan.updatedToday)) {
            return RolloverSnapshot(
                RolloverResult.Failed("cannot write $todayName"),
                todayName,
                todayContent,
            )
        }
        val verify =
            vault.readNote(todayName)
                ?: return RolloverSnapshot(
                    RolloverResult.Failed("cannot verify $todayName"),
                    todayName,
                    todayContent,
                )
        if (ObsidianNotes.parse(verify).carryOverTasks.size < plan.carriedTasks.size) {
            return RolloverSnapshot(
                RolloverResult.Failed("verify failed for $todayName"),
                todayName,
                todayContent,
            )
        }
        if (!vault.writeNote(previousName, plan.updatedPrevious)) {
            return RolloverSnapshot(
                RolloverResult.Failed("cannot write $previousName"),
                todayName,
                todayContent,
            )
        }
        // Today's note has not been touched since the verify read above, so it is the snapshot.
        return RolloverSnapshot(RolloverResult.Carried(plan.carriedTasks.size, previousName), todayName, verify)
    }
}
