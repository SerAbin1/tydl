package io.github.serabin1.tydl.data

import android.content.Context
import io.github.serabin1.tydl.domain.obsidian.TaskGate

/**
 * The Obsidian integration settings plus Tydl behaviour toggles. The tasks folder is picked once
 * via Android folder access; filename format, rollover hour, and task gate are tunable per device.
 *
 * Behaviour toggles (away mode, daily stats, sleep) default to on so existing users
 * keep the current experience unless they opt out. The Random button is opt-in and starts off.
 */
data class TydlSettings(
    val vaultUri: String? = null,
    val filenameFormat: String = DEFAULT_FILENAME_FORMAT,
    val templateUri: String? = null,
    val rolloverHour: Int = DEFAULT_ROLLOVER_HOUR,
    val taskGate: TaskGate = DEFAULT_TASK_GATE,
    val randomButtonEnabled: Boolean = DEFAULT_RANDOM_BUTTON,
    val awayModeEnabled: Boolean = DEFAULT_AWAY_MODE,
    val homeLatitude: Double? = null,
    val homeLongitude: Double? = null,
    val radiusMeters: Int = DEFAULT_RADIUS_METERS,
    val dailyStatsEnabled: Boolean = DEFAULT_DAILY_STATS,
    val sleepTrackingEnabled: Boolean = DEFAULT_SLEEP,
    /** Rolling daily-stats retention in Tydl days (7 or 14); null/off keeps all history. */
    val dailyStatsRetentionDays: Int? = DEFAULT_DAILY_STATS_RETENTION_DAYS,
    // v3.0.0 productivity reminders and habit insights, each individually toggleable.
    val idleRemindersEnabled: Boolean = DEFAULT_IDLE_REMINDERS,
    val idleThresholdMinutes: Int = DEFAULT_IDLE_THRESHOLD_MINUTES,
    val idleRepeatIntervalMinutes: Int = DEFAULT_IDLE_REPEAT_INTERVAL_MINUTES,
    val behindScheduleEnabled: Boolean = DEFAULT_BEHIND_SCHEDULE,
    val deadSlotsEnabled: Boolean = DEFAULT_DEAD_SLOTS,
    val goodCallEnabled: Boolean = DEFAULT_GOOD_CALL,
    val endOfDaySummaryEnabled: Boolean = DEFAULT_END_OF_DAY_SUMMARY,
    val streakEnabled: Boolean = DEFAULT_STREAK,
    val habitGraphEnabled: Boolean = DEFAULT_HABIT_GRAPH,
    val streakThreshold: Int = DEFAULT_STREAK_THRESHOLD,
) {
    companion object {
        const val DEFAULT_FILENAME_FORMAT = "DD-MM-YYYY"
        const val DEFAULT_ROLLOVER_HOUR = 4
        val DEFAULT_TASK_GATE = TaskGate.HARD
        const val DEFAULT_RANDOM_BUTTON = false

        const val DEFAULT_AWAY_MODE = false
        const val DEFAULT_RADIUS_METERS = 300
        const val DEFAULT_DAILY_STATS = true
        const val DEFAULT_SLEEP = true
        val DEFAULT_DAILY_STATS_RETENTION_DAYS: Int? = null

        // v3.0.0: productivity reminders and habit insights, individually toggleable.
        const val DEFAULT_IDLE_REMINDERS = true
        const val DEFAULT_IDLE_THRESHOLD_MINUTES = 60
        const val DEFAULT_IDLE_REPEAT_INTERVAL_MINUTES = 60
        const val DEFAULT_BEHIND_SCHEDULE = true
        const val DEFAULT_DEAD_SLOTS = true
        const val DEFAULT_GOOD_CALL = true
        const val DEFAULT_END_OF_DAY_SUMMARY = true
        const val DEFAULT_STREAK = true
        const val DEFAULT_HABIT_GRAPH = true
        const val DEFAULT_STREAK_THRESHOLD = 1

        fun defaults() = TydlSettings()
    }
}

/** Persists the Obsidian integration settings. The defaults live in [TydlSettings]. */
class TydlSettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): TydlSettings = TydlSettings(
        vaultUri = prefs.getString(KEY_VAULT_URI, null),
        filenameFormat = prefs.getString(KEY_FILENAME_FORMAT, TydlSettings.DEFAULT_FILENAME_FORMAT)
            ?: TydlSettings.DEFAULT_FILENAME_FORMAT,
        templateUri = prefs.getString(KEY_TEMPLATE_URI, null),
        rolloverHour = prefs.getInt(KEY_ROLLOVER_HOUR, TydlSettings.DEFAULT_ROLLOVER_HOUR),
        taskGate = prefs.getString(KEY_TASK_GATE, TydlSettings.DEFAULT_TASK_GATE.name)
            ?.let { runCatching { TaskGate.valueOf(it) }.getOrNull() }
            ?: TydlSettings.DEFAULT_TASK_GATE,
        randomButtonEnabled = prefs.getBoolean(KEY_RANDOM_BUTTON, TydlSettings.DEFAULT_RANDOM_BUTTON),
        awayModeEnabled = prefs.getBoolean(KEY_AWAY_MODE, TydlSettings.DEFAULT_AWAY_MODE),
        homeLatitude = prefs.getString(KEY_HOME_LAT, null)?.toDoubleOrNull(),
        homeLongitude = prefs.getString(KEY_HOME_LON, null)?.toDoubleOrNull(),
        radiusMeters = prefs.getInt(KEY_RADIUS, TydlSettings.DEFAULT_RADIUS_METERS),
        dailyStatsEnabled = prefs.getBoolean(KEY_DAILY_STATS, TydlSettings.DEFAULT_DAILY_STATS),
        sleepTrackingEnabled = prefs.getBoolean(KEY_SLEEP, TydlSettings.DEFAULT_SLEEP),
        // A legacy weekend-wipe opt-in becomes a 7-day rolling window. Off stays the default, so
        // upgrading never silently deletes existing history.
        dailyStatsRetentionDays = if (prefs.contains(KEY_RETENTION_DAYS)) {
            prefs.getInt(KEY_RETENTION_DAYS, 0).takeIf { it > 0 }
        } else if (prefs.getString(KEY_AUTO_DELETE_WEEKEND_DAY, null) != null) {
            7
        } else {
            null
        },
        idleRemindersEnabled = prefs.getBoolean(KEY_IDLE_REMINDERS, TydlSettings.DEFAULT_IDLE_REMINDERS),
        idleThresholdMinutes = prefs.getInt(KEY_IDLE_THRESHOLD_MINUTES, TydlSettings.DEFAULT_IDLE_THRESHOLD_MINUTES),
        idleRepeatIntervalMinutes = prefs.getInt(KEY_IDLE_REPEAT_INTERVAL_MINUTES, TydlSettings.DEFAULT_IDLE_REPEAT_INTERVAL_MINUTES),
        behindScheduleEnabled = prefs.getBoolean(KEY_BEHIND_SCHEDULE, TydlSettings.DEFAULT_BEHIND_SCHEDULE),
        deadSlotsEnabled = prefs.getBoolean(KEY_DEAD_SLOTS, TydlSettings.DEFAULT_DEAD_SLOTS),
        goodCallEnabled = prefs.getBoolean(KEY_GOOD_CALL, TydlSettings.DEFAULT_GOOD_CALL),
        endOfDaySummaryEnabled = prefs.getBoolean(KEY_END_OF_DAY_SUMMARY, TydlSettings.DEFAULT_END_OF_DAY_SUMMARY),
        streakEnabled = prefs.getBoolean(KEY_STREAK, TydlSettings.DEFAULT_STREAK),
        habitGraphEnabled = prefs.getBoolean(KEY_HABIT_GRAPH, TydlSettings.DEFAULT_HABIT_GRAPH),
        streakThreshold = prefs.getInt(KEY_STREAK_THRESHOLD, TydlSettings.DEFAULT_STREAK_THRESHOLD),
    )

    fun save(settings: TydlSettings) {
        prefs.edit().apply {
            putString(KEY_VAULT_URI, settings.vaultUri)
            putString(KEY_FILENAME_FORMAT, settings.filenameFormat)
            putString(KEY_TEMPLATE_URI, settings.templateUri)
            putInt(KEY_ROLLOVER_HOUR, settings.rolloverHour)
            putString(KEY_TASK_GATE, settings.taskGate.name)
            putBoolean(KEY_RANDOM_BUTTON, settings.randomButtonEnabled)
            putBoolean(KEY_AWAY_MODE, settings.awayModeEnabled)
            putString(KEY_HOME_LAT, settings.homeLatitude?.toString())
            putString(KEY_HOME_LON, settings.homeLongitude?.toString())
            putInt(KEY_RADIUS, settings.radiusMeters)
            putBoolean(KEY_DAILY_STATS, settings.dailyStatsEnabled)
            putBoolean(KEY_SLEEP, settings.sleepTrackingEnabled)
            putInt(KEY_RETENTION_DAYS, settings.dailyStatsRetentionDays ?: 0)
            remove(KEY_AUTO_DELETE_WEEKEND_DAY) // migrated on load; never re-applied after save
            putBoolean(KEY_IDLE_REMINDERS, settings.idleRemindersEnabled)
            putInt(KEY_IDLE_THRESHOLD_MINUTES, settings.idleThresholdMinutes)
            putInt(KEY_IDLE_REPEAT_INTERVAL_MINUTES, settings.idleRepeatIntervalMinutes)
            putBoolean(KEY_BEHIND_SCHEDULE, settings.behindScheduleEnabled)
            putBoolean(KEY_DEAD_SLOTS, settings.deadSlotsEnabled)
            putBoolean(KEY_GOOD_CALL, settings.goodCallEnabled)
            putBoolean(KEY_END_OF_DAY_SUMMARY, settings.endOfDaySummaryEnabled)
            putBoolean(KEY_STREAK, settings.streakEnabled)
            putBoolean(KEY_HABIT_GRAPH, settings.habitGraphEnabled)
            putInt(KEY_STREAK_THRESHOLD, settings.streakThreshold)
        }.apply()
    }

    private companion object {
        const val PREFS = "tydl_obsidian"
        const val KEY_VAULT_URI = "vault_uri"
        const val KEY_FILENAME_FORMAT = "filename_format"
        const val KEY_TEMPLATE_URI = "template_uri"
        const val KEY_ROLLOVER_HOUR = "rollover_hour"
        const val KEY_TASK_GATE = "task_gate"
        const val KEY_RANDOM_BUTTON = "random_button"
        const val KEY_AWAY_MODE = "away_mode"
        const val KEY_HOME_LAT = "home_lat"
        const val KEY_HOME_LON = "home_lon"
        const val KEY_RADIUS = "radius_meters"
        const val KEY_DAILY_STATS = "daily_stats"
        const val KEY_SLEEP = "sleep_tracking"
        const val KEY_RETENTION_DAYS = "daily_stats_retention_days"
        const val KEY_AUTO_DELETE_WEEKEND_DAY = "auto_delete_weekend_day" // legacy, read for migration only
        const val KEY_IDLE_REMINDERS = "idle_reminders"
        const val KEY_IDLE_THRESHOLD_MINUTES = "idle_threshold_minutes"
        const val KEY_IDLE_REPEAT_INTERVAL_MINUTES = "idle_repeat_interval_minutes"
        const val KEY_BEHIND_SCHEDULE = "behind_schedule"
        const val KEY_DEAD_SLOTS = "dead_slots"
        const val KEY_GOOD_CALL = "good_call"
        const val KEY_END_OF_DAY_SUMMARY = "end_of_day_summary"
        const val KEY_STREAK = "streak"
        const val KEY_HABIT_GRAPH = "habit_graph"
        const val KEY_STREAK_THRESHOLD = "streak_threshold"
    }
}
