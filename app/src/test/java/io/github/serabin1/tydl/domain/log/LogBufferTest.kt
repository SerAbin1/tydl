package io.github.serabin1.tydl.domain.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LogBufferTest {

    private fun entry(n: Int) = LogEntry(n.toLong(), LogTag.APP, "line $n")

    @Test
    fun `keeps only the newest entries`() {
        val buffer = LogBuffer(capacity = 3)

        (1..5).forEach { buffer.add(entry(it)) }

        assertEquals(listOf("line 3", "line 4", "line 5"), buffer.entries.map { it.message })
    }

    @Test
    fun `replaceAll keeps only the newest entries`() {
        val buffer = LogBuffer(capacity = 2)

        buffer.replaceAll((1..4).map(::entry))

        assertEquals(listOf("line 3", "line 4"), buffer.entries.map { it.message })
    }

    @Test
    fun `a non-positive capacity is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { LogBuffer(capacity = 0) }
        assertThrows(IllegalArgumentException::class.java) { LogBuffer(capacity = -1) }
    }

    @Test
    fun `filling exactly to capacity keeps everything`() {
        val buffer = LogBuffer(capacity = 2)

        buffer.add(entry(1))
        val returned = buffer.add(entry(2))

        assertEquals(listOf("line 1", "line 2"), buffer.entries.map { it.message })
        assertEquals(buffer.entries, returned)
    }

    @Test
    fun `replaceAll with no entries empties the buffer`() {
        val buffer = LogBuffer(capacity = 2)
        buffer.add(entry(1))

        assertTrue(buffer.replaceAll(emptyList()).isEmpty())
        assertTrue(buffer.entries.isEmpty())
    }

    @Test
    fun `clear empties the buffer`() {
        val buffer = LogBuffer(capacity = 2)
        buffer.add(entry(1))

        assertTrue(buffer.clear().isEmpty())
        assertTrue(buffer.entries.isEmpty())
    }
}
