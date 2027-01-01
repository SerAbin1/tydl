package io.github.serabin1.tydl.integration

import io.github.serabin1.tydl.data.FakeContext
import io.github.serabin1.tydl.data.GuardStore
import io.github.serabin1.tydl.domain.GuardEngine
import io.github.serabin1.tydl.domain.GuardEvent
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.PickedTask
import io.github.serabin1.tydl.domain.Session
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardStatePersistenceTest {
    private val minute = Session.MINUTE_MS
    private val t0 = 1_800_000_000_000L

    private fun persisted(
        ctx: FakeContext,
        state: GuardState,
    ): GuardState {
        GuardStore(ctx).save(state)
        return GuardStore(ctx).load()
    }

    private fun start(ctx: FakeContext): GuardState {
        val state =
            GuardEngine
                .reduce(
                    GuardState(),
                    GuardEvent.Start(
                        reason = "Write parser",
                        minutes = 5,
                        now = t0,
                        task = PickedTask(raw = "Write parser", display = "Write parser"),
                        leisureRatePercent = 37,
                    ),
                ).state
        val loaded = persisted(ctx, state)
        assertEquals("Write parser", loaded.session?.reason)
        assertEquals(37, loaded.session?.leisureRatePercent)
        return loaded
    }

    private fun pause(
        ctx: FakeContext,
        state: GuardState,
    ): GuardState {
        val paused =
            GuardEngine
                .reduce(
                    state,
                    GuardEvent.Paused(
                        now = t0 + minute,
                        until = t0 + 4 * minute,
                        reason = "Tea break in between",
                        minutes = 3,
                    ),
                ).state
        val loaded = persisted(ctx, paused)
        assertEquals(t0 + minute, loaded.session?.pausedAt)
        assertEquals("Tea break in between", loaded.pauseReason)
        assertEquals(t0 + 4 * minute, loaded.pausedUntil)
        assertEquals(4, loaded.session?.remainingMinutes(t0 + 2 * minute))
        assertTrue(loaded.pauseRecordsReflection)
        return loaded
    }

    private fun deadline(
        ctx: FakeContext,
        state: GuardState,
    ): GuardState {
        val resumed = GuardEngine.reduce(state, GuardEvent.DeadlineReached(t0 + 4 * minute)).state
        val loaded = persisted(ctx, resumed)
        assertNull(loaded.session?.pausedAt)
        assertEquals(3 * minute, loaded.session?.pausedMs)
        assertEquals(t0 + 8 * minute, loaded.session?.endsAt)
        assertEquals(3, loaded.session?.elapsedMinutes(t0 + 6 * minute))
        return loaded
    }

    private fun extend(
        ctx: FakeContext,
        state: GuardState,
    ): GuardState {
        val extended =
            GuardEngine
                .reduce(
                    state,
                    GuardEvent.Extend(t0 + 6 * minute, minutes = 2, reason = "Need extra time now"),
                ).state
        val loaded = persisted(ctx, extended)
        assertEquals(1, loaded.session?.extensionsUsed)
        assertEquals(t0 + 10 * minute, loaded.session?.endsAt)
        return loaded
    }

    private fun endEarly(
        ctx: FakeContext,
        state: GuardState,
    ): GuardState {
        val done = GuardEngine.reduce(state, GuardEvent.EndEarly).state
        val loaded = persisted(ctx, done)
        assertNull(loaded.session)
        assertEquals("Write parser", loaded.completedSession?.reason)
        assertEquals(37, loaded.completedSession?.leisureRatePercent)
        assertEquals(3 * minute, loaded.completedSession?.pausedMs)
        assertEquals(1, loaded.completedSession?.extensionsUsed)
        return loaded
    }

    private fun end(
        ctx: FakeContext,
        state: GuardState,
    ): GuardState {
        val ended = persisted(ctx, GuardEngine.reduce(state, GuardEvent.End).state)
        assertEquals(GuardState(), ended)
        return ended
    }

    private fun quickPause(ctx: FakeContext) {
        val quick =
            GuardEngine
                .reduce(
                    GuardState(),
                    GuardEvent.Paused(
                        now = t0,
                        until = t0 + minute,
                        recordReflection = false,
                    ),
                ).state
        val loaded = persisted(ctx, quick)
        assertFalse(loaded.pauseRecordsReflection)
        assertEquals(t0, loaded.pauseStartedAt)
        assertEquals(t0 + minute, loaded.pausedUntil)
        assertEquals(GuardStore(ctx).load(), loaded)
    }

    @Test
    fun `a full session lifecycle survives store recreation at every step`() {
        val ctx = FakeContext()
        var state = start(ctx)
        state = pause(ctx, state)
        state = deadline(ctx, state)
        state = extend(ctx, state)
        state = endEarly(ctx, state)
        end(ctx, state)
        quickPause(ctx)
    }
}
