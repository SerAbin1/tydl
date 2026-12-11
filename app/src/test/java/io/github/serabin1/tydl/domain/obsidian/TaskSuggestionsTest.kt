package io.github.serabin1.tydl.domain.obsidian

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class TaskSuggestionsTest {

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
            TaskSuggestions.suggestions(note).map { it.text },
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

        assertEquals(listOf("Buy groceries"), TaskSuggestions.suggestions(note).map { it.text })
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

        assertEquals(3, TaskSuggestions.suggestions(note).size)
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
        assertEquals(listOf("Routine 1", "Routine 2"), TaskSuggestions.suggestions(note, TaskGate.HARD).map { it.text })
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
            TaskSuggestions.suggestions(note, TaskGate.SOFT).map { it.text })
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
            TaskSuggestions.suggestions(note, TaskGate.MIXED).map { it.text })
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
            TaskSuggestions.suggestions(note, TaskGate.MIXED).map { it.text })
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
        val result = TaskSuggestions.suggestionsWithRandom(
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
        val result = TaskSuggestions.suggestionsWithRandom(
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
                TaskSuggestions.suggestionsWithRandom(note, gate, randomCandidateIndex = index)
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
            val base = TaskSuggestions.suggestions(note, gate).map { it.text }
            val candidates = note.carryOverTasks.map { it.text }.filter { it !in base }
            candidates.indices.forEach { index ->
                val result = TaskSuggestions.suggestionsWithRandom(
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
            TaskSuggestions.suggestionsWithRandom(note, TaskGate.SOFT, randomCandidateIndex = 2)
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
        val candidates = TaskSuggestions.randomCandidates(note)

        val picked = TaskSuggestions.randomTasks(candidates, seed = 7L)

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
        val candidates = TaskSuggestions.randomCandidates(note)

        assertEquals(
            TaskSuggestions.randomTasks(candidates, seed = 42L).map { it.text },
            TaskSuggestions.randomTasks(candidates, seed = 42L).map { it.text },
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
            TaskSuggestions.randomCandidates(note).map { it.text },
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

        val picked = TaskSuggestions.randomTasks(TaskSuggestions.randomCandidates(note), seed = 1L)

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
            TaskSuggestions.randomCandidates(note).map { it.text },
        )
    }

    @Test
    fun `suggestions honour a custom limit`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3
        """.trimIndent()
        )

        assertEquals(
            listOf("Backlog 1", "Backlog 2"),
            TaskSuggestions.suggestions(note, TaskGate.SOFT, limit = 2).map { it.text },
        )
    }

    @Test
    fun `random tasks honour a custom limit`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3
            - [ ] Backlog 4
        """.trimIndent()
        )
        val candidates = TaskSuggestions.randomCandidates(note)

        val picked = TaskSuggestions.randomTasks(candidates, limit = 2, seed = 7L)

        assertEquals(2, picked.size)
        assertTrue(picked.all { it in candidates })
    }

    @Ignore("BUG confirmed: negative randomCandidateIndex crashes with IndexOutOfBoundsException (-1 % size stays negative in Kotlin). The shell currently only supplies non-negative indexes, so this is latent. Awaiting approval to fix TaskSuggestions.")
    @Test
    fun `BUG a negative random candidate index wraps instead of crashing`() {
        val note = ObsidianNotes.parse(
            """
            Today

            - [ ] Routine 1

            ---

            - [ ] Backlog 1
            - [ ] Backlog 2
            - [ ] Backlog 3
        """.trimIndent()
        )

        // HARD shows the routine task; the three backlog tasks are the unseen
        // candidates. Index -1 should wrap (floorMod) to the last candidate.
        val result = TaskSuggestions.suggestionsWithRandom(note, TaskGate.HARD, randomCandidateIndex = -1)
            .map { it.text }

        assertEquals(listOf("Routine 1", "Backlog 3"), result)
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
            TaskSuggestions.suggestionsWithRandom(note, randomCandidateIndex = null).map { it.text },
        )
        assertEquals(
            listOf("Routine 1"),
            TaskSuggestions.suggestionsWithRandom(note, randomCandidateIndex = 0).map { it.text },
        )
    }
}
