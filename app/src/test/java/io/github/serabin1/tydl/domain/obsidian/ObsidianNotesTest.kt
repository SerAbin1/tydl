package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.domain.TydlDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ObsidianNotesTest {

    @Test
    fun `routine tasks are parsed from the first block`() {
        val note = ObsidianNotes.parse(template, "22-11-2026.md")

        assertEquals("Write the design doc", note.routineTasks[0].text)
        assertEquals(false, note.routineTasks[0].checked)
        assertEquals("Polish the settings screen", note.routineTasks[1].text)
    }

    @Test
    fun `carry over tasks are parsed from the second block`() {
        val content = """
            Today, 22-11-2026

            - [ ] Write the design doc

            ---

            - [ ] Buy groceries
            - [ ] Ship the release

            ---

            -
            > [!quote] Consistency Before Greatness
            """.trimIndent()
        val note = ObsidianNotes.parse(content, "22-11-2026.md")

        assertEquals(listOf("Buy groceries", "Ship the release"), note.carryOverTasks.map { it.text })
    }

    @Test
    fun `reflection is the text after the second anchor, ignoring the placeholder and the quote`() {
        val content = """
            Today, 22-11-2026

            - [ ] Write the design doc

            ---

            -

            > [!quote] Consistency Before Greatness

            ---

            - went well
            """.trimIndent()
        val note = ObsidianNotes.parse(content, "22-11-2026.md")

        assertEquals("- went well", note.reflection)
    }

    @Test
    fun `an empty reflection slot parses as null`() {
        assertNull(ObsidianNotes.parse(template, "22-11-2026.md").reflection)
    }

    @Test
    fun `pending routine tasks are the unchecked ones`() {
        val content = """
            Today, 22-11-2026

            - [ ] Write the design doc
            - [x] Polish the settings screen

            ---

            -

            > [!quote] Consistency Before Greatness
            """.trimIndent()
        val note = ObsidianNotes.parse(content, "22-11-2026.md")

        assertEquals(listOf("Write the design doc"), ObsidianNotes.pendingRoutineTasks(content).map { it.text })
    }

    @Test
    fun `carry over tasks are the unchecked backlog tasks`() {
        val content = """
            Today, 22-11-2026

            - [ ] Write the design doc

            ---

            - [ ] Buy groceries
            - [x] Ship the release

            ---

            -
            > [!quote] Consistency Before Greatness
            """.trimIndent()
        val note = ObsidianNotes.parse(content, "22-11-2026.md")

        assertEquals(listOf("Buy groceries"), ObsidianNotes.carryOverTasks(content).map { it.text })
    }

    @Test
    fun `effective date is previous day before rollover hour`() {
        val now = java.time.LocalDateTime.of(2026, 11, 24, 3, 59)
        assertEquals(java.time.LocalDate.of(2026, 11, 23), TydlDay.of(now, rolloverHour = 4))
    }

    @Test
    fun `effective date is same day at and after rollover hour`() {
        val at = java.time.LocalDateTime.of(2026, 11, 24, 4, 0)
        val after = java.time.LocalDateTime.of(2026, 11, 24, 23, 30)
        assertEquals(java.time.LocalDate.of(2026, 11, 24), TydlDay.of(at, rolloverHour = 4))
        assertEquals(java.time.LocalDate.of(2026, 11, 24), TydlDay.of(after, rolloverHour = 4))
    }

    @Test
    fun `template quote extracts first quote callout`() {
        val content = """
            Today

            ---

            -

            ---

            -
            > [!quote] Consistency Before Greatness
        """.trimIndent()
        assertEquals("Consistency Before Greatness", ObsidianNotes.templateQuote(content))
    }

    @Test
    fun `template quote extracts multi-line callout body`() {
        val content = """
            [On Writing as Thinking](https://example.com)

            >[!quote]
            > Consistency Before Greatness.
            > Journey Before Destination.

            - [ ] Task
            ---
            ---
            -
            >[!quote] Abraham Lincoln
            >"Give me six hours to chop down a tree and I will spend the first four sharpening the axe."
        """.trimIndent()
        assertEquals(
            "Consistency Before Greatness. Journey Before Destination.",
            ObsidianNotes.templateQuote(content),
        )
    }

    @Test
    fun `checked task count includes checked routine and backlog tasks`() {
        val content = """
            Today, 22-11-2026

            - [ ] Write the design doc
            - [x] Polish the settings screen

            ---

            - [ ] Buy groceries
            - [x] Ship the release

            ---

            -
            > [!quote] Consistency Before Greatness
            """.trimIndent()

        assertEquals(2, ObsidianNotes.checkedTaskCount(content))
    }

    @Test
    fun `checked task count is zero when nothing is checked`() {
        val content = """
            Today, 22-11-2026

            - [ ] Write the design doc

            ---

            - [ ] Buy groceries

            ---

            -
            > [!quote] Consistency Before Greatness
            """.trimIndent()

        assertEquals(0, ObsidianNotes.checkedTaskCount(content))
    }

    @Test
    fun `checked task count ignores unchecked tasks and counts only boxes`() {
        val content = """
            Today, 22-11-2026

            - [x] Done routine
            - [ ] Pending routine
            - [x] Done routine two

            ---

            - [x] Done backlog

            ---

            -
            > [!quote] Consistency Before Greatness
            """.trimIndent()

        assertEquals(3, ObsidianNotes.checkedTaskCount(content))
    }
}
