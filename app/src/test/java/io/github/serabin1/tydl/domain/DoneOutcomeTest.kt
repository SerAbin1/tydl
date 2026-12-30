package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoneOutcomeTest {
    @Test
    fun `a successful lock needs no warning`() {
        assertNull(DoneOutcome.warning(lockSucceeded = true))
    }

    @Test
    fun `a failed lock explains that device admin is needed`() {
        val message = DoneOutcome.warning(lockSucceeded = false)

        assertTrue(message!!.contains("device admin", ignoreCase = true))
    }

    @Test
    fun `reflection below the configured minimum is rejected`() {
        assertNull(DoneOutcome.reflection("   ", minWords = 4))
        assertNull(DoneOutcome.reflection("went well", minWords = 4))
    }

    @Test
    fun `reflection meeting the configured minimum is trimmed and normalised`() {
        assertEquals(
            "went really very well",
            DoneOutcome.reflection("  went   really very well  ", minWords = 4),
        )
    }

    @Test
    fun `zero reflection minimum accepts an empty reflection`() {
        assertEquals("", DoneOutcome.reflection("   ", minWords = 0))
    }
}
