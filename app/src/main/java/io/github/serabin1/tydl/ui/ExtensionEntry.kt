package io.github.serabin1.tydl.ui

import androidx.compose.runtime.Composable
import io.github.serabin1.tydl.domain.Reasons
import io.github.serabin1.tydl.domain.Session

/**
 * The extend-session popup over the expiry choice screen: a reason and minutes, capped by the
 * remaining leisure balance when the session is gated. Reuses [ReasonTimePopup] (the same pattern
 * as the task/leisure prompt popups) and only diverges on the confirm label and the leisure cap.
 */
@Composable
fun ExtensionEntry(
    open: Boolean,
    maxMinutes: Int = Session.MAX_MINUTES_PER_GRANT,
    minReasonWords: Int = Reasons.DEFAULT_MIN_WORDS,
    leisureExtensionAvailableMinutes: Int? = null,
    onDismiss: () -> Unit,
    onExtend: (reason: String, minutes: Int) -> Unit,
) {
    ReasonTimePopup(
        open = open,
        maxMinutes = maxMinutes,
        minReasonWords = minReasonWords,
        lockInAllowed = false,
        leisureBalance = leisureExtensionAvailableMinutes,
        confirmLabel = "Extend",
        onDismiss = onDismiss,
        onStart = { reason, minutes, _ -> onExtend(reason, minutes) },
    )
}
