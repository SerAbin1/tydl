package io.github.serabin1.tydl.domain

import kotlin.math.abs
import kotlin.math.roundToLong

/** Single user-facing duration format: `36m`, `1h 36m`, `6h`; negative balances keep a leading `-`. */
object DurationFormat {
    fun minutes(totalMinutes: Long): String {
        val sign = if (totalMinutes < 0) "-" else ""
        val magnitude = abs(totalMinutes)
        val hours = magnitude / 60
        val minutes = magnitude % 60
        return sign +
            when {
                hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
                hours > 0 -> "${hours}h"
                else -> "${minutes}m"
            }
    }

    fun hours(hours: Double): String = minutes((hours * 60).roundToLong())
}
