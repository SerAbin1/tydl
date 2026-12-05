package io.github.serabin1.tydl.domain

/** Which screen a guard prompt opens. */
enum class PromptScreen { Tasks, ReasonTime }

/**
 * Decides what a prompt shows, separately from the I/O and Compose that show it.
 *
 * The key rule: a prompt that already has a picked task only needs the reason/time form. It must
 * not read the vault for a suggestion list it is going to discard.
 */
object PromptPlanner {

    /** True when nothing is picked yet, so suggestions have to come from the vault. */
    fun needsVault(hasPendingTask: Boolean): Boolean = !hasPendingTask

    /** The prompt's first screen, once suggestions are known. */
    fun screen(hasPendingTask: Boolean, hasSuggestions: Boolean): PromptScreen =
        if (hasSuggestions && !hasPendingTask) PromptScreen.Tasks else PromptScreen.ReasonTime
}
