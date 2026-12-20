package io.github.serabin1.tydl.domain

/**
 * The R&T screen's power button: turn the phone off (lock the screen) without ending or
 * starting a session. The phone can only be locked when device admin is active; otherwise
 * the shell must say so instead of silently pretending it worked.
 */
object TurnOffPhone {

    private const val LOCK_FAILED_MESSAGE =
        "Tydl could not turn off the phone. " +
            "Enable device admin in Tydl setup so the power button can turn it off."

    fun warning(lockSucceeded: Boolean): String? =
        if (lockSucceeded) null else LOCK_FAILED_MESSAGE
}
