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
        val state =
            GuardState(
                session = Session.start(reason = "check the build", minutes = 5, now = t0).extend(t0 + minute, 5),
                selectedTask = PickedTask(raw = "[[Tydl]]: check the build", display = "[[Tydl]]: check the build"),
                pausedUntil = t0 + 30 * minute,
            )

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `a task session round-trips`() {
        val state =
            GuardState(
                session = Session.start(reason = "Write the design doc", minutes = 5, now = t0),
                selectedTask = PickedTask(raw = "Write the design doc", display = "Write the design doc"),
            )

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `a lock-in session round-trips`() {
        val state = GuardState(session = Session.start(reason = "Write the design doc", minutes = 60, now = t0, lockIn = true))

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `selected task with pipe round-trips`() {
        val state =
            GuardState(
                session = Session.start(reason = "BullMQ", minutes = 5, now = t0),
                selectedTask = PickedTask(raw = "[[System_Design/LLD/BullMQ|BullMQ]]", display = "BullMQ"),
            )

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `reasons with separators, newlines and unicode survive`() {
        val reason = "a|b\nc — café 🚀 100%"
        val state = GuardState(session = Session.start(reason = reason, minutes = 5, now = t0))

        val restored = GuardCodec.decode(GuardCodec.encode(state))

        assertEquals(reason, restored.session!!.reason)
    }

    @Test
    fun `session leisure rates round-trip for live and completed sessions`() {
        val state =
            GuardState(
                session =
                    Session.start(
                        reason = "Write the design doc",
                        minutes = 5,
                        now = t0,
                        leisureRatePercent = 50,
                    ),
                completedSession =
                    Session.start(
                        reason = "Break: rest",
                        minutes = 15,
                        now = t0 - minute,
                        leisureRatePercent = 27,
                    ),
            )

        val restored = GuardCodec.decode(GuardCodec.encode(state))

        assertEquals(50, restored.session?.leisureRatePercent)
        assertEquals(27, restored.completedSession?.leisureRatePercent)
        assertEquals(state, restored)
    }

    @Test
    fun `a quick pause flag round-trips`() {
        val state =
            GuardState(
                pausedUntil = t0 + 2 * minute,
                promptOnPauseEnd = true,
            )

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }

    @Test
    fun `sleep state round-trips`() {
        val state =
            SleepTracker.State(
                screenOffAt = 1_700_000_000_000L,
                lastSleepWakeDay = "2026-12-19",
            )

        assertEquals(state, GuardCodec.decodeSleep(GuardCodec.encodeSleep(state)))
    }

    @Test
    fun `empty sleep state round-trips`() {
        assertEquals(SleepTracker.State(), GuardCodec.decodeSleep(GuardCodec.encodeSleep(SleepTracker.State())))
    }

    @Test
    fun `garbage sleep state decodes to the default state`() {
        assertEquals(SleepTracker.State(), GuardCodec.decodeSleep("not|a|sleep|state"))
    }

    @Test
    fun `an older state string decodes to the default state`() {
        // No migration: a state written before the quick-pause flag is intentionally dropped.
        assertEquals(GuardState(), GuardCodec.decode("v6" + "|".repeat(16)))
    }

    @Test
    fun `paused session fields and pause reason round-trip`() {
        val state =
            GuardState(
                session =
                    Session
                        .start(reason = "Email", minutes = 30, now = t0)
                        .paused(t0 + 5 * minute),
                pausedUntil = t0 + 15 * minute,
                pauseReason = "coffee | stretch",
            )

        assertEquals(state, GuardCodec.decode(GuardCodec.encode(state)))
    }
}
