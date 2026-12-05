package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteCacheTest {

    @Test
    fun `a note read is memoized per filename`() {
        var calls = 0
        val cache = NoteCache()
        val first = cache.read("a.md") { calls++; "content" }
        val second = cache.read("a.md") { calls++; "other" }

        assertEquals("content", first)
        assertEquals("content", second)
        assertEquals(1, calls)
    }

    @Test
    fun `a missing note is memoized per filename`() {
        var calls = 0
        val cache = NoteCache()
        val first = cache.read("gone.md") { calls++; null }
        val second = cache.read("gone.md") { calls++; "now here" }

        assertNull(first)
        assertNull(second)
        assertEquals(1, calls)
    }

    @Test
    fun `different filenames are read separately`() {
        val cache = NoteCache()
        val a = cache.read("a.md") { "a" }
        val b = cache.read("b.md") { "b" }

        assertEquals("a", a)
        assertEquals("b", b)
    }
}
