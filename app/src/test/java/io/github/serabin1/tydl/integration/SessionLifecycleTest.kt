package io.github.serabin1.tydl.integration

import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.Session
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

private fun noteWith(
    day: String,
    routine: String = "- [ ] post test session",
    carryOver: String = "- [ ] carry over",
): String =
    listOf(
        "Today, $day",
        "",
        routine,
        "",
        "---",
        "",
        carryOver,
        "",
        "---",
        "-",
        "> [!quote] Consistency Before Greatness",
    ).joinToString("\n")

class SessionLifecycleTest {
    private val zone = ZoneId.systemDefault()
    private val day = "31-12-2026"

    private fun at(
        hour: Int,
        minute: Int = 0,
    ): Long =
        LocalDateTime
            .of(2026, 12, 31, hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun atDate(
        year: Int,
        month: Int,
        dayOfMonth: Int,
        hour: Int,
        minute: Int = 0,
    ): Long =
        LocalDateTime
            .of(year, month, dayOfMonth, hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    @Test
    fun `a productive session writes start, extensions, done paragraphs and the captured rate as one note`() {
        val harness = NoteLifecycleHarness(noteWith(day))
        harness.startSession(
            enteredReason = "post test session",
            minutes = 4,
            at = at(10, 13),
            pickedTask = "post test session",
            leisureRatePercent = 37,
        )
        // The rate captured at start is what gets written, even if the setting changes mid-session.
        harness.settings = harness.settings.copy(leisureTimeRatioPercent = 50)
        harness.extendSession("First extension reason here", 3, at = at(10, 15))
        harness.extendSession("Second extension reason here", 5, at = at(10, 18))
        harness.sessionDone("Finished the whole task\n\nWrote integration tests", at = at(10, 25))

        val expected =
            listOf(
                "Today, $day",
                "",
                "- [ ] post test session",
                "",
                "---",
                "",
                "- [ ] carry over",
                "",
                "---",
                "- 10:13 to 10:25 → post test session",
                "\t- 3m → First extension reason here",
                "\t- 5m → Second extension reason here",
                "\t- Finished the whole task",
                "\t- Wrote integration tests",
                "\t- tydl-leisure-rate: 37%",
                "> [!quote] Consistency Before Greatness",
            ).joinToString("\n")
        assertEquals(expected, harness.store.content)
    }

    @Test
    fun `a taskless session is recorded as Break and done without a leisure rate marker`() {
        val harness = NoteLifecycleHarness(noteWith(day))
        harness.startSession(
            enteredReason = "Tea and reading",
            minutes = 5,
            at = at(11, 0),
            pickedTask = null,
        )
        val afterStart =
            listOf(
                "Today, $day",
                "",
                "- [ ] post test session",
                "",
                "---",
                "",
                "- [ ] carry over",
                "",
                "---",
                "- 11:00 → Break: Tea and reading",
                "> [!quote] Consistency Before Greatness",
            ).joinToString("\n")
        assertEquals(afterStart, harness.store.content)

        harness.sessionDone("Read a chapter", at = at(11, 4))

        val expected =
            listOf(
                "Today, $day",
                "",
                "- [ ] post test session",
                "",
                "---",
                "",
                "- [ ] carry over",
                "",
                "---",
                "- 11:00 to 11:04 → Break: Tea and reading",
                "\t- Read a chapter",
                "> [!quote] Consistency Before Greatness",
            ).joinToString("\n")
        assertEquals(expected, harness.store.content)
    }

    @Test
    fun `a second session nests its extension and done under its own header`() {
        val harness = NoteLifecycleHarness(noteWith(day))
        harness.startSession("Write tests", 5, at = at(9, 0), pickedTask = "post test session")
        harness.sessionDone("First done", at = at(9, 10))
        assertEquals(
            listOf(
                "Today, $day",
                "",
                "- [ ] post test session",
                "",
                "---",
                "",
                "- [ ] carry over",
                "",
                "---",
                "- 09:00 to 09:10 → Write tests",
                "\t- First done",
                "\t- tydl-leisure-rate: 27%",
                "> [!quote] Consistency Before Greatness",
            ).joinToString("\n"),
            harness.store.content,
        )

        harness.startSession("Review code", 5, at = at(10, 20), pickedTask = "post test session")
        harness.extendSession("More review needed now", 2, at = at(10, 22))
        harness.sessionDone("Second done", at = at(10, 30))

        val expected =
            listOf(
                "Today, $day",
                "",
                "- [ ] post test session",
                "",
                "---",
                "",
                "- [ ] carry over",
                "",
                "---",
                "- 09:00 to 09:10 → Write tests",
                "\t- First done",
                "\t- tydl-leisure-rate: 27%",
                "- 10:20 to 10:30 → Review code",
                "\t- 2m → More review needed now",
                "\t- Second done",
                "\t- tydl-leisure-rate: 27%",
                "> [!quote] Consistency Before Greatness",
            ).joinToString("\n")
        assertEquals(expected, harness.store.content)
    }

    @Test
    fun `a refused extension writes neither an extension bullet nor extension stats`() {
        val harness =
            NoteLifecycleHarness(
                noteWith(day),
                settings = TydlSettings.defaults().copy(dailyStatsEnabled = true, maxExtensions = 1),
            )
        harness.startSession("Write tests", 4, at = at(10, 13), pickedTask = "post test session")
        val afterStart = harness.store.content
        val writesAfterStart = harness.store.writes.toList()

        // Too short a reason: the engine refuses it, so the shell must not write anything.
        harness.extendSession("Too short", 3, at = at(10, 14))
        assertEquals(afterStart, harness.store.content)
        assertEquals(writesAfterStart, harness.store.writes)

        harness.extendSession("Need extra time now", 2, at = at(10, 15))
        val afterAccepted =
            listOf(
                "Today, $day",
                "",
                "- [ ] post test session",
                "",
                "---",
                "",
                "- [ ] carry over",
                "",
                "---",
                "- 10:13 → Write tests",
                "\t- 2m → Need extra time now",
                "> [!quote] Consistency Before Greatness",
            ).joinToString("\n")
        assertEquals(afterAccepted, harness.store.content)
        val writesAfterAccepted = harness.store.writes.toList()

        // Cap reached: the second valid extension is refused and also writes nothing.
        harness.extendSession("One more extension please", 2, at = at(10, 16))
        assertEquals(afterAccepted, harness.store.content)
        assertEquals(writesAfterAccepted, harness.store.writes)

        val stats = harness.stats.load(DayKey.parse("2026-12-31"))
        assertEquals(1, stats.extensionsCount)
        assertEquals(2, stats.extensionsMinutes)
    }

    @Test
    fun `a quick pause leaves the note unchanged with and without an active session`() {
        val active = NoteLifecycleHarness(noteWith(day))
        active.startSession("Write tests", 4, at = at(10, 13), pickedTask = "post test session")
        val withSession = active.store.content
        active.pause("", minutes = 1, at = at(10, 14), promptOnPauseEnd = true)
        assertEquals(withSession, active.store.content)
        active.deadline(at(10, 15))
        assertEquals(withSession, active.store.content)

        val sessionless = NoteLifecycleHarness(noteWith(day))
        val idle = sessionless.store.content
        sessionless.pause("", minutes = 1, at = at(10, 14), promptOnPauseEnd = true)
        assertEquals(idle, sessionless.store.content)
        sessionless.deadline(at(10, 15))
        assertEquals(idle, sessionless.store.content)
    }

    @Test
    fun `an early-ended manual pause writes the actual minutes after an extension`() {
        val harness = NoteLifecycleHarness(noteWith(day))
        harness.startSession("Write tests", 4, at = at(10, 13), pickedTask = "post test session")
        harness.extendSession("Need extra time now", 2, at = at(10, 14))
        val afterExtension = harness.store.content
        harness.pause("Tea break in between", minutes = 5, at = at(10, 15))
        assertEquals(afterExtension, harness.store.content)
        harness.resume(at(10, 17))
        val afterPause =
            listOf(
                "Today, $day",
                "",
                "- [ ] post test session",
                "",
                "---",
                "",
                "- [ ] carry over",
                "",
                "---",
                "- 10:13 → Write tests",
                "\t- 2m → Need extra time now",
                "\t- Pause (2 min): Tea break in between",
                "> [!quote] Consistency Before Greatness",
            ).joinToString("\n")
        assertEquals(afterPause, harness.store.content)
        harness.sessionDone("Finished after pause", at = at(10, 20))

        val expected =
            listOf(
                "Today, $day",
                "",
                "- [ ] post test session",
                "",
                "---",
                "",
                "- [ ] carry over",
                "",
                "---",
                "- 10:13 to 10:20 → Write tests",
                "\t- 2m → Need extra time now",
                "\t- Pause (2 min): Tea break in between",
                "\t- Finished after pause",
                "\t- tydl-leisure-rate: 27%",
                "> [!quote] Consistency Before Greatness",
            ).joinToString("\n")
        assertEquals(expected, harness.store.content)
    }

    @Test
    fun `a session crossing midnight without its header in today's note appends a standalone block`() {
        val today = noteWith("01-01-2027", routine = "- [ ] task today", carryOver = "- [ ] backlog today")
        val harness = NoteLifecycleHarness(today)
        val session =
            Session.start(
                reason = "Write tests",
                minutes = 20,
                now = atDate(2026, 12, 31, 23, 50),
            )
        harness.notes.sessionDone("Crossed midnight", session, atDate(2027, 1, 1, 0, 10))

        val expected =
            listOf(
                "Today, 01-01-2027",
                "",
                "- [ ] task today",
                "",
                "---",
                "",
                "- [ ] backlog today",
                "",
                "---",
                "- 23:50 to 00:10 → Write tests",
                "\t- Crossed midnight",
                "\t- tydl-leisure-rate: 27%",
                "> [!quote] Consistency Before Greatness",
            ).joinToString("\n")
        assertEquals(expected, harness.store.content)
    }
}
