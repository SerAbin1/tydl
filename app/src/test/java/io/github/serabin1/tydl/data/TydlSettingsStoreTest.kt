package io.github.serabin1.tydl.data

import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.SessionEndSound
import io.github.serabin1.tydl.domain.SessionSoundSetting
import io.github.serabin1.tydl.domain.Streak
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
    }

    @Test
    fun `every field round-trips through save and load`() {
        val ctx = FakeContext()
        val store = TydlSettingsStore(ctx)
        val settings =
            TydlSettings(
                vaultUri = "content://vault",
                filenameFormat = "YYYY-MM-DD",
                templateUri = "content://template",
                rolloverHour = 2,
                awayModeEnabled = true,
                homeLatitude = 12.34,
                homeLongitude = -56.78,
                radiusMeters = 750,
                dailyStatsEnabled = false,
                sleepTrackingEnabled = false,
                dailyStatsRetentionDays = 14,
                endOfDaySummaryEnabled = false,
                streakEnabled = false,
                streakThreshold = 7,
                streakReminderEnabled = true,
                streakReminderHour = 20,
                streakBaseline = Streak.Baseline(through = DayKey.parse("2026-11-22"), count = 4),
                habitGraphEnabled = false,
                quotesEnabled = false,
                leisureTimeEnabled = false,
                leisureTimeRatioPercent = 50,
                leisureCarryOverEnabled = false,
                focusEndSound = SessionSoundSetting(true, SessionEndSound.CLANG),
                leisureBreakEndSound = SessionSoundSetting(false, SessionEndSound.CHIME),
                lockInEndSound = SessionSoundSetting(true, SessionEndSound.ARPEGGIO),
                pauseEndNoSessionSound = SessionSoundSetting(false, SessionEndSound.CLANG),
                pauseEndWithSessionSound = SessionSoundSetting(true, SessionEndSound.CHIME),
            )

        store.save(settings)

        assertEquals(settings, store.load())
    }

    @Test
    fun `leisure carry over defaults to enabled`() {
        assertEquals(true, TydlSettingsStore(FakeContext()).load().leisureCarryOverEnabled)
    }

    @Test
    fun `each sound moment round-trips independently`() {
        val ctx = FakeContext()
        val store = TydlSettingsStore(ctx)
        val settings =
            TydlSettings(
                focusEndSound = SessionSoundSetting(true, SessionEndSound.ARPEGGIO),
                leisureBreakEndSound = SessionSoundSetting(false, SessionEndSound.CHIME),
                lockInEndSound = SessionSoundSetting(true, SessionEndSound.CLANG),
                pauseEndNoSessionSound = SessionSoundSetting(true, SessionEndSound.CHIME),
                pauseEndWithSessionSound = SessionSoundSetting(false, SessionEndSound.CLANG),
            )

        store.save(settings)
        val loaded = store.load()

        assertEquals(SessionSoundSetting(true, SessionEndSound.ARPEGGIO), loaded.focusEndSound)
        assertEquals(SessionSoundSetting(false, SessionEndSound.CHIME), loaded.leisureBreakEndSound)
        assertEquals(SessionSoundSetting(true, SessionEndSound.CLANG), loaded.lockInEndSound)
        assertEquals(SessionSoundSetting(true, SessionEndSound.CHIME), loaded.pauseEndNoSessionSound)
        assertEquals(SessionSoundSetting(false, SessionEndSound.CLANG), loaded.pauseEndWithSessionSound)
    }

    @Test
    fun `each reason minimum round-trips independently`() {
        val ctx = FakeContext()
        val store = TydlSettingsStore(ctx)
        val settings =
            TydlSettings(
                leisureReasonMinWords = 1,
                pauseReasonMinWords = 2,
                extensionReasonMinWords = 3,
                reflectionMinWords = 4,
            )

        store.save(settings)
        val loaded = store.load()

        assertEquals(1, loaded.leisureReasonMinWords)
        assertEquals(2, loaded.pauseReasonMinWords)
        assertEquals(3, loaded.extensionReasonMinWords)
        assertEquals(4, loaded.reflectionMinWords)
    }

    @Test
    fun `old shared reason and reflection keys are ignored`() {
        val ctx = FakeContext()
        prefs(ctx)
            .edit()
            .putInt("min_reason_words", 0)
            .putBoolean("done_text_required", false)
            .apply()

        val loaded = TydlSettingsStore(ctx).load()

        assertEquals(4, loaded.leisureReasonMinWords)
        assertEquals(4, loaded.pauseReasonMinWords)
        assertEquals(4, loaded.extensionReasonMinWords)
        assertEquals(1, loaded.reflectionMinWords)
    }

    @Test
    fun `retention off round-trips as null`() {
        val ctx = FakeContext()
        val store = TydlSettingsStore(ctx)

        store.save(TydlSettings(dailyStatsRetentionDays = null))

        assertNull(store.load().dailyStatsRetentionDays)
    }

    @Test
    fun `unparseable stored coordinates load as null`() {
        val ctx = FakeContext()
        prefs(ctx)
            .edit()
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
        prefs(ctx)
            .edit()
            .putString("auto_delete_weekend_day", "true")
            .putInt("daily_stats_retention_days", 14)
            .apply()
        val store = TydlSettingsStore(ctx)

        assertEquals(14, store.load().dailyStatsRetentionDays)
    }

    @Test
    fun `a stored retention of zero means off even with the legacy key present`() {
        val ctx = FakeContext()
        prefs(ctx)
            .edit()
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
