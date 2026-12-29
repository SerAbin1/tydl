package io.github.serabin1.tydl.domain

import io.github.serabin1.tydl.domain.obsidian.ObsidianNotes
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class TydlDayTest {
    private val utc = ZoneId.of("UTC")

    private fun at(
        hour: Int,
        minute: Int = 0,
        day: Int = 27,
    ): Long =
        LocalDateTime
            .of(2026, 11, day, hour, minute)
            .atZone(utc)
            .toInstant()
            .toEpochMilli()

    @Test
    fun `date key is previous calendar day before rollover hour`() {
        assertEquals(DayKey.parse("2026-11-26"), TydlDay.key(at(3, 59), rolloverHour = 4, zone = utc))
    }

    @Test
    fun `date key rolls over at the configured hour`() {
        assertEquals(DayKey.parse("2026-11-27"), TydlDay.key(at(4, 0), rolloverHour = 4, zone = utc))
        assertEquals(DayKey.parse("2026-11-27"), TydlDay.key(at(23, 30), rolloverHour = 4, zone = utc))
        assertEquals(DayKey.parse("2026-11-26"), TydlDay.key(at(0, 0), rolloverHour = 4, zone = utc))
    }

    @Test
    fun `rollover hour zero keeps the calendar day`() {
        assertEquals(DayKey.parse("2026-11-27"), TydlDay.key(at(0, 0), rolloverHour = 0, zone = utc))
        assertEquals(DayKey.parse("2026-11-27"), TydlDay.key(at(23, 59), rolloverHour = 0, zone = utc))
    }

    @Test
    fun `yesterday key is the previous Tydl day`() {
        assertEquals(DayKey.parse("2026-11-25"), TydlDay.previousKey(at(3, 59), rolloverHour = 4, zone = utc))
        assertEquals(DayKey.parse("2026-11-26"), TydlDay.previousKey(at(4, 0), rolloverHour = 4, zone = utc))
    }

    @Test
    fun `sleep belongs to its wake Tydl day, not a later detection time`() {
        val wake = at(3, 30)
        val detectedLater = at(8, 30)

        assertEquals(DayKey.parse("2026-11-26"), TydlDay.key(wake, rolloverHour = 4, zone = utc))
        assertEquals(DayKey.parse("2026-11-27"), TydlDay.key(detectedLater, rolloverHour = 4, zone = utc))
    }

    @Test
    fun `hour comparison uses the supplied zone`() {
        val kolkata = ZoneId.of("Asia/Kolkata")
        val at0430Kolkata =
            LocalDateTime
                .of(2026, 11, 27, 4, 30)
                .atZone(kolkata)
                .toInstant()
                .toEpochMilli()

        assertEquals(DayKey.parse("2026-11-27"), TydlDay.key(at0430Kolkata, rolloverHour = 4, zone = kolkata))
        assertEquals(DayKey.parse("2026-11-26"), TydlDay.key(at0430Kolkata, rolloverHour = 4, zone = utc))
    }

    @Test
    fun `retention deletes nothing when off`() {
        val tydlToday = getTydlDay(at(3, 59), rolloverHour = 4, zone = utc) // 2026-11-26

        assertEquals(
            emptyList<DayKey>(),
            StatsRetention.datesToDelete(
                dates = listOf("2026-11-24", "2026-11-25", "2026-11-26").map(DayKey::parse),
                today = tydlToday,
                retentionDays = null,
            ),
        )
    }

    @Test
    fun `rollover hours outside 0 to 23 are clamped`() {
        // -1 clamps to 0: the calendar day always applies.
        assertEquals(DayKey.parse("2026-11-27"), TydlDay.key(at(3, 59), rolloverHour = -1, zone = utc))
        // 24 clamps to 23: only the 23:00 hour stays on the same Tydl day.
        assertEquals(DayKey.parse("2026-11-27"), TydlDay.key(at(23, 30), rolloverHour = 24, zone = utc))
        assertEquals(DayKey.parse("2026-11-26"), TydlDay.key(at(22, 0), rolloverHour = 24, zone = utc))
    }

    @Test
    fun `previous key crosses a month boundary`() {
        val nov1Noon =
            LocalDateTime
                .of(2026, 11, 1, 12, 0)
                .atZone(utc)
                .toInstant()
                .toEpochMilli()

        assertEquals(DayKey.parse("2026-10-31"), TydlDay.previousKey(nov1Noon, rolloverHour = 4, zone = utc))
    }

    @Test
    fun `the rollover hour still applies across a DST spring-forward`() {
        val newYork = ZoneId.of("America/New_York")
        // 2026-03-08: clocks jump 02:00 EST -> 03:00 EDT.
        // 06:30Z = 01:30 EST (before the jump) -> still the previous Tydl day.
        val beforeJump =
            java.time.Instant
                .parse("2026-03-08T06:30:00Z")
                .toEpochMilli()
        // 08:30Z = 04:30 EDT (after the jump) -> the new Tydl day.
        val afterJump =
            java.time.Instant
                .parse("2026-03-08T08:30:00Z")
                .toEpochMilli()

        assertEquals(DayKey.parse("2026-03-07"), TydlDay.key(beforeJump, rolloverHour = 4, zone = newYork))
        assertEquals(DayKey.parse("2026-03-08"), TydlDay.key(afterJump, rolloverHour = 4, zone = newYork))
    }
}
