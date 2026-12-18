package io.github.serabin1.tydl.guard

import io.github.serabin1.tydl.domain.PromptAction
import io.github.serabin1.tydl.domain.Reasons
import io.github.serabin1.tydl.domain.Session

/**
 * Everything the guard can put over the phone.
 *
 * Each screen carries the data it was shown with, so swapping screens is a recomposition inside
 * one already-attached window instead of tearing a window down and building another.
 */
sealed interface OverlayScreen {

    data class Tasks(
        val actions: List<PromptAction>,
        /** Signed lazy balance including carry-over: positive = credit, negative = debt. */
        val lazyTime: Int,
        /** Maximum minutes per session grant (user-configured). */
        val maxMinutes: Int = Session.MAX_MINUTES_PER_GRANT,
        /** Minimum words for a typed reason (user-configured, 0 = optional). */
        val minReasonWords: Int = Reasons.DEFAULT_MIN_WORDS,
    ) : OverlayScreen

    data class LockIn(val session: Session) : OverlayScreen

    data class Expiry(
        val session: Session,
        val now: Long,
        val extensionsTodayCount: Int,
        val extensionsTodayMinutes: Int,
        val quote: String,
        val task: String?,
        /** Lazy minutes still available to extend by; null when the extension is ungated. */
        val lazyExtensionAvailableMinutes: Int? = null,
        /** Inline feedback shown after a refused extension; null in the normal flow. */
        val notice: String? = null,
        /** Maximum minutes per session grant (user-configured). */
        val maxMinutes: Int = Session.MAX_MINUTES_PER_GRANT,
        /** Maximum extensions per session (user-configured). */
        val maxExtensions: Int = Session.MAX_EXTENSIONS,
    ) : OverlayScreen

    data class Done(val session: Session, val task: String?) : OverlayScreen
}