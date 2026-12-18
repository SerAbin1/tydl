package io.github.serabin1.tydl.ui

import androidx.compose.runtime.Composable
import io.github.serabin1.tydl.domain.Reasons
import io.github.serabin1.tydl.domain.Session

/**
 * The lazy-time popup over the prompt: spend earned minutes on a taskless break. Minutes must
 * be 1..[maxMinutes] and within the remaining lazy balance, and the reason follows the same
 * configured [minReasonWords] rule as the task popup. State resets on every open.
 *
 * [lazyTime] is the signed balance (positive = credit, negative = debt).
 *
 * Reuses [ReasonTimePopup] and only diverges on its core lazy rules (balance display/cap, no
 * lock-in).
 */
@Composable
fun LazyTimeEntry(
    open: Boolean,
    lazyTime: Int,
    maxMinutes: Int = Session.MAX_MINUTES_PER_GRANT,
    minReasonWords: Int = Reasons.DEFAULT_MIN_WORDS,
    onDismiss: () -> Unit,
    onStart: (minutes: Int, reason: String) -> Unit,
) {
    ReasonTimePopup(
        open = open,
        maxMinutes = maxMinutes,
        minReasonWords = minReasonWords,
        lockInAllowed = false,
        lazyBalance = lazyTime,
        onDismiss = onDismiss,
        onStart = { reason, minutes, _ -> onStart(minutes, reason) },
    )
}
