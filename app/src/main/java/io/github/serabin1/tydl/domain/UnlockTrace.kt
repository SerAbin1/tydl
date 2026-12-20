package io.github.serabin1.tydl.domain

import io.github.serabin1.tydl.domain.obsidian.Task

/** Whether the process already drew an unlock overlay, or this is its first unlock. */
enum class UnlockStartKind(val label: String) {
    COLD("cold"),
    WARM("warm"),
}

/**
 * One unlock's checkpoints on [android.os.SystemClock.elapsedRealtime]. Deltas are contiguous
 * (t0 -> readStart -> readEnd -> parseDone -> addView -> firstFrame), so they telescope to
 * [totalMs]. Pure so the log format can be unit tested without Android.
 */
data class UnlockTimings(
    val runId: Int,
    val trigger: String,
    val method: String,
    val startKind: UnlockStartKind,
    val t0Ms: Long,
    val processStartMs: Long,
    val tReadStartMs: Long,
    val tReadEndMs: Long,
    val tParseDoneMs: Long,
    val tAddViewMs: Long,
    val tFirstFrameMs: Long,
) {
    val processAgeMs: Long get() = t0Ms - processStartMs
    val triggerToReadMs: Long get() = tReadStartMs - t0Ms
    val readDurationMs: Long get() = tReadEndMs - tReadStartMs
    val parseDurationMs: Long get() = tParseDoneMs - tReadEndMs
    val parseToAddViewMs: Long get() = tAddViewMs - tParseDoneMs
    val addViewToFirstFrameMs: Long get() = tFirstFrameMs - tAddViewMs
    val totalMs: Long get() = tFirstFrameMs - t0Ms
}

/** Formats the unlock-path checkpoints under one `[unlock#N]` prefix in the in-app log. */
object UnlockTrace {
    /** Stand-in tasks for the debug-only pure overlay measurement; never user prose. */
    val HARDCODED_TASKS: List<Task> = listOf(
        Task("Review the open pull request", checked = false),
        Task("Write the release notes", checked = false),
        Task("Answer the design thread", checked = false),
        Task("Fix the failing test", checked = false),
        Task("Plan tomorrow's tasks", checked = false),
    )

    fun startKind(hasShownOverlayInProcess: Boolean): UnlockStartKind =
        if (hasShownOverlayInProcess) UnlockStartKind.WARM else UnlockStartKind.COLD

    fun prefix(runId: Int): String = "[unlock#$runId]"

    private fun plus(t0Ms: Long, atMs: Long): String = "(+${atMs - t0Ms}ms)"

    fun formatTrigger(
        runId: Int,
        t0Ms: Long,
        trigger: String,
        processStartMs: Long,
        startKind: UnlockStartKind,
    ): String =
        "${prefix(runId)} t0=${t0Ms}ms trigger=$trigger " +
            "processAge=${t0Ms - processStartMs}ms start=${startKind.label}"

    fun formatReadStart(runId: Int, t0Ms: Long, tReadStartMs: Long, method: String, fileName: String): String =
        "${prefix(runId)} read start t=${tReadStartMs}ms ${plus(t0Ms, tReadStartMs)} " +
            "method=$method file=$fileName"

    fun formatReadEnd(
        runId: Int,
        t0Ms: Long,
        tReadStartMs: Long,
        tReadEndMs: Long,
        method: String,
        found: Boolean,
        chars: Int,
    ): String =
        "${prefix(runId)} read end t=${tReadEndMs}ms " +
            "(+${tReadEndMs - t0Ms}ms, dur=${tReadEndMs - tReadStartMs}ms) " +
            "method=$method found=$found chars=$chars"

    fun formatParseDone(runId: Int, t0Ms: Long, tReadEndMs: Long, tParseDoneMs: Long, tasks: Int): String =
        "${prefix(runId)} parse done t=${tParseDoneMs}ms " +
            "(+${tParseDoneMs - t0Ms}ms, dur=${tParseDoneMs - tReadEndMs}ms) tasks=$tasks"

    fun formatReadSkippedHardcoded(runId: Int, t0Ms: Long, tSkipMs: Long, tasks: Int): String =
        "${prefix(runId)} read/parse skipped t=${tSkipMs}ms ${plus(t0Ms, tSkipMs)} " +
            "method=hardcoded tasks=$tasks"

    fun formatAddView(runId: Int, t0Ms: Long, tAddViewMs: Long, reused: Boolean): String =
        "${prefix(runId)} overlay addView t=${tAddViewMs}ms ${plus(t0Ms, tAddViewMs)} reused=$reused"

    fun formatFirstFrame(runId: Int, t0Ms: Long, tFirstFrameMs: Long): String =
        "${prefix(runId)} overlay first frame t=${tFirstFrameMs}ms ${plus(t0Ms, tFirstFrameMs)}"

    fun formatSummary(timings: UnlockTimings): String =
        "${prefix(timings.runId)} summary: method=${timings.method} start=${timings.startKind.label} " +
            "processAge=${timings.processAgeMs}ms trigger->read=${timings.triggerToReadMs}ms " +
            "read=${timings.readDurationMs}ms parse=${timings.parseDurationMs}ms " +
            "parse->addView=${timings.parseToAddViewMs}ms " +
            "addView->firstFrame=${timings.addViewToFirstFrameMs}ms total=${timings.totalMs}ms"

    fun formatSkipped(runId: Int, reason: String): String = "${prefix(runId)} skipped: $reason"
}
