package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class ReflectionsTest {
    private val t0 = 1_000_000L // 00:16:40 UTC
    private val zone = ZoneId.of("UTC")

    @Test
    fun `session writes its starting time and trimmed reason`() {
        assertEquals(
            "- 00:16 → finish the design doc",
            Reflections.session(t0, "  finish the design doc  ", zone),
        )
    }

    @Test
    fun `extension writes its minutes and note, nested`() {
        assertEquals(
            "\t- 45m → Implementation underway. It's gonna take a while.",
            Reflections.extension(45, "Implementation underway. It's gonna take a while."),
        )
    }

    @Test
    fun `extension minutes are clamped to the supported range`() {
        assertEquals(
            "\t- 180m → a bit more time",
            Reflections.extension(999, "a bit more time"),
        )
    }

    @Test
    fun `session time rewrites the header to start-to-end at done`() {
        assertEquals(
            "- 00:16 to 00:31 → finish the design doc",
            Reflections.sessionTime(t0, t0 + 15 * 60_000L, "finish the design doc", zone),
        )
    }

    @Test
    fun `leisure rate marker is a nested bullet with the captured percent`() {
        assertEquals("\t- tydl-leisure-rate: 27%", Reflections.leisureRateMarker(27))
        assertEquals("\t- tydl-leisure-rate: 50%", Reflections.leisureRateMarker(50))
    }

    @Test
    fun `pause records minutes and its mandatory reason`() {
        assertEquals(
            "Pause (10 min): stretch",
            Reflections.pause(10, "stretch"),
        )
    }

    @Test
    fun `extension with a blank note still writes its minutes`() {
        assertEquals("\t- 45m →", Reflections.extension(45, "   "))
    }

    @Test
    fun `extension minutes are clamped at the low end too`() {
        assertEquals("\t- 1m → a bit more time", Reflections.extension(0, "a bit more time"))
    }

    @Test
    fun `pause minutes are clamped to the supported range`() {
        assertEquals("Pause (180 min): stretch", Reflections.pause(999, "stretch"))
        assertEquals("Pause (1 min): stretch", Reflections.pause(0, "stretch"))
    }

    @Test
    fun `session time across midnight shows the wrapped end clock`() {
        val start =
            java.time.LocalDateTime
                .of(2026, 11, 24, 23, 50)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        val end =
            java.time.LocalDateTime
                .of(2026, 11, 25, 0, 10)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()

        assertEquals(
            "- 23:50 to 00:10 → finish the design doc",
            Reflections.sessionTime(start, end, "finish the design doc", zone),
        )
    }

    @Test
    fun `extension splits paragraphs into separate bullets`() {
        assertEquals(
            "\t- 45m → first paragraph.\n\t- second paragraph.",
            Reflections.extension(45, "first paragraph.\n\nsecond paragraph."),
        )
    }

    @Test
    fun `nested pause records its minutes and reason under a session`() {
        assertEquals(
            "\t- Pause (10 min): stretch",
            Reflections.pauseNested(10, "stretch"),
        )
    }
}
