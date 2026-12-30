package io.github.serabin1.tydl.domain

/**
 * Pure validation shared by the task and leisure reason/time popups. The two modes differ only
 * in their core inputs — a task reason is locked to the picked task text, and a leisure session
 * is capped by the remaining leisure balance. Editable reasons honor the configured
 * [minReasonWords] / [maxMinutes].
 */
data class ReasonTimeDraft(
    val reasonText: String,
    val minutesText: String,
    val reasonLocked: Boolean = false,
    val minReasonWords: Int = Reasons.DEFAULT_MIN_WORDS,
    val maxMinutes: Int = Session.MAX_MINUTES_PER_GRANT,
    /** Non-null for a leisure session: signed balance floored at 0 for gating; null for a task. */
    val leisureRemainingMinutes: Int? = null,
) {
    val remainingMinutes: Int? get() = leisureRemainingMinutes?.coerceAtLeast(0)

    val reason: String?
        get() = if (reasonLocked) Reasons.picked(reasonText) else Reasons.typed(reasonText, minReasonWords)

    val minutes: Int? get() = Session.promptMinutes(minutesText, maxMinutes)

    val exceedsLeisure: Boolean
        get() {
            val remaining = remainingMinutes ?: return false
            val chosen = minutes ?: return false
            return chosen > remaining
        }

    val noLeisureLeft: Boolean get() = remainingMinutes == 0

    val canStart: Boolean
        get() = reason != null && minutes != null && !exceedsLeisure && !noLeisureLeft
}
