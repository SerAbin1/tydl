package io.github.serabin1.tydl.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuardActionsTest {

    @Test
    fun `a typed reason has no picked task and is a lazy Break session`() {
        val fields = resolveSessionStartFields(taskText = null, taskDisplay = null)

        assertNull(fields.task)
        assertNull(fields.taskDisplay)
        assertEquals(false, fields.lazyExempt)
    }

    @Test
    fun `a picked task is remembered with its display, falling back to the task text`() {
        val withDisplay = resolveSessionStartFields(
            taskText = "[[Tydl]]: check the build",
            taskDisplay = "Tydl: check the build",
        )
        assertEquals("[[Tydl]]: check the build", withDisplay.task)
        assertEquals("Tydl: check the build", withDisplay.taskDisplay)

        val withoutDisplay = resolveSessionStartFields(
            taskText = "Write the design doc",
            taskDisplay = null,
        )
        assertEquals("Write the design doc", withoutDisplay.task)
        assertEquals("Write the design doc", withoutDisplay.taskDisplay)
    }

    @Test
    fun `the deprecated addAsTask flag is ignored for typed reasons and picked tasks`() {
        for (taskText in listOf(null, "Write the design doc")) {
            val ignored = resolveSessionStartFields(
                taskText = taskText,
                taskDisplay = null,
                addAsTask = false,
            )
            val requested = resolveSessionStartFields(
                taskText = taskText,
                taskDisplay = null,
                addAsTask = true,
            )
            assertEquals(ignored, requested)
        }
    }

    @Test
    fun `lockIn and lazyExempt pass through independently`() {
        val exempt = resolveSessionStartFields(
            taskText = null,
            taskDisplay = null,
            lockIn = true,
            lazyExempt = true,
        )
        assertEquals(true, exempt.lockIn)
        assertEquals(true, exempt.lazyExempt)

        val ordinary = resolveSessionStartFields(
            taskText = "Write the design doc",
            taskDisplay = null,
            lockIn = false,
            lazyExempt = false,
        )
        assertEquals(false, ordinary.lockIn)
        assertEquals(false, ordinary.lazyExempt)
    }

    @Test
    fun `the lazy exemption uses the frozen wire key`() {
        assertEquals("lazy_exempt", GuardActions.EXTRA_LAZY_EXEMPT)
    }
}
