package io.github.serabin1.tydl.domain.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class LogFileTest {
    @Test
    fun `trims to a whole line and keeps the newest`() {
        val content = (1..50).joinToString("\n") { "line $it" }

        val result = LogFile.trimToNewest(content, maxBytes = 100)

        assertTrue(result.toByteArray().size <= 100)
        assertTrue(result.lines().all { it.startsWith("line ") })
        assertTrue(result.lines().contains("line 50"))
        assertFalse(result.lines().contains("line 1"))
    }

    @Test
    fun `leaves small content alone`() {
        assertEquals("hello", LogFile.trimToNewest("hello", maxBytes = 100))
    }

    @Test
    fun `content exactly at the cap is left alone`() {
        val content = "a".repeat(100)

        assertEquals(content, LogFile.trimToNewest(content, maxBytes = 100))
    }

    @Test
    fun `a non-positive cap is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { LogFile.trimToNewest("hello", maxBytes = 0) }
        assertThrows(IllegalArgumentException::class.java) { LogFile.trimToNewest("hello", maxBytes = -5) }
    }

    @Test
    fun `a single enormous line keeps its newest tail`() {
        val result = LogFile.trimToNewest("a".repeat(500), maxBytes = 100)

        assertEquals(50, result.length)
        assertTrue(result.all { it == 'a' })
    }

    @Ignore(
        "BUG confirmed: the single-huge-line fallback cuts at a raw byte offset and can split a multi-byte UTF-8 character, producing U+FFFD. Awaiting approval to fix LogFile.",
    )
    @Test
    fun `BUG trimming never splits a multi-byte character`() {
        // "aa" + 200 two-byte chars = 402 bytes; with an odd cap the kept
        // tail (49 bytes) starts on a continuation byte unless the trim
        // rounds the cut to a character boundary.
        val content = "aa" + "é".repeat(200)

        val result = LogFile.trimToNewest(content, maxBytes = 99)

        assertFalse(result.contains('\uFFFD'))
        assertTrue(result.endsWith("é".repeat(10)))
    }

    @Test
    fun `CRLF content trims to whole lines`() {
        val content = (1..50).joinToString("\r\n") { "line $it" }

        val result = LogFile.trimToNewest(content, maxBytes = 100)

        assertTrue(result.toByteArray().size <= 100)
        assertTrue(result.lines().all { it.startsWith("line ") })
        assertTrue(result.lines().contains("line 50"))
    }
}
