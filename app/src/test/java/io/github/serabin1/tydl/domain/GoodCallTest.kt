package io.github.serabin1.tydl.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoodCallTest {

    @Test
    fun `task session started inside a dead hour is a good call`() {
        assertTrue(GoodCall.recognize(taskSession = true, deadHours = setOf(5, 6, 7), hour = 6))
    }

    @Test
    fun `taskless session inside a dead hour is not a good call`() {
        assertFalse(GoodCall.recognize(taskSession = false, deadHours = setOf(5, 6, 7), hour = 6))
    }

    @Test
    fun `live hour inside a dead window is not a good call`() {
        assertFalse(GoodCall.recognize(taskSession = true, deadHours = setOf(5, 6, 7), hour = 9))
    }
}
