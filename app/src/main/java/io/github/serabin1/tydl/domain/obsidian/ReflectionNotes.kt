package io.github.serabin1.tydl.domain.obsidian

/** Writing into the REFLECTION slot: reflections, session start headers, extension bullets, and session-done rewrites. */
object ReflectionNotes {
    /**
     * Set the reflection. The first reflection of the day replaces the lone `- ` placeholder;
     * later ones append below, above the closing quote. Existing lines are kept verbatim so a
     * nested session block (extensions, done text) is never flattened.
     */
    fun withReflection(
        content: String,
        text: String,
    ): String {
        val paragraphs =
            text
                .trim()
                .split(Regex("\\n\\s*\\n"))
                .map { it.trim().replace(Regex("\\s+"), " ") }
                .filter { it.isNotBlank() }
        val bullets = if (paragraphs.isEmpty()) listOf("- ") else paragraphs.map { "- $it" }
        return withReflectionBullets(content, bullets)
    }

    /**
     * Appends a session start header `- HH:MM → reason` to today's REFLECTION slot.
     */
    fun withSessionStarted(
        content: String,
        header: String,
    ): String = withReflectionBullets(content, listOf(header))

    /**
     * Nests an extension bullet `\t- Nm → note` under its session header, right after any
     * earlier extensions for that same session. When the header isn't in today's note (session
     * crossed a day boundary), the bullet is appended as a standalone line.
     */
    fun withExtension(
        content: String,
        header: String,
        bullet: String,
    ): String {
        val lines = content.split("\n").toMutableList()
        val bounds = reflectionBounds(lines) ?: return content
        val headerIdx = lines.subList(bounds[0], bounds[1]).indexOfFirst { it.trim() == header }
        if (headerIdx < 0) return withReflectionBullets(content, listOf(bullet))
        val insertAt = insertionPointAfter(lines, bounds, bounds[0] + headerIdx)
        lines.add(insertAt, bullet)
        return lines.joinToString("\n")
    }

    /**
     * Nests a pause bullet under its still-open session header. When the header is not in today's
     * note (cross-day rollover), the nested bullet is skipped; the top-level pause line still stands.
     */
    fun withPause(
        content: String,
        header: String,
        bullet: String,
    ): String {
        val lines = content.split("\n").toMutableList()
        val bounds = reflectionBounds(lines) ?: return content
        val headerIdx = lines.subList(bounds[0], bounds[1]).indexOfFirst { it.trim() == header }
        if (headerIdx < 0) return content
        val insertAt = insertionPointAfter(lines, bounds, bounds[0] + headerIdx)
        lines.add(insertAt, bullet)
        return lines.joinToString("\n")
    }

    /**
     * Rewrites a session's start header in place to `- HH:MM to HH:MM → reason` and nests the
     * done text `\t- ...` beneath it (after any extensions). When the header isn't in today's
     * note, a standalone completed block is appended.
     */
    fun withSessionDone(
        content: String,
        startedHeader: String,
        endedHeader: String,
        doneBullet: String,
        rateMarker: String? = null,
    ): String {
        val lines = content.split("\n").toMutableList()
        val bounds = reflectionBounds(lines) ?: return content
        val headerIdx = lines.subList(bounds[0], bounds[1]).indexOfFirst { it.trim() == startedHeader }
        if (headerIdx < 0) {
            val block =
                buildList {
                    add(endedHeader)
                    add(doneBullet)
                    rateMarker?.let(::add)
                }
            return withReflectionBullets(content, block)
        }
        val absHeader = bounds[0] + headerIdx
        lines[absHeader] = endedHeader
        val insertAt = insertionPointAfter(lines, bounds, absHeader)
        lines.add(insertAt, doneBullet)
        if (rateMarker != null) lines.add(insertAt + 1, rateMarker)
        return lines.joinToString("\n")
    }

    /** First index after the header line and any nested bullets already belonging to that session. */
    private fun insertionPointAfter(
        lines: List<String>,
        bounds: IntArray,
        headerIndex: Int,
    ): Int {
        var insertAt = headerIndex + 1
        while (insertAt < bounds[1] &&
            (lines[insertAt].startsWith(" ") || lines[insertAt].startsWith("\t"))
        ) {
            insertAt++
        }
        return insertAt
    }
}
