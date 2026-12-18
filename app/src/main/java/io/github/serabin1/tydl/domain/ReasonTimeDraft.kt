package io.github.serabin1.tydl.domain

/**
 * Pure validation shared by the task and lazy reason/time popups. The two modes differ only
 * in their core inputs — a task may pre-fill the reason, and a lazy session is capped by the
 * remaining lazy balance. Reason and minutes rules are identical and both honor the
 * configured [minReasonWords] / [maxMinutes].
 */
data class ReasonTimeDraft(
    val reasonText: String,
    val minutesText: String,
    val preFilledReason: Boolean = false,
    val minReasonWords: Int = Reasons.DEFAULT_MIN_WORDS,
    val maxMinutes: Int = Session.MAX_MINUTES_PER_GRANT,
    /** Non-null for a lazy session: signed balance floored at 0 for gating; null for a task. */
    val lazyRemainingMinutes: Int? = null,
) {
    val remainingMinutes: Int? get() = lazyRemainingMinutes?.coerceAtLeast(0)

    val reason: String?
        get() = Reasons.accepted(
            reasonText,
            preFilled = preFilledReason,
            minWords = minReasonWords,
        )

    val minutes: Int? get() = Session.promptMinutes(minutesText, maxMinutes)

    val exceedsLazy: Boolean
        get() {
            val remaining = remainingMinutes ?: return false
            val chosen = minutes ?: return false
            return chosen > remaining
        }

    val noLazyLeft: Boolean get() = remainingMinutes == 0

    val canStart: Boolean
        get() = reason != null && minutes != null && !exceedsLazy && !noLazyLeft
}
