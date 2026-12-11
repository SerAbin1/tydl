package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.StatsRetention
import java.time.LocalDate

/**
 * Reconciles Obsidian-owned daily stats from daily notes.
 *
 * Obsidian is authoritative for: tasksDone, sessions, extensionsCount, extensionsMinutes,
 * totalMinutes, taskDoneByHour. Tydl-owned fields (unlocks, sleepStart, wakeTime) are preserved.
 * Read-only with respect to Obsidian.
 */
class ObsidianStatsReconciliation(
    private val vault: DailyNoteVault,
    private val store: DailyStatsStore,
) {

    data class Summary(
        val reconciledDates: List<DayKey>,
        val replaced: Int,
    )

    data class DeleteSummary(
        val deletedDates: List<DayKey>,
        val deletedNotes: Int,
    )

    fun reconcile(today: LocalDate, windowDays: Int?): Result<Summary> {
        if (!vault.isConfigured()) return Result.success(Summary(emptyList(), 0))

        val format = vault.filenameFormat()
        val names = try {
            vault.listNoteNames()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val inWindow = names.mapNotNull { name ->
            val date = DailyNoteNames.parseDailyNoteDate(name, format) ?: return@mapNotNull null
            name to date
        }.filter { (_, date) ->
            windowDays == null || windowDays <= 0 || !date.isBefore(today.minusDays(windowDays.toLong() - 1))
        }.sortedBy { it.second }

        // Read phase: fail before any writes. A note name came from the vault listing, so a
        // null/missing read or thrown read is unreadable and must not become an empty note.
        val reconstructed = ArrayList<Pair<DayKey, ObsidianReconstruction.ReconstructedDayStats>>()
        for ((name, date) in inWindow) {
            val content = try {
                vault.readNote(name)
            } catch (e: Exception) {
                return Result.failure(IllegalStateException("Unreadable daily note: $name", e))
            } ?: return Result.failure(IllegalStateException("Unreadable daily note: $name"))
            reconstructed.add(DayKey.of(date) to ObsidianReconstruction.reconstructDayStats(content))
        }

        // Write phase: only Obsidian-owned fields replaced.
        for ((date, stats) in reconstructed) {
            store.replaceObsidianStats(
                date = date,
                tasksDone = stats.tasksDone,
                sessions = stats.sessionsCompleted,
                totalMinutes = stats.totalMinutes,
                extensionsCount = stats.extensionsCount,
                extensionsMinutes = stats.extensionsMinutes,
                taskDoneByHour = stats.taskDoneByHour,
            )
        }

        return Result.success(Summary(reconciledDates = reconstructed.map { it.first }, replaced = reconstructed.size))
    }

    fun deleteOlderNotes(today: LocalDate, retentionDays: Int?): Result<DeleteSummary> {
        if (!vault.isConfigured()) return Result.success(DeleteSummary(emptyList(), 0))

        val toDelete = StatsRetention.datesToDelete(store.dates(), today, retentionDays)
        val toDeleteSet = toDelete.toSet()
        val format = vault.filenameFormat()

        var deletedNotes = 0
        for (name in vault.listNoteNames()) {
            val date = DailyNoteNames.parseDailyNoteDate(name, format) ?: continue
            if (DayKey.of(date) in toDeleteSet) {
                if (vault.deleteNote(name)) deletedNotes++
            }
        }

        store.clearDates(toDelete)
        return Result.success(DeleteSummary(deletedDates = toDelete, deletedNotes = deletedNotes))
    }

}
