package io.github.serabin1.tydl.domain

import io.github.serabin1.tydl.domain.PromptAction.AddTaskAction
import io.github.serabin1.tydl.domain.PromptAction.JustAMinuteAction
import io.github.serabin1.tydl.domain.PromptAction.LeisureAction
import io.github.serabin1.tydl.domain.PromptAction.TaskAction
import io.github.serabin1.tydl.domain.obsidian.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptActionsTest {
    private val tasks =
        listOf(
            Task("task one", checked = false),
            Task("task two", checked = false),
            Task("task three", checked = false),
            Task("task four", checked = false),
        )

    @Test
    fun `build contains every task in note order and each special action once`() {
        val actions = PromptActions.build(tasks, leisureEnabled = true, seed = 42L)

        assertEquals(7, actions.size)
        assertEquals(tasks.map { TaskAction(it) }, actions.filterIsInstance<TaskAction>())
        assertEquals(1, actions.count { it == LeisureAction })
        assertEquals(1, actions.count { it == AddTaskAction })
        assertEquals(1, actions.count { it == JustAMinuteAction })
    }

    @Test
    fun `build omits Leisure when disabled`() {
        val actions = PromptActions.build(tasks, leisureEnabled = false, seed = 42L)

        assertEquals(6, actions.size)
        assertFalse(actions.contains(LeisureAction))
        assertTrue(actions.contains(AddTaskAction))
        assertTrue(actions.contains(JustAMinuteAction))
    }

    @Test
    fun `build is deterministic for a seed`() {
        val first = PromptActions.build(tasks, leisureEnabled = true, seed = 7L)
        val second = PromptActions.build(tasks, leisureEnabled = true, seed = 7L)

        assertEquals(first, second)
    }

    @Test
    fun `special positions vary across seeds`() {
        val positions =
            (0L until 50L).map { seed ->
                val actions = PromptActions.build(tasks, leisureEnabled = true, seed = seed)
                Triple(
                    actions.indexOf(LeisureAction),
                    actions.indexOf(AddTaskAction),
                    actions.indexOf(JustAMinuteAction),
                )
            }

        assertTrue("expected varied positions, got $positions", positions.toSet().size > 1)
        assertEquals(50, positions.size)
        assertTrue(
            positions.all { (leisure, add, minute) ->
                listOf(leisure, add, minute).all { it in 0..6 }
            },
        )
    }

    @Test
    fun `tasks never reorder relative to each other`() {
        (0L until 50L).forEach { seed ->
            val actions = PromptActions.build(tasks, leisureEnabled = true, seed = seed)
            assertEquals(tasks.map { TaskAction(it) }, actions.filterIsInstance<TaskAction>())
        }
    }

    @Test
    fun `build with no tasks still offers the special actions`() {
        val actions = PromptActions.build(emptyList(), leisureEnabled = true, seed = 1L)

        assertEquals(
            listOf(AddTaskAction, LeisureAction, JustAMinuteAction).toSet(),
            actions.toSet(),
        )
        assertEquals(3, actions.size)
    }
}
