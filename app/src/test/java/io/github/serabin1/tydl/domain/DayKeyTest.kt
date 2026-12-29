package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Ignore
import org.junit.Test
import java.time.LocalDate

class DayKeyTest {
    @Test
    fun `parse and toString round-trip an ISO date`() {
        val key = DayKey.parse("2026-11-25")

        assertEquals("2026-11-25", key.value)
        assertEquals("2026-11-25", key.toString())
        assertEquals(LocalDate.of(2026, 11, 25), key.toLocalDate())
    }

    @Test
    fun `of and parse agree`() {
        assertEquals(DayKey.parse("2028-02-29"), DayKey.of(LocalDate.of(2028, 2, 29)))
    }

    @Test
    fun `a leap day in a leap year is valid`() {
        assertEquals(LocalDate.of(2028, 2, 29), DayKey.parse("2028-02-29").toLocalDate())
    }

    @Test
    fun `keys compare chronologically`() {
        // ISO strings sort chronologically, which compareTo relies on.
        assertEquals(true, DayKey.parse("2026-11-25") < DayKey.parse("2026-11-26"))
        assertEquals(true, DayKey.parse("2026-12-01") > DayKey.parse("2026-11-30"))
        assertEquals(0, DayKey.parse("2026-11-25").compareTo(DayKey.parse("2026-11-25")))
    }

    @Test
    fun `non-ISO shapes are rejected`() {
        for (bad in listOf("2026-1-25", "25-11-2026", "2026/11/25", "20261125", "", "abcd-ef-gh")) {
            try {
                DayKey.parse(bad)
                fail("accepted malformed DayKey: '$bad'")
            } catch (expected: IllegalArgumentException) {
                // expected: the init require() rejects anything not shaped yyyy-MM-dd
            }
        }
    }

    @Ignore(
        "BUG confirmed: the shape regex accepts impossible calendar dates (2026-13-40, 2026-02-30); init passes and toLocalDate() later throws, and DailyStatsStore.dates() keeps such keys. Awaiting approval to validate via LocalDate.parse in DayKey.init.",
    )
    @Test
    fun `BUG impossible calendar dates are rejected`() {
        for (bad in listOf("2026-13-40", "2026-02-30", "2026-02-29")) {
            try {
                DayKey.parse(bad)
                fail("accepted impossible date: '$bad'")
            } catch (expected: IllegalArgumentException) {
                // expected once init validates the calendar date, not just the shape
            }
        }
    }
}
