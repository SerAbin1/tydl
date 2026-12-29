package io.github.serabin1.tydl.domain

import io.github.serabin1.tydl.domain.obsidian.Task

/**
 * One button on the unlock prompt. Task buttons keep the note's own order; the special
 * actions (Leisure, Add task, Just 1 min) are inserted at random positions among them.
 */
sealed interface PromptAction {
    /** A task button; tapping it opens the reason/time form for [task]. */
    data class TaskAction(
        val task: Task,
    ) : PromptAction

    /** Spends earned leisure time on a taskless Break session; present only when leisure time is enabled. */
    data object LeisureAction : PromptAction

    /** Opens the popup that writes a new task into today's backlog. */
    data object AddTaskAction : PromptAction

    /** The 1-minute escape hatch; always present, never counted in stats. */
    data object JustAMinuteAction : PromptAction
}

/**
 * Builds the prompt's button list: [tasks] in the given (Obsidian) order with the special
 * actions inserted at random positions, seeded by the shell. The tasks themselves never
 * reorder, so their positions stay familiar, while Just 1 min has no fixed spot.
 */
object PromptActions {
    fun build(
        tasks: List<Task>,
        leisureEnabled: Boolean,
        seed: Long,
    ): List<PromptAction> {
        val random = kotlin.random.Random(seed)
        val specials =
            buildList {
                if (leisureEnabled) add(PromptAction.LeisureAction)
                add(PromptAction.AddTaskAction)
                add(PromptAction.JustAMinuteAction)
            }.shuffled(random)
        val actions: MutableList<PromptAction> = tasks.map { PromptAction.TaskAction(it) }.toMutableList()
        specials.forEach { special ->
            actions.add(random.nextInt(actions.size + 1), special)
        }
        return actions
    }
}
