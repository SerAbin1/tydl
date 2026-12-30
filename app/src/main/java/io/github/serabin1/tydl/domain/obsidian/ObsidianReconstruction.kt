package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.domain.LeisureTime

/** Stats reconstructed purely from a note's reflection blocks: completed sessions, extensions, active (pause-excluded) minutes (focusMinutes and Break-session leisureSessionMinutes), and per-hour check-offs. */
object ObsidianReconstruction {
    data class ReconstructedDayStats(
        val checkedTasks: Int = 0,
        val allSessionsCompleted: Int = 0,
        val extensionsCount: Int = 0,
        val extensionsMinutes: Int = 0,
        val focusMinutes: Int = 0,
        val leisureSessionMinutes: Int = 0,
        val taskCheckOffsBySessionHour: Map<Int, Int> = emptyMap(),
        val leisureEarnedPoints: Int = 0,
    ) {
        val leisureEarnedMinutes: Int
            get() = LeisureTime.earnedMinutesFromPoints(leisureEarnedPoints)
    }

    private data class SessionEntry(
        val startMinutes: Int,
        val endMinutes: Int,
        val isBreak: Boolean,
        val extensionCount: Int,
        val extensionMinutes: Int,
        val isComplete: Boolean,
        val leisureRatePercent: Int? = null,
        val pausedMinutes: Int = 0,
    ) {
        /** Wall-clock span between header times, before subtracting nested pauses. */
        val wallDurationMinutes: Int = ((endMinutes - startMinutes) % (24 * 60) + (24 * 60)) % (24 * 60)

        /** Active minutes used for focus/leisure stats and earned points. */
        val durationMinutes: Int = (wallDurationMinutes - pausedMinutes).coerceAtLeast(0)
        val startHour: Int = (startMinutes / 60) % 24

        /**
         * Wall-clock hours the session overlaps. Ending exactly on an hour boundary (e.g. 18:00) does not
         * count the hour it ends in (hour 18); ending mid-hour (e.g. 18:12) does count hour 18.
         */
        fun hoursOverlapped(): List<Int> {
            if (wallDurationMinutes == 0) return listOf(startHour)
            val hours = mutableListOf<Int>()
            var elapsed = 0
            while (elapsed < wallDurationMinutes) {
                val absMinute = startMinutes + elapsed
                hours.add((absMinute / 60) % 24)
                elapsed = ((absMinute / 60 + 1) * 60) - startMinutes
            }
            return hours
        }
    }

    private val sessionRegex = Regex("""^-\s+(\d{1,2}):(\d{2})\s+to\s+(\d{1,2}):(\d{2})\s+→\s+(.+)$""")
    private val sessionStartRegex = Regex("""^-\s+(\d{1,2}):(\d{2})\s+→\s*(.*)$""")
    private val extensionMinutesRegex = Regex("""^(\d+)\s*m\b""", RegexOption.IGNORE_CASE)
    private val leisureRateRegex = Regex("""^tydl-leisure-rate:\s*(\d{1,3})\s*%\s*$""", RegexOption.IGNORE_CASE)
    private val pauseRegex = Regex("""^Pause\s*\((\d+)\s*min\)(?::.*)?$""", RegexOption.IGNORE_CASE)

    fun reconstructDayStats(content: String): ReconstructedDayStats {
        val sessions = parseSessions(content)
        val completedSessions = sessions.filter { it.isComplete }

        val taskCheckOffsBySessionHour = linkedMapOf<Int, Int>()
        completedSessions.forEach { session ->
            if (session.isBreak) return@forEach
            // Count every wall-clock hour the session overlaps; each hour counts once per session.
            session.hoursOverlapped().forEach { hour ->
                taskCheckOffsBySessionHour[hour] = (taskCheckOffsBySessionHour[hour] ?: 0) + 1
            }
        }

        return ReconstructedDayStats(
            checkedTasks = ObsidianNotes.checkedTaskCount(content),
            allSessionsCompleted = completedSessions.size,
            extensionsCount = sessions.sumOf { it.extensionCount },
            extensionsMinutes = sessions.sumOf { it.extensionMinutes },
            focusMinutes = completedSessions.filter { !it.isBreak }.sumOf { it.durationMinutes },
            leisureSessionMinutes = completedSessions.filter { it.isBreak }.sumOf { it.durationMinutes },
            taskCheckOffsBySessionHour = taskCheckOffsBySessionHour.toSortedMap(),
            leisureEarnedPoints =
                completedSessions
                    .filter { !it.isBreak }
                    .sumOf { session ->
                        session.leisureRatePercent?.let { LeisureTime.earnedPoints(session.durationMinutes, it) } ?: 0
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
        val end =
            lines
                .drop(start + 1)
                .indexOfFirst { it.trim().startsWith(">") }
                .let { if (it < 0) lines.size else start + 1 + it }

        val sessions = mutableListOf<SessionEntry>()
        var current: SessionEntry? = null

        fun flush() {
            current?.let { sessions.add(it) }
            current = null
        }

        for (i in (start + 1) until end) {
            val line = lines[i]
            val sessionMatch = sessionRegex.matchEntire(line.trim())
            if (sessionMatch != null) {
                flush()
                val (sh, sm, eh, em, reason) = sessionMatch.destructured
                current =
                    sessionEntry(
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
                current =
                    sessionEntry(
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
                val rate =
                    leisureRateRegex
                        .matchEntire(bullet)
                        ?.groupValues
                        ?.get(1)
                        ?.toIntOrNull()
                if (rate != null) {
                    current = session.copy(leisureRatePercent = rate)
                    continue
                }
                val paused =
                    pauseRegex
                        .matchEntire(bullet)
                        ?.groupValues
                        ?.get(1)
                        ?.toIntOrNull()
                if (paused != null) {
                    current = session.copy(pausedMinutes = session.pausedMinutes + paused)
                    continue
                }
                val minutes =
                    extensionMinutesRegex
                        .find(bullet)
                        ?.groupValues
                        ?.get(1)
                        ?.toIntOrNull()
                if (minutes != null) {
                    current =
                        session.copy(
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
