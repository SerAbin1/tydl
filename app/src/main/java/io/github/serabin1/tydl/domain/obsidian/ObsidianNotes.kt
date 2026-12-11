package io.github.serabin1.tydl.domain.obsidian


/**
 * A task line from a daily note. The text is trimmed and the checkbox marker is stripped; the
 * indent is kept so a carried task can be written back indented.
 */
data class Task(
    val text: String,
    val checked: Boolean,
    val indent: Int = 0,
) {
    fun line(checked: Boolean): String = " ".repeat(indent) + "- [${if (checked) "x" else " "}] $text"
}

/**
 * The daily-note sections Tydl acts on. Anchors are `---` lines, never hardcoded contents, so
 * the note template can change without breaking the guard.
 */
enum class ObsidianSection { ROUTINE, BACKLOG, REFLECTION }

/** How the intent screen picks suggested tasks. */
enum class TaskGate { HARD, SOFT, MIXED }

/**
 * The slices of a daily note Tydl reads and writes: the routine tasks, the carried backlog
 * tasks, and the reflection. Pure: no Android, no filesystem.
 */
data class ObsidianNote(
    val filename: String,
    val routineTasks: List<Task>,
    val carryOverTasks: List<Task>,
    val reflection: String?,
) {
    /** Unchecked routine tasks still pending — the routine-first gate reads from here. */
    val pendingRoutineTasks: List<Task>
        get() = routineTasks.filter { !it.checked }
}

/**
 * Pure rules over Tydl's Obsidian daily notes. The vault itself is an Android concern; this
 * object decides what the notes mean and how Tydl mutates them.
 */

/**
 * Pure rules over Tydl's Obsidian daily notes. The vault itself is an Android concern; this
 * object decides what the notes mean and how Tydl mutates them.
 */
object ObsidianNotes {

fun parse(content: String, filename: String = ""): ObsidianNote {
    val routineTasks = mutableListOf<Task>()
    val carryOverTasks = mutableListOf<Task>()
    val reflectionLines = mutableListOf<String>()
    var section: ObsidianSection = ObsidianSection.ROUTINE

    content.lineSequence().forEach { raw ->
        val line = raw.trimEnd()
        if (line.trim() == "---") {
            section = when (section) {
                ObsidianSection.ROUTINE -> ObsidianSection.BACKLOG
                ObsidianSection.BACKLOG -> ObsidianSection.REFLECTION
                else -> ObsidianSection.REFLECTION
            }
            return@forEach
        }
        val task = line.toTask()
        when (section) {
            ObsidianSection.ROUTINE -> task?.let { routineTasks.add(it) }
            ObsidianSection.BACKLOG -> task?.let { carryOverTasks.add(it) }
            ObsidianSection.REFLECTION -> if (task == null) reflectionLines.add(line)
        }
    }

    val reflectionText = reflectionLines
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != "-" && !it.startsWith(">") }
        .joinToString("\n")
    return ObsidianNote(
        filename = filename,
        routineTasks = routineTasks,
        carryOverTasks = carryOverTasks,
        reflection = reflectionText.ifBlank { null },
    )
}

/** Unchecked routine tasks still pending. */
fun pendingRoutineTasks(content: String): List<Task> = parse(content).pendingRoutineTasks

/** Unchecked backlog tasks waiting in the carry-over slot. */
fun carryOverTasks(content: String): List<Task> =
    parse(content).carryOverTasks.filter { !it.checked }

/** Count of checked tasks (`- [x]`) across routine and backlog sections. */
fun checkedTaskCount(content: String): Int {
    val note = parse(content)
    return note.routineTasks.count { it.checked } + note.carryOverTasks.count { it.checked }
}

/** Extracts first quote callout text from template content, including multi-line callout bodies. */
fun templateQuote(content: String): String? {
    val lines = content.lines()
    for (i in lines.indices) {
        val header = Regex("""^>\s*\[!quote\]\s*(.*)$""", RegexOption.IGNORE_CASE)
            .find(lines[i].trim()) ?: continue
        val parts = mutableListOf<String>()
        header.groupValues[1].trim().takeIf { it.isNotEmpty() }?.let(parts::add)
        var j = i + 1
        while (j < lines.size) {
            val body = Regex("""^>\s?(.*)$""").find(lines[j].trim())?.groupValues?.get(1)?.trim()
                ?: break
            if (body.isNotEmpty() && !body.startsWith("[!")) parts.add(body)
            j++
        }
        val quote = parts.joinToString(" ").trim()
        if (quote.isNotEmpty()) return quote
    }
    return null
}

}
