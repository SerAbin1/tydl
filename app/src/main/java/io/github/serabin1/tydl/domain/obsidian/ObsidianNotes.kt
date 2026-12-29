package io.github.serabin1.tydl.domain.obsidian

/**
 * A task line from a daily note. The text is trimmed and the checkbox marker is stripped; the
 * indent is kept so a carried task can be written back indented.
 */
data class Task(
    val text: String,
    val checked: Boolean,
    val indent: Int = 0,
    val reminder: java.time.LocalDateTime? = null,
) {
    fun line(checked: Boolean): String {
        val base = " ".repeat(indent) + "- [${if (checked) "x" else " "}] $text"
        return reminder?.let { "$base ${TaskReminders.format(it)}" } ?: base
    }
}

/**
 * The daily-note sections Tydl acts on. Anchors are `---` lines, never hardcoded contents, so
 * the note template can change without breaking the guard.
 */
enum class ObsidianSection { ROUTINE, BACKLOG, REFLECTION }

/** The slices of a daily note Tydl reads and writes: the routine tasks, the carried backlog
 * tasks, and the reflection. Pure: no Android, no filesystem.
 */
data class ObsidianNote(
    val filename: String,
    val routineTasks: List<Task>,
    val carryOverTasks: List<Task>,
    val reflection: String?,
) {
    /** Every unchecked task in the note: routine section then backlog section, note order. */
    val pendingTasks: List<Task>
        get() = (routineTasks + carryOverTasks).filter { !it.checked }
}

/**
 * Pure rules over Tydl's Obsidian daily notes. The vault itself is an Android concern; this
 * object decides what the notes mean and how Tydl mutates them.
 */
object ObsidianNotes {
    fun parse(
        content: String,
        filename: String = "",
    ): ObsidianNote {
        val routineTasks = mutableListOf<Task>()
        val carryOverTasks = mutableListOf<Task>()
        val reflectionLines = mutableListOf<String>()
        var section: ObsidianSection = ObsidianSection.ROUTINE

        content.lineSequence().forEach { raw ->
            val line = raw.trimEnd()
            if (line.trim() == "---") {
                section =
                    when (section) {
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

        val reflectionText =
            reflectionLines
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

    /** Unchecked backlog tasks waiting in the carry-over slot. */
    fun carryOverTasks(content: String): List<Task> = parse(content).carryOverTasks.filter { !it.checked }

    /** Count of checked tasks (`- [x]`) across routine and backlog sections. */
    fun checkedTaskCount(content: String): Int {
        val note = parse(content)
        return note.routineTasks.count { it.checked } + note.carryOverTasks.count { it.checked }
    }
}
