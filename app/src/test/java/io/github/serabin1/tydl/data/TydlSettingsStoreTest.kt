package io.github.serabin1.tydl.data

import io.github.serabin1.tydl.domain.obsidian.TaskGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TydlSettingsStoreTest {

    private fun prefs(ctx: FakeContext) = ctx.getPrefs("tydl_obsidian")

    @Test
    fun `empty prefs load the defaults`() {
        val store = TydlSettingsStore(FakeContext())

        assertEquals(TydlSettings(), store.load())
        assertEquals(TydlSettings.defaults(), store.load())

        // v7 lazy time: enabled by default, ratio default 27 (0.27).
        val loaded = store.load()
        assertEquals(true, loaded.lazyTimeEnabled)
        assertEquals(27, loaded.lazyTimeRatioPercent)
    }

    @Test
    fun `every field round-trips through save and load`() {
        val ctx = FakeContext()
        val store = TydlSettingsStore(ctx)
        val settings = TydlSettings(
            vaultUri = "content://vault",
            filenameFormat = "YYYY-MM-DD",
            templateUri = "content://template",
            rolloverHour = 2,
            taskGate = TaskGate.MIXED,
            randomButtonEnabled = true,
            awayModeEnabled = true,
            homeLatitude = 12.34,
            homeLongitude = -56.78,
            radiusMeters = 750,
            dailyStatsEnabled = false,
            sleepTrackingEnabled = false,
            dailyStatsRetentionDays = 14,
            deadSlotsEnabled = false,
            endOfDaySummaryEnabled = false,
            streakEnabled = false,
            habitGraphEnabled = false,
            quotesEnabled = false,
            lazyTimeEnabled = false,
            lazyTimeRatioPercent = 50,
        )

        store.save(settings)

        assertEquals(settings, store.load())
    }

    @Test
    fun `retention off round-trips as null`() {
        val ctx = FakeContext()
        val store = TydlSettingsStore(ctx)

        store.save(TydlSettings(dailyStatsRetentionDays = null))

        assertNull(store.load().dailyStatsRetentionDays)
    }

    @Test
    fun `an unknown stored task gate falls back to the default`() {
        val ctx = FakeContext()
        prefs(ctx).edit().putString("task_gate", "NOPE").apply()
        val store = TydlSettingsStore(ctx)

        assertEquals(TydlSettings.DEFAULT_TASK_GATE, store.load().taskGate)
    }

    @Test
    fun `unparseable stored coordinates load as null`() {
        val ctx = FakeContext()
        prefs(ctx).edit()
            .putString("home_lat", "abc")
            .putString("home_lon", "1.2.3")
            .apply()
        val store = TydlSettingsStore(ctx)

        val loaded = store.load()

        assertNull(loaded.homeLatitude)
        assertNull(loaded.homeLongitude)
    }

    @Test
    fun `legacy weekend-wipe opt-in migrates to a 7-day retention`() {
        val ctx = FakeContext()
        prefs(ctx).edit().putString("auto_delete_weekend_day", "true").apply()
        val store = TydlSettingsStore(ctx)

        assertEquals(7, store.load().dailyStatsRetentionDays)
    }

    @Test
    fun `a stored retention value wins over the legacy key`() {
        val ctx = FakeContext()
        prefs(ctx).edit()
            .putString("auto_delete_weekend_day", "true")
            .putInt("daily_stats_retention_days", 14)
            .apply()
        val store = TydlSettingsStore(ctx)

        assertEquals(14, store.load().dailyStatsRetentionDays)
    }

    @Test
    fun `a stored retention of zero means off even with the legacy key present`() {
        val ctx = FakeContext()
        prefs(ctx).edit()
            .putString("auto_delete_weekend_day", "true")
            .putInt("daily_stats_retention_days", 0)
            .apply()
        val store = TydlSettingsStore(ctx)

        assertNull(store.load().dailyStatsRetentionDays)
    }

    @Test
    fun `saving removes the legacy weekend key so it cannot re-migrate`() {
        val ctx = FakeContext()
        prefs(ctx).edit().putString("auto_delete_weekend_day", "true").apply()
        val store = TydlSettingsStore(ctx)

        store.save(TydlSettings())

        assertFalse(prefs(ctx).contains("auto_delete_weekend_day"))
        // And the migrated 7 is not resurrected: defaults keep retention off.
        assertNull(store.load().dailyStatsRetentionDays)
    }
}
