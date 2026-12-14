package io.github.serabin1.tydl.domain

/** Which screen a guard prompt opens. */
enum class PromptScreen { Tasks, ReasonTime }

/**
 * Decides what a prompt shows, separately from the I/O and Compose that show it.
 *
 * The key rule: a prompt that already has a picked task only needs the reason/time form. It must
 * not read the vault for a task list it is going to discard.
 */
object PromptPlanner {

    /** True when nothing is picked yet, so tasks have to come from the vault. */
    fun needsVault(hasPendingTask: Boolean): Boolean = !hasPendingTask

    /**
     * The prompt's first screen. With no picked task it always shows the tasks list, even when
     * the note has no tasks — Add task, Lazy and Just 1 min live there.
     */
    fun screen(hasPendingTask: Boolean): PromptScreen =
        if (hasPendingTask) PromptScreen.ReasonTime else PromptScreen.Tasks
}
