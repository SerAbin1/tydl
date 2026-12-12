package io.github.serabin1.tydl.domain

import io.github.serabin1.tydl.domain.obsidian.Task

/**
 * One button on the unlock prompt. The prompt is a single continuous list of these —
 * tasks, Random, Lazy and Just 2 mins have no fixed sections or positions.
 */
sealed interface PromptAction {

    /** A suggested task button; tapping it opens the reason/time form for [task]. */
    data class TaskAction(val task: Task) : PromptAction

    /** Reshuffles the task set (Random button); present only when enabled in settings. */
    data object RandomAction : PromptAction

    /** Spends earned lazy time on a taskless Break session; present only when lazy time is enabled. */
    data object LazyAction : PromptAction

    /** The 2-minute escape hatch; always present, never counted in stats. */
    data object JustTwoMinutesAction : PromptAction
}

/**
 * Builds the prompt's button list in a fully shuffled order (seed supplied by the shell,
 * cf. `TaskSuggestions.randomTasks`). Everything shuffles together — gate order no longer
 * implies position, so Just 2 mins cannot be hit from muscle memory.
 */
object PromptActions {

    fun build(
        tasks: List<Task>,
        randomEnabled: Boolean,
        lazyEnabled: Boolean,
        seed: Long,
    ): List<PromptAction> {
        val actions = mutableListOf<PromptAction>()
        tasks.forEach { actions += PromptAction.TaskAction(it) }
        if (randomEnabled) actions += PromptAction.RandomAction
        if (lazyEnabled) actions += PromptAction.LazyAction
        actions += PromptAction.JustTwoMinutesAction
        return actions.shuffled(kotlin.random.Random(seed))
    }
}
