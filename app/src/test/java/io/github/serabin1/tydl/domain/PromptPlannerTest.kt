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
    fun `a picked task wins over suggestions`() {
        assertEquals(
            PromptScreen.ReasonTime,
            PromptPlanner.screen(hasPendingTask = true, hasSuggestions = true),
        )
    }

    @Test
    fun `a picked task with no suggestions still opens the form`() {
        assertEquals(
            PromptScreen.ReasonTime,
            PromptPlanner.screen(hasPendingTask = true, hasSuggestions = false),
        )
    }

    @Test
    fun `suggestions without a picked task open the tasks list`() {
        assertEquals(
            PromptScreen.Tasks,
            PromptPlanner.screen(hasPendingTask = false, hasSuggestions = true),
        )
    }

    @Test
    fun `nothing suggested opens the reason form`() {
        assertEquals(
            PromptScreen.ReasonTime,
            PromptPlanner.screen(hasPendingTask = false, hasSuggestions = false),
        )
    }
}
