package io.github.serabin1.tydl.data

import android.content.Context
import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DayKey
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

    /** Loads today's stats, or a fresh record when none exists yet. */
    fun loadToday(now: Long = System.currentTimeMillis()): DailyStats {
        val date = dateKey(now)
        return load(date)
    }

    /** Records that a session started today. */
    fun recordSessionStart(minutes: Int, now: Long = System.currentTimeMillis()) {
        val stats = loadToday(now).withSessionStarted(minutes)
        save(stats)
    }

    /** Records that an extension was applied today. */
    fun recordExtension(minutes: Int, now: Long = System.currentTimeMillis()) {
        val stats = loadToday(now).withExtensionAdded(minutes)
        save(stats)
    }

    /** Records that a task was completed today. */
    fun recordTaskDone(now: Long = System.currentTimeMillis()) {
        val stats = loadToday(now).withTaskDone()
        save(stats)
    }

    /** Records that an unlock was observed today. */
    fun recordUnlock(now: Long = System.currentTimeMillis()) {
        val stats = loadToday(now).withUnlock()
        save(stats)
    }

    /** Records sleep on the Tydl day it woke up in, even when detected after rollover. */
    fun recordSleep(sleepStart: Long, wakeTime: Long) {
        val stats = load(dateKey(wakeTime)).withSleep(sleepStart, wakeTime)
        save(stats)
    }

    /** Loads the stats for [date]. */
    fun load(date: DayKey): DailyStats {
        val raw = prefs.getString(keyFor(date), null)
        return decode(raw, date) ?: DailyStats.forDate(date)
    }

    /** Saves [stats] for its [date]. */
    fun save(stats: DailyStats) {
        prefs.edit().putString(keyFor(stats.date), encode(stats)).apply()
    }

    /** Clears all stats, or just one [date] when provided. */
    fun clear(date: DayKey? = null) {
        val editor = prefs.edit()
        if (date == null) {
            editor.clear()
        } else {
            editor.remove(keyFor(date))
        }
        editor.apply()
    }

    /** Removes the given [dates] in one commit, used by the auto-delete policy. */
    fun clearDates(dates: List<DayKey>) {
        if (dates.isEmpty()) return
        val editor = prefs.edit()
        dates.forEach { editor.remove(keyFor(it)) }
        editor.apply()
    }

    /** Returns every date that has stats stored. */
    fun dates(): List<DayKey> {
        return prefs.all.keys
            .filter { it.startsWith(PREFIX) }
            .mapNotNull { runCatching { DayKey.parse(it.removePrefix(PREFIX)) }.getOrNull() }
            .sorted()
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
        ).joinToString("|")
    }

    private fun decode(raw: String?, date: DayKey): DailyStats? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split("|")
        return try {
            DailyStats(
                date = date,
                tasksDone = parts[0].toInt(),
                sessions = parts[1].toInt(),
                totalMinutes = parts[2].toInt(),
                extensionsCount = parts[3].toInt(),
                extensionsMinutes = parts[4].toInt(),
                unlocks = parts[5].toInt(),
                sleepStart = parts[6].takeIf { it != "-" }?.toLong(),
                wakeTime = parts[7].takeIf { it != "-" }?.toLong(),
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun dateKey(at: Long): DayKey = TydlDay.key(at, rolloverHour())

    private companion object {
        const val PREFS = "tydl_daily_stats"
        const val PREFIX = "stats_"
    }
}
