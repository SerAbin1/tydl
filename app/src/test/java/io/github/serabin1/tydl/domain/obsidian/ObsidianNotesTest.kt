package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.domain.TydlDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun `pending tasks are all unchecked routine then backlog tasks in note order`() {
        val content = """
            Today, 22-11-2026

            - [ ] Routine one
            - [x] Routine done
            - [ ] Routine two

            ---

            - [ ] Backlog one
            - [x] Backlog done
            - [ ] Backlog two

            ---

            -
            > [!quote] Consistency Before Greatness
            """.trimIndent()
        val note = ObsidianNotes.parse(content, "22-11-2026.md")

        assertEquals(
            listOf("Routine one", "Routine two", "Backlog one", "Backlog two"),
            note.pendingTasks.map { it.text },
        )
    }

    @Test
    fun `pending tasks is empty when everything is checked`() {
        val content = """
            Today, 22-11-2026

            - [x] Routine done

            ---

            - [x] Backlog done

            ---

            -
            """.trimIndent()

        assertTrue(ObsidianNotes.parse(content, "22-11-2026.md").pendingTasks.isEmpty())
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

    @Test
    fun `uppercase X and star bullets parse as tasks`() {
        val note = ObsidianNotes.parse("- [X] Done upper\n* [ ] Star pending\n* [x] Star done", "x.md")

        assertEquals(listOf("Done upper", "Star pending", "Star done"), note.routineTasks.map { it.text })
        assertEquals(listOf(true, false, true), note.routineTasks.map { it.checked })
    }

    @Test
    fun `an indented task keeps its indent and writes back indented`() {
        val note = ObsidianNotes.parse("  - [ ] Indented task", "x.md")
        val task = note.routineTasks.single()

        assertEquals(2, task.indent)
        assertEquals("  - [ ] Indented task", task.line(checked = false))
        assertEquals("  - [x] Indented task", task.line(checked = true))
    }

    @Test
    fun `a note with no separators is all routine`() {
        val note = ObsidianNotes.parse("- [ ] One\n- [x] Two", "x.md")

        assertEquals(listOf("One", "Two"), note.routineTasks.map { it.text })
        assertTrue(note.carryOverTasks.isEmpty())
        assertNull(note.reflection)
    }

    @Test
    fun `a note with one separator has no reflection`() {
        val content = "- [ ] Routine\n\n---\n\n- [ ] Backlog\n- went well"
        val note = ObsidianNotes.parse(content, "x.md")

        assertEquals(listOf("Backlog"), note.carryOverTasks.map { it.text })
        assertNull(note.reflection)
    }

    @Test
    fun `a checkbox line in the reflection section is not a task`() {
        val content = "- [ ] Routine\n\n---\n\n- [ ] Backlog\n\n---\n\n- [x] Sneaky checked in reflection\n- a real reflection"

        val note = ObsidianNotes.parse(content, "x.md")

        assertEquals(0, ObsidianNotes.checkedTaskCount(content))
        assertEquals("- a real reflection", note.reflection) // task line excluded from reflection text too
    }

    @Test
    fun `CRLF line endings parse like LF`() {
        val content = "- [ ] One\r\n\r\n---\r\n\r\n- [x] Two\r\n\r\n---\r\n\r\n- note"
        val note = ObsidianNotes.parse(content, "x.md")

        assertEquals(listOf("One"), note.routineTasks.map { it.text })
        assertEquals(listOf("Two"), note.carryOverTasks.map { it.text })
        assertEquals("- note", note.reflection)
    }

    @Test
    fun `an empty note parses to nothing`() {
        val note = ObsidianNotes.parse("", "x.md")

        assertTrue(note.routineTasks.isEmpty())
        assertTrue(note.carryOverTasks.isEmpty())
        assertNull(note.reflection)
    }
}
