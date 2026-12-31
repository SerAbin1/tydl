package io.github.serabin1.tydl.domain.obsidian

/**
 * Human-facing task text: wikilinks and markdown links rendered as their display text.
 * `[[Project]]: task` shows as "Project: task".
 */
object TaskDisplay {
    fun display(task: Task): String {
        val withoutReminder = TaskReminders.withoutReminder(task.text)
        val rendered = replaceMarkdownLinks(replaceWikilinks(withoutReminder))
        return rendered.trim().ifBlank { task.text }
    }

    private fun replaceMarkdownLinks(text: String): String {
        var result = text
        var pos = 0
        while (pos < result.length) {
            val bracketStart = result.indexOf("[", pos)
            if (bracketStart < 0) break
            val bracketEnd = result.indexOf("]", bracketStart + 1)
            if (bracketEnd < 0) break
            if (result.getOrNull(bracketEnd + 1) != '(') {
                pos = bracketEnd + 1
                continue
            }
            val closeParen = result.indexOf(')', bracketEnd + 2)
            if (closeParen < 0) {
                pos = bracketEnd + 1
                continue
            }
            val linkText = result.substring(bracketStart + 1, bracketEnd)
            result = result.substring(0, bracketStart) + linkText + result.substring(closeParen + 1)
            pos = bracketStart + linkText.length
        }
        return result
    }

    private fun replaceWikilinks(text: String): String {
        var result = text
        var pos = 0
        while (pos < result.length) {
            val start = result.indexOf("[[", pos)
            if (start < 0) break
            val end = result.indexOf("]]", start + 2)
            if (end < 0) break

            val inner = result.substring(start + 2, end)
            val replacement = wikiReplacement(inner)

            result = result.substring(0, start) + replacement + result.substring(end + 2)
            pos = start + replacement.length
        }
        return result
    }

    private fun wikiReplacement(inner: String): String {
        val parts = inner.split("|")
        val targetWithAlias = parts[0].trim()
        val alias = parts.getOrNull(1)?.trim() ?: ""
        val hasHeading = inner.contains('#')

        val baseTarget = targetWithAlias.substringBefore('#').trim()
        val heading = if (hasHeading) inner.substringAfter('#').trim() else ""

        return when {
            alias.isNotEmpty() -> alias
            hasHeading -> "$baseTarget → $heading"
            else -> baseTarget
        }
    }
}
