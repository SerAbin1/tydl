package io.github.serabin1.tydl.domain.obsidian

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReflectionNotesTest {
    @Test
    fun `the first reflection replaces the lone placeholder`() {
        val updated = ReflectionNotes.withReflection(noteContent, "went well")

        assertTrue(updated.contains("- went well"))
        assertTrue(!updated.contains("\n-\n") && !updated.contains("- \n"))
    }

    @Test
    fun `later reflections append below the first, above the closing quote`() {
        val once = ReflectionNotes.withReflection(noteContent, "went well")
        val twice = ReflectionNotes.withReflection(once, "felt rough")

        assertTrue(twice.contains("- went well"))
        assertTrue(twice.contains("- felt rough"))
        assertTrue(twice.indexOf("- felt rough") > twice.indexOf("- went well"))
        assertTrue(twice.contains("> [!quote] Consistency Before Greatness"))
    }

    @Test
    fun `session start header is appended to an empty reflection slot`() {
        val updated = ReflectionNotes.withSessionStarted(noteContent, "- 00:16 → finish the design doc")

        assertTrue(updated.contains("- 00:16 → finish the design doc"))
        assertTrue(updated.contains("> [!quote] Consistency Before Greatness"))
        assertTrue(!updated.contains("\n-\n") && !updated.contains("- \n"))
    }

    @Test
    fun `extension nests under its own session even when a sibling session follows`() {
        val content =
            "Today, 22-11-2026\n\n---\n\n---\n\n" +
                "- 00:16 → finish the design doc\n\t- 45m → design note\n" +
                "- 00:30 → clear the inbox\n> [!quote] Consistency Before Greatness"
        val updated =
            ReflectionNotes.withExtension(
                content,
                "- 00:16 → finish the design doc",
                "\t- 13m → more design note",
            )

        val designIdx = updated.indexOf("- 00:16 → finish the design doc")
        val moreIdx = updated.indexOf("\t- 13m → more design note")
        val inboxIdx = updated.indexOf("- 00:30 → clear the inbox")
        assertTrue(designIdx < moreIdx && moreIdx < inboxIdx)
        assertTrue(updated.contains("\t- 45m → design note"))
        assertTrue(updated.contains("\t- 13m → more design note"))
    }

    @Test
    fun `extension stacks after earlier extensions for the same session`() {
        val updated =
            ReflectionNotes.withExtension(
                sessionNote(),
                "- 00:16 → finish the design doc",
                "\t- 13m → Some more refactors done",
            )

        val headerIdx = updated.indexOf("- 00:16 → finish the design doc")
        val firstIdx = updated.indexOf("\t- 45m → Implementation underway.")
        val secondIdx = updated.indexOf("\t- 13m → Some more refactors done")
        assertTrue(headerIdx < firstIdx && firstIdx < secondIdx)
        assertTrue(updated.indexOf("> [!quote]") > secondIdx)
    }

    @Test
    fun `extension without a matching session header is appended as a standalone bullet`() {
        val updated = ReflectionNotes.withExtension(sessionNote(), "- 00:99 → nowhere", "\t- 5m → orphan")

        assertTrue(updated.contains("\t- 5m → orphan"))
        assertTrue(updated.indexOf("\t- 5m → orphan") > updated.indexOf("- 00:16 → finish the design doc"))
    }

    @Test
    fun `session done rewrites the header to start-to-end and nests the done text`() {
        val ended = "- 00:16 to 00:40 → finish the design doc"
        val done = "\t- Took much longer but I'm the better for it, I think."
        val updated = ReflectionNotes.withSessionDone(sessionNote(), "- 00:16 → finish the design doc", ended, done)

        assertTrue(updated.contains(ended))
        assertTrue(!updated.contains("- 00:16 → finish the design doc"))
        val doneIdx = updated.indexOf(done)
        assertTrue(doneIdx > updated.indexOf(ended))
        assertTrue(updated.indexOf("\t- 45m → Implementation underway.") < doneIdx)
        assertTrue(updated.indexOf("> [!quote]") > doneIdx)
    }

    @Test
    fun `session done writes the leisure rate marker after the done reflection`() {
        val ended = "- 00:16 to 00:40 → finish the design doc"
        val done = "\t- Took much longer but I'm the better for it, I think."
        val marker = "\t- tydl-leisure-rate: 27%"
        val updated =
            ReflectionNotes.withSessionDone(
                sessionNote(),
                "- 00:16 → finish the design doc",
                ended,
                done,
                rateMarker = marker,
            )

        val extIdx = updated.indexOf("\t- 45m → Implementation underway.")
        val doneIdx = updated.indexOf(done)
        val markerIdx = updated.indexOf(marker)
        val quoteIdx = updated.indexOf("> [!quote]")
        assertTrue(extIdx < doneIdx)
        assertTrue(doneIdx < markerIdx)
        assertTrue(markerIdx < quoteIdx)
    }

    @Test
    fun `session done without a matching header appends a standalone completed block`() {
        val ended = "- 00:16 to 00:40 → finish the design doc"
        val done = "\t- Took much longer but I'm the better for it, I think."
        val updated = ReflectionNotes.withSessionDone(sessionNote(), "- 00:99 → nowhere", ended, done)

        assertTrue(updated.contains(ended))
        assertTrue(updated.contains(done))
        assertTrue(updated.indexOf(done) > updated.indexOf(ended))
    }

    @Test
    fun `standalone completed block keeps header then done then leisure rate marker`() {
        val ended = "- 00:16 to 00:40 → finish the design doc"
        val done = "\t- Took much longer but I'm the better for it, I think."
        val marker = "\t- tydl-leisure-rate: 50%"
        val updated =
            ReflectionNotes.withSessionDone(
                sessionNote(),
                "- 00:99 → nowhere",
                ended,
                done,
                rateMarker = marker,
            )

        val endedIdx = updated.indexOf(ended)
        val doneIdx = updated.indexOf(done)
        val markerIdx = updated.indexOf(marker)
        assertTrue(endedIdx < doneIdx)
        assertTrue(doneIdx < markerIdx)
    }

    @Test
    fun `withReflection preserves nested session extensions instead of flattening them`() {
        val updated = ReflectionNotes.withReflection(sessionNote(), "Pause (10 min): stretch")

        assertTrue(updated.contains("- 00:16 → finish the design doc"))
        assertTrue(updated.contains("\t- 45m → Implementation underway."))
        assertTrue(updated.contains("- Pause (10 min): stretch"))
        assertTrue(updated.indexOf("\t- 45m") < updated.indexOf("- Pause"))
    }

    @Test
    fun `a blank reflection leaves no reflection text`() {
        val updated = ReflectionNotes.withReflection(noteContent, "   ")

        assertNull(ObsidianNotes.parse(updated).reflection)
        assertTrue(updated.contains("> [!quote] Consistency Before Greatness"))
    }

    @Test
    fun `a multi-paragraph reflection becomes one bullet per paragraph`() {
        val updated = ReflectionNotes.withReflection(noteContent, "first part\n\nsecond part")

        assertTrue(updated.contains("- first part"))
        assertTrue(updated.contains("- second part"))
        assertTrue(updated.indexOf("- first part") < updated.indexOf("- second part"))
        assertTrue(updated.indexOf("- second part") < updated.indexOf("> [!quote]"))
    }

    @Test
    fun `withPause nests the pause under its active session header`() {
        val updated =
            ReflectionNotes.withPause(
                sessionNote(),
                "- 00:16 → finish the design doc",
                "\t- Pause (10 min): stretch",
            )

        val headerIdx = updated.indexOf("- 00:16 → finish the design doc")
        val pauseIdx = updated.indexOf("\t- Pause (10 min): stretch")
        val quoteIdx = updated.indexOf("> [!quote]")
        assertTrue(headerIdx < pauseIdx)
        assertTrue(pauseIdx < quoteIdx)
    }

    @Test
    fun `withPause skips the nested bullet when the session header is not in today's note`() {
        val updated =
            ReflectionNotes.withPause(
                sessionNote(),
                "- 00:99 → nowhere",
                "\t- Pause (10 min): stretch",
            )

        assertTrue(!updated.contains("\t- Pause (10 min): stretch"))
    }
}
