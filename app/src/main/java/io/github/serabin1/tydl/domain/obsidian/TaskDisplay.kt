package io.github.serabin1.tydl.domain.obsidian

/** Human-facing task text: wikilinks and markdown links rendered as their display text. */
object TaskDisplay {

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

}
