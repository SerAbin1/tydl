package io.github.serabin1.tydl.domain.obsidian

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Ignore
import org.junit.Test

class DailyNoteNamesTest {
    @Test
    fun `daily note filename uses month not minute and appends md`() {
        val date = java.time.LocalDate.of(2026, 11, 23)
        assertEquals("23-11-2026.md", DailyNoteNames.dailyNoteName("DD-MM-YYYY", date))
    }

    @Test
    fun `daily note filename supports iso format and appends md`() {
        val date = java.time.LocalDate.of(2026, 11, 23)
        assertEquals("2026-11-23.md", DailyNoteNames.dailyNoteName("YYYY-MM-DD", date))
    }

    @Test
    fun `parse daily note date returns null for non-matching names`() {
        assertNull(DailyNoteNames.parseDailyNoteDate("README.md", "DD-MM-YYYY"))
        assertNull(DailyNoteNames.parseDailyNoteDate("template.md", "DD-MM-YYYY"))
    }

    @Test
    fun `latest earlier daily note is by date not lexical name`() {
        val names = listOf("01-12-2026.md", "23-11-2026.md", "22-11-2026.md", "README.md")
        val picked = DailyNoteNames.latestEarlierDailyNote(names, "23-11-2026.md", "DD-MM-YYYY")
        assertEquals("22-11-2026.md", picked)
    }

    @Test
    fun `two-digit year format round-trips`() {
        val date = java.time.LocalDate.of(2026, 11, 23)

        assertEquals("23-11-26.md", DailyNoteNames.dailyNoteName("DD-MM-YY", date))
        assertEquals(date, DailyNoteNames.parseDailyNoteDate("23-11-26.md", "DD-MM-YY"))
    }

    @Test
    fun `slash separated format round-trips`() {
        val date = java.time.LocalDate.of(2026, 11, 23)

        assertEquals("23/11/2026.md", DailyNoteNames.dailyNoteName("DD/MM/YYYY", date))
        assertEquals(date, DailyNoteNames.parseDailyNoteDate("23/11/2026.md", "DD/MM/YYYY"))
    }

    @Test
    fun `invalid calendar dates and suffixed names do not parse`() {
        assertNull(DailyNoteNames.parseDailyNoteDate("32-13-2026.md", "DD-MM-YYYY"))
        assertNull(DailyNoteNames.parseDailyNoteDate("23-11-2026.backup.md", "DD-MM-YYYY"))
    }

    @Ignore(
        "BUG confirmed: DateTimeFormatter SMART resolution rolls 30-02-2026 to 2026-02-28 instead of rejecting it, so bogus filenames acquire a real date in latestEarlierDailyNote/reconciliation. Awaiting approval to use ResolverStyle.STRICT in DailyNoteNames.",
    )
    @Test
    fun `BUG a February 30 filename does not parse as February 28`() {
        assertNull(DailyNoteNames.parseDailyNoteDate("30-02-2026.md", "DD-MM-YYYY"))
    }

    @Test
    fun `a name without the md suffix still parses`() {
        assertEquals(
            java.time.LocalDate.of(2026, 11, 23),
            DailyNoteNames.parseDailyNoteDate("23-11-2026", "DD-MM-YYYY"),
        )
    }

    @Test
    fun `latest earlier note needs a parseable before-name and an earlier candidate`() {
        assertNull(DailyNoteNames.latestEarlierDailyNote(listOf("22-11-2026.md"), "not-a-date.md", "DD-MM-YYYY"))
        assertNull(DailyNoteNames.latestEarlierDailyNote(emptyList(), "23-11-2026.md", "DD-MM-YYYY"))
        assertNull(DailyNoteNames.latestEarlierDailyNote(listOf("23-11-2026.md", "24-11-2026.md"), "23-11-2026.md", "DD-MM-YYYY"))
    }
}
