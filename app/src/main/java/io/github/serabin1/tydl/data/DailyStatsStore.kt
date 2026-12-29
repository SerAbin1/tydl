package io.github.serabin1.tydl.data

import android.content.Context
import androidx.core.content.edit
import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.LeisureTime
import io.github.serabin1.tydl.domain.TydlDay
import io.github.serabin1.tydl.domain.obsidian.ObsidianStatsTarget

/**
 * Persists [DailyStats] per Tydl day in SharedPreferences. Local records survive deleted weekly
 * notes, while Obsidian reconciliation can rebuild them — including [DailyStats.leisureEarnedPoints]
 * derived from completed sessions' recorded rate markers.
 *
 * The rollover hour is supplied by the caller (read fresh from settings on every lookup), so all
 * records use the same day boundary as daily notes. Serialisation is a single pipe-delimited
 * string per date, so there are no extra dependencies and no JSON library.
 */
class DailyStatsStore(
    context: Context,
    private val rolloverHour: () -> Int,
) : ObsidianStatsTarget {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** In-memory pending stats that get coalesced into a single save at flush time. */
    private var pendingStats: DailyStats? = null

    /** Loads today's stats, or a fresh record when none exists yet. */
    fun loadToday(now: Long = System.currentTimeMillis()): DailyStats {
        val date = dateKey(now)
        return load(date)
    }

    /** Records that a session ended, adding the actual elapsed minutes to the day the session started.
     *
     * The minutes are attributed to the Tydl day containing [sessionStartedAt], so a session that
     * crosses the rollover boundary counts toward the day it began. A productive session also
     * credits leisure points using [leisureRatePercent], the rate captured when it started. A [leisure]
     * session instead adds its minutes to [DailyStats.leisureSessionMinutes].
     */
    @JvmOverloads
    fun recordSessionEnd(
        actualMinutes: Int,
        sessionStartedAt: Long,
        leisure: Boolean,
        now: Long = System.currentTimeMillis(),
        leisureRatePercent: Int = LeisureTime.DEFAULT_RATIO_PERCENT,
    ) {
        val date = TydlDay.key(sessionStartedAt, rolloverHour())
        val stats = pendingStats ?: load(date)
        pendingStats =
            if (leisure) {
                stats.withLeisureSessionEnded(actualMinutes)
            } else {
                stats.withSessionStarted(actualMinutes, leisureRatePercent)
            }
    }

    /** Records that an extension was applied today. */
    fun recordExtension(
        minutes: Int,
        now: Long = System.currentTimeMillis(),
    ) {
        val stats = pendingStats ?: loadToday(now)
        pendingStats = stats.withExtensionAdded(minutes)
    }

    /** Records that a task was completed today, at the wall-clock hour of the check-off. */
    fun recordTaskDone(now: Long = System.currentTimeMillis()) {
        val stats = pendingStats ?: loadToday(now)
        pendingStats = stats.withTaskDone().withTaskDoneAtHour(nowToHour(now))
    }

    /**
     * Replaces Obsidian-owned stats for [date], including leisure spend and leisure earned points.
     * Tydl-owned fields (unlocks, sleep) are preserved.
     */
    override fun replaceObsidianStats(
        date: DayKey,
        checkedTasks: Int,
        allSessions: Int,
        focusMinutes: Int,
        extensionsCount: Int,
        extensionsMinutes: Int,
        leisureSessionMinutes: Int,
        taskCheckOffsBySessionHour: Map<Int, Int>,
        leisureEarnedPoints: Int,
    ) {
        save(
            load(date).copy(
                checkedTasks = checkedTasks,
                allSessions = allSessions,
                focusMinutes = focusMinutes,
                extensionsCount = extensionsCount,
                extensionsMinutes = extensionsMinutes,
                leisureSessionMinutes = leisureSessionMinutes,
                taskCheckOffsBySessionHour = taskCheckOffsBySessionHour,
                leisureEarnedPoints = leisureEarnedPoints,
            ),
        )
    }

    /** Records that an unlock was observed today. */
    fun recordUnlock(now: Long = System.currentTimeMillis()) {
        val stats = pendingStats ?: loadToday(now)
        pendingStats = stats.withUnlock()
    }

    /** Records sleep on the Tydl day it woke up in, even when detected after rollover. */
    fun recordSleep(
        sleepStart: Long,
        wakeTime: Long,
    ) {
        val stats = pendingStats ?: load(dateKey(wakeTime))
        pendingStats = stats.withSleep(sleepStart, wakeTime)
    }

    /** Loads the stats for [date]. */
    fun load(date: DayKey): DailyStats {
        val raw = prefs.getString(keyFor(date), null)
        return decode(raw, date) ?: DailyStats.forDate(date)
    }

    /** Saves [stats] for its [date]. */
    fun save(stats: DailyStats) {
        prefs.edit { putString(keyFor(stats.date), encode(stats)) }
    }

    /** Forces a save of any pending coalesced stats.
     *
     * This is the explicit flush point: any [record*] calls since the last flush (or creation)
     * are written to SharedPreferences in a single [save] call. After flush, the pending state
     * is cleared, and subsequent [record*] calls start a new batch.
     *
     * Calling flush after each [record*] still works (one save per call), but the primary
     * batching use case is multiple calls between flushes producing exactly one save. */
    fun flush() {
        if (pendingStats != null) {
            save(pendingStats!!)
            pendingStats = null
        }
    }

    /** Clears all stats, or just one [date] when provided. */
    fun clear(date: DayKey? = null) {
        prefs.edit {
            if (date == null) clear() else remove(keyFor(date))
        }
    }

    /** Removes the given [dates], first folding each day's leisure net into the carried balance.
     *
     * The day net is the cached earned credit minus leisure spend, so pruning never re-rates history
     * using a later setting. The carry update, folded-date cutoff, and removals happen in one
     * SharedPreferences transaction, making a retry safe: dates already folded are skipped.
     */
    override fun clearDates(dates: List<DayKey>) {
        if (dates.isEmpty()) return
        val foldedThrough = loadLeisureFoldedThrough()
        var leisureCarried = loadLeisureCarried()
        val sorted = dates.sorted()
        for (date in sorted) {
            if (foldedThrough != null && date <= foldedThrough) continue
            leisureCarried += leisureNet(load(date))
        }
        val newFoldedThrough = foldedThrough?.let { maxOf(it, sorted.last()) } ?: sorted.last()
        prefs.edit {
            putInt(KEY_LEISURE_CARRIED, leisureCarried)
            putString(KEY_LEISURE_FOLDED_THROUGH, newFoldedThrough.value)
            dates.forEach { remove(keyFor(it)) }
        }
    }

    /** Returns every date that has stats stored. */
    override fun dates(): List<DayKey> =
        prefs.all.keys
            .filter { it.startsWith(PREFIX) }
            .mapNotNull { runCatching { DayKey.parse(it.removePrefix(PREFIX)) }.getOrNull() }
            .sorted()

    /**
     * The signed leisure-time balance carried into [today], folding every Tydl day before [today].
     * Days without a stats record contribute zero net, so a skipped day neither adds nor
     * subtracts from the carried balance. Carrying over instead of resetting at rollover hour is
     * what lets leisure time cross Tydl days. The fold spans at most a month of days, so
     * recomputing it on every call is cheap and keeps every caller agreeing on one number.
     *
     * The result excludes [today]'s own stats — callers add today's earned/spent on top via
     * [LeisureTime.leisureTime].
     */
    fun leisureCarryInto(today: DayKey): Int {
        val foldedThrough = loadLeisureFoldedThrough()
        var leisureCarried = loadLeisureCarried()
        for (date in dates().filter {
            it < today && (foldedThrough == null || it > foldedThrough)
        }) {
            leisureCarried += leisureNet(load(date))
        }
        return leisureCarried
    }

    /** Returns [days] ending at the Tydl day containing [now], oldest-first, filling gaps. */
    fun loadRecent(
        days: Int,
        now: Long = System.currentTimeMillis(),
    ): List<DailyStats> {
        val today = TydlDay.of(now, rolloverHour())
        return io.github.serabin1.tydl.domain.StatsHistory.window(
            dates = dates(),
            lookup = { load(it) },
            today = today,
            days = days,
        )
    }

    private fun keyFor(date: DayKey) = "$PREFIX${date.value}"

    private fun loadLeisureCarried(): Int = prefs.getInt(KEY_LEISURE_CARRIED, 0)

    private fun loadLeisureFoldedThrough(): DayKey? =
        prefs
            .getString(KEY_LEISURE_FOLDED_THROUGH, null)
            ?.let { runCatching { DayKey.parse(it) }.getOrNull() }

    private fun leisureSpent(stats: DailyStats): Int = stats.leisureSessionMinutes.coerceAtLeast(0)

    private fun leisureNet(stats: DailyStats): Int = stats.leisureEarnedMinutes - leisureSpent(stats)

    private fun encode(stats: DailyStats): String =
        listOf(
            stats.checkedTasks.toString(),
            stats.allSessions.toString(),
            stats.focusMinutes.toString(),
            stats.extensionsCount.toString(),
            stats.extensionsMinutes.toString(),
            stats.unlocks.toString(),
            stats.sleepStart?.toString() ?: "-",
            stats.wakeTime?.toString() ?: "-",
            "-", // taskless slot removed; placeholder keeps pipe indices stable
            stats.taskCheckOffsBySessionHour.entries
                .sortedBy { it.key }
                .joinToString(";") { "${it.key}=${it.value}" },
            stats.leisureSessionMinutes.toString(),
            stats.leisureEarnedPoints.toString(),
        ).joinToString("|")

    private fun decode(
        raw: String?,
        date: DayKey,
    ): DailyStats? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split("|")
        return try {
            DailyStats(
                date = date,
                checkedTasks = parts.getOrNull(0)?.toInt() ?: 0,
                allSessions = parts.getOrNull(1)?.toInt() ?: 0,
                focusMinutes = parts.getOrNull(2)?.toInt() ?: 0,
                extensionsCount = parts.getOrNull(3)?.toInt() ?: 0,
                extensionsMinutes = parts.getOrNull(4)?.toInt() ?: 0,
                unlocks = parts.getOrNull(5)?.toInt() ?: 0,
                // Older records kept taskCheckOffsBySessionHour after the removed taskless slot at index 8.
                taskCheckOffsBySessionHour = decodeTaskCheckOffsBySessionHour(parts.getOrNull(9) ?: parts.getOrNull(8)),
                sleepStart = parts.getOrNull(6)?.takeIf { it != "-" }?.toLong(),
                wakeTime = parts.getOrNull(7)?.takeIf { it != "-" }?.toLong(),
                leisureSessionMinutes = parts.getOrNull(10)?.toInt() ?: 0,
                leisureEarnedPoints = parts.getOrNull(11)?.toInt() ?: 0,
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Task check-offs per wall-clock hour, as `hour=count` pairs; empty when nothing was recorded. */
    private fun decodeTaskCheckOffsBySessionHour(raw: String?): Map<Int, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw
            .split(";")
            .mapNotNull { pair ->
                val separator = pair.indexOf('=')
                if (separator < 0) return@mapNotNull null
                val hour = pair.substringBefore('=').toIntOrNull() ?: return@mapNotNull null
                hour to pair.substringAfter('=').toInt()
            }.toMap()
    }

    /** The wall-clock hour of an instant, used as the task check-off hour key. */
    private fun nowToHour(now: Long): Int =
        java.time.Instant
            .ofEpochMilli(now)
            .atZone(java.time.ZoneId.systemDefault())
            .hour

    private fun dateKey(at: Long): DayKey = TydlDay.key(at, rolloverHour())

    private companion object {
        const val PREFS = "tydl_daily_stats"
        const val PREFIX = "stats_"
        const val KEY_LEISURE_CARRIED = "leisure_carried_minutes"
        const val KEY_LEISURE_FOLDED_THROUGH = "leisure_folded_through"
    }
}
