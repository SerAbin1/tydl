package io.github.serabin1.tydl.domain.obsidian

/** Shared line-level helpers for the obsidian note objects: task-line parsing, section separators, and the reflection region. Internal: implementation detail, not API. */
internal val taskRegex = Regex("""^\s*[-*]\s\[([ xX])\]\s*(.+)$""")
internal val whitespaceRegex = Regex("\\s+")

/** Bounds of today's REFLECTION region: [first line after the second `---`, line of the closing `>` quote). */
internal fun reflectionBounds(lines: List<String>): IntArray? {
    val second = separatorIndex(lines, 2)
    if (second < 0) return null
    val quoteIdx = (second + 1 until lines.size).firstOrNull { lines[it].trim().startsWith(">") }
    val end = quoteIdx ?: lines.size
    return intArrayOf(second + 1, end)
}

/** Rebuilds the reflection region from its raw lines (indentation preserved), dropping the
 * lone `-` placeholder and blank lines, then appending [newBullets]. */
internal fun withReflectionBullets(
    content: String,
    newBullets: List<String>,
): String {
    val lines = content.split("\n").toMutableList()
    val bounds = reflectionBounds(lines) ?: return content
    val start = bounds[0]
    val end = bounds[1]
    val existing =
        lines
            .subList(start, end)
            .filter { it.trim().isNotEmpty() && it.trim() != "-" }
    val updated = existing + newBullets
    return (lines.subList(0, start) + updated + lines.subList(end, lines.size))
        .joinToString("\n")
}

internal fun String.toTask(): Task? =
    taskRegex.matchEntire(trim())?.let { match ->
        val parsed = TaskReminders.split(match.groupValues[2].trim())
        Task(
            text = parsed.text,
            checked = match.groupValues[1].equals("x", ignoreCase = true),
            indent = this.takeWhile { it.isWhitespace() }.length,
            reminder = parsed.reminder,
        )
    }

internal fun separatorIndex(
    lines: List<String>,
    ordinal: Int,
): Int {
    var seen = 0
    for (index in lines.indices) {
        if (lines[index].trim() == "---") {
            seen++
            if (seen == ordinal) return index
        }
    }
    return -1
}
