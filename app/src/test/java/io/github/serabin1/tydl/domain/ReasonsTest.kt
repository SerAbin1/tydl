package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReasonsTest {

    @Test
    fun `a typed reason is returned trimmed when it has at least four words`() {
        assertEquals("finish the code review", Reasons.typed("  finish the code review "))
    }

    @Test
    fun `a typed reason collapses internal whitespace`() {
        assertEquals("Buy milk today please", Reasons.typed("Buy   milk   today  please"))
    }

    @Test
    fun `a typed reason rejects blank and short text`() {
        assertNull(Reasons.typed(""))
        assertNull(Reasons.typed("   "))
        assertNull(Reasons.typed("call mom"))
    }

    @Test
    fun `a picked reason only needs to be non-blank`() {
        assertEquals("call mom", Reasons.picked("  call mom "))
        assertNull(Reasons.picked(""))
        assertNull(Reasons.picked("   "))
    }

    @Test
    fun `a reason pre-filled from a task is accepted even when short`() {
        assertEquals("Email", Reasons.accepted("Email", preFilled = true))
        assertNull(Reasons.accepted("Email", preFilled = false))
        assertEquals("finish the code review", Reasons.accepted("finish the code review", preFilled = true))
    }

    @Test
    fun `a reason can stay pre-filled while the user adds words`() {
        assertEquals("read the late review notes", Reasons.accepted("read the late review notes", preFilled = true))
    }

    @Test
    fun `a typed reason collapses tabs and newlines into single spaces`() {
        assertEquals("one two three four", Reasons.typed("one\ttwo\nthree   four"))
    }

    @Test
    fun `a three-word typed reason is still rejected`() {
        assertNull(Reasons.typed("call mom now"))
    }

    @Test
    fun `a blank pre-filled reason is rejected even though pre-filling waives length`() {
        assertNull(Reasons.accepted("   ", preFilled = true))
        assertNull(Reasons.accepted("", preFilled = true))
    }

    @Test
    fun `canAddAsTask is removed and always false`() {
        // Temporary stub: ReasonTimeScreen still calls it; T8 deletes it with its callers.
        assertEquals(false, Reasons.canAddAsTask(preFilled = true))
        assertEquals(false, Reasons.canAddAsTask(preFilled = false))
    }
}
