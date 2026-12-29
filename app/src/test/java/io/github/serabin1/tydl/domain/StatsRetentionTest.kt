package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StatsRetentionTest {
    private val today = LocalDate.of(2026, 11, 23) // Monday
    private val saturday = LocalDate.of(2026, 11, 21)

    @Test
    fun `seven day window keeps six day old stats and deletes seven day old stats`() {
        val dates = listOf("2026-11-17", "2026-11-16").map(DayKey::parse)

        assertEquals(
            listOf("2026-11-16").map(DayKey::parse),
            StatsRetention.datesToDelete(dates, today, retentionDays = 7),
        )
    }

    @Test
    fun `fourteen day window keeps thirteen day old stats and deletes fourteen day old stats`() {
        val dates = listOf("2026-11-10", "2026-11-09").map(DayKey::parse)

        assertEquals(
            listOf("2026-11-09").map(DayKey::parse),
            StatsRetention.datesToDelete(dates, today, retentionDays = 14),
        )
    }

    @Test
    fun `off deletes nothing even for very old stats`() {
        val dates = listOf("2026-01-01", "2026-11-16").map(DayKey::parse)

        assertEquals(
            emptyList<DayKey>(),
            StatsRetention.datesToDelete(dates, today, retentionDays = null),
        )
    }

    @Test
    fun `zero is treated as off`() {
        val dates = listOf("2026-01-01", "2026-11-16").map(DayKey::parse)

        assertEquals(
            emptyList<DayKey>(),
            StatsRetention.datesToDelete(dates, today, retentionDays = 0),
        )
    }

    @Test
    fun `today and future dates are never deleted`() {
        val dates = listOf("2026-11-23", "2026-11-24").map(DayKey::parse)

        assertEquals(emptyList<DayKey>(), StatsRetention.datesToDelete(dates, today, retentionDays = 7))
        assertEquals(emptyList<DayKey>(), StatsRetention.datesToDelete(dates, today, retentionDays = 14))
    }

    @Test
    fun `mixed unordered gapped dates are deleted in input order`() {
        val dates =
            listOf(
                "2026-11-01", // old: delete
                "2026-11-22", // within window: keep
                "2026-11-15", // old: delete
                "2026-11-24", // future: keep
                "2026-11-10", // old: delete
            ).map(DayKey::parse)

        assertEquals(
            listOf("2026-11-01", "2026-11-15", "2026-11-10").map(DayKey::parse),
            StatsRetention.datesToDelete(dates, today, retentionDays = 7),
        )
    }

    @Test
    fun `regression - a weekend day no longer wipes every earlier record`() {
        // The old rule wiped everything before today on Saturday/Sunday. Rolling retention on a
        // Saturday must keep six-day-old history and only drop the seventh day.
        val dates = listOf("2026-11-15", "2026-11-14").map(DayKey::parse)

        assertEquals(
            listOf("2026-11-14").map(DayKey::parse),
            StatsRetention.datesToDelete(dates, saturday, retentionDays = 7),
        )
    }
}
