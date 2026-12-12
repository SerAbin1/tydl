package io.github.serabin1.tydl.domain.obsidian

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteMutationsTest {

    @Test
    fun `flipping a task checks it off in place`() {
        val updated = NoteMutations.withTaskChecked(noteContent, "Write the design doc")

        assertTrue(updated.contains("- [x] Write the design doc"))
        assertTrue(!updated.contains("- [ ] Write the design doc"))
        assertTrue(updated.contains("- [ ] Polish the settings screen"))
    }

    @Test
    fun `flipping an unknown task leaves the note alone`() {
        assertEquals(noteContent, NoteMutations.withTaskChecked(noteContent, "Nope"))
    }

    @Test
    fun `task removal deletes the task line`() {
        val updated = NoteMutations.withTaskRemoved(noteContent, "Write the design doc")

        assertTrue(!updated.contains("Write the design doc"))
        assertTrue(updated.contains("- [ ] Polish the settings screen"))
    }

    @Test
    fun `task removal of an unknown task is a no-op`() {
        assertEquals(noteContent, NoteMutations.withTaskRemoved(noteContent, "Nope"))
    }

    @Test
    fun `insert into carry over puts tasks between first and second separator`() {
        val content = """
            Today, 22-11-2026

            - [ ] Write the design doc

            ---

            -

            ---

            -
            > [!quote] Consistency Before Greatness
            """.trimIndent()
        val carried = listOf(Task("Buy groceries", checked = false))

        val updated = NoteMutations.insertIntoCarryOver(content, carried)

        val note = ObsidianNotes.parse(updated, "22-11-2026.md")
        assertEquals(listOf("Buy groceries"), note.carryOverTasks.map { it.text })
        assertEquals(listOf("Write the design doc"), note.routineTasks.map { it.text })
        assertNull(note.reflection)
    }

    @Test
    fun `rollover plan moves unchecked carry over from previous to today`() {
        val today = """
            Today, 23-11-2026

            - [ ] Routine

            ---

            -

            ---

            -
            > [!quote] Q
            """.trimIndent()
        val previous = """
            Today, 22-11-2026

            - [ ] Routine

            ---

            - [ ] Unfinished
            - [x] Done

            ---

            -
            > [!quote] Q
            """.trimIndent()

        val plan = NoteMutations.planRollover(today, previous)!!

        assertEquals(listOf("Unfinished"), ObsidianNotes.parse(plan.updatedToday).carryOverTasks.map { it.text })
        assertTrue(!plan.updatedPrevious.contains("- [ ] Unfinished"))
        assertTrue(plan.updatedPrevious.contains("- [x] Done"))
    }

    @Test
    fun `adding a reason as a task puts an unchecked line in the backlog slot`() {
        val updated = NoteMutations.withTaskAdded(noteContent, "Call the dentist tomorrow")

        val note = ObsidianNotes.parse(updated, "22-11-2026.md")
        assertEquals(listOf("Call the dentist tomorrow", "Buy groceries"), note.carryOverTasks.map { it.text })
        assertEquals(false, note.carryOverTasks.first().checked)
        assertEquals(listOf("Write the design doc", "Polish the settings screen"), note.routineTasks.map { it.text })
        assertNull(note.reflection)
        assertTrue(updated.contains("> [!quote] Consistency Before Greatness"))
    }

    @Test
    fun `adding a task below last checked when checked tasks exist`() {
        val content = """
            
            - [ ] Pending task

            ---

            - [x] Done first
            - [ ] Pending backlog

            ---

            -
        """.trimIndent()
        val updated = NoteMutations.withTaskAdded(content, "New task")
        val note = ObsidianNotes.parse(updated, "x.md")
        assertEquals(listOf("Done first", "New task", "Pending backlog"), note.carryOverTasks.map { it.text })
    }

    @Test
    fun `adding a task below last checked when non-consecutive checked tasks exist`() {
        val content = """
            
            - [ ] Pending task

            ---

            - [x] Done first
            - [ ] Pending backlog
            - [x] another done

            ---

            -
        """.trimIndent()
        val updated = NoteMutations.withTaskAdded(content, "New task")
        val note = ObsidianNotes.parse(updated, "x.md")
        assertEquals(listOf("Done first", "Pending backlog", "another done", "New task"), note.carryOverTasks.map { it.text })
    }

    @Test
    fun `adding a task at top when no checked tasks`() {
        val content = """
            
            - [ ] Pending task

            ---

            - [ ] Pending backlog

            ---

            -
        """.trimIndent()
        val updated = NoteMutations.withTaskAdded(content, "New task")
        val note = ObsidianNotes.parse(updated, "x.md")
        assertEquals(listOf("New task", "Pending backlog"), note.carryOverTasks.map { it.text })
    }

    @Test
    fun `adding a task trims the reason text`() {
        val updated = NoteMutations.withTaskAdded(noteContent, "  Call the dentist  ")

        assertTrue(updated.contains("- [ ] Call the dentist\n"))
    }

    @Test
    fun `adding a multiline reason writes one task line`() {
        val updated = NoteMutations.withTaskAdded(noteContent, "Call the dentist\ntomorrow  morning")

        assertTrue(updated.contains("- [ ] Call the dentist tomorrow morning\n"))
        assertEquals(2, ObsidianNotes.parse(updated).carryOverTasks.size)
    }

    @Test
    fun `a typed reason with no picked task has no session task`() {
        val reason = "  Call the dentist\n tomorrow  morning "

        assertNull(NoteMutations.sessionTask(null))
        assertNull(NoteMutations.sessionTask(null, reason, addAsTask = true))
    }

    @Test
    fun `a picked task is the session task`() {
        val picked = "[[Tydl]]: Write the design doc"

        assertEquals(
            picked,
            NoteMutations.sessionTask(picked),
        )
        assertEquals(
            picked,
            NoteMutations.sessionTask(picked, "Write the design doc", addAsTask = true),
        )
    }

    @Test
    fun `a plain or blank reason has no session task`() {
        assertNull(NoteMutations.sessionTask(null))
        assertNull(NoteMutations.sessionTask(null, "Call the dentist", addAsTask = true))
        assertNull(NoteMutations.sessionTask(null, "   ", addAsTask = true))
    }

    @Test
    fun `a picked task session task can be checked off`() {
        val sessionTask = NoteMutations.sessionTask("Write the design doc")!!

        val checked = NoteMutations.withTaskChecked(noteContent, sessionTask)

        assertTrue(checked.contains("- [x] Write the design doc\n"))
    }

    @Test
    fun `a taskless typed reason is formatted as a break for reflections`() {
        assertEquals(
            "Break: Call the dentist tomorrow morning",
            NoteMutations.sessionReason(
                picked = null,
                reason = "  Call the dentist\n tomorrow  morning ",
            ),
        )
        // addAsTask is ignored: a typed reason with no picked task is always a break.
        assertEquals(
            "Break: Call the dentist tomorrow morning",
            NoteMutations.sessionReason(
                picked = null,
                reason = "  Call the dentist\n tomorrow  morning ",
                addAsTask = true,
            ),
        )
    }

    @Test
    fun `adding an already pending task is a no-op`() {
        assertEquals(noteContent, NoteMutations.withTaskAdded(noteContent, "Buy groceries"))
    }

    @Test
    fun `adding a completed task again creates a new pending task`() {
        val content = noteContent.replace("- [ ] Buy groceries", "- [x] Buy groceries")

        val updated = NoteMutations.withTaskAdded(content, "Buy groceries")

        val lines = updated.lines().filter { it.contains("Buy groceries") }.map { it.trim() }
        assertEquals(2, lines.size)
        assertTrue("- [ ] Buy groceries" in lines)
        assertTrue("- [x] Buy groceries" in lines)
    }

    @Test
    fun `adding a blank task leaves the note alone`() {
        assertEquals(noteContent, NoteMutations.withTaskAdded(noteContent, "   "))
    }

    @Test
    fun `adding a task to a note without a backlog anchor leaves it alone`() {
        val content = "Today\n\n- [ ] Routine\n"

        assertEquals(content, NoteMutations.withTaskAdded(content, "Call the dentist"))
    }

    @Test
    fun `rollover plan is null when today carry over is not empty`() {
        val today = """
            Today

            - [ ] Routine

            ---

            - [ ] Already here

            ---

            -
        """.trimIndent()
        val previous = """
            Yesterday

            - [ ] R

            ---

            - [ ] Unfinished

            ---

            -
        """.trimIndent()
        assertNull(NoteMutations.planRollover(today, previous))
    }

    @Test
    fun `taskText strips wikilink paths and aliases`() {
        assertEquals("BullMQ", NoteMutations.taskText("[[System_Design/LLD/BullMQ|BullMQ]]"))
        assertEquals("BullMQ", NoteMutations.taskText("[[System_Design/LLD/BullMQ]]"))
        assertEquals("Tydl: ship it", NoteMutations.taskText("[[Tydl]]: ship it"))
        assertEquals("Buy milk today", NoteMutations.taskText("  Buy   milk\ttoday  "))
    }

    @Test
    fun `taskText keeps a heading when there is no alias`() {
        // Unlike TaskDisplay, taskText does not render #heading specially.
        assertEquals("note#Heading", NoteMutations.taskText("[[note#Heading]]"))
        assertEquals("Heading", NoteMutations.taskText("[[note#Heading|Heading]]"))
    }

    @Test
    fun `a picked task session reason gets no Break prefix`() {
        assertEquals(
            "Write the design doc",
            NoteMutations.sessionReason(picked = "[[Tydl]]: Write the design doc", reason = "Write the design doc"),
        )
        // addAsTask is ignored: a picked task keeps the plain reason.
        assertEquals(
            "Write the design doc",
            NoteMutations.sessionReason(
                picked = "[[Tydl]]: Write the design doc",
                reason = "Write the design doc",
                addAsTask = true,
            ),
        )
    }

    @Test
    fun `an already Break-prefixed reason is not prefixed twice`() {
        assertEquals(
            "Break: rest",
            NoteMutations.sessionReason(picked = null, reason = "Break: rest"),
        )
        assertEquals(
            "break: rest",
            NoteMutations.sessionReason(picked = null, reason = "break: rest"),
        )
        assertEquals(
            "Break: rest",
            NoteMutations.sessionReason(picked = null, reason = "Break: rest", addAsTask = true),
        )
    }

    @Test
    fun `checking an already checked task leaves the note alone`() {
        val content = noteContent.replace("- [ ] Write the design doc", "- [x] Write the design doc")

        assertEquals(content, NoteMutations.withTaskChecked(content, "Write the design doc"))
    }

    @Test
    fun `checking flips the first unchecked duplicate, not a checked one above it`() {
        val content = noteContent.replace("- [ ] Buy groceries", "- [x] Buy groceries")
        val withDuplicate = content.replace("> [!quote]", "- [ ] Buy groceries\n\n> [!quote]")

        val updated = NoteMutations.withTaskChecked(withDuplicate, "Buy groceries")

        assertEquals(2, updated.lines().count { it.contains("Buy groceries") })
        assertTrue(updated.contains("- [x] Buy groceries\n\n> [!quote]")) // the later duplicate flipped
        assertTrue(updated.contains("- [x] Buy groceries\n\n---")) // checked original untouched in backlog
    }

    @Test
    fun `removing a task removes the first matching line even if it is checked`() {
        // Current behaviour: first match wins regardless of checked state.
        // (Rollover removes carried unchecked texts; if a checked duplicate
        // with the same text appears earlier, that line is removed instead.)
        val content = noteContent.replace("- [ ] Buy groceries", "- [x] Buy groceries\n- [ ] Buy groceries")

        val updated = NoteMutations.withTaskRemoved(content, "Buy groceries")

        assertTrue(!updated.contains("- [x] Buy groceries"))
        assertTrue(updated.contains("- [ ] Buy groceries"))
    }
}
