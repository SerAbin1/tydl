package io.github.serabin1.tydl.domain

/**
 * Which overlay is on screen: at most one.
 *
 * Screens are owned by the code that showed them. A handler that finishes (a session starting,
 * an expiry being extended) must only clear its own screen, never whichever screen replaced it in
 * the meantime; [dismissIf] is the whole reason this type exists.
 */
class OverlaySlot<S : Any>(
    private val onChanged: (S?) -> Unit = {},
) {
    var current: S? = null
        private set

    val isShowing: Boolean get() = current != null

    /** True when the current screen satisfies [predicate]. */
    fun matches(predicate: (S) -> Boolean): Boolean = current?.let(predicate) == true

    /** Makes [screen] the one overlay, replacing anything already there. */
    fun show(screen: S) {
        current = screen
        onChanged(screen)
    }

    /**
     * Clears the slot only when [predicate] matches the current screen. Returns whether it cleared.
     */
    fun dismissIf(predicate: (S) -> Boolean): Boolean {
        val screen = current ?: return false
        if (!predicate(screen)) return false
        current = null
        onChanged(null)
        return true
    }

    /** Clears whatever is showing. */
    fun dismiss() {
        if (current == null) return
        current = null
        onChanged(null)
    }
}
