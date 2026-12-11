package io.github.serabin1.tydl.guard

import android.content.Context
import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.DaySummary
import io.github.serabin1.tydl.domain.HabitInsights
import io.github.serabin1.tydl.domain.StatsRetention
import io.github.serabin1.tydl.domain.TydlDay
import io.github.serabin1.tydl.domain.getTydlDay
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog

/** The habit window for dead-slot analysis and the habit graph: 7 days. */
private const val HABIT_WINDOW_DAYS = 7

/**
 * v3.0.0 productivity reminders, all derived from stored stats: dead-slot reminders and the
 * end-of-day summary, plus daily-stats retention pruning. Re-evaluated on events by
 * [GuardService], which passes the plain values this needs (settings, the current time, the
 * recorded stats) so the policy stays testable without the service.
 */
class Reminders(
    private val context: Context,
    private val dailyStatsStore: DailyStatsStore,
    private val settingsLoader: () -> TydlSettings,
    private val now: () -> Long,
) {
    /** Dead hours already reminded about, so each is reported once. */
    private val deadSlotNotifiedHours: MutableSet<Int> = mutableSetOf()

    /** Tydl day the end-of-day summary was already fired for. */
    private var lastSummaryDayKey: String? = null

    /**
     * Dead-slot reminders: only on a non-task session, for fresh dead hours.
     * Re-evaluated on every event so the wake the clock just delivered is the moment the
     * reminders are decided on.
     */
    fun checkReminders(nonTaskSession: Boolean) {
        val settings = settingsLoader()
        if (!settings.dailyStatsEnabled) return
        if (settings.deadSlotsEnabled && nonTaskSession) checkDeadSlots()
    }

    /** Hours with zero task check-offs over the habit window, reminded about once each. */
    private fun checkDeadSlots() {
        val settings = settingsLoader()
        if (!settings.deadSlotsEnabled) return
        val deadHours = HabitInsights.deadHours(dailyStatsStore.loadRecent(HABIT_WINDOW_DAYS, now()))
        if (deadHours.isEmpty()) return
        // Only nudge when the user is currently inside one of their dead hours.
        if (!deadHours.contains(currentWallClockHour(now()))) return
        val fresh = deadHours.filterNot { it in deadSlotNotifiedHours }
        // The current hour must be fresh for us to notify now.
        if (currentWallClockHour(now()) !in fresh) return
        deadSlotNotifiedHours.add(currentWallClockHour(now()))
        val range = HabitInsights.deadHourRange(deadHours)
        TydlLog.i(LogTag.DEAD_SLOT, "dead hours: $range")
        GuardNotifications.reminder(
            context,
            title = "Dead slot",
            text = "you never do tasks at this time ($range), do now and break that",
        )
    }

    /** End-of-day summary comparing today with yesterday, once per Tydl day. */
    fun maybeFireDaySummary() {
        val settings = settingsLoader()
        if (!settings.endOfDaySummaryEnabled) return
        dailyStatsStore.flush()
        val dayKey = TydlDay.key(now(), settings.rolloverHour).value
        if (dayKey == lastSummaryDayKey) return
        lastSummaryDayKey = dayKey
        val todayStats = dailyStatsStore.load(TydlDay.key(now(), settings.rolloverHour))
        val yesterdayStats = dailyStatsStore.load(TydlDay.previousKey(now(), settings.rolloverHour))
        val summary = DaySummary.text(todayStats, yesterdayStats) ?: return
        TydlLog.i(LogTag.SUMMARY, "day summary: $summary")
        GuardNotifications.reminder(context, title = "Day summary", text = summary)
    }

    /** Runs daily stats retention pruning. */
    fun pruneDailyStats() {
        val settings = settingsLoader()
        if (!settings.dailyStatsEnabled || settings.dailyStatsRetentionDays == null) return
        val toDelete = StatsRetention.datesToDelete(
            dates = dailyStatsStore.dates(),
            today = getTydlDay(at = now(), rolloverHour = settings.rolloverHour),
            retentionDays = settings.dailyStatsRetentionDays,
        )
        if (toDelete.isEmpty()) return
        dailyStatsStore.clearDates(toDelete)
        TydlLog.i(
            LogTag.SERVICE,
            "daily stats retention (${settings.dailyStatsRetentionDays}d): deleted ${toDelete.size} day(s)",
        )
    }

    /** The wall-clock hour of an instant, in the device's zone. */
    private fun currentWallClockHour(at: Long): Int =
        java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).hour
}
