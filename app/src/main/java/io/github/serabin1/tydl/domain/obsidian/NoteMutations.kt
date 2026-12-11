package io.github.serabin1.tydl.domain.obsidian

/** How a session's reason becomes a task, and how task lines are added, carried over, checked off, and removed in a note. */
object NoteMutations {

/** The exact form a reason takes when it is written as a task line, used for later matching. Wiki-link brackets are stripped so a checked task written as `[[Pumato]]: ...` matches a session reason written as `Pumato: ...`. */
fun taskText(text: String): String = text.trim()
    .replace(Regex("""\[\[([^]]+)]]""")) { m ->
        val inner = m.groupValues[1]
        val display = inner.substringAfter('|').trim()
        display.substringAfterLast('/').trim()
    }
    .replace(whitespaceRegex, " ")

/**
 * The task a session remembers so its done screen can offer to check it off. A task picked
 * from the backlog wins, even if the add flag is set; a typed reason that is saved as a new
 * task becomes that task in the exact form the note stores, so checking it off works.
 */
fun sessionTask(picked: String?, reason: String, addAsTask: Boolean): String? =
    picked ?: if (addAsTask) taskText(reason).takeIf { it.isNotEmpty() } else null

/**
 * The reason text recorded for a session. Taskless sessions (no picked task and the reason
 * was not saved as a task) are prefixed with `Break:` so reflection/stats can tell them apart
 * from task sessions. Task-backed sessions keep the normalized reason.
 */
fun sessionReason(picked: String?, reason: String, addAsTask: Boolean): String {
    val normalized = taskText(reason).ifEmpty { reason.trim() }
    if (sessionTask(picked, reason, addAsTask) != null) return normalized
    if (normalized.startsWith("Break:", ignoreCase = true)) return normalized
    return "Break: $normalized"
}

/**
 * Adds one new task to the CARRY-OVER (backlog) slot. Used when a reason entered in R&T is
 * marked as a task: the sentence becomes an unchecked line in today's note.
 *
 * Blank text and a task that is already pending are no-ops, so re-tapping Start cannot litter
 * the backlog. A completed task with the same text may be added again as a new todo. Internal
 * whitespace is flattened so a pasted newline cannot break the markdown task line.
 */
fun withTaskAdded(content: String, text: String): String {
    val normalized = taskText(text)
    if (normalized.isEmpty()) return content
    val alreadyPending = content.lineSequence().any { line ->
        val task = line.toTask()
        task != null && !task.checked && task.text == normalized
    }
    if (alreadyPending) return content
    return insertIntoCarryOver(content, listOf(Task(normalized, checked = false)))
}

/** Insert [tasks] into the CARRY-OVER slot: just below the last checked task, or at the top of the slot when none. */
fun insertIntoCarryOver(content: String, tasks: List<Task>): String {
    val lines = content.split("\n")
    val first = separatorIndex(lines, 1)
    if (first < 0) return content
    val second = separatorIndex(lines, 2)
    val slotEnd = if (second < 0) lines.size else second
    val inserted = tasks.map { it.line(checked = false) }
    // Find the last checked task line within the carry-over slot.
    var insertAt = first + 1
    for (i in (first + 1) until slotEnd) {
        val t = lines[i].toTask()
        if (t != null && t.checked) insertAt = i + 1
    }
    return (lines.subList(0, insertAt) + inserted + lines.subList(insertAt, lines.size))
        .joinToString("\n")
}

/**
 * Plan rollover: carry unchecked backlog from previous note into today's carry-over slot.
 * Returns null when nothing to carry or today's carry-over is not empty.
 */
data class RolloverPlan(
    val updatedToday: String,
    val updatedPrevious: String,
    val carriedTasks: List<Task>,
)

fun planRollover(todayContent: String, previousContent: String): RolloverPlan? {
    val carried = ObsidianNotes.carryOverTasks(previousContent)
    if (carried.isEmpty()) return null
    val today = ObsidianNotes.parse(todayContent)
    if (today.carryOverTasks.isNotEmpty()) return null
    val updatedToday = insertIntoCarryOver(todayContent, carried)
    var updatedPrevious = previousContent
    carried.forEach { updatedPrevious = withTaskRemoved(updatedPrevious, it.text) }
    return RolloverPlan(updatedToday, updatedPrevious, carried)
}

/** Flip a task's checkbox in place: `- [ ]` becomes `- [x]` on that exact line. */
fun withTaskChecked(content: String, taskText: String): String {
    val lines = content.split("\n").toMutableList()
    val index = lines.indexOfFirst { line ->
        val task = line.toTask() ?: return@indexOfFirst false
        task.text == taskText && !task.checked
    }
    if (index < 0) return content
    val task = lines[index].toTask()!!
    lines[index] = task.line(checked = true)
    return lines.joinToString("\n")
}

/** Remove a task line (the one that was carried over) from a note. */
fun withTaskRemoved(content: String, taskText: String): String {
    val lines = content.split("\n").toMutableList()
    val index = lines.indexOfFirst { line ->
        val task = line.toTask() ?: return@indexOfFirst false
        task.text == taskText
    }
    if (index < 0) return content
    lines.removeAt(index)
    return lines.joinToString("\n")
}

}
