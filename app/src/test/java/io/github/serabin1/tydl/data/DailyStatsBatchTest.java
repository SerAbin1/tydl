package io.github.serabin1.tydl.data;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import org.junit.Test;

public class DailyStatsBatchTest {

    /** Test that consecutive record* calls without explicit flush produce exactly ONE save at flush time. */
    @Test
    public void batchConsecutiveRecordCallsProduceSingleSaveAtFlush() {
        FakeContext ctx = new FakeContext();
        DailyStatsStore store = new DailyStatsStore(ctx, () -> 4);

        // Simulate a burst of record calls - these should NOT trigger saves individually
        store.recordSessionEnd(10, false, 0, System.currentTimeMillis());
        store.recordExtension(5, System.currentTimeMillis());
        store.recordTaskDone(System.currentTimeMillis());
        store.recordUnlock(System.currentTimeMillis());
        store.recordSleep(0, 0);

        // Before flush, applyCount should be 0 (batched, not yet written)
        assertEquals(0, ctx.getPrefs().applyCount);

        // Flush to commit the pending stats - this should produce exactly ONE save
        store.flush();
        // After flush, applyCount should be 1 (the batched write)
        assertEquals(1, ctx.getPrefs().applyCount);

        // After flush, a new record would start a new batch
        store.recordSessionEnd(3, false, 0, System.currentTimeMillis());
        // Before second flush, applyCount should still be 1 (no new save yet)
        assertEquals(1, ctx.getPrefs().applyCount);

        // Second flush should produce another save
        store.flush();
        assertEquals(2, ctx.getPrefs().applyCount);
    }

    /** Test that flush after each record still works (one save per record). */
    @Test
    public void flushAfterEachRecordProducesOneSavePerRecord() {
        FakeContext ctx = new FakeContext();
        DailyStatsStore store = new DailyStatsStore(ctx, () -> 4);

        store.recordSessionEnd(10, false, 0, System.currentTimeMillis());
        store.flush();
        assertEquals(1, ctx.getPrefs().applyCount);

        store.recordExtension(5, System.currentTimeMillis());
        store.flush();
        assertEquals(2, ctx.getPrefs().applyCount);

        store.recordTaskDone(System.currentTimeMillis());
        store.flush();
        assertEquals(3, ctx.getPrefs().applyCount);

        store.recordUnlock(System.currentTimeMillis());
        store.flush();
        assertEquals(4, ctx.getPrefs().applyCount);

        store.recordSleep(0, 0);
        store.flush();
        assertEquals(5, ctx.getPrefs().applyCount);
    }
}
