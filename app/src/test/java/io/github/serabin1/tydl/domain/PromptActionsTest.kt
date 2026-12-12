package io.github.serabin1.tydl.domain

import io.github.serabin1.tydl.domain.PromptAction.JustTwoMinutesAction
import io.github.serabin1.tydl.domain.PromptAction.LazyAction
import io.github.serabin1.tydl.domain.PromptAction.RandomAction
import io.github.serabin1.tydl.domain.PromptAction.TaskAction
import io.github.serabin1.tydl.domain.obsidian.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptActionsTest {

    private val tasks = listOf(
        Task("task one", checked = false),
        Task("task two", checked = false),
        Task("task three", checked = false),
    )

    @Test
    fun `build contains every action exactly once`() {
        val actions = PromptActions.build(tasks, randomEnabled = true, lazyEnabled = true, seed = 42L)

        assertEquals(6, actions.size)
        assertEquals(tasks.map { TaskAction(it) }.toSet(), actions.filterIsInstance<TaskAction>().toSet())
        assertEquals(1, actions.count { it == RandomAction })
        assertEquals(1, actions.count { it == LazyAction })
        assertEquals(1, actions.count { it == JustTwoMinutesAction })
    }

    @Test
    fun `build omits Random and Lazy when disabled`() {
        val actions = PromptActions.build(tasks, randomEnabled = false, lazyEnabled = false, seed = 42L)

        assertEquals(4, actions.size)
        assertFalse(actions.contains(RandomAction))
        assertFalse(actions.contains(LazyAction))
        assertTrue(actions.contains(JustTwoMinutesAction))
    }

    @Test
    fun `build is deterministic for a seed`() {
        val first = PromptActions.build(tasks, randomEnabled = true, lazyEnabled = true, seed = 7L)
        val second = PromptActions.build(tasks, randomEnabled = true, lazyEnabled = true, seed = 7L)

        assertEquals(first, second)
    }

    @Test
    fun `just two minutes position varies across seeds`() {
        val positions = (0L until 50L).map { seed ->
            PromptActions.build(tasks, randomEnabled = true, lazyEnabled = true, seed = seed)
                .indexOf(JustTwoMinutesAction)
        }

        assertTrue("expected varied positions, got $positions", positions.toSet().size > 1)
        assertEquals(50, positions.size)
        assertTrue(positions.all { it in 0..5 })
    }

    @Test
    fun `build with no tasks still offers the non-task actions`() {
        val actions = PromptActions.build(emptyList(), randomEnabled = true, lazyEnabled = true, seed = 1L)

        assertEquals(listOf(RandomAction, LazyAction, JustTwoMinutesAction).toSet(), actions.toSet())
    }
}
