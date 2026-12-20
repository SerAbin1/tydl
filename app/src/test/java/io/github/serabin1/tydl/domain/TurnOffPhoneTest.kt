package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnOffPhoneTest {

    @Test
    fun `a successful lock needs no warning`() {
        assertNull(TurnOffPhone.warning(lockSucceeded = true))
    }

    @Test
    fun `a failed turn-off explains that device admin is needed`() {
        val message = TurnOffPhone.warning(lockSucceeded = false)

        assertTrue(message!!.contains("device admin", ignoreCase = true))
        assertTrue(message.contains("turn off", ignoreCase = true))
    }

    @Test
    fun `the turn-off warning is its own message, not the done warning`() {
        val turnOff = TurnOffPhone.warning(lockSucceeded = false)
        val done = DoneOutcome.warning(lockSucceeded = false)

        assertEquals(false, turnOff == done)
    }
}
