package io.github.serabin1.tydl.domain.obsidian

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ObsidianReconstructionTest {
    @Test
    fun `fixture 01 reconstructs Obsidian-owned stats`() {
        val stats = ObsidianReconstruction.reconstructDayStats(note01)

        assertEquals(3, stats.checkedTasks) // includes checked task with no session note (Buy groceries)
        assertEquals(3, stats.allSessionsCompleted)
        assertEquals(0, stats.extensionsCount)
        // start or end hour counts (non-break/task sessions; Clean the desk session does not count because task is unchecked)
        assertEquals(mapOf(8 to 1, 9 to 1, 13 to 1, 14 to 1, 16 to 1), stats.taskCheckOffsBySessionHour)
    }

    @Test
    fun `fixture 02 reconstructs Obsidian-owned stats`() {
        val stats = ObsidianReconstruction.reconstructDayStats(note02)

        assertEquals(1, stats.checkedTasks)
        assertEquals(1, stats.allSessionsCompleted)
        assertEquals(0, stats.extensionsCount)
        assertEquals(mapOf(10 to 1, 11 to 1), stats.taskCheckOffsBySessionHour)
    }

    @Test
    fun `fixture 03 reconstructs Obsidian-owned stats`() {
        val stats = ObsidianReconstruction.reconstructDayStats(note03)

        assertEquals(3, stats.checkedTasks)
        assertEquals(3, stats.allSessionsCompleted)
        assertEquals(0, stats.extensionsCount)
        assertEquals(mapOf(8 to 1, 9 to 1, 10 to 1, 16 to 1, 17 to 1), stats.taskCheckOffsBySessionHour)
    }

    @Test
    fun `fixture 04 reconstructs Obsidian-owned stats`() {
        val stats = ObsidianReconstruction.reconstructDayStats(note04)

        assertEquals(7, stats.checkedTasks)
        assertEquals(11, stats.allSessionsCompleted)
        assertEquals(4, stats.extensionsCount)
        assertEquals(65, stats.extensionsMinutes) // 30m + 15m + 15m + 5m nested bullets
        // Non-break: 32 + 21 + 27 + 11. Break: 32 + 93 + 60 + 33 + 31 + 19 + 32.
        assertEquals(91, stats.focusMinutes)
        assertEquals(300, stats.leisureSessionMinutes)
        // start or end hour counts, non-break sessions only
        assertEquals(mapOf(15 to 1, 16 to 1, 19 to 1, 20 to 2, 21 to 1), stats.taskCheckOffsBySessionHour)
    }

    @Test
    fun `ordinary markdown bullets and frontmatter-like content are ignored`() {
        val stats = ObsidianReconstruction.reconstructDayStats(note04)

        // No bullet/link/count pollution from top-of-note content.
        assertEquals(7, stats.checkedTasks)
        assertEquals(11, stats.allSessionsCompleted)
    }

    @Test
    fun `a checked task is counted once even if multiple sessions match it`() {
        val content =
            """
            
            - [x] Same task

            ---

            -

            ---

            - 09:00 to 09:30 → Same task
            - 10:00 to 10:15 → Same task
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(1, stats.checkedTasks)
        // Both matching non-break sessions contribute their start/end hours.
        assertEquals(mapOf(9 to 1, 10 to 1), stats.taskCheckOffsBySessionHour)
    }

    @Test
    fun `multiple tasks completed in the same hour accumulate correctly`() {
        val content =
            """
            
            - [x] Task A
            - [x] Task B

            ---

            -

            ---

            - 09:00 to 09:30 → Task A
            - 09:10 to 09:40 → Task B
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(2, stats.checkedTasks)
        assertEquals(2, stats.taskCheckOffsBySessionHour[9])
    }

    @Test
    fun `empty note produces zero completed tasks and an empty hour map`() {
        val stats = ObsidianReconstruction.reconstructDayStats("")

        assertEquals(0, stats.checkedTasks)
        assertEquals(0, stats.allSessionsCompleted)
        assertEquals(0, stats.extensionsCount)
        assertTrue(stats.taskCheckOffsBySessionHour.isEmpty())
    }

    // ---------------------------------------------------------------------
    // 4. Aggregate habit insights (actual reconstructed stats)
    // ---------------------------------------------------------------------

    @Test
    fun `extensions under a start-only session are counted`() {
        val content =
            """
            
            - [x] Study Rust

            ---

            -

            ---

            - 09:00 → Study Rust
            	- 10m → Still studying
            - 09:30 to 10:00 → Study Rust
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(1, stats.allSessionsCompleted)
        assertEquals(1, stats.extensionsCount)
        assertEquals(10, stats.extensionsMinutes)
        assertEquals(30, stats.focusMinutes)
    }

    @Test
    fun `a session crossing midnight counts its minutes across the wrap`() {
        val content =
            """
            
            - [x] Night task

            ---

            -

            ---

            - 23:45 to 00:15 → Night task
            	- 10m → more
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(30, stats.focusMinutes)
        assertEquals(1, stats.extensionsCount)
        assertEquals(10, stats.extensionsMinutes)
        assertEquals(mapOf(23 to 1, 0 to 1), stats.taskCheckOffsBySessionHour)
    }

    @Test
    fun `an unindented minutes bullet is not an extension`() {
        val content =
            """
            
            - [x] Task

            ---

            -

            ---

            - 09:00 to 09:30 → Task
            - 45m → stray bullet at top level
            	- 10m → real extension
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(1, stats.extensionsCount)
        assertEquals(10, stats.extensionsMinutes)
    }

    @Test
    fun `a session-shaped line outside the reflection section is ignored`() {
        val content =
            """
            
            - [x] Task
            - 09:00 to 09:30 → Task

            ---

            -

            ---

            -
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(0, stats.allSessionsCompleted)
        assertEquals(1, stats.checkedTasks)
    }

    @Test
    fun `hours above 23 currently wrap modulo 24`() {
        // Current behaviour: the regex accepts any 1-2 digit hour and the
        // hour computation wraps with % 24 instead of rejecting the line.
        // 25:00-26:00 wraps to 01:00-02:00 and overlaps only hour 1.
        val content =
            """
            
            - [x] Odd

            ---

            -

            ---

            - 25:00 to 26:00 → Odd
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(1, stats.allSessionsCompleted)
        assertEquals(60, stats.focusMinutes)
        assertEquals(mapOf(1 to 1), stats.taskCheckOffsBySessionHour)
    }

    @Test
    fun `break sessions are excluded from total focus minutes`() {
        val content =
            """
            
            - [x] Study Rust

            ---

            -

            ---

            - 10:00 to 10:30 → Break: Rest
            - 11:00 to 11:15 → Study Rust
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(15, stats.focusMinutes)
        assertEquals(30, stats.leisureSessionMinutes)
        assertEquals(2, stats.allSessionsCompleted)
    }

    @Test
    fun `mixed day splits focusMinutes and leisureSessionMinutes`() {
        val content =
            """
            
            - [x] Study Rust

            ---

            -

            ---

            - 09:00 to 09:30 → Study Rust
            - 09:30 to 09:45 → Break: Rest
            - 10:00 to 10:20 → Study Rust
            - 10:20 to 11:05 → Break: Scrolling
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(50, stats.focusMinutes)
        assertEquals(60, stats.leisureSessionMinutes)
        assertEquals(4, stats.allSessionsCompleted)
    }

    @Test
    fun `break-only day has zero focusMinutes and counts breaks as sessions`() {
        val content =
            """
            
            - [ ] Study Rust

            ---

            -

            ---

            - 09:00 to 09:45 → Break: Rest
            - 23:45 to 00:15 → Break: Late scroll
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(0, stats.focusMinutes)
        assertEquals(75, stats.leisureSessionMinutes) // 45 + 30 across midnight wrap
        assertEquals(2, stats.allSessionsCompleted)
        assertTrue(stats.taskCheckOffsBySessionHour.isEmpty())
    }

    @Test
    fun `task-only day has zero leisureSessionMinutes`() {
        val content =
            """
            
            - [x] Study Rust

            ---

            -

            ---

            - 09:00 to 09:30 → Study Rust
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(30, stats.focusMinutes)
        assertEquals(0, stats.leisureSessionMinutes)
        assertEquals(0, stats.leisureEarnedPoints)
        assertEquals(1, stats.allSessionsCompleted)
    }

    @Test
    fun `leisure rate marker after the done reflection derives earned minutes from session duration`() {
        val content =
            listOf(
                "",
                "- [x] Study Rust",
                "",
                "---",
                "",
                "-",
                "",
                "---",
                "",
                "- 08:30 to 09:15 → Study Rust",
                "\t- Finished the parser implementation.",
                "\t- tydl-leisure-rate: 27%",
            ).joinToString("\n")

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(45, stats.focusMinutes)
        assertEquals(45 * 27, stats.leisureEarnedPoints)
        assertEquals(12, stats.leisureEarnedMinutes)
        assertEquals(0, stats.extensionsCount)
        assertEquals(1, stats.allSessionsCompleted)
    }

    @Test
    fun `session points accumulate fractionally within a day before flooring`() {
        val content =
            listOf(
                "",
                "- [x] Task A",
                "- [x] Task B",
                "",
                "---",
                "",
                "-",
                "",
                "---",
                "",
                "- 09:00 to 09:03 → Task A",
                "\t- 3m → extension",
                "\t- tydl-leisure-rate: 27%",
                "- 09:10 to 09:17 → Task B",
                "\t- tydl-leisure-rate: 27%",
            ).joinToString("\n")

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(10, stats.focusMinutes)
        assertEquals(270, stats.leisureEarnedPoints) // per-session flooring would lose one point-minute
        assertEquals(2, stats.leisureEarnedMinutes)
        assertEquals(1, stats.extensionsCount)
        assertEquals(3, stats.extensionsMinutes)
    }

    @Test
    fun `each session is earned at its own stamped rate`() {
        val content =
            listOf(
                "",
                "- [x] Task A",
                "",
                "---",
                "",
                "-",
                "",
                "---",
                "",
                "- 09:00 to 09:10 → Task A",
                "\t- tydl-leisure-rate: 27%",
                "- 10:00 to 10:10 → Task B",
                "\t- tydl-leisure-rate: 50%",
            ).joinToString("\n")

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(20, stats.focusMinutes)
        assertEquals(10 * 27 + 10 * 50, stats.leisureEarnedPoints)
        assertEquals(7, stats.leisureEarnedMinutes)
    }

    @Test
    fun `a break session marker is ignored and its duration stays leisure spend`() {
        val content =
            listOf(
                "",
                "- [ ] Task A",
                "",
                "---",
                "",
                "-",
                "",
                "---",
                "",
                "- 09:00 to 09:30 → Break: Rest",
                "\t- tydl-leisure-rate: 27%",
            ).joinToString("\n")

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(0, stats.focusMinutes)
        assertEquals(0, stats.leisureEarnedPoints)
        assertEquals(30, stats.leisureSessionMinutes)
    }

    @Test
    fun `an incomplete session with a rate marker does not earn`() {
        val content =
            listOf(
                "",
                "- [ ] Task A",
                "",
                "---",
                "",
                "-",
                "",
                "---",
                "",
                "- 09:00 → Task A",
                "\t- tydl-leisure-rate: 27%",
            ).joinToString("\n")

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(0, stats.focusMinutes)
        assertEquals(0, stats.leisureEarnedPoints)
        assertEquals(0, stats.allSessionsCompleted)
    }

    @Test
    fun `a session spanning hours counts every hour with overlap`() {
        val content =
            """
            
            - [x] Long task

            ---

            -

            ---

            - 14:13 to 17:30 → Long task
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(mapOf(14 to 1, 15 to 1, 16 to 1, 17 to 1), stats.taskCheckOffsBySessionHour)
    }

    @Test
    fun `a rate marker nested under a completed session is not counted as an extension`() {
        val content =
            listOf(
                "",
                "- [x] Study Rust",
                "",
                "---",
                "",
                "-",
                "",
                "---",
                "",
                "- 09:00 to 09:30 → Study Rust",
                "\t- 10m → more time",
                "\t- tydl-leisure-rate: 27%",
            ).joinToString("\n")

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(1, stats.extensionsCount)
        assertEquals(10, stats.extensionsMinutes)
        assertEquals(30, stats.focusMinutes)
        assertEquals(30 * 27, stats.leisureEarnedPoints)
    }

    @Test
    fun `nested pauses are subtracted from active session minutes and earned points`() {
        val content =
            """
            
            - [x] Study Rust

            ---

            -

            ---

            - 10:00 to 11:30 → Study Rust
            	- Pause (30 min): lunch
            	- Well enough
            	- tydl-leisure-rate: 37%
            """.trimIndent()

        val stats = ObsidianReconstruction.reconstructDayStats(content)

        assertEquals(60, stats.focusMinutes)
        assertEquals(60 * 37, stats.leisureEarnedPoints)
        // Hour attribution still follows the wall-clock span, including both 10 and 11.
        assertEquals(mapOf(10 to 1, 11 to 1), stats.taskCheckOffsBySessionHour)
    }
}
