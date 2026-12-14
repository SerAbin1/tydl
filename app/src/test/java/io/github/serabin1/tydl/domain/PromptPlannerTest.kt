package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptPlannerTest {

    @Test
    fun `a picked task opens the form without reading the vault`() {
        assertFalse(PromptPlanner.needsVault(hasPendingTask = true))
    }

    @Test
    fun `a fresh prompt reads the vault`() {
        assertTrue(PromptPlanner.needsVault(hasPendingTask = false))
    }

    @Test
    fun `a picked task opens the reason form`() {
        assertEquals(
            PromptScreen.ReasonTime,
            PromptPlanner.screen(hasPendingTask = true),
        )
    }

    @Test
    fun `no picked task opens the tasks list even with no tasks`() {
        assertEquals(
            PromptScreen.Tasks,
            PromptPlanner.screen(hasPendingTask = false),
        )
    }
}
