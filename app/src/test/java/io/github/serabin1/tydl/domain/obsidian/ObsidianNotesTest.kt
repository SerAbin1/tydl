package io.github.serabin1.tydl.domain.obsidian

import io.github.serabin1.tydl.domain.TydlDay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObsidianNotesTest {

    private val noteContent = """
        Today, 22-11-2026

        - [ ] Write the design doc
        - [ ] Polish the settings screen

        ---

        - [ ] Buy groceries

        ---

        -
        > [!quote] Consistency Before Greatness
        """.trimIndent()

    private val template = """
        Today, 22-11-2026

        - [ ] Write the design doc
        - [ ] Polish the settings screen

        ---

        -

        > [!quote] Consistency Before Greatness
        """.trimIndent()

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
    fun `suggestions prefer routine tasks while any routine box is unchecked`() {
        val content = """
            Today, 22-11-2026

            - [ ] Write the design doc
            - [ ] Polish the settings screen

            ---

            - [ ] Buy groceries

            ---

            -
            > [!quote] Consistency Before Greatness
            """.trimIndent()
        val note = ObsidianNotes.parse(content, "22-11-2026.md")

        assertEquals(
            listOf("Write the design doc", "Polish the settings screen"),
            ObsidianNotes.suggestions(note).map { it.text },
        )
    }

    @Test
    fun `suggestions fall back to the backlog once the routine is done`() {
        val content = """
            Today, 22-11-2026

            - [x] Write the design doc
            - [x] Polish the settings screen

            ---

            - [ ] Buy groceries

            ---

            -
            > [!quote] Consistency Before Greatness
            """.trimIndent()
        val note = ObsidianNotes.parse(content, "22-11-2026.md")

        assertEquals(listOf("Buy groceries"), ObsidianNotes.suggestions(note).map { it.text })
    }

    @Test
    fun `suggestions are capped at three`() {
        val content = """
            Today, 22-11-2026

            - [ ] Task one
            - [ ] Task two
            - [ ] Task three
            - [ ] Task four

            ---

            -

            > [!quote] Consistency Before Greatness
            """.trimIndent()
        val note = ObsidianNotes.parse(content, "22-11-2026.md")

        assertEquals(3, ObsidianNotes.suggestions(note).size)
    }

    @Test
    fun `hard gate shows routine only while routine pending`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1
            - [ ] Routine 2

            ---

            - [ ] Backlog 1

            ---

            -
        """.trimIndent()
        )
        assertEquals(listOf("Routine 1", "Routine 2"), ObsidianNotes.suggestions(note, TaskGate.HARD).map { it.text })
    }

    @Test
    fun `soft gate shows backlog only`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3
            - [ ] Backlog 4

            ---

            -
        """.trimIndent()
        )
        assertEquals(
            listOf("Backlog 1", "Backlog 2", "Backlog 3"),
            ObsidianNotes.suggestions(note, TaskGate.SOFT).map { it.text })
    }

    @Test
    fun `mixed gate shows one routine and two backlog`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1
            - [ ] Routine 2

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3

            ---

            -
        """.trimIndent()
        )
        assertEquals(
            listOf("Routine 1", "Backlog 1", "Backlog 2"),
            ObsidianNotes.suggestions(note, TaskGate.MIXED).map { it.text })
    }

    @Test
    fun `mixed gate fills from backlog when routine empty`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [x] Routine 1

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3

            ---

            -
        """.trimIndent()
        )
        assertEquals(
            listOf("Backlog 1", "Backlog 2", "Backlog 3"),
            ObsidianNotes.suggestions(note, TaskGate.MIXED).map { it.text })
    }

    @Test
    fun `random suggestion appends one backlog task not already shown`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1
            - [ ] Routine 2

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3

            ---

            -
        """.trimIndent()
        )

        // Routine fills the three suggestions; the random pick (index 2) is Backlog 3, not shown.
        val result = ObsidianNotes.suggestionsWithRandom(
            note,
            TaskGate.HARD,
            randomCandidateIndex = 2,
        ).map { it.text }

        assertEquals(listOf("Routine 1", "Routine 2", "Backlog 3"), result)
    }

    @Test
    fun `random suggestion is not duplicated when already among the suggestions`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2

            ---

            -
        """.trimIndent()
        )

        // SOFT gate shows both backlog tasks; the random pick (Backlog 1) is already present.
        val result = ObsidianNotes.suggestionsWithRandom(
            note,
            TaskGate.SOFT,
            randomCandidateIndex = 0,
        ).map { it.text }

        assertEquals(listOf("Backlog 1", "Backlog 2"), result)
    }

    @Test
    fun `random suggestion picks from unseen backlog candidates for every gate`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [x] Routine 1

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3
            - [ ] Backlog 4
            - [ ] Backlog 5
            - [ ] Backlog 6

            ---

            -
        """.trimIndent()
        )

        TaskGate.entries.forEach { gate ->
            // The routine is done, so every gate shows the same first three backlog tasks.
            // The random pick selects among the three unseen backlog tasks.
            val suggestionTexts = { index: Int ->
                ObsidianNotes.suggestionsWithRandom(note, gate, randomCandidateIndex = index)
                    .map { it.text }
            }
            assertEquals(
                "$gate index=0",
                listOf("Backlog 1", "Backlog 2", "Backlog 3", "Backlog 4"),
                suggestionTexts(0),
            )
            assertEquals(
                "$gate index=1",
                listOf("Backlog 1", "Backlog 2", "Backlog 3", "Backlog 5"),
                suggestionTexts(1),
            )
            assertEquals(
                "$gate index=2",
                listOf("Backlog 1", "Backlog 2", "Backlog 3", "Backlog 6"),
                suggestionTexts(2),
            )
        }
    }

    @Test
    fun `random suggestion appends an unseen backlog task for every gate with pending routine`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1
            - [ ] Routine 2

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3
            - [ ] Backlog 4
            - [ ] Backlog 5
            - [ ] Backlog 6

            ---

            -
        """.trimIndent()
        )

        TaskGate.entries.forEach { gate ->
            val base = ObsidianNotes.suggestions(note, gate).map { it.text }
            val candidates = note.carryOverTasks.map { it.text }.filter { it !in base }
            candidates.indices.forEach { index ->
                val result = ObsidianNotes.suggestionsWithRandom(
                    note, gate, randomCandidateIndex = index,
                ).map { it.text }
                val message = "$gate index=$index result=$result"
                assertEquals(message, base.size + 1, result.size)
                assertEquals(message, base, result.take(base.size))
                assertEquals(message, candidates[index], result.last())
                assertEquals(message, result.size, result.toSet().size)
            }
        }
    }

    @Test
    fun `random suggestion is a no-op when every backlog task is already shown`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [x] Routine 1

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3

            ---

            -
        """.trimIndent()
        )

        assertEquals(
            listOf("Backlog 1", "Backlog 2", "Backlog 3"),
            ObsidianNotes.suggestionsWithRandom(note, TaskGate.SOFT, randomCandidateIndex = 2)
                .map { it.text },
        )
    }

    @Test
    fun `random tasks pick four distinct candidates from routine and backlog`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1
            - [ ] Routine 2

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3
            - [ ] Backlog 4

            ---

            -
        """.trimIndent()
        )
        val candidates = ObsidianNotes.randomCandidates(note)

        val picked = ObsidianNotes.randomTasks(candidates, seed = 7L)

        assertEquals(4, picked.size)
        assertEquals(4, picked.map { it.text }.toSet().size)
        assertTrue(picked.all { it in candidates })
    }

    @Test
    fun `random tasks are deterministic for a seed`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3
            - [ ] Backlog 4

            ---

            -
        """.trimIndent()
        )
        val candidates = ObsidianNotes.randomCandidates(note)

        assertEquals(
            ObsidianNotes.randomTasks(candidates, seed = 42L).map { it.text },
            ObsidianNotes.randomTasks(candidates, seed = 42L).map { it.text },
        )
    }

    @Test
    fun `random candidates skip checked routine and backlog tasks`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [x] Routine done
            - [ ] Routine open

            ---

            - [x] Backlog done
            - [ ] Backlog open

            ---

            -
        """.trimIndent()
        )

        assertEquals(
            listOf("Routine open", "Backlog open"),
            ObsidianNotes.randomCandidates(note).map { it.text },
        )
    }

    @Test
    fun `random tasks return every candidate when fewer than four exist`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1

            ---

            - [ ] Backlog 1

            ---

            -
        """.trimIndent()
        )

        val picked = ObsidianNotes.randomTasks(ObsidianNotes.randomCandidates(note), seed = 1L)

        assertEquals(
            setOf("Routine 1", "Backlog 1"),
            picked.map { it.text }.toSet(),
        )
    }

    @Test
    fun `random candidates do not repeat a text found in both sections`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Same task

            ---

            - [ ] Same task
            - [ ] Backlog 1

            ---

            -
        """.trimIndent()
        )

        assertEquals(
            listOf("Same task", "Backlog 1"),
            ObsidianNotes.randomCandidates(note).map { it.text },
        )
    }

    @Test
    fun `random suggestion is a no-op without a backlog or index`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1

            ---

            -

            -
        """.trimIndent()
        )

        assertEquals(
            listOf("Routine 1"),
            ObsidianNotes.suggestionsWithRandom(note, randomCandidateIndex = null).map { it.text },
        )
        assertEquals(
            listOf("Routine 1"),
            ObsidianNotes.suggestionsWithRandom(note, randomCandidateIndex = 0).map { it.text },
        )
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
    fun `wikilink task text shows the alias not the path`() {
        val task = Task(text = "[[System_Design/LLD/BullMQ|BullMQ]]", checked = false)

        assertEquals("BullMQ", ObsidianNotes.display(task))
    }

    @Test
    fun `project prefixed task text shows the project and task`() {
        val task = Task(text = "[[Tydl]]: v0.8.0", checked = false)

        assertEquals("Tydl: v0.8.0", ObsidianNotes.display(task))
    }

    @Test
    fun `markdown link task shows link text`() {
        val task = Task(
            text = "[PortSwigger WebSecurity Academy](https://portswigger.net/web-security)",
            checked = false,
        )

        assertEquals("PortSwigger WebSecurity Academy", ObsidianNotes.display(task))
    }

    @Test
    fun `flipping a task checks it off in place`() {
        val updated = ObsidianNotes.withTaskChecked(noteContent, "Write the design doc")

        assertTrue(updated.contains("- [x] Write the design doc"))
        assertTrue(!updated.contains("- [ ] Write the design doc"))
        assertTrue(updated.contains("- [ ] Polish the settings screen"))
    }

    @Test
    fun `flipping an unknown task leaves the note alone`() {
        assertEquals(noteContent, ObsidianNotes.withTaskChecked(noteContent, "Nope"))
    }

    @Test
    fun `the first reflection replaces the lone placeholder`() {
        val updated = ObsidianNotes.withReflection(noteContent, "went well")

        assertTrue(updated.contains("- went well"))
        assertTrue(!updated.contains("\n-\n") && !updated.contains("- \n"))
    }

    @Test
    fun `later reflections append below the first, above the closing quote`() {
        val once = ObsidianNotes.withReflection(noteContent, "went well")
        val twice = ObsidianNotes.withReflection(once, "felt rough")

        assertTrue(twice.contains("- went well"))
        assertTrue(twice.contains("- felt rough"))
        assertTrue(twice.indexOf("- felt rough") > twice.indexOf("- went well"))
        assertTrue(twice.contains("> [!quote] Consistency Before Greatness"))
    }

    @Test
    fun `task removal deletes the task line`() {
        val updated = ObsidianNotes.withTaskRemoved(noteContent, "Write the design doc")

        assertTrue(!updated.contains("Write the design doc"))
        assertTrue(updated.contains("- [ ] Polish the settings screen"))
    }

    @Test
    fun `task removal of an unknown task is a no-op`() {
        assertEquals(noteContent, ObsidianNotes.withTaskRemoved(noteContent, "Nope"))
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

        val updated = ObsidianNotes.insertIntoCarryOver(content, carried)

        val note = ObsidianNotes.parse(updated, "22-11-2026.md")
        assertEquals(listOf("Buy groceries"), note.carryOverTasks.map { it.text })
        assertEquals(listOf("Write the design doc"), note.routineTasks.map { it.text })
        assertNull(note.reflection)
    }

    @Test
    fun `daily note filename uses month not minute and appends md`() {
        val date = java.time.LocalDate.of(2026, 11, 23)
        assertEquals("23-11-2026.md", ObsidianNotes.dailyNoteName("DD-MM-YYYY", date))
    }

    @Test
    fun `daily note filename supports iso format and appends md`() {
        val date = java.time.LocalDate.of(2026, 11, 23)
        assertEquals("2026-11-23.md", ObsidianNotes.dailyNoteName("YYYY-MM-DD", date))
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
    fun `parse daily note date returns null for non-matching names`() {
        assertNull(ObsidianNotes.parseDailyNoteDate("README.md", "DD-MM-YYYY"))
        assertNull(ObsidianNotes.parseDailyNoteDate("template.md", "DD-MM-YYYY"))
    }

    @Test
    fun `latest earlier daily note is by date not lexical name`() {
        val names = listOf("01-12-2026.md", "23-11-2026.md", "22-11-2026.md", "README.md")
        val picked = ObsidianNotes.latestEarlierDailyNote(names, "23-11-2026.md", "DD-MM-YYYY")
        assertEquals("22-11-2026.md", picked)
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

        val plan = ObsidianNotes.planRollover(today, previous)!!

        assertEquals(listOf("Unfinished"), ObsidianNotes.parse(plan.updatedToday).carryOverTasks.map { it.text })
        assertTrue(!plan.updatedPrevious.contains("- [ ] Unfinished"))
        assertTrue(plan.updatedPrevious.contains("- [x] Done"))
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
    fun `adding a reason as a task puts an unchecked line in the backlog slot`() {
        val updated = ObsidianNotes.withTaskAdded(noteContent, "Call the dentist tomorrow")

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
        val updated = ObsidianNotes.withTaskAdded(content, "New task")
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
        val updated = ObsidianNotes.withTaskAdded(content, "New task")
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
        val updated = ObsidianNotes.withTaskAdded(content, "New task")
        val note = ObsidianNotes.parse(updated, "x.md")
        assertEquals(listOf("New task", "Pending backlog"), note.carryOverTasks.map { it.text })
    }

    @Test
    fun `adding a task trims the reason text`() {
        val updated = ObsidianNotes.withTaskAdded(noteContent, "  Call the dentist  ")

        assertTrue(updated.contains("- [ ] Call the dentist\n"))
    }

    @Test
    fun `adding a multiline reason writes one task line`() {
        val updated = ObsidianNotes.withTaskAdded(noteContent, "Call the dentist\ntomorrow  morning")

        assertTrue(updated.contains("- [ ] Call the dentist tomorrow morning\n"))
        assertEquals(2, ObsidianNotes.parse(updated).carryOverTasks.size)
    }

    @Test
    fun `a reason saved as a task becomes the session task in stored form`() {
        val reason = "  Call the dentist\n tomorrow  morning "

        assertEquals(
            "Call the dentist tomorrow morning",
            ObsidianNotes.sessionTask(null, reason, addAsTask = true),
        )
    }

    @Test
    fun `a picked task stays the session task even with the add flag`() {
        val picked = "[[Tydl]]: Write the design doc"

        assertEquals(
            picked,
            ObsidianNotes.sessionTask(picked, "Write the design doc", addAsTask = true),
        )
    }

    @Test
    fun `a plain or blank reason has no session task`() {
        assertNull(ObsidianNotes.sessionTask(null, "Call the dentist", addAsTask = false))
        assertNull(ObsidianNotes.sessionTask(null, "   ", addAsTask = true))
    }

    @Test
    fun `a reason saved as a task can be checked off with its session task text`() {
        val reason = "Call the dentist\ntomorrow  morning"
        val withNewTask = ObsidianNotes.withTaskAdded(noteContent, reason)
        val sessionTask = ObsidianNotes.sessionTask(null, reason, addAsTask = true)!!

        val checked = ObsidianNotes.withTaskChecked(withNewTask, sessionTask)

        assertTrue(checked.contains("- [x] Call the dentist tomorrow morning\n"))
    }

    @Test
    fun `a taskless typed reason is formatted as a break for reflections`() {
        assertEquals(
            "Break: Call the dentist tomorrow morning",
            ObsidianNotes.sessionReason(
                picked = null,
                reason = "  Call the dentist\n tomorrow  morning ",
                addAsTask = false,
            ),
        )
    }

    @Test
    fun `adding an already pending task is a no-op`() {
        assertEquals(noteContent, ObsidianNotes.withTaskAdded(noteContent, "Buy groceries"))
    }

    @Test
    fun `adding a completed task again creates a new pending task`() {
        val content = noteContent.replace("- [ ] Buy groceries", "- [x] Buy groceries")

        val updated = ObsidianNotes.withTaskAdded(content, "Buy groceries")

        val lines = updated.lines().filter { it.contains("Buy groceries") }.map { it.trim() }
        assertEquals(2, lines.size)
        assertTrue("- [ ] Buy groceries" in lines)
        assertTrue("- [x] Buy groceries" in lines)
    }

    @Test
    fun `adding a blank task leaves the note alone`() {
        assertEquals(noteContent, ObsidianNotes.withTaskAdded(noteContent, "   "))
    }

    @Test
    fun `adding a task to a note without a backlog anchor leaves it alone`() {
        val content = "Today\n\n- [ ] Routine\n"

        assertEquals(content, ObsidianNotes.withTaskAdded(content, "Call the dentist"))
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
        assertNull(ObsidianNotes.planRollover(today, previous))
    }

    private fun sessionNote(startedHeader: String = "- 00:16 → finish the design doc"): String =
        "Today, 22-11-2026\n\n- [ ] Write the design doc\n\n---\n\n- [ ] Buy groceries\n\n---\n\n" +
                "$startedHeader\n\t- 45m → Implementation underway.\n> [!quote] Consistency Before Greatness"

    @Test
    fun `session start header is appended to an empty reflection slot`() {
        val updated = ObsidianNotes.withSessionStarted(noteContent, "- 00:16 → finish the design doc")

        assertTrue(updated.contains("- 00:16 → finish the design doc"))
        assertTrue(updated.contains("> [!quote] Consistency Before Greatness"))
        assertTrue(!updated.contains("\n-\n") && !updated.contains("- \n"))
    }

    @Test
    fun `extension nests under its own session even when a sibling session follows`() {
        val content = "Today, 22-11-2026\n\n---\n\n---\n\n" +
                "- 00:16 → finish the design doc\n\t- 45m → design note\n" +
                "- 00:30 → clear the inbox\n> [!quote] Consistency Before Greatness"
        val updated = ObsidianNotes.withExtension(
            content, "- 00:16 → finish the design doc",
            "\t- 13m → more design note"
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
        val updated = ObsidianNotes.withExtension(
            sessionNote(), "- 00:16 → finish the design doc",
            "\t- 13m → Some more refactors done"
        )

        val headerIdx = updated.indexOf("- 00:16 → finish the design doc")
        val firstIdx = updated.indexOf("\t- 45m → Implementation underway.")
        val secondIdx = updated.indexOf("\t- 13m → Some more refactors done")
        assertTrue(headerIdx < firstIdx && firstIdx < secondIdx)
        assertTrue(updated.indexOf("> [!quote]") > secondIdx)
    }

    @Test
    fun `extension without a matching session header is appended as a standalone bullet`() {
        val updated = ObsidianNotes.withExtension(sessionNote(), "- 00:99 → nowhere", "\t- 5m → orphan")

        assertTrue(updated.contains("\t- 5m → orphan"))
        assertTrue(updated.indexOf("\t- 5m → orphan") > updated.indexOf("- 00:16 → finish the design doc"))
    }

    @Test
    fun `session done rewrites the header to start-to-end and nests the done text`() {
        val ended = "- 00:16 to 00:40 → finish the design doc"
        val done = "\t- Took much longer but I'm the better for it, I think."
        val updated = ObsidianNotes.withSessionDone(sessionNote(), "- 00:16 → finish the design doc", ended, done)

        assertTrue(updated.contains(ended))
        assertTrue(!updated.contains("- 00:16 → finish the design doc"))
        val doneIdx = updated.indexOf(done)
        assertTrue(doneIdx > updated.indexOf(ended))
        assertTrue(updated.indexOf("\t- 45m → Implementation underway.") < doneIdx)
        assertTrue(updated.indexOf("> [!quote]") > doneIdx)
    }

    @Test
    fun `session done without a matching header appends a standalone completed block`() {
        val ended = "- 00:16 to 00:40 → finish the design doc"
        val done = "\t- Took much longer but I'm the better for it, I think."
        val updated = ObsidianNotes.withSessionDone(sessionNote(), "- 00:99 → nowhere", ended, done)

        assertTrue(updated.contains(ended))
        assertTrue(updated.contains(done))
        assertTrue(updated.indexOf(done) > updated.indexOf(ended))
    }

    @Test
    fun `withReflection preserves nested session extensions instead of flattening them`() {
        val updated = ObsidianNotes.withReflection(sessionNote(), "Pause (10 min): stretch")

        assertTrue(updated.contains("- 00:16 → finish the design doc"))
        assertTrue(updated.contains("\t- 45m → Implementation underway."))
        assertTrue(updated.contains("- Pause (10 min): stretch"))
        assertTrue(updated.indexOf("\t- 45m") < updated.indexOf("- Pause"))
    }

    @Test
    fun `multiple markdown links show all link texts`() {
        val task = Task(
            text = "[LeetCode](https://leetcode.com) [Spiral 50](https://ntree.ai/studies/spiral-50/)",
            checked = false,
        )

        assertEquals("LeetCode Spiral 50", ObsidianNotes.display(task))
    }

    @Test
    fun `wikilink heading shows note and heading`() {
        val task = Task(
            text = "[[rss-reader#Offline reading for unread]]",
            checked = false,
        )

        assertEquals(
            "rss-reader → Offline reading for unread",
            ObsidianNotes.display(task),
        )
    }

    @Test
    fun `wikilink alias takes precedence over heading`() {
        val task = Task(
            text = "[[rss-reader#Offline reading|Offline reading]]",
            checked = false,
        )

        assertEquals("Offline reading", ObsidianNotes.display(task))
    }

    @Test
    fun `multiple wikilinks show all their display texts`() {
        val task = Task(
            text = "[[Rust]] and [[Redis]]",
            checked = false,
        )

        assertEquals("Rust and Redis", ObsidianNotes.display(task))
    }

    @Test
    fun `mixed wikilinks and markdown links preserve surrounding text`() {
        val task = Task(
            text = "Study [[Rust]] and read [the documentation](url)",
            checked = false,
        )

        assertEquals(
            "Study Rust and read the documentation",
            ObsidianNotes.display(task),
        )
    }

    @Test
    fun `markdown links preserve surrounding text`() {
        val task = Task(
            text = "Practice [LeetCode](url) every day",
            checked = false,
        )

        assertEquals("Practice LeetCode every day", ObsidianNotes.display(task))
    }

    @Test
    fun `wikilink with alias and surrounding text preserves both`() {
        val task = Task(
            text = "Work on [[System_Design/LLD/BullMQ|BullMQ]] implementation",
            checked = false,
        )

        assertEquals("Work on BullMQ implementation", ObsidianNotes.display(task))
    }

    @Test
    fun `wikilink without heading or alias shows note name`() {
        val task = Task(
            text = "[[rss-reader]]",
            checked = false,
        )

        assertEquals("rss-reader", ObsidianNotes.display(task))
    }

    @Test
    fun `plain task text remains unchanged`() {
        val task = Task(
            text = "Implement Redis parser",
            checked = false,
        )

        assertEquals("Implement Redis parser", ObsidianNotes.display(task))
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
