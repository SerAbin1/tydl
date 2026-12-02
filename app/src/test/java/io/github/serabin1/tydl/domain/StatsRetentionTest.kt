package io.github.serabin1.tydl.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsRetentionTest {

    private val saturday = LocalDate.of(2026, 11, 21)
    private val sunday = LocalDate.of(2026, 11, 22)
    private val monday = LocalDate.of(2026, 11, 23)

    @Test
    fun `no weekend day deletes nothing`() {
        val dates = listOf("2026-01-01","2026-11-21","2026-11-22","2026-11-23").map(DayKey::parse)

        assertEquals(
            emptyList<DayKey>(),
            StatsRetention.datesToDelete(dates, monday, weekendDay = null),
        )
    }

    @Test
    fun `saturday wipes every earlier day but keeps today`() {
        val dates = listOf("2026-11-19","2026-11-20","2026-11-21").map(DayKey::parse)

        assertEquals(
            listOf("2026-11-19","2026-11-20").map(DayKey::parse),
            StatsRetention.datesToDelete(dates, saturday, weekendDay = "SATURDAY"),
        )
    }

    @Test
    fun `sunday wipes every earlier day but keeps today`() {
        val dates = listOf("2026-11-20","2026-11-22").map(DayKey::parse)

        assertEquals(
            listOf("2026-11-20").map(DayKey::parse),
            StatsRetention.datesToDelete(dates, sunday, weekendDay = "SUNDAY"),
        )
    }

    @Test
    fun `weekday does not wipe even when weekend day configured`() {
        val dates = listOf("2026-11-20","2026-11-23").map(DayKey::parse)

        assertEquals(
            emptyList<DayKey>(),
            StatsRetention.datesToDelete(dates, monday, weekendDay = "SATURDAY"),
        )
        assertEquals(
            emptyList<DayKey>(),
            StatsRetention.datesToDelete(dates, monday, weekendDay = "SUNDAY"),
        )
    }

    @Test
    fun `unparseable dates are impossible at the type boundary`() {
        assertEquals(emptyList<DayKey>(), StatsRetention.datesToDelete(listOf(DayKey.parse("2026-11-23")), monday, weekendDay = "SATURDAY"))
    }
}
