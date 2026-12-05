package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlaySlotTest {

    private val changes = mutableListOf<String?>()
    private val slot = OverlaySlot<String> { changes.add(it) }

    @Test
    fun `a shown screen becomes current and is announced`() {
        slot.show("Tasks")

        assertEquals("Tasks", slot.current)
        assertEquals(listOf<String?>("Tasks"), changes)
    }

    @Test
    fun `showing another screen replaces the current one`() {
        slot.show("Tasks")
        slot.show("ReasonTime")

        assertEquals("ReasonTime", slot.current)
        assertEquals(listOf<String?>("Tasks", "ReasonTime"), changes)
    }

    @Test
    fun `showing the same screen again is still announced`() {
        slot.show("Tasks")
        slot.show("Tasks")

        assertEquals("Tasks", slot.current)
        assertEquals(listOf<String?>("Tasks", "Tasks"), changes)
    }

    @Test
    fun `a screen only dismisses itself`() {
        slot.show("Tasks")

        assertFalse(slot.dismissIf { it == "Expiry" })
        assertEquals("Tasks", slot.current)

        assertTrue(slot.dismissIf { it == "Tasks" })
        assertNull(slot.current)
        assertEquals(listOf<String?>("Tasks", null), changes)
    }

    @Test
    fun `dismissing an empty slot does nothing`() {
        assertFalse(slot.dismissIf { true })
        assertTrue(changes.isEmpty())

        slot.dismiss()
        assertTrue(changes.isEmpty())
    }

    @Test
    fun `dismiss always clears the current screen`() {
        slot.show("Done")
        slot.dismiss()

        assertNull(slot.current)
        assertEquals(listOf<String?>("Done", null), changes)
    }

    @Test
    fun `is showing answers for the current screen only`() {
        assertFalse(slot.isShowing)

        slot.show("LockIn")
        assertTrue(slot.isShowing)
        assertTrue(slot.matches { it == "LockIn" })
        assertFalse(slot.matches { it == "Tasks" })
    }
}
