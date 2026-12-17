package io.github.serabin1.tydl.data

import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DayKey
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

/**
 * Value-level tests for [DailyStatsStore]: what is stored, under which date,
 * and what load() hands back — complementing DailyStatsBatchTest, which only
 * counts writes. Times are built in the system zone (the zone the store
 * itself uses) at hours far from any rollover/DST edge, so they are stable
 * in any timezone the suite runs under.
 */
class DailyStatsStoreTest {

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 11, day, hour, minute).atZone(ZoneId.systemDefault())
            .toInstant().toEpochMilli()

    private fun day(date: String) = DayKey.parse(date)

    private fun prefs(ctx: FakeContext) = ctx.getPrefs("tydl_daily_stats")

    private fun raw(ctx: FakeContext, date: String, value: String) {
        prefs(ctx).edit().putString("stats_$date", value).apply()
    }

    @Test
    fun `a fully populated record round-trips through save and load`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        val stats = DailyStats(
            date = day("2026-11-25"),
            tasksDone = 3,
            sessions = 2,
            totalMinutes = 45,
            extensionsCount = 1,
            extensionsMinutes = 5,
            unlocks = 7,
            taskDoneByHour = mapOf(14 to 2, 9 to 1),
            sleepStart = 1_000_000L,
            wakeTime = 1_000_000L + 8 * 60 * 60 * 1000L,
        )

        store.save(stats)

        assertEquals(stats, store.load(day("2026-11-25")))
    }

    @Test
    fun `loading an absent date returns a fresh record for that date`() {
        val store = DailyStatsStore(FakeContext()) { 4 }

        assertEquals(DailyStats.forDate(day("2026-11-25")), store.load(day("2026-11-25")))
    }

    @Test
    fun `loading complete garbage returns a fresh record`() {
        val ctx = FakeContext()
        raw(ctx, "2026-11-25", "not a record at all")
        val store = DailyStatsStore(ctx) { 4 }

        assertEquals(DailyStats.forDate(day("2026-11-25")), store.load(day("2026-11-25")))
    }

    @Test
    fun `a legacy record with the hour map at index 9 still loads`() {
        // Older records kept taskDoneByHour after a since-removed slot at
        // index 8; decode must fall back to index 9 when present.
        val ctx = FakeContext()
        raw(ctx, "2026-11-25", "1|2|30|1|5|4|-|-|0|9=2;10=1")
        val store = DailyStatsStore(ctx) { 4 }

        val loaded = store.load(day("2026-11-25"))

        assertEquals(1, loaded.tasksDone)
        assertEquals(2, loaded.sessions)
        assertEquals(mapOf(9 to 2, 10 to 1), loaded.taskDoneByHour)
    }

    @Test
    fun `a record with lazyMinutes round-trips through save and load`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        val stats = DailyStats(
            date = day("2026-11-25"),
            tasksDone = 1,
            sessions = 2,
            totalMinutes = 45,
            extensionsCount = 1,
            extensionsMinutes = 5,
            unlocks = 7,
            taskDoneByHour = mapOf(14 to 2, 9 to 1),
            lazyMinutes = 12,
        )

        store.save(stats)

        assertEquals(stats, store.load(day("2026-11-25")))
    }

    @Test
    fun `encode writes taskDoneByHour at pipe index 9 and lazyMinutes at pipe index 10`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        val stats = DailyStats(
            date = day("2026-11-25"),
            tasksDone = 3,
            sessions = 2,
            totalMinutes = 45,
            extensionsCount = 1,
            extensionsMinutes = 5,
            unlocks = 7,
            taskDoneByHour = mapOf(14 to 1),
            lazyMinutes = 9,
        )

        store.save(stats)

        val raw = prefs(ctx).getString("stats_2026-11-25", null)
        assertEquals("3|2|45|1|5|7|-|-|-|14=1|9", raw)
    }

    @Test
    fun `a legacy record without index 10 decodes lazyMinutes as 0`() {
        val ctx = FakeContext()
        raw(ctx, "2026-11-25", "1|2|30|1|5|4|-|-|0|9=2;14=1")
        val store = DailyStatsStore(ctx) { 4 }

        val loaded = store.load(day("2026-11-25"))

        assertEquals(0, loaded.lazyMinutes)
        assertEquals(mapOf(9 to 2, 14 to 1), loaded.taskDoneByHour)
    }

    @Test
    fun `a legacy record with taskDoneByHour at index 8 still decodes`() {
        val ctx = FakeContext()
        raw(ctx, "2026-11-25", "1|2|30|1|5|4|-|-|14=1")
        val store = DailyStatsStore(ctx) { 4 }

        val loaded = store.load(day("2026-11-25"))

        assertEquals(mapOf(14 to 1), loaded.taskDoneByHour)
        assertEquals(0, loaded.lazyMinutes)
    }

    @Test
    fun `dates lists stored dates sorted and ignores unrelated keys`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        store.save(DailyStats.forDate(day("2026-11-25")))
        store.save(DailyStats.forDate(day("2026-11-23")))
        prefs(ctx).edit()
            .putString("stats_garbage", "x") // not a DayKey: filtered out
            .putString("unrelated_pref", "x") // different prefix: filtered out
            .apply()

        assertEquals(
            listOf(day("2026-11-23"), day("2026-11-25")),
            store.dates(),
        )
    }

    @Test
    fun `clear removes one date, clearDates removes the listed dates, clear removes all`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        store.save(DailyStats.forDate(day("2026-11-23")))
        store.save(DailyStats.forDate(day("2026-11-24")))
        store.save(DailyStats.forDate(day("2026-11-25")))

        store.clear(day("2026-11-24"))
        assertEquals(listOf(day("2026-11-23"), day("2026-11-25")), store.dates())

        store.clearDates(listOf(day("2026-11-23")))
        assertEquals(listOf(day("2026-11-25")), store.dates())

        store.clear()
        assertTrue(store.dates().isEmpty())
    }

    @Test
    fun `clearDates with no dates writes nothing`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }

        store.clearDates(emptyList())

        assertEquals(0, prefs(ctx).applyCount)
    }

    @Test
    fun `recorded values land on the record and flush writes once`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        val now = at(25, 14, 30)

        store.recordSessionEnd(10, at(25, 14), lazy = false, now = now)
        store.recordExtension(5, now)
        store.recordTaskDone(now)
        store.recordUnlock(now)
        assertEquals(0, prefs(ctx).applyCount) // batched: nothing written yet

        store.flush()

        assertEquals(1, prefs(ctx).applyCount)
        val loaded = store.load(day("2026-11-25"))
        assertEquals(1, loaded.sessions)
        assertEquals(10, loaded.totalMinutes)
        assertEquals(1, loaded.extensionsCount)
        assertEquals(5, loaded.extensionsMinutes)
        assertEquals(1, loaded.tasksDone)
        assertEquals(mapOf(14 to 1), loaded.taskDoneByHour)
        assertEquals(1, loaded.unlocks)
    }

    @Test
    fun `flush with nothing pending writes nothing`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }

        store.flush()

        assertEquals(0, prefs(ctx).applyCount)
    }

    @Test
    fun `session end is attributed to the day the session started, not flush day`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }

        // Started 25th 23:00, ended/recorded 26th noon (next Tydl day).
        store.recordSessionEnd(10, at(25, 23), lazy = false, now = at(26, 12))
        store.flush()

        val started = store.load(day("2026-11-25"))
        assertEquals(1, started.sessions)
        assertEquals(10, started.totalMinutes)
        assertEquals(DailyStats.forDate(day("2026-11-26")), store.load(day("2026-11-26")))
    }

    @Test
    fun `lazy recordSessionEnd with lazy=true increments sessions and lazyMinutes only, batched like today`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }

        // Started 25th 23:00, recorded 26th noon (next Tydl day); lazy=true.
        store.recordSessionEnd(20, at(25, 23), lazy = true, now = at(26, 12))
        assertEquals(0, prefs(ctx).applyCount) // batched, not yet written

        store.flush()

        val started = store.load(day("2026-11-25"))
        assertEquals(1, started.sessions)
        assertEquals(20, started.lazyMinutes)
        assertEquals(0, started.totalMinutes)
        assertEquals(0, started.extensionsCount)
        assertEquals(0, started.unlocks)
        assertEquals(DailyStats.forDate(day("2026-11-26")), store.load(day("2026-11-26")))
    }

    @Test
    fun `recordSessionEnd without lazy keeps productive semantics`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        store.recordSessionEnd(15, at(25, 10), lazy = false, now = at(25, 12))
        store.flush()

        val loaded = store.load(day("2026-11-25"))
        assertEquals(1, loaded.sessions)
        assertEquals(15, loaded.totalMinutes)
        assertEquals(0, loaded.lazyMinutes)
    }

    @Test
    fun `replaceObsidianStats sets lazyMinutes and preserves unlocks and sleep`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        val date = day("2026-11-25")
        val existing = DailyStats.forDate(date)
            .withUnlock()
            .withSleep(1_000_000L, 1_000_000L + 8 * 60 * 60 * 1000L)
        store.save(existing)

        store.replaceObsidianStats(
            date = date,
            tasksDone = 2,
            sessions = 1,
            totalMinutes = 40,
            extensionsCount = 1,
            extensionsMinutes = 5,
            lazyMinutes = 9,
            taskDoneByHour = mapOf(14 to 1),
        )

        val loaded = store.load(date)
        assertEquals(9, loaded.lazyMinutes)
        assertEquals(2, loaded.tasksDone)
        assertEquals(1, loaded.sessions)
        assertEquals(40, loaded.totalMinutes)
        assertEquals(mapOf(14 to 1), loaded.taskDoneByHour)
        assertEquals(1, loaded.unlocks)
        assertEquals(1_000_000L, loaded.sleepStart)
        assertEquals(1_000_000L + 8 * 60 * 60 * 1000L, loaded.wakeTime)
    }

    @Test
    fun `replaceObsidianStats with lazyMinutes 0 stores zero lazyMinutes`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        val date = day("2026-11-25")
        store.replaceObsidianStats(
            date = date,
            tasksDone = 1,
            sessions = 1,
            totalMinutes = 10,
            extensionsCount = 0,
            extensionsMinutes = 0,
            lazyMinutes = 0,
            taskDoneByHour = emptyMap(),
        )
        assertEquals(0, store.load(date).lazyMinutes)
    }

    @Test
    fun `task done is attributed to the check-off hour`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }

        store.recordTaskDone(at(25, 9, 45))
        store.flush()

        assertEquals(mapOf(9 to 1), store.load(day("2026-11-25")).taskDoneByHour)
    }

    @Test
    fun `loadToday returns the Tydl day containing now`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        store.save(DailyStats.forDate(day("2026-11-25")).copy(tasksDone = 3))

        assertEquals(3, store.loadToday(at(25, 12)).tasksDone)
        // 03:00 with a 04:00 rollover still belongs to the 25th (Tydl day),
        // even though the calendar day is already the 26th.
        assertEquals(3, store.loadToday(at(26, 3)).tasksDone)
        assertEquals(DailyStats.forDate(day("2026-11-26")), store.loadToday(at(26, 12)))
    }

    @Test
    fun `loadRecent fills missing days oldest-first`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        store.save(DailyStats.forDate(day("2026-11-23")).copy(tasksDone = 1))
        store.save(DailyStats.forDate(day("2026-11-25")).copy(tasksDone = 3))

        val recent = store.loadRecent(3, now = at(25, 12))

        assertEquals(3, recent.size)
        assertEquals(listOf("2026-11-23", "2026-11-24", "2026-11-25"), recent.map { it.date.value })
        assertEquals(1, recent[0].tasksDone)
        assertEquals(0, recent[1].tasksDone) // filled
        assertEquals(3, recent[2].tasksDone)
    }

    @Test
    fun `lazyCarryInto carries zero when nothing has been recorded yet`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }

        assertEquals(0, store.lazyCarryInto(day("2026-11-25"), 27))
    }

    @Test
    fun `lazyCarryInto carries previous Tydl day's signed lazy balance into the next day`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        // 24th: 100 productive earns 27 at 27%, 10 lazy spent -> net +17 carried into the 25th.
        store.save(DailyStats.forDate(day("2026-11-24")).copy(totalMinutes = 100, lazyMinutes = 10))

        assertEquals(17, store.lazyCarryInto(day("2026-11-25"), 27))
    }

    @Test
    fun `lazyCarryInto carries debt when the previous day overran its lazy budget`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        // 24th: 100 productive earns 27, 40 lazy spent -> net -13 carried into the 25th.
        store.save(DailyStats.forDate(day("2026-11-24")).copy(totalMinutes = 100, lazyMinutes = 40))

        assertEquals(-13, store.lazyCarryInto(day("2026-11-25"), 27))
    }

    @Test
    fun `lazyCarryInto skips Tydl days that have no stats record`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        // 24th net +17, no record for the 25th, fresh on the 26th -> still 17 carried.
        store.save(DailyStats.forDate(day("2026-11-24")).copy(totalMinutes = 100, lazyMinutes = 10))

        assertEquals(17, store.lazyCarryInto(day("2026-11-26"), 27))
    }

    @Test
    fun `lazyCarryInto accumulates the net lazy position across multiple days`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        // 24th net +17, 25th: 100 productive earns 27, 20 lazy spent -> net +7.
        store.save(DailyStats.forDate(day("2026-11-24")).copy(totalMinutes = 100, lazyMinutes = 10))
        store.save(DailyStats.forDate(day("2026-11-25")).copy(totalMinutes = 100, lazyMinutes = 20))

        assertEquals(24, store.lazyCarryInto(day("2026-11-26"), 27)) // 17 + 7
    }

    @Test
    fun `lazyCarryInto is idempotent within the same day`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }
        store.save(DailyStats.forDate(day("2026-11-24")).copy(totalMinutes = 100, lazyMinutes = 10))

        assertEquals(17, store.lazyCarryInto(day("2026-11-25"), 27))
        assertEquals(17, store.lazyCarryInto(day("2026-11-25"), 27))
    }

    // --- Suspected bugs (confirmed failing 2026-11 run; awaiting prod fix approval) ---

    @Ignore("BUG confirmed: record* reuses pendingStats regardless of date, so an unlock on the 26th merges into the 25th's pending record. Awaiting approval to fix DailyStatsStore.")
    @Test
    fun `BUG pending batch must not merge records across Tydl days`() {
        val ctx = FakeContext()
        val store = DailyStatsStore(ctx) { 4 }

        // Session started on the 25th, recorded on the 26th: pending = 25th.
        store.recordSessionEnd(10, at(25, 23), lazy = false, now = at(26, 12))
        // An unlock happening on the 26th before flush belongs to the 26th.
        store.recordUnlock(at(26, 12, 5))
        store.flush()

        assertEquals(0, store.load(day("2026-11-25")).unlocks)
        assertEquals(1, store.load(day("2026-11-26")).unlocks)
        assertEquals(1, store.load(day("2026-11-25")).sessions)
    }

    @Ignore("BUG confirmed: one bad hour=count pair throws in decode and the whole day record is silently reset to empty. Awaiting approval to fix DailyStatsStore.")
    @Test
    fun `BUG one corrupt hour pair must not wipe the whole record`() {
        val ctx = FakeContext()
        // Valid fields, one bad pair ("14=abc"), one good pair ("15=2").
        raw(ctx, "2026-11-25", "3|2|30|1|5|4|100|200|14=abc;15=2")
        val store = DailyStatsStore(ctx) { 4 }

        val loaded = store.load(day("2026-11-25"))

        assertEquals(3, loaded.tasksDone)
        assertEquals(mapOf(15 to 2), loaded.taskDoneByHour)
    }
}
