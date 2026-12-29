package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.StatsRetention
import java.time.LocalDate

/**
 * Reconciles Obsidian-owned daily stats from daily notes.
 *
 * Obsidian is authoritative for: checkedTasks, allSessions, extensionsCount, extensionsMinutes,
 * focusMinutes, leisureSessionMinutes, taskCheckOffsBySessionHour. Tydl-owned fields (unlocks, sleepStart, wakeTime) are preserved.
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

    fun reconcile(
        today: LocalDate,
        windowDays: Int?,
    ): Result<Summary> {
        if (!vault.isConfigured()) return Result.success(Summary(emptyList(), 0))

        val format = vault.filenameFormat()
        val names =
            try {
                vault.listNoteNames()
            } catch (e: Exception) {
                return Result.failure(e)
            }

        val inWindow =
            names
                .mapNotNull { name ->
                    val date = DailyNoteNames.parseDailyNoteDate(name, format) ?: return@mapNotNull null
                    name to date
                }.filter { (_, date) ->
                    windowDays == null || windowDays <= 0 || !date.isBefore(today.minusDays(windowDays.toLong() - 1))
                }.sortedBy { it.second }

        // Read phase: fail before any writes. A note name came from the vault listing, so a
        // null/missing read or thrown read is unreadable and must not become an empty note.
        val reconstructed = ArrayList<Pair<DayKey, ObsidianReconstruction.ReconstructedDayStats>>()
        for ((name, date) in inWindow) {
            val content =
                try {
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
                checkedTasks = stats.checkedTasks,
                allSessions = stats.allSessionsCompleted,
                focusMinutes = stats.focusMinutes,
                extensionsCount = stats.extensionsCount,
                extensionsMinutes = stats.extensionsMinutes,
                leisureSessionMinutes = stats.leisureSessionMinutes,
                taskCheckOffsBySessionHour = stats.taskCheckOffsBySessionHour,
                leisureEarnedPoints = stats.leisureEarnedPoints,
            )
        }

        return Result.success(Summary(reconciledDates = reconstructed.map { it.first }, replaced = reconstructed.size))
    }

    fun deleteOlderNotes(
        today: LocalDate,
        retentionDays: Int?,
    ): Result<DeleteSummary> {
        if (!vault.isConfigured()) return Result.failure(IllegalStateException("Vault not configured"))

        // Notes and stats age out independently: the rollover prune may already have cleared
        // a day's stats while its note remains, so old notes are derived from the vault
        // listing dates alone, and old stats from the store dates alone.
        val format = vault.filenameFormat()
        val parsedNotes =
            vault.listNoteNames().mapNotNull { name ->
                DailyNoteNames.parseDailyNoteDate(name, format)?.let { name to DayKey.of(it) }
            }
        val oldNoteDates =
            StatsRetention
                .datesToDelete(
                    dates = parsedNotes.map { it.second },
                    today = today,
                    retentionDays = retentionDays,
                ).toSet()
        val oldStatDates = StatsRetention.datesToDelete(store.dates(), today, retentionDays)

        // Fold expired leisure net into shared prefs before deleting stats or notes, so
        // pruning cannot make the leisure balance jump.
        store.clearDates(oldStatDates)

        val deletedNotes =
            parsedNotes
                .filter { it.second in oldNoteDates }
                .count { vault.deleteNote(it.first) }

        return Result.success(DeleteSummary(deletedDates = oldStatDates, deletedNotes = deletedNotes))
    }
}
