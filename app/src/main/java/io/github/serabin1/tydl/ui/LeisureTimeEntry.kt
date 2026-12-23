package io.github.serabin1.tydl.ui

import androidx.compose.runtime.Composable
import io.github.serabin1.tydl.domain.Reasons
import io.github.serabin1.tydl.domain.Session

/**
 * The leisure-time popup over the prompt: spend earned minutes on a taskless break. Minutes must
 * be 1..[maxMinutes] and within the remaining leisure balance, and the reason follows the same
 * configured [minReasonWords] rule as the task popup. State resets on every open.
 *
 * [leisureTime] is the signed balance (positive = credit, negative = debt).
 *
 * Reuses [ReasonTimePopup] and only diverges on its core leisure rules (balance display/cap, no
 * lock-in).
 */
@Composable
fun LeisureTimeEntry(
    open: Boolean,
    leisureTime: Int,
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
        leisureBalance = leisureTime,
        onDismiss = onDismiss,
        onStart = { reason, minutes, _ -> onStart(minutes, reason) },
    )
}
