package io.github.serabin1.tydl.data

import android.content.Context
import androidx.core.content.edit
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.DoneOutcome
import io.github.serabin1.tydl.domain.SessionEndSound
import io.github.serabin1.tydl.domain.SessionSoundMoment
import io.github.serabin1.tydl.domain.SessionSoundSetting
import io.github.serabin1.tydl.domain.Streak

/**
 * The Obsidian integration settings plus Tydl behaviour toggles. The tasks folder is picked once
 * via Android folder access; filename format and rollover hour are tunable per device.
 *
 * Behaviour toggles (away mode, daily stats, sleep) default to on so existing users
 * keep the current experience unless they opt out.
 */
data class TydlSettings(
    val vaultUri: String? = null,
    val filenameFormat: String = DEFAULT_FILENAME_FORMAT,
    val templateUri: String? = null,
    val rolloverHour: Int = DEFAULT_ROLLOVER_HOUR,
    val awayModeEnabled: Boolean = DEFAULT_AWAY_MODE,
    val homeLatitude: Double? = null,
    val homeLongitude: Double? = null,
    val radiusMeters: Int = DEFAULT_RADIUS_METERS,
    val dailyStatsEnabled: Boolean = DEFAULT_DAILY_STATS,
    val sleepTrackingEnabled: Boolean = DEFAULT_SLEEP,
    /** Rolling daily-stats retention in Tydl days (7 or 14); null/off keeps all history. */
    val dailyStatsRetentionDays: Int? = DEFAULT_DAILY_STATS_RETENTION_DAYS,
    // v3.0.0 productivity reminders and habit insights, each individually toggleable.
    val endOfDaySummaryEnabled: Boolean = DEFAULT_END_OF_DAY_SUMMARY,
    val streakEnabled: Boolean = DEFAULT_STREAK,
    val streakThreshold: Int = DEFAULT_STREAK_THRESHOLD,
    val streakReminderEnabled: Boolean = DEFAULT_STREAK_REMINDER_ENABLED,
    val streakReminderHour: Int = DEFAULT_STREAK_REMINDER_HOUR,
    val streakBaseline: Streak.Baseline? = null,
    val habitGraphEnabled: Boolean = DEFAULT_HABIT_GRAPH,
    val quotesEnabled: Boolean = DEFAULT_QUOTES,
    // v7 leisure time: the enabled toggle is the real opt-out; ratio is percent of
    // productive time (27 == 0.27) and is clamped/validated by LeisureTime later.
    val leisureTimeEnabled: Boolean = DEFAULT_LEISURE_TIME,
    val leisureTimeRatioPercent: Int = DEFAULT_LEISURE_TIME_RATIO_PERCENT,
    /** Whether each day's signed leisure balance carries into the next Tydl day. */
    val leisureCarryOverEnabled: Boolean = DEFAULT_LEISURE_CARRY_OVER_ENABLED,
    /** Maximum minutes per session grant (1-180, default 60). */
    val maxSessionMinutes: Int = DEFAULT_MAX_SESSION_MINUTES,
    /** Minimum words for a leisure-break reason (0 = optional, default 4). */
    val leisureReasonMinWords: Int = DEFAULT_MIN_REASON_WORDS,
    /** Minimum words for a manual-pause reason (0 = optional, default 4). */
    val pauseReasonMinWords: Int = DEFAULT_MIN_REASON_WORDS,
    /** Minimum words for a session-extension reason (0 = optional, default 4). */
    val extensionReasonMinWords: Int = DEFAULT_MIN_REASON_WORDS,
    /** Minimum words for the end-of-session reflection (0 = optional, default 1). */
    val reflectionMinWords: Int = DoneOutcome.DEFAULT_MIN_WORDS,
    /** Maximum number of extensions per session (1-5, default 2). */
    val maxExtensions: Int = DEFAULT_MAX_EXTENSIONS,
    /** Minutes for the quick pause escape hatch (1-10, default 1). */
    val quickPauseMinutes: Int = DEFAULT_QUICK_PAUSE_MINUTES,
    /** Minimum screen-off gap to count as sleep, in hours (1-8, default 3). */
    val minSleepGapHours: Int = DEFAULT_MIN_SLEEP_GAP_HOURS,
    /** Maximum minutes for a manual pause (1-480, default 180). */
    val pauseMaxMinutes: Int = DEFAULT_PAUSE_MAX_MINUTES,
    /** Play a short tick/cling at focus session end. */
    val focusEndSound: SessionSoundSetting = SessionSoundSetting(),
    /** Play a short tick/cling at leisure break end. */
    val leisureBreakEndSound: SessionSoundSetting = SessionSoundSetting(),
    /** Play a short tick/cling at lock-in session end. */
    val lockInEndSound: SessionSoundSetting = SessionSoundSetting(),
    /** Play a short tick/cling when a manual pause ends with no live session. */
    val pauseEndNoSessionSound: SessionSoundSetting = SessionSoundSetting(),
    /** Play a short tick/cling when a manual pause ends with a live session. */
    val pauseEndWithSessionSound: SessionSoundSetting = SessionSoundSetting(),
) {
    /** Leisure time is only enforced while daily stats provide the ledger. */
    val leisureGatingEnabled: Boolean
        get() = leisureTimeEnabled && dailyStatsEnabled

    /** Every per-moment sound choice; used by the settings UI and alarm resync. */
    val anySessionSoundEnabled: Boolean
        get() = SessionSoundMoment.entries.any { soundFor(it).enabled }

    fun soundFor(moment: SessionSoundMoment): SessionSoundSetting =
        when (moment) {
            SessionSoundMoment.FOCUS_SESSION_END -> focusEndSound
            SessionSoundMoment.LEISURE_BREAK_END -> leisureBreakEndSound
            SessionSoundMoment.LOCK_IN_END -> lockInEndSound
            SessionSoundMoment.PAUSE_END_NO_SESSION -> pauseEndNoSessionSound
            SessionSoundMoment.PAUSE_END_WITH_SESSION -> pauseEndWithSessionSound
        }

    fun withSound(
        moment: SessionSoundMoment,
        setting: SessionSoundSetting,
    ): TydlSettings =
        when (moment) {
            SessionSoundMoment.FOCUS_SESSION_END -> copy(focusEndSound = setting)
            SessionSoundMoment.LEISURE_BREAK_END -> copy(leisureBreakEndSound = setting)
            SessionSoundMoment.LOCK_IN_END -> copy(lockInEndSound = setting)
            SessionSoundMoment.PAUSE_END_NO_SESSION -> copy(pauseEndNoSessionSound = setting)
            SessionSoundMoment.PAUSE_END_WITH_SESSION -> copy(pauseEndWithSessionSound = setting)
        }

    companion object {
        const val DEFAULT_FILENAME_FORMAT = "DD-MM-YYYY"
        const val DEFAULT_ROLLOVER_HOUR = 4

        const val DEFAULT_AWAY_MODE = false
        const val DEFAULT_RADIUS_METERS = 300
        const val DEFAULT_DAILY_STATS = true
        const val DEFAULT_SLEEP = true
        val DEFAULT_DAILY_STATS_RETENTION_DAYS: Int? = null

        // v3.0.0: productivity reminders and habit insights, individually toggleable.
        const val DEFAULT_END_OF_DAY_SUMMARY = true
        const val DEFAULT_STREAK = true
        const val DEFAULT_STREAK_THRESHOLD = 1
        const val DEFAULT_STREAK_REMINDER_ENABLED = false
        const val DEFAULT_STREAK_REMINDER_HOUR = 21
        const val DEFAULT_HABIT_GRAPH = true
        const val DEFAULT_QUOTES = true

        const val DEFAULT_LEISURE_TIME = true
        const val DEFAULT_LEISURE_TIME_RATIO_PERCENT = 27
        const val DEFAULT_LEISURE_CARRY_OVER_ENABLED = true
        const val DEFAULT_MAX_SESSION_MINUTES = 60
        const val DEFAULT_MIN_REASON_WORDS = 4
        const val DEFAULT_MAX_EXTENSIONS = 2
        const val DEFAULT_QUICK_PAUSE_MINUTES = 1
        const val DEFAULT_MIN_SLEEP_GAP_HOURS = 3
        const val DEFAULT_PAUSE_MAX_MINUTES = 180

        fun defaults() = TydlSettings()
    }
}

/** Persists the Obsidian integration settings. The defaults live in [TydlSettings]. */
class TydlSettingsStore(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): TydlSettings =
        TydlSettings(
            vaultUri = prefs.getString(KEY_VAULT_URI, null),
            filenameFormat =
                prefs.getString(KEY_FILENAME_FORMAT, TydlSettings.DEFAULT_FILENAME_FORMAT)
                    ?: TydlSettings.DEFAULT_FILENAME_FORMAT,
            templateUri = prefs.getString(KEY_TEMPLATE_URI, null),
            rolloverHour = prefs.getInt(KEY_ROLLOVER_HOUR, TydlSettings.DEFAULT_ROLLOVER_HOUR),
            awayModeEnabled = prefs.getBoolean(KEY_AWAY_MODE, TydlSettings.DEFAULT_AWAY_MODE),
            homeLatitude = prefs.getString(KEY_HOME_LAT, null)?.toDoubleOrNull(),
            homeLongitude = prefs.getString(KEY_HOME_LON, null)?.toDoubleOrNull(),
            radiusMeters = prefs.getInt(KEY_RADIUS, TydlSettings.DEFAULT_RADIUS_METERS),
            dailyStatsEnabled = prefs.getBoolean(KEY_DAILY_STATS, TydlSettings.DEFAULT_DAILY_STATS),
            sleepTrackingEnabled = prefs.getBoolean(KEY_SLEEP, TydlSettings.DEFAULT_SLEEP),
            dailyStatsRetentionDays = loadRetentionDays(),
            endOfDaySummaryEnabled = prefs.getBoolean(KEY_END_OF_DAY_SUMMARY, TydlSettings.DEFAULT_END_OF_DAY_SUMMARY),
            streakEnabled = prefs.getBoolean(KEY_STREAK, TydlSettings.DEFAULT_STREAK),
            streakThreshold =
                prefs
                    .getInt(KEY_STREAK_THRESHOLD, TydlSettings.DEFAULT_STREAK_THRESHOLD)
                    .coerceAtLeast(1),
            streakReminderEnabled =
                prefs.getBoolean(
                    KEY_STREAK_REMINDER_ENABLED,
                    TydlSettings.DEFAULT_STREAK_REMINDER_ENABLED,
                ),
            streakReminderHour =
                prefs
                    .getInt(KEY_STREAK_REMINDER_HOUR, TydlSettings.DEFAULT_STREAK_REMINDER_HOUR)
                    .coerceIn(0, 23),
            streakBaseline = loadStreakBaseline(),
            habitGraphEnabled = prefs.getBoolean(KEY_HABIT_GRAPH, TydlSettings.DEFAULT_HABIT_GRAPH),
            quotesEnabled = prefs.getBoolean(KEY_QUOTES, TydlSettings.DEFAULT_QUOTES),
            leisureTimeEnabled = prefs.getBoolean(KEY_LEISURE_TIME_ENABLED, TydlSettings.DEFAULT_LEISURE_TIME),
            leisureTimeRatioPercent = prefs.getInt(KEY_LEISURE_TIME_RATIO_PERCENT, TydlSettings.DEFAULT_LEISURE_TIME_RATIO_PERCENT),
            leisureCarryOverEnabled =
                prefs.getBoolean(KEY_LEISURE_CARRY_OVER_ENABLED, TydlSettings.DEFAULT_LEISURE_CARRY_OVER_ENABLED),
            maxSessionMinutes = prefs.getInt(KEY_MAX_SESSION_MINUTES, TydlSettings.DEFAULT_MAX_SESSION_MINUTES),
            leisureReasonMinWords =
                prefs.getInt(KEY_LEISURE_REASON_MIN_WORDS, TydlSettings.DEFAULT_MIN_REASON_WORDS),
            pauseReasonMinWords =
                prefs.getInt(KEY_PAUSE_REASON_MIN_WORDS, TydlSettings.DEFAULT_MIN_REASON_WORDS),
            extensionReasonMinWords =
                prefs.getInt(KEY_EXTENSION_REASON_MIN_WORDS, TydlSettings.DEFAULT_MIN_REASON_WORDS),
            reflectionMinWords =
                prefs.getInt(KEY_REFLECTION_MIN_WORDS, DoneOutcome.DEFAULT_MIN_WORDS),
            maxExtensions = prefs.getInt(KEY_MAX_EXTENSIONS, TydlSettings.DEFAULT_MAX_EXTENSIONS),
            quickPauseMinutes = prefs.getInt(KEY_QUICK_PAUSE_MINUTES, TydlSettings.DEFAULT_QUICK_PAUSE_MINUTES),
            minSleepGapHours = prefs.getInt(KEY_MIN_SLEEP_GAP_HOURS, TydlSettings.DEFAULT_MIN_SLEEP_GAP_HOURS),
            pauseMaxMinutes = prefs.getInt(KEY_PAUSE_MAX_MINUTES, TydlSettings.DEFAULT_PAUSE_MAX_MINUTES),
            focusEndSound = loadSound(SessionSoundMoment.FOCUS_SESSION_END),
            leisureBreakEndSound = loadSound(SessionSoundMoment.LEISURE_BREAK_END),
            lockInEndSound = loadSound(SessionSoundMoment.LOCK_IN_END),
            pauseEndNoSessionSound = loadSound(SessionSoundMoment.PAUSE_END_NO_SESSION),
            pauseEndWithSessionSound = loadSound(SessionSoundMoment.PAUSE_END_WITH_SESSION),
        )

    /**
     * A legacy weekend-wipe opt-in becomes a 7-day rolling window. Off stays the default, so
     * upgrading never silently deletes existing history.
     */
    private fun loadRetentionDays(): Int? =
        if (prefs.contains(KEY_RETENTION_DAYS)) {
            prefs.getInt(KEY_RETENTION_DAYS, 0).takeIf { it > 0 }
        } else if (prefs.getString(KEY_AUTO_DELETE_WEEKEND_DAY, null) != null) {
            7
        } else {
            null
        }

    private fun loadSound(moment: SessionSoundMoment): SessionSoundSetting =
        SessionSoundSetting(
            enabled = prefs.getBoolean("${moment.key}_enabled", false),
            sound = SessionEndSound.fromKey(prefs.getString("${moment.key}_choice", null)),
        )

    fun save(settings: TydlSettings) {
        prefs.edit {
            putString(KEY_VAULT_URI, settings.vaultUri)
            putString(KEY_FILENAME_FORMAT, settings.filenameFormat)
            putString(KEY_TEMPLATE_URI, settings.templateUri)
            putInt(KEY_ROLLOVER_HOUR, settings.rolloverHour)
            putBoolean(KEY_AWAY_MODE, settings.awayModeEnabled)
            putString(KEY_HOME_LAT, settings.homeLatitude?.toString())
            putString(KEY_HOME_LON, settings.homeLongitude?.toString())
            putInt(KEY_RADIUS, settings.radiusMeters)
            putBoolean(KEY_DAILY_STATS, settings.dailyStatsEnabled)
            putBoolean(KEY_SLEEP, settings.sleepTrackingEnabled)
            putInt(KEY_RETENTION_DAYS, settings.dailyStatsRetentionDays ?: 0)
            remove(KEY_AUTO_DELETE_WEEKEND_DAY) // migrated on load; never re-applied after save
            putBoolean(KEY_END_OF_DAY_SUMMARY, settings.endOfDaySummaryEnabled)
            putBoolean(KEY_STREAK, settings.streakEnabled)
            putInt(KEY_STREAK_THRESHOLD, settings.streakThreshold)
            putBoolean(KEY_STREAK_REMINDER_ENABLED, settings.streakReminderEnabled)
            putInt(KEY_STREAK_REMINDER_HOUR, settings.streakReminderHour)
            val baseline = settings.streakBaseline
            if (baseline == null) {
                remove(KEY_STREAK_BASELINE_DATE)
                remove(KEY_STREAK_BASELINE_COUNT)
            } else {
                putString(KEY_STREAK_BASELINE_DATE, baseline.through.value)
                putInt(KEY_STREAK_BASELINE_COUNT, baseline.count)
            }
            putBoolean(KEY_HABIT_GRAPH, settings.habitGraphEnabled)
            putBoolean(KEY_QUOTES, settings.quotesEnabled)
            putBoolean(KEY_LEISURE_TIME_ENABLED, settings.leisureTimeEnabled)
            putInt(KEY_LEISURE_TIME_RATIO_PERCENT, settings.leisureTimeRatioPercent)
            putBoolean(KEY_LEISURE_CARRY_OVER_ENABLED, settings.leisureCarryOverEnabled)
            putInt(KEY_MAX_SESSION_MINUTES, settings.maxSessionMinutes)
            putInt(KEY_LEISURE_REASON_MIN_WORDS, settings.leisureReasonMinWords)
            putInt(KEY_PAUSE_REASON_MIN_WORDS, settings.pauseReasonMinWords)
            putInt(KEY_EXTENSION_REASON_MIN_WORDS, settings.extensionReasonMinWords)
            putInt(KEY_REFLECTION_MIN_WORDS, settings.reflectionMinWords)
            putInt(KEY_MAX_EXTENSIONS, settings.maxExtensions)
            putInt(KEY_QUICK_PAUSE_MINUTES, settings.quickPauseMinutes)
            putInt(KEY_MIN_SLEEP_GAP_HOURS, settings.minSleepGapHours)
            putInt(KEY_PAUSE_MAX_MINUTES, settings.pauseMaxMinutes)
            for (moment in SessionSoundMoment.entries) {
                val setting = settings.soundFor(moment)
                putBoolean("${moment.key}_enabled", setting.enabled)
                putString("${moment.key}_choice", setting.sound.key)
            }
        }
    }

    /** Runtime coordination flag: the exact alarm already clanged for this expiry episode. */
    fun isSessionEndSounded(): Boolean = prefs.getBoolean(KEY_SESSION_END_SOUNDED, false)

    fun markSessionEndSounded() = prefs.edit { putBoolean(KEY_SESSION_END_SOUNDED, true) }

    fun resetSessionEndSounded() = prefs.edit { putBoolean(KEY_SESSION_END_SOUNDED, false) }

    /** Runtime coordination flag: the exact alarm already clanged for this pause. */
    fun isPauseEndSounded(): Boolean = prefs.getBoolean(KEY_PAUSE_END_SOUNDED, false)

    fun markPauseEndSounded() = prefs.edit { putBoolean(KEY_PAUSE_END_SOUNDED, true) }

    fun resetPauseEndSounded() = prefs.edit { putBoolean(KEY_PAUSE_END_SOUNDED, false) }

    private fun loadStreakBaseline(): Streak.Baseline? {
        val through =
            prefs
                .getString(KEY_STREAK_BASELINE_DATE, null)
                ?.let { raw -> runCatching { DayKey.parse(raw) }.getOrNull() }
                ?: return null
        return Streak.Baseline(
            through = through,
            count = prefs.getInt(KEY_STREAK_BASELINE_COUNT, 0),
        )
    }

    private companion object {
        const val PREFS = "tydl_obsidian"
        const val KEY_VAULT_URI = "vault_uri"
        const val KEY_FILENAME_FORMAT = "filename_format"
        const val KEY_TEMPLATE_URI = "template_uri"
        const val KEY_ROLLOVER_HOUR = "rollover_hour"
        const val KEY_AWAY_MODE = "away_mode"
        const val KEY_HOME_LAT = "home_lat"
        const val KEY_HOME_LON = "home_lon"
        const val KEY_RADIUS = "radius_meters"
        const val KEY_DAILY_STATS = "daily_stats"
        const val KEY_SLEEP = "sleep_tracking"
        const val KEY_RETENTION_DAYS = "daily_stats_retention_days"
        const val KEY_AUTO_DELETE_WEEKEND_DAY = "auto_delete_weekend_day" // legacy, read for migration only
        const val KEY_END_OF_DAY_SUMMARY = "end_of_day_summary"
        const val KEY_STREAK = "streak"
        const val KEY_STREAK_THRESHOLD = "streak_threshold"
        const val KEY_STREAK_REMINDER_ENABLED = "streak_reminder_enabled"
        const val KEY_STREAK_REMINDER_HOUR = "streak_reminder_hour"
        const val KEY_STREAK_BASELINE_DATE = "streak_baseline_date"
        const val KEY_STREAK_BASELINE_COUNT = "streak_baseline_count"
        const val KEY_HABIT_GRAPH = "habit_graph"
        const val KEY_QUOTES = "quotes"
        const val KEY_LEISURE_TIME_ENABLED = "leisure_time_enabled"
        const val KEY_LEISURE_TIME_RATIO_PERCENT = "leisure_time_ratio_percent"
        const val KEY_LEISURE_CARRY_OVER_ENABLED = "leisure_carry_over_enabled"
        const val KEY_MAX_SESSION_MINUTES = "max_session_minutes"
        const val KEY_LEISURE_REASON_MIN_WORDS = "leisure_reason_min_words"
        const val KEY_PAUSE_REASON_MIN_WORDS = "pause_reason_min_words"
        const val KEY_EXTENSION_REASON_MIN_WORDS = "extension_reason_min_words"
        const val KEY_REFLECTION_MIN_WORDS = "reflection_min_words"
        const val KEY_MAX_EXTENSIONS = "max_extensions"
        const val KEY_QUICK_PAUSE_MINUTES = "quick_pause_minutes"
        const val KEY_MIN_SLEEP_GAP_HOURS = "min_sleep_gap_hours"
        const val KEY_PAUSE_MAX_MINUTES = "pause_max_minutes"
        const val KEY_SESSION_END_SOUNDED = "session_end_sounded"
        const val KEY_PAUSE_END_SOUNDED = "pause_end_sounded"
    }
}
