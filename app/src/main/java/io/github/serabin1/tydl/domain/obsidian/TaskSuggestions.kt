package io.github.serabin1.tydl.domain.obsidian

/** Which tasks the intent screen offers: the gate-shaped suggestions plus the Random button's pool and shuffle. */
object TaskSuggestions {

const val MAX_SUGGESTIONS = 3

/** The four task buttons on the intent screen: the gate's suggestions plus one random backlog task. */
const val TASK_SLOTS = MAX_SUGGESTIONS + 1

/**
 * Up to [MAX_SUGGESTIONS] tasks to show on the intent screen, shaped by [gate]:
 * HARD = routine while pending else backlog, SOFT = backlog only, MIXED = 1 routine + 2 backlog.
 */
fun suggestions(
    note: ObsidianNote,
    gate: TaskGate = TaskGate.HARD,
    limit: Int = MAX_SUGGESTIONS,
): List<Task> {
    val routine = note.pendingRoutineTasks
    val backlog = note.carryOverTasks.filter { !it.checked }
    return when (gate) {
        TaskGate.HARD -> if (routine.isNotEmpty()) routine.take(limit) else backlog.take(limit)
        TaskGate.SOFT -> backlog.take(limit)
        TaskGate.MIXED -> (routine.take(1) + backlog).take(limit)
    }
}

/**
 * The R&T screen task list: the usual [suggestions] plus one extra task picked at random from
 * the backlog, so a routine day still surfaces an unrelated task. The shell supplies a random
 * index into the unseen backlog candidates; the rule stays pure and testable.
 *
 * Returns the suggestions with an unseen random backlog task appended, or just the suggestions
 * when there is no index or every backlog task is already shown.
 */
fun suggestionsWithRandom(
    note: ObsidianNote,
    gate: TaskGate = TaskGate.HARD,
    limit: Int = MAX_SUGGESTIONS,
    randomCandidateIndex: Int?,
): List<Task> {
    val base = suggestions(note, gate, limit)
    val shown = base.map { it.text }.toSet()
    val candidates = note.carryOverTasks.filter { !it.checked && it.text !in shown }
    if (candidates.isEmpty() || randomCandidateIndex == null) return base
    val index = randomCandidateIndex % candidates.size
    return base + candidates[index]
}

/**
 * Everything the Random button may surface: unchecked routine and backlog tasks, one per text
 * so a task carried in both sections is not offered twice.
 */
fun randomCandidates(note: ObsidianNote): List<Task> =
    (note.pendingRoutineTasks + note.carryOverTasks.filter { !it.checked })
        .distinctBy { it.text }

/**
 * Up to [limit] candidates shuffled with [seed]. The shell supplies a fresh seed per tap; the
 * rule stays pure and deterministic, so it can be tested.
 */
fun randomTasks(
    candidates: List<Task>,
    limit: Int = TASK_SLOTS,
    seed: Long,
): List<Task> = candidates.shuffled(kotlin.random.Random(seed)).take(limit)

}
