package io.github.serabin1.tydl.data

import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.domain.SleepTracker
import org.junit.Assert.assertEquals
import org.junit.Test

class GuardStoreTest {
    private val t0 = 1_700_000_000_000L

    @Test
    fun `sleep state survives a store recreation`() {
        val ctx = FakeContext()
        val state =
            SleepTracker.State(
                screenOffAt = t0,
                lastSleepWakeDay = "2026-12-19",
            )

        GuardStore(ctx).saveSleepState(state)

        assertEquals(state, GuardStore(ctx).loadSleepState())
    }

    @Test
    fun `saving an unchanged sleep state does not commit again`() {
        val ctx = FakeContext()
        val store = GuardStore(ctx)
        val state =
            SleepTracker.State(
                screenOffAt = t0,
                lastSleepWakeDay = "2026-12-19",
            )

        store.saveSleepState(state)
        store.saveSleepState(state)

        assertEquals(1, ctx.getPrefs(GuardStore.PREFS).commitCount)
    }

    @Test
    fun `saving a changed sleep state still commits`() {
        val ctx = FakeContext()
        val store = GuardStore(ctx)

        store.saveSleepState(SleepTracker.State(screenOffAt = t0))
        val changed = SleepTracker.State(screenOffAt = t0 + 1, lastSleepWakeDay = "2026-12-19")
        store.saveSleepState(changed)

        assertEquals(2, ctx.getPrefs(GuardStore.PREFS).commitCount)
        assertEquals(changed, store.loadSleepState())
    }

    @Test
    fun `loading an absent sleep state returns a fresh state`() {
        assertEquals(SleepTracker.State(), GuardStore(FakeContext()).loadSleepState())
    }

    @Test
    fun `saving sleep state leaves guard state untouched`() {
        val ctx = FakeContext()
        val store = GuardStore(ctx)
        val guard = GuardState(session = Session.start(reason = "Write the fix", minutes = 5, now = t0))
        store.save(guard)

        store.saveSleepState(SleepTracker.State(screenOffAt = t0))

        assertEquals(guard, store.load())
    }
}
