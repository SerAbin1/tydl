package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.domain.LazyTime

/** Stats reconstructed purely from a note's reflection blocks: completed sessions, extensions, elapsed minutes (focusMinutes and Break-session lazySessionMinutes), and per-hour check-offs. */
object ObsidianReconstruction {

data class ReconstructedDayStats(
    val checkedTasks: Int = 0,
    val allSessionsCompleted: Int = 0,
    val extensionsCount: Int = 0,
    val extensionsMinutes: Int = 0,
    val focusMinutes: Int = 0,
    val lazySessionMinutes: Int = 0,
    val taskCheckOffsBySessionHour: Map<Int, Int> = emptyMap(),
    val lazyEarnedPoints: Int = 0,
) {
    val lazyEarnedMinutes: Int
        get() = LazyTime.earnedMinutesFromPoints(lazyEarnedPoints)
}

private data class SessionEntry(
    val startMinutes: Int,
    val endMinutes: Int,
    val isBreak: Boolean,
    val extensionCount: Int,
    val extensionMinutes: Int,
    val isComplete: Boolean,
    val lazyRatePercent: Int? = null,
) {
    val durationMinutes: Int = ((endMinutes - startMinutes) % (24 * 60) + (24 * 60)) % (24 * 60)
    val startHour: Int = (startMinutes / 60) % 24
    val endHour: Int = (endMinutes / 60) % 24
}

private val sessionRegex = Regex("""^-\s+(\d{1,2}):(\d{2})\s+to\s+(\d{1,2}):(\d{2})\s+→\s+(.+)$""")
private val sessionStartRegex = Regex("""^-\s+(\d{1,2}):(\d{2})\s+→\s*(.*)$""")
private val extensionMinutesRegex = Regex("""^(\d+)\s*m\b""", RegexOption.IGNORE_CASE)
private val lazyRateRegex = Regex("""^tydl-lazy-rate:\s*(\d{1,3})\s*%\s*$""", RegexOption.IGNORE_CASE)

fun reconstructDayStats(content: String): ReconstructedDayStats {
    val sessions = parseSessions(content)
    val completedSessions = sessions.filter { it.isComplete }

    val taskCheckOffsBySessionHour = linkedMapOf<Int, Int>()
    completedSessions.forEach { session ->
        if (session.isBreak) return@forEach
        // Count start and end hour (fixture 4 rule). Same hour counts once.
        val hours = linkedSetOf(session.startHour, session.endHour)
        hours.forEach { hour ->
            taskCheckOffsBySessionHour[hour] = (taskCheckOffsBySessionHour[hour] ?: 0) + 1
        }
    }

    return ReconstructedDayStats(
        checkedTasks = ObsidianNotes.checkedTaskCount(content),
        allSessionsCompleted = completedSessions.size,
        extensionsCount = sessions.sumOf { it.extensionCount },
        extensionsMinutes = sessions.sumOf { it.extensionMinutes },
        focusMinutes = completedSessions.filter { !it.isBreak }.sumOf { it.durationMinutes },
        lazySessionMinutes = completedSessions.filter { it.isBreak }.sumOf { it.durationMinutes },
        taskCheckOffsBySessionHour = taskCheckOffsBySessionHour.toSortedMap(),
        lazyEarnedPoints = completedSessions
            .filter { !it.isBreak }
            .sumOf { session ->
                session.lazyRatePercent?.let { LazyTime.earnedPoints(session.durationMinutes, it) } ?: 0
            },
    )
}

private fun sessionEntry(
    startMinutes: Int,
    endMinutes: Int,
    reasonText: String,
    isComplete: Boolean,
) = SessionEntry(
    startMinutes = startMinutes,
    endMinutes = endMinutes,
    isBreak = reasonText.startsWith("Break:", ignoreCase = true),
    extensionCount = 0,
    extensionMinutes = 0,
    isComplete = isComplete,
)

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
            current = sessionEntry(
                startMinutes = sh.toInt() * 60 + sm.toInt(),
                endMinutes = eh.toInt() * 60 + em.toInt(),
                reasonText = reason.trim(),
                isComplete = true,
            )
            continue
        }

        val startMatch = sessionStartRegex.matchEntire(line.trim())
        if (startMatch != null) {
            flush()
            val (sh, sm, reason) = startMatch.destructured
            val startMinutes = sh.toInt() * 60 + sm.toInt()
            current = sessionEntry(
                startMinutes = startMinutes,
                endMinutes = startMinutes,
                reasonText = reason.trim(),
                isComplete = false,
            )
            continue
        }

        // Nested extension/detail bullet belongs to current session.
        val session = current
        if (session != null && line.isNotEmpty() && line[0].isWhitespace() && line.trimStart().startsWith("- ")) {
            val bullet = line.trim().removePrefix("- ").trim()
            val rate = lazyRateRegex.matchEntire(bullet)?.groupValues?.get(1)?.toIntOrNull()
            if (rate != null) {
                current = session.copy(lazyRatePercent = rate)
                continue
            }
            val minutes = extensionMinutesRegex.find(bullet)?.groupValues?.get(1)?.toIntOrNull()
            if (minutes != null) {
                current = session.copy(
                    extensionCount = session.extensionCount + 1,
                    extensionMinutes = session.extensionMinutes + minutes,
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
