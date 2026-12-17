package io.github.serabin1.tydl.data

import android.content.Context
import androidx.core.content.edit
import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.LazyTime
import io.github.serabin1.tydl.domain.TydlDay

/**
 * Persists [DailyStats] per Tydl day in SharedPreferences. One record per date, never parsed from
 * Obsidian notes, so it survives deleted weekly notes.
 *
 * The rollover hour is supplied by the caller (read fresh from settings on every lookup), so all
 * records use the same day boundary as daily notes. Serialisation is a single pipe-delimited
 * string per date, so there are no extra dependencies and no JSON library.
 */
class DailyStatsStore(
    context: Context,
    private val rolloverHour: () -> Int,
) {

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
     * crosses the rollover boundary counts toward the day it began. The session counts as
     * productive (minutes go to [DailyStats.totalMinutes]) unless [lazy] is set, in which case the
     * minutes go to [DailyStats.lazyMinutes] instead.
     */
    fun recordSessionEnd(
        actualMinutes: Int,
        sessionStartedAt: Long,
        lazy: Boolean,
        now: Long = System.currentTimeMillis(),
    ) {
        val date = TydlDay.key(sessionStartedAt, rolloverHour())
        val stats = pendingStats ?: load(date)
        pendingStats = if (lazy) {
            stats.withLazySessionEnded(actualMinutes)
        } else {
            stats.withSessionStarted(actualMinutes)
        }
    }

    /** Records that an extension was applied today. */
    fun recordExtension(minutes: Int, now: Long = System.currentTimeMillis()) {
        val stats = pendingStats ?: loadToday(now)
        pendingStats = stats.withExtensionAdded(minutes)
    }

    /** Records that a task was completed today, at the wall-clock hour of the check-off. */
    fun recordTaskDone(now: Long = System.currentTimeMillis()) {
        val stats = pendingStats ?: loadToday(now)
        pendingStats = stats.withTaskDone().withTaskDoneAtHour(nowToHour(now))
    }

    /**
     * Replaces Obsidian-owned stats for [date], preserving Tydl-owned fields (unlocks, sleep),
     * including [DailyStats.lazyMinutes].
     */
    fun replaceObsidianStats(
        date: DayKey,
        tasksDone: Int,
        sessions: Int,
        totalMinutes: Int,
        extensionsCount: Int,
        extensionsMinutes: Int,
        lazyMinutes: Int,
        taskDoneByHour: Map<Int, Int>,
    ) {
        save(
            load(date).copy(
                tasksDone = tasksDone,
                sessions = sessions,
                totalMinutes = totalMinutes,
                extensionsCount = extensionsCount,
                extensionsMinutes = extensionsMinutes,
                lazyMinutes = lazyMinutes,
                taskDoneByHour = taskDoneByHour,
            ),
        )
    }

    /** Records that an unlock was observed today. */
    fun recordUnlock(now: Long = System.currentTimeMillis()) {
        val stats = pendingStats ?: loadToday(now)
        pendingStats = stats.withUnlock()
    }

    /** Records sleep on the Tydl day it woke up in, even when detected after rollover. */
    fun recordSleep(sleepStart: Long, wakeTime: Long) {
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

    /** Removes the given [dates] in one commit, used by the auto-delete policy. */
    fun clearDates(dates: List<DayKey>) {
        if (dates.isEmpty()) return
        prefs.edit { dates.forEach { remove(keyFor(it)) } }
    }

    /** Returns every date that has stats stored. */
    fun dates(): List<DayKey> {
        return prefs.all.keys
            .filter { it.startsWith(PREFIX) }
            .mapNotNull { runCatching { DayKey.parse(it.removePrefix(PREFIX)) }.getOrNull() }
            .sorted()
    }

    /**
     * The signed lazy-time balance carried into [today], advancing through any Tydl days skipped
     * since the balance was last advanced. Days without a stats record contribute zero net, so a
     * day with no activity neither adds nor subtracts from the carried balance.
     *
     * The result excludes [today]'s own stats — callers add today's earned/spent on top. This is
     * what makes lazy time carry over to the next Tydl day instead of resetting at rollover hour.
     */
    fun lazyCarryInto(today: DayKey, ratioPercent: Int): Int {
        val (balance, completedDay) = lazyCarryState()
        val start = completedDay?.let { DayKey.of(it.toLocalDate().plusDays(1)) }
        val foldFrom = if (start == null) dates().filter { it < today }.minOrNull() else start
        val yesterday = DayKey.of(today.toLocalDate().minusDays(1))
        var b = balance
        dates().filter { date ->
            val f = foldFrom ?: return@filter false
            date in f..yesterday
        }.forEach { date ->
            val s = load(date)
            b += LazyTime.earnedMinutes(s.totalMinutes, ratioPercent) - s.lazyMinutes.coerceAtLeast(0)
        }
        saveLazyCarryState(b, yesterday)
        return b
    }

    /** Returns [days] ending at the Tydl day containing [now], oldest-first, filling gaps. */
    fun loadRecent(days: Int, now: Long = System.currentTimeMillis()): List<DailyStats> {
        val today = TydlDay.of(now, rolloverHour())
        return io.github.serabin1.tydl.domain.StatsHistory.window(
            dates = dates(),
            lookup = { load(it) },
            today = today,
            days = days,
        )
    }

    private fun keyFor(date: DayKey) = "$PREFIX${date.value}"

    private fun lazyCarryState(): Pair<Int, DayKey?> =
        prefs.getInt(LAZY_CARRY_BALANCE, 0) to
            prefs.getString(LAZY_CARRY_DAY, null)?.let { DayKey.parse(it) }

    private fun saveLazyCarryState(balance: Int, day: DayKey) {
        prefs.edit { putInt(LAZY_CARRY_BALANCE, balance); putString(LAZY_CARRY_DAY, day.value) }
    }

    private fun encode(stats: DailyStats): String {
        return listOf(
            stats.tasksDone.toString(),
            stats.sessions.toString(),
            stats.totalMinutes.toString(),
            stats.extensionsCount.toString(),
            stats.extensionsMinutes.toString(),
            stats.unlocks.toString(),
            stats.sleepStart?.toString() ?: "-",
            stats.wakeTime?.toString() ?: "-",
            "-", // taskless slot removed; placeholder keeps pipe indices stable
            stats.taskDoneByHour.entries.sortedBy { it.key }
                .joinToString(";") { "${it.key}=${it.value}" },
            stats.lazyMinutes.toString(),
        ).joinToString("|")
    }

    private fun decode(raw: String?, date: DayKey): DailyStats? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split("|")
        return try {
            DailyStats(
                date = date,
                tasksDone = parts.getOrNull(0)?.toInt() ?: 0,
                sessions = parts.getOrNull(1)?.toInt() ?: 0,
                totalMinutes = parts.getOrNull(2)?.toInt() ?: 0,
                extensionsCount = parts.getOrNull(3)?.toInt() ?: 0,
                extensionsMinutes = parts.getOrNull(4)?.toInt() ?: 0,
                unlocks = parts.getOrNull(5)?.toInt() ?: 0,
                // Older records kept taskDoneByHour after the removed taskless slot at index 8.
                taskDoneByHour = decodeTaskDoneByHour(parts.getOrNull(9) ?: parts.getOrNull(8)),
                sleepStart = parts.getOrNull(6)?.takeIf { it != "-" }?.toLong(),
                wakeTime = parts.getOrNull(7)?.takeIf { it != "-" }?.toLong(),
                lazyMinutes = parts.getOrNull(10)?.toInt() ?: 0,
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Task check-offs per wall-clock hour, as `hour=count` pairs; empty when nothing was recorded. */
    private fun decodeTaskDoneByHour(raw: String?): Map<Int, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(";").mapNotNull { pair ->
            val separator = pair.indexOf('=')
            if (separator < 0) return@mapNotNull null
            val hour = pair.substringBefore('=').toIntOrNull() ?: return@mapNotNull null
            hour to pair.substringAfter('=').toInt()
        }.toMap()
    }

    /** The wall-clock hour of an instant, used as the task check-off hour key. */
    private fun nowToHour(now: Long): Int =
        java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).hour


    private fun dateKey(at: Long): DayKey = TydlDay.key(at, rolloverHour())

    private companion object {
        const val PREFS = "tydl_daily_stats"
        const val PREFIX = "stats_"
        const val LAZY_CARRY_BALANCE = "lazy_carry_balance"
        const val LAZY_CARRY_DAY = "lazy_carry_day"
    }
}
