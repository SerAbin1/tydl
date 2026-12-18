package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionEndSoundTest {

    @Test
    fun `every sound round-trips through its storage key`() {
        for (sound in SessionEndSound.entries) {
            assertEquals(sound, SessionEndSound.fromKey(sound.key))
        }
    }

    @Test
    fun `unknown or missing key falls back to the default arpeggio`() {
        assertEquals(SessionEndSound.ARPEGGIO, SessionEndSound.fromKey(null))
        assertEquals(SessionEndSound.ARPEGGIO, SessionEndSound.fromKey(""))
        assertEquals(SessionEndSound.ARPEGGIO, SessionEndSound.fromKey("bogus"))
    }

    @Test
    fun `arpeggio is the default`() {
        assertEquals(SessionEndSound.ARPEGGIO, SessionEndSound.DEFAULT)
    }

    @Test
    fun `all sounds have distinct keys and non-blank labels`() {
        val keys = SessionEndSound.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        SessionEndSound.entries.forEach { assertEquals(true, it.label.isNotBlank()) }
    }
}
