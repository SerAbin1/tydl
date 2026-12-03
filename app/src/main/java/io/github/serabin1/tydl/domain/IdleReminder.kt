package io.github.serabin1.tydl.domain

/**
 * Idle reminders: taskless session minutes accumulate; a reminder fires when the running total
 * reaches a milestone — the threshold first, then every interval after.
 *
 * Pure: the caller supplies the counters, so the milestone arithmetic stays testable without a
 * clock or storage.
 */
object IdleReminder {

    /**
     * The taskless-minute value of the next unfired milestone, or null while the total is under
     * the threshold. Milestones are the threshold plus every interval after the first.
     */
    fun nextMilestone(
        tasklessMinutes: Int,
        thresholdMinutes: Int,
        intervalMinutes: Int,
        remindersFired: Int,
    ): Int? {
        val interval = intervalMinutes.coerceAtLeast(1)
        val next = thresholdMinutes + remindersFired * interval
        return if (tasklessMinutes >= next) next else null
    }

    /**
     * How many milestones taskless minutes have consumed; 0 while under the threshold. A total at
     * or past a milestone means that milestone fired (possibly several, if a taskless session jumped
     * the total in one grant).
     */
    fun milestonesConsumed(tasklessMinutes: Int, thresholdMinutes: Int, intervalMinutes: Int): Int {
        val interval = intervalMinutes.coerceAtLeast(1)
        if (tasklessMinutes < thresholdMinutes) return 0
        return (tasklessMinutes - thresholdMinutes) / interval + 1
    }
}
