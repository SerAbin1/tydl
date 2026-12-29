package io.github.serabin1.tydl.domain.obsidian

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskDisplayTest {
    @Test
    fun `wikilink task text shows the alias not the path`() {
        val task = Task(text = "[[System_Design/LLD/BullMQ|BullMQ]]", checked = false)

        assertEquals("BullMQ", TaskDisplay.display(task))
    }

    @Test
    fun `project prefixed task text shows the project and task`() {
        val task = Task(text = "[[Tydl]]: v0.8.0", checked = false)

        assertEquals("Tydl: v0.8.0", TaskDisplay.display(task))
    }

    @Test
    fun `markdown link task shows link text`() {
        val task =
            Task(
                text = "[PortSwigger WebSecurity Academy](https://portswigger.net/web-security)",
                checked = false,
            )

        assertEquals("PortSwigger WebSecurity Academy", TaskDisplay.display(task))
    }

    @Test
    fun `multiple markdown links show all link texts`() {
        val task =
            Task(
                text = "[LeetCode](https://leetcode.com) [Spiral 50](https://ntree.ai/studies/spiral-50/)",
                checked = false,
            )

        assertEquals("LeetCode Spiral 50", TaskDisplay.display(task))
    }

    @Test
    fun `wikilink heading shows note and heading`() {
        val task =
            Task(
                text = "[[rss-reader#Offline reading for unread]]",
                checked = false,
            )

        assertEquals(
            "rss-reader → Offline reading for unread",
            TaskDisplay.display(task),
        )
    }

    @Test
    fun `wikilink alias takes precedence over heading`() {
        val task =
            Task(
                text = "[[rss-reader#Offline reading|Offline reading]]",
                checked = false,
            )

        assertEquals("Offline reading", TaskDisplay.display(task))
    }

    @Test
    fun `multiple wikilinks show all their display texts`() {
        val task =
            Task(
                text = "[[Rust]] and [[Redis]]",
                checked = false,
            )

        assertEquals("Rust and Redis", TaskDisplay.display(task))
    }

    @Test
    fun `mixed wikilinks and markdown links preserve surrounding text`() {
        val task =
            Task(
                text = "Study [[Rust]] and read [the documentation](url)",
                checked = false,
            )

        assertEquals(
            "Study Rust and read the documentation",
            TaskDisplay.display(task),
        )
    }

    @Test
    fun `markdown links preserve surrounding text`() {
        val task =
            Task(
                text = "Practice [LeetCode](url) every day",
                checked = false,
            )

        assertEquals("Practice LeetCode every day", TaskDisplay.display(task))
    }

    @Test
    fun `wikilink with alias and surrounding text preserves both`() {
        val task =
            Task(
                text = "Work on [[System_Design/LLD/BullMQ|BullMQ]] implementation",
                checked = false,
            )

        assertEquals("Work on BullMQ implementation", TaskDisplay.display(task))
    }

    @Test
    fun `wikilink without heading or alias shows note name`() {
        val task =
            Task(
                text = "[[rss-reader]]",
                checked = false,
            )

        assertEquals("rss-reader", TaskDisplay.display(task))
    }

    @Test
    fun `plain task text remains unchanged`() {
        val task =
            Task(
                text = "Implement Redis parser",
                checked = false,
            )

        assertEquals("Implement Redis parser", TaskDisplay.display(task))
    }
}
