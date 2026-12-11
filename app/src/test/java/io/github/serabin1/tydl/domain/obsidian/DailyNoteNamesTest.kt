package io.github.serabin1.tydl.domain.obsidian

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
