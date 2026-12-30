package io.github.serabin1.tydl.domain

/**
 * The user chose "I'm done", so the session is over. The phone can only be locked when device
 * admin is active; otherwise the shell must say so instead of silently pretending it worked.
 */
object DoneOutcome {
    private const val LOCK_FAILED_MESSAGE =
        "Your session ended, but Tydl could not lock the screen. " +
            "Enable device admin in Tydl setup so \"I'm done\" can turn off the phone."

    fun warning(lockSucceeded: Boolean): String? = if (lockSucceeded) null else LOCK_FAILED_MESSAGE

    /** Default minimum words for the end-of-session reflection. */
    const val DEFAULT_MIN_WORDS = 1

    fun reflection(
        text: String,
        minWords: Int = DEFAULT_MIN_WORDS,
    ): String? = Reasons.typed(text, minWords)
}
