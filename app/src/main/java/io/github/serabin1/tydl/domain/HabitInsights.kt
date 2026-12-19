package io.github.serabin1.tydl.domain

/** The two bars of the compact habit graph: a peak hour and the dead hours, labelled for the card. */
data class HabitGraphBars(
    val peakLabel: String,
    val deadLabel: String,
    val hasCheckOffs: Boolean,
    val peakReason: String? = null,
    val deadReason: String? = null,
)

/**
 * Habit analysis over a window of [DailyStats] days: which hours of the day get task check-offs,
 * which are dead, and which hour is the peak.
 *
 * Pure: the caller supplies the window (already windowed and gap-filled by [StatsHistory]), so
 * nothing here reads a clock or storage. The window is the habit graph's "window" from the daybook.
 */
object HabitInsights {

    /**
     * Labels for the phone-width, two-bar habit graph. Hours go inside the bars so the card no
     * longer tries to fit 24 separately labelled bars across a portrait screen.
     */
    fun habitGraphBars(days: List<DailyStats>): HabitGraphBars {
        val peak = peakHour(days)
        val dead = deadHours(days)
        val deadRange = deadHourRange(dead)
        val totals = taskCheckOffsByHour(days)
        val peakCount = peak?.let { totals[it] ?: 0 } ?: 0
        val dayCount = days.size
        return HabitGraphBars(
            peakLabel = peak?.let { "${it.toString().padStart(2, '0')}:00" } ?: "No check-offs yet",
            deadLabel = deadRange.ifEmpty { "None" },
            hasCheckOffs = peak != null,
            peakReason = peak?.let { "Most tasks completed ($peakCount) during ${it.toString().padStart(2, '0')}:00 across $dayCount days." },
            deadReason = if (dead.isEmpty()) null else "No task check-offs during $deadRange across $dayCount days.",
        )
    }

    /** Task check-offs per wall-clock hour, aggregated over the window's days. */
    fun taskCheckOffsByHour(days: List<DailyStats>): Map<Int, Int> {
        val totals = HashMap<Int, Int>()
        days.forEach { day ->
            day.taskCheckOffsBySessionHour.forEach { (hour, count) ->
                totals[hour] = (totals[hour] ?: 0) + count
            }
        }
        return totals
    }

    /** Hours with zero task check-offs over the window are dead. */
    fun deadHours(days: List<DailyStats>): Set<Int> {
        val totals = taskCheckOffsByHour(days)
        return (0..23).filter { (totals[it] ?: 0) == 0 }.toSet()
    }

    /** The hour with the most task check-offs over the window; null when nothing was ever checked off. */
    fun peakHour(days: List<DailyStats>): Int? =
        taskCheckOffsByHour(days).entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key

    /**
     * Human label for a set of dead hours: consecutive runs collapse to `a-b` ("5-7"), singletons
     * stand alone ("8").
     */
    fun deadHourRange(deadHours: Set<Int>): String {
        val sorted = deadHours.sorted()
        if (sorted.isEmpty()) return ""
        val runs = mutableListOf<String>()
        var start = sorted.first()
        var prev = sorted.first()
        sorted.drop(1).forEach { hour ->
            if (hour == prev + 1) {
                prev = hour
            } else {
                runs.add(if (start == prev) "$start" else "$start-$prev")
                start = hour
                prev = hour
            }
        }
        runs.add(if (start == prev) "$start" else "$start-$prev")
        return runs.joinToString(", ")
    }
}
