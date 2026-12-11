package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Ignore
import org.junit.Test

class GuardCodecTest {

    private val t0 = 1_000_000L
    private val minute = 60_000L

    @Test
    fun `empty state round-trips`() {
        val restored = GuardCodec.decode(GuardCodec.encode(GuardState()))

        assertEquals(GuardState(), restored)
    }

    @Test
    fun `a full state round-trips`() {
        val state = GuardState(
            session = Session.start("check the build", 5, t0).extend(t0 + minute),
            selectedTask = PickedTask(raw = "[[Tydl]]: check the build", display = "[[Tydl]]: check the build"),
            pausedUntil = t0 + 30 * minute,
        )

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `a task session round-trips`() {
        val state = GuardState(session = Session.start("Write the design doc", 5, t0), selectedTask = PickedTask(raw = "Write the design doc", display = "Write the design doc"))

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `a lock-in session round-trips`() {
        val state = GuardState(session = Session.start("Write the design doc", 60, t0, lockIn = true))

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `selected task with pipe round-trips`() {
        val state = GuardState(
            session = Session.start("BullMQ", 5, t0),
            selectedTask = PickedTask(raw = "[[System_Design/LLD/BullMQ|BullMQ]]", display = "BullMQ"),
        )

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `reasons with separators, newlines and unicode survive`() {
        val reason = "a|b\nc — café 🚀 100%"
        val state = GuardState(session = Session.start(reason, 5, t0))

        val restored = GuardCodec.decode(GuardCodec.encode(state))

        assertEquals(reason, restored.session!!.reason)
    }

    @Test
    fun `a quick pause flag round-trips`() {
        val state = GuardState(
            pausedUntil = t0 + 2 * minute,
            promptOnPauseEnd = true,
        )

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `an older state string decodes to the default state`() {
        // No migration: a state written before the quick-pause flag is intentionally dropped.
        assertEquals(GuardState(), GuardCodec.decode("v6" + "|".repeat(16)))
    }

    @Test
    fun `garbage decodes to an empty state`() {
        assertEquals(GuardState(), GuardCodec.decode("nonsense"))
        assertEquals(GuardState(), GuardCodec.decode(""))
        assertNull(GuardCodec.decode(null).session)
    }

    @Test
    fun `a completed session round-trips on its own`() {
        val state = GuardState(completedSession = Session.start("done thing", 5, t0).extend(t0))

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `every field populated round-trips together`() {
        val state = GuardState(
            session = Session.start("a+b 100% done", 5, t0, lockIn = true),
            completedSession = Session.start("earlier task", 15, t0 - 60 * minute).extend(t0),
            pausedUntil = t0 + 2 * minute,
            promptOnPauseEnd = true,
            selectedTask = PickedTask(raw = "[[Tydl]]: a+b 100% done", display = "Tydl: a+b 100% done"),
        )

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `a selected task with a blank display falls back to the raw text`() {
        val state = GuardState(
            session = Session.start("Email", 5, t0),
            selectedTask = PickedTask(raw = "Write the doc", display = ""),
        )

        val restored = GuardCodec.decode(GuardCodec.encode(state))

        assertEquals("Write the doc", restored.selectedTask?.display)
    }

    @Test
    fun `a v11 string with the wrong number of parts decodes to the default state`() {
        assertEquals(GuardState(), GuardCodec.decode("v11|only|three"))
        assertEquals(GuardState(), GuardCodec.decode("v11" + "|".repeat(30)))
    }

    @Test
    fun `a v11 string with non-numeric fields decodes to the default state`() {
        // 17 parts, but startedAt is not a number: decode is all-or-nothing.
        val raw = listOf(
            "v11", "reason", "notanumber", "2000000", "5", "0", "false",
            "0", "", "-", "-", "-", "-", "false", "", "", "false",
        ).joinToString("|")

        assertEquals(GuardState(), GuardCodec.decode(raw))
    }

    @Ignore("BUG confirmed: a session with a blank reason encodes with an empty reason field and decodeSession treats empty as no session, so the session is silently dropped. Awaiting approval to fix GuardCodec.")
    @Test
    fun `BUG a session with a blank reason round-trips`() {
        val state = GuardState(session = Session.start("", 5, t0))

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Ignore("BUG confirmed: same blank-reason drop as the live session, for completedSession. Awaiting approval to fix GuardCodec.")
    @Test
    fun `BUG a completed session with a blank reason round-trips`() {
        val state = GuardState(completedSession = Session.start("", 5, t0))

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }
}
