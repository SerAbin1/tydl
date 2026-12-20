package io.github.serabin1.tydl.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockTraceTest {

    private val timings = UnlockTimings(
        runId = 1,
        trigger = "USER_PRESENT",
        method = "SAF",
        startKind = UnlockStartKind.COLD,
        t0Ms = 123_456L,
        processStartMs = 78_246L,
        tReadStartMs = 123_462L,
        tReadEndMs = 123_810L,
        tParseDoneMs = 123_814L,
        tAddViewMs = 123_845L,
        tFirstFrameMs = 123_920L,
    )

    @Test
    fun `deltas telescope to the total unlock time`() {
        assertEquals(45_210L, timings.processAgeMs)
        assertEquals(6L, timings.triggerToReadMs)
        assertEquals(348L, timings.readDurationMs)
        assertEquals(4L, timings.parseDurationMs)
        assertEquals(31L, timings.parseToAddViewMs)
        assertEquals(75L, timings.addViewToFirstFrameMs)
        assertEquals(
            timings.triggerToReadMs + timings.readDurationMs + timings.parseDurationMs +
                timings.parseToAddViewMs + timings.addViewToFirstFrameMs,
            timings.totalMs,
        )
        assertEquals(464L, timings.totalMs)
    }

    @Test
    fun `first unlock in a process is cold and later ones are warm`() {
        assertEquals(UnlockStartKind.COLD, UnlockTrace.startKind(hasShownOverlayInProcess = false))
        assertEquals(UnlockStartKind.WARM, UnlockTrace.startKind(hasShownOverlayInProcess = true))
    }

    @Test
    fun `formats every checkpoint under one run prefix`() {
        assertEquals(
            "[unlock#1] t0=123456ms trigger=USER_PRESENT processAge=45210ms start=cold",
            UnlockTrace.formatTrigger(1, 123_456L, "USER_PRESENT", 78_246L, UnlockStartKind.COLD),
        )
        assertEquals(
            "[unlock#1] read start t=123462ms (+6ms) method=SAF file=19-04-2026.md",
            UnlockTrace.formatReadStart(1, 123_456L, 123_462L, "SAF", "19-04-2026.md"),
        )
        assertEquals(
            "[unlock#1] read end t=123810ms (+354ms, dur=348ms) method=SAF found=true chars=1420",
            UnlockTrace.formatReadEnd(1, 123_456L, 123_462L, 123_810L, "SAF", found = true, chars = 1420),
        )
        assertEquals(
            "[unlock#1] parse done t=123814ms (+358ms, dur=4ms) tasks=6",
            UnlockTrace.formatParseDone(1, 123_456L, 123_810L, 123_814L, 6),
        )
        assertEquals(
            "[unlock#1] read/parse skipped t=123470ms (+14ms) method=hardcoded tasks=5",
            UnlockTrace.formatReadSkippedHardcoded(1, 123_456L, 123_470L, 5),
        )
        assertEquals(
            "[unlock#1] overlay addView t=123845ms (+389ms) reused=false",
            UnlockTrace.formatAddView(1, 123_456L, 123_845L, reused = false),
        )
        assertEquals(
            "[unlock#1] overlay first frame t=123920ms (+464ms)",
            UnlockTrace.formatFirstFrame(1, 123_456L, 123_920L),
        )
    }

    @Test
    fun `formats the one-line summary`() {
        assertEquals(
            "[unlock#1] summary: method=SAF start=cold processAge=45210ms " +
                "trigger->read=6ms read=348ms parse=4ms parse->addView=31ms " +
                "addView->firstFrame=75ms total=464ms",
            UnlockTrace.formatSummary(timings),
        )
    }

    @Test
    fun `different run ids get different prefixes`() {
        assertNotEquals(UnlockTrace.prefix(1), UnlockTrace.prefix(2))
        assertEquals(
            "[unlock#2] skipped: debounced (40 ms)",
            UnlockTrace.formatSkipped(2, "debounced (40 ms)"),
        )
        assertTrue(UnlockTrace.formatFirstFrame(2, 0L, 10L).startsWith("[unlock#2] "))
    }

    @Test
    fun `hardcoded tasks are a fixed non-empty list`() {
        assertEquals(5, UnlockTrace.HARDCODED_TASKS.size)
        assertTrue(UnlockTrace.HARDCODED_TASKS.all { it.text.isNotBlank() && !it.checked })
    }
}
