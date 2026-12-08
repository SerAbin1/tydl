package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.domain.TydlDay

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
object ObsidianNotes {

    const val MAX_SUGGESTIONS = 3

    /** The four task buttons on the intent screen: the gate's suggestions plus one random backlog task. */
    const val TASK_SLOTS = MAX_SUGGESTIONS + 1

    /** Formats a daily-note filename from a user-facing pattern (DD/MM/YYYY) using LocalDate. */
    fun dailyNoteName(format: String, date: java.time.LocalDate): String =
        date.format(dateFormatter(format)) + ".md"


    /** Parses a daily-note filename into its date, or null when it doesn't match the format. */
    fun parseDailyNoteDate(name: String, format: String): java.time.LocalDate? {
        val base = name.removeSuffix(".md")
        return runCatching {
            java.time.LocalDate.parse(base, dateFormatter(format))
        }.getOrNull()
    }

    /** Most recent earlier daily-note filename by actual date, ignoring non-matching files. */
    fun latestEarlierDailyNote(names: List<String>, beforeName: String, format: String): String? {
        val beforeDate = parseDailyNoteDate(beforeName, format) ?: return null
        return names
            .mapNotNull { n -> parseDailyNoteDate(n, format)?.let { n to it } }
            .filter { (_, d) -> d.isBefore(beforeDate) }
            .maxByOrNull { (_, d) -> d.toEpochDay() }
            ?.first
    }

    private fun dateFormatter(format: String): java.time.format.DateTimeFormatter {
        val pattern = format
            .replace("YYYY", "yyyy")
            .replace("YY", "yy")
            .replace("DD", "dd")
        return java.time.format.DateTimeFormatter.ofPattern(pattern)
    }

    private val taskRegex = Regex("""^\s*[-*]\s\[([ xX])\]\s*(.+)$""")
    private val whitespaceRegex = Regex("\\s+")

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

    /** Human-facing task text: wikilink alias, link text, or plain text. `[[Project]]: task` shows as "Project: task". */
    fun display(task: Task): String {
        var text = task.text

        // Process all wikilinks [[...]]: alias takes precedence over heading, target→heading format
        var pos = 0
        while (pos < text.length) {
            val start = text.indexOf("[[", pos)
            if (start < 0) break
            val end = text.indexOf("]]", start + 2)
            if (end < 0) break

            val inner = text.substring(start + 2, end)
            val parts = inner.split("|")
            val targetWithAlias = parts[0].trim()
            val alias = parts.getOrNull(1)?.trim() ?: ""
            val hasHeading = inner.contains('#')

            // Extract base target (before #) and heading (after #)
            val baseTarget = targetWithAlias.substringBefore('#').trim()
            val heading = if (hasHeading) inner.substringAfter('#').trim() else ""

            var replacement: String
            if (alias.isNotEmpty()) {
                // Alias takes precedence over heading
                replacement = alias
            } else if (hasHeading) {
                replacement = "$baseTarget → $heading"
            } else {
                replacement = baseTarget
            }

            text = text.substring(0, start) + replacement + text.substring(end + 2)
            pos = start + replacement.length
        }

        // Process all markdown links [text](url): replace with link text, preserve surrounding
        pos = 0
        while (pos < text.length) {
            val bracketStart = text.indexOf("[", pos)
            if (bracketStart < 0) break
            val bracketEnd = text.indexOf("]", bracketStart + 1)
            if (bracketEnd < 0) break
            val afterBracket = text.substring(bracketEnd + 1)
            val parenStart = afterBracket.indexOf("(")
            if (parenStart < 0 || parenStart != 0) {
                // Not a markdown link (no `(` immediately after `]`)
                pos = bracketEnd + 1
                continue
            }
            val closeParenEnd = afterBracket.indexOf(")")
            if (closeParenEnd < 0) {
                pos = bracketEnd + 1
                continue
            }
            val linkText = text.substring(bracketStart + 1, bracketEnd)

            // Remove [linkText](url) and keep just linkText, preserving surrounding text
            val beforeBracket = text.substring(0, bracketStart)
            val afterCloseParen = text.substring(bracketEnd + 1 + closeParenEnd + 1)
            text = beforeBracket + linkText + afterCloseParen
            pos = bracketStart + linkText.length
        }

        return text.trim().ifBlank { task.text }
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
        val carried = carryOverTasks(previousContent)
        if (carried.isEmpty()) return null
        val today = parse(todayContent)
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

    /**
     * Set the reflection. The first reflection of the day replaces the lone `- ` placeholder;
     * later ones append below, above the closing quote. Existing lines are kept verbatim so a
     * nested session block (extensions, done text) is never flattened.
     */
    fun withReflection(content: String, text: String): String {
        val paragraphs = text.trim().split(Regex("\\n\\s*\\n"))
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotBlank() }
        val bullets = if (paragraphs.isEmpty()) listOf("- ") else paragraphs.map { "- $it" }
        return withReflectionBullets(content, bullets)
    }

    /**
     * Appends a session start header `- HH:MM → reason` to today's REFLECTION slot.
     */
    fun withSessionStarted(content: String, header: String): String =
        withReflectionBullets(content, listOf(header))

    /**
     * Nests an extension bullet `\t- Nm → note` under its session header, right after any
     * earlier extensions for that same session. When the header isn't in today's note (session
     * crossed a day boundary), the bullet is appended as a standalone line.
     */
    fun withExtension(content: String, header: String, bullet: String): String {
        val lines = content.split("\n").toMutableList()
        val bounds = reflectionBounds(lines) ?: return content
        val start = bounds[0]
        val end = bounds[1]
        val region = lines.subList(start, end)
        val headerIdx = region.indexOfFirst { it.trim() == header }
        if (headerIdx < 0) return withReflectionBullets(content, listOf(bullet))
        val absHeader = start + headerIdx
        // Insert after the header and any nested bullets already belonging to this session.
        var insertAt = absHeader + 1
        while (insertAt < end && (lines[insertAt].startsWith(" ") || lines[insertAt].startsWith("\t"))) {
            insertAt++
        }
        lines.add(insertAt, bullet)
        return lines.joinToString("\n")
    }

    /**
     * Rewrites a session's start header in place to `- HH:MM to HH:MM → reason` and nests the
     * done text `\t- ...` beneath it (after any extensions). When the header isn't in today's
     * note, a standalone completed block is appended.
     */
    fun withSessionDone(content: String, startedHeader: String, endedHeader: String, doneBullet: String): String {
        val lines = content.split("\n").toMutableList()
        val bounds = reflectionBounds(lines) ?: return content
        val start = bounds[0]
        val end = bounds[1]
        val region = lines.subList(start, end)
        val headerIdx = region.indexOfFirst { it.trim() == startedHeader }
        if (headerIdx < 0) return withReflectionBullets(content, listOf(endedHeader, doneBullet))
        val absHeader = start + headerIdx
        lines[absHeader] = endedHeader
        var insertAt = absHeader + 1
        while (insertAt < end && (lines[insertAt].startsWith(" ") || lines[insertAt].startsWith("\t"))) {
            insertAt++
        }
        lines.add(insertAt, doneBullet)
        return lines.joinToString("\n")
    }

    /** Bounds of today's REFLECTION region: [first line after the second `---`, line of the closing `>` quote). */
    private fun reflectionBounds(lines: List<String>): IntArray? {
        val second = separatorIndex(lines, 2)
        if (second < 0) return null
        val quoteIdx = (second + 1 until lines.size).firstOrNull { lines[it].trim().startsWith(">") }
        val end = quoteIdx ?: lines.size
        return intArrayOf(second + 1, end)
    }

    /** Rebuilds the reflection region from its raw lines (indentation preserved), dropping the
     * lone `-` placeholder and blank lines, then appending [newBullets]. */
    private fun withReflectionBullets(content: String, newBullets: List<String>): String {
        val lines = content.split("\n").toMutableList()
        val bounds = reflectionBounds(lines) ?: return content
        val start = bounds[0]
        val end = bounds[1]
        val existing = lines.subList(start, end)
            .filter { it.trim().isNotEmpty() && it.trim() != "-" }
        val updated = existing + newBullets
        return (lines.subList(0, start) + updated + lines.subList(end, lines.size))
            .joinToString("\n")
    }

    private fun String.toTask(): Task? =
        taskRegex.matchEntire(trim())?.let { match ->
            Task(
                text = match.groupValues[2].trim(),
                checked = match.groupValues[1].equals("x", ignoreCase = true),
                indent = this.takeWhile { it.isWhitespace() }.length,
            )
        }

    private fun separatorIndex(lines: List<String>, ordinal: Int): Int {
        var seen = 0
        for (index in lines.indices) {
            if (lines[index].trim() == "---") {
                seen++
                if (seen == ordinal) return index
            }
        }
        return -1
    }

    // -----------------------------------------------------------------
    // Reconciliation (pure): Obsidian-owned stats reconstructed from a note
    // -----------------------------------------------------------------

    data class ReconstructedDayStats(
        val tasksDone: Int = 0,
        val sessionsCompleted: Int = 0,
        val extensionsCount: Int = 0,
        val extensionsMinutes: Int = 0,
        val totalMinutes: Int = 0,
        val taskDoneByHour: Map<Int, Int> = emptyMap(),
    )

    private data class SessionEntry(
        val startMinutes: Int,
        val endMinutes: Int,
        val reason: String,
        val isBreak: Boolean,
        val extensionCount: Int,
        val extensionMinutes: Int,
    ) {
        val durationMinutes: Int = ((endMinutes - startMinutes) % (24 * 60) + (24 * 60)) % (24 * 60)
        val startHour: Int = (startMinutes / 60) % 24
        val endHour: Int = (endMinutes / 60) % 24
    }

    private val sessionRegex = Regex("""^-\s+(\d{1,2}):(\d{2})\s+to\s+(\d{1,2}):(\d{2})\s+→\s+(.+)$""")
    private val extensionMinutesRegex = Regex("""^(\d+)\s*m\b""", RegexOption.IGNORE_CASE)

    fun reconstructDayStats(content: String): ReconstructedDayStats {
        val sessions = parseSessions(content)

        val taskDoneByHour = linkedMapOf<Int, Int>()
        sessions.forEach { session ->
            if (session.isBreak) return@forEach
            // Count start and end hour (fixture 4 rule). Same hour counts once.
            val hours = linkedSetOf(session.startHour, session.endHour)
            hours.forEach { hour ->
                taskDoneByHour[hour] = (taskDoneByHour[hour] ?: 0) + 1
            }
        }

        return ReconstructedDayStats(
            tasksDone = checkedTaskCount(content),
            sessionsCompleted = sessions.size,
            extensionsCount = sessions.sumOf { it.extensionCount },
            extensionsMinutes = sessions.sumOf { it.extensionMinutes },
            totalMinutes = sessions.filter { !it.isBreak }.sumOf { it.durationMinutes },
            taskDoneByHour = taskDoneByHour.toSortedMap(),
        )
    }

    private fun parseSessions(content: String): List<SessionEntry> {
        val lines = content.lines()
        val start = separatorIndex(lines, 2)
        if (start < 0) return emptyList()
        val end = lines.drop(start + 1).indexOfFirst { it.trim().startsWith(">") }
            .let { if (it < 0) lines.size else start + 1 + it }

        val sessions = mutableListOf<SessionEntry>()
        var current: SessionEntry? = null
        fun flush() { current?.let { sessions.add(it) }; current = null }

        for (i in (start + 1) until end) {
            val line = lines[i]
            val sessionMatch = sessionRegex.matchEntire(line.trim())
            if (sessionMatch != null) {
                flush()
                val (sh, sm, eh, em, reason) = sessionMatch.destructured
                val reasonText = reason.trim()
                current = SessionEntry(
                    startMinutes = sh.toInt() * 60 + sm.toInt(),
                    endMinutes = eh.toInt() * 60 + em.toInt(),
                    reason = reasonText,
                    isBreak = reasonText.startsWith("Break:", ignoreCase = true),
                    extensionCount = 0,
                    extensionMinutes = 0,
                )
                continue
            }

            // Nested extension/detail bullet belongs to current session.
            if (current != null && line.isNotEmpty() && line[0].isWhitespace() && line.trimStart().startsWith("- ")) {
                val bullet = line.trim().removePrefix("- ").trim()
                val minutes = extensionMinutesRegex.find(bullet)?.groupValues?.get(1)?.toIntOrNull()
                if (minutes != null) {
                    current = current!!.copy(
                        extensionCount = current!!.extensionCount + 1,
                        extensionMinutes = current!!.extensionMinutes + minutes,
                    )
                }
                // Non-minute bullets are session notes/reflection details, not extensions.
            }
            // Other lines (quotes, blanks, plain text) are ignored.
        }
        flush()
        return sessions
    }
}
