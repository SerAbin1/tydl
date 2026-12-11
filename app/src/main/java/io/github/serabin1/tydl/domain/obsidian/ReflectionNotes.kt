package io.github.serabin1.tydl.domain.obsidian

/** Writing into the REFLECTION slot: reflections, session start headers, extension bullets, and session-done rewrites. */
object ReflectionNotes {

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

}
