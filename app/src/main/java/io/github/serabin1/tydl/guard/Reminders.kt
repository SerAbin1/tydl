package io.github.serabin1.tydl.guard

import android.content.Context
import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.DaySummary
import io.github.serabin1.tydl.domain.StatsRetention
import io.github.serabin1.tydl.domain.TydlDay
import io.github.serabin1.tydl.domain.getTydlDay
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog

/**
 * v3.0.0 productivity reminders derived from stored stats: the end-of-day summary, plus
 * daily-stats retention pruning. Re-evaluated on events by [GuardService], which passes the
 * plain values this needs (settings, the current time, the recorded stats) so the policy stays
 * testable without the service.
 */
class Reminders(
    private val context: Context,
    private val dailyStatsStore: DailyStatsStore,
    private val settingsLoader: () -> TydlSettings,
    private val now: () -> Long,
) {
    /** Tydl day the end-of-day summary was already fired for. */
    private var lastSummaryDayKey: String? = null

    /** End-of-day summary comparing today with yesterday, once per Tydl day. */
    fun maybeFireDaySummary() {
        val settings = settingsLoader()
        if (!settings.endOfDaySummaryEnabled) return
        dailyStatsStore.flush()
        val at = now()
        val todayKey = TydlDay.key(at, settings.rolloverHour)
        if (todayKey.value == lastSummaryDayKey) return
        lastSummaryDayKey = todayKey.value
        val todayStats = dailyStatsStore.load(todayKey)
        val yesterdayStats = dailyStatsStore.load(TydlDay.previousKey(at, settings.rolloverHour))
        val summary = DaySummary.text(todayStats, yesterdayStats) ?: return
        TydlLog.i(LogTag.SUMMARY, "day summary: $summary")
        GuardNotifications.reminder(context, title = "Day summary", text = summary)
    }

    /** Runs daily stats retention pruning. */
    fun pruneDailyStats() {
        val settings = settingsLoader()
        if (!settings.dailyStatsEnabled || settings.dailyStatsRetentionDays == null) return
        val toDelete =
            StatsRetention.datesToDelete(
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
}
