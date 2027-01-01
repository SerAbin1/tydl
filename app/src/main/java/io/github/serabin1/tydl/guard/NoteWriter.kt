package io.github.serabin1.tydl.guard

import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.NoteStore
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.Reflections
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.domain.obsidian.NoteGate
import io.github.serabin1.tydl.log.TydlLog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Every read-modify-write of today's note, serialized through the shared [NoteGate] lock so
 * reflections and a reason saved as a task cannot clobber each other. Writes run on IO in [scope];
 * [GuardService] stays responsible for deciding *when* a write happens and hands over plain
 * snapshots (the session being ended, its end time), so nothing here reads live service state.
 */
class NoteWriter(
    private val vault: NoteStore,
    private val scope: CoroutineScope,
    private val dailyStatsStore: DailyStatsStore,
    private val settingsLoader: () -> TydlSettings,
    private val now: () -> Long,
    private val lock: Mutex = NoteGate.mutex,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val log: (LogTag, String) -> Unit = { tag, message -> TydlLog.i(tag, message) },
) {
    /** Adds a task to today's backlog note, serialized with the other note writes. */
    suspend fun addTask(text: String): Boolean = lock.withLock { vault.addTask(text) }

    /** Sets or removes a task reminder in today's note, serialized with the other note writes. */
    suspend fun setTaskReminder(
        taskText: String,
        reminder: java.time.LocalDateTime?,
    ): Boolean = lock.withLock { vault.setTaskReminder(taskText, reminder) }

    /** Checks the picked task off in today's note when the user confirms the session is done. */
    fun completeTask(taskText: String?) {
        val task = taskText ?: return
        scope.launch(ioDispatcher) {
            val done = lock.withLock { vault.completeTask(task) }
            if (done && settingsLoader().dailyStatsEnabled) {
                dailyStatsStore.recordTaskDone(now = now())
                dailyStatsStore.flush()
            }
            log(LogTag.TASKS, "task check-off done=$done")
        }
    }

    /** Appends the how-it-went reflection to today's note, if the vault is configured. */
    fun appendReflection(reflection: String) {
        scope.launch(ioDispatcher) {
            val done = lock.withLock { vault.appendReflection(reflection) }
            log(LogTag.REFLECTION, "reflection saved=$done")
        }
    }

    /** Appends the manual pause's top-level line to today's note, exactly as before. */
    fun appendPauseTopLevel(
        minutes: Int,
        reason: String,
    ) {
        val line = Reflections.pause(minutes, reason, settingsLoader().pauseMaxMinutes)
        appendReflection(line)
    }

    /** Nests the pause's actual duration under the session that was active when it happened. */
    fun appendPauseNested(
        session: Session,
        pausedMinutes: Int,
        reason: String,
    ) {
        scope.launch(ioDispatcher) {
            val maxMinutes = settingsLoader().pauseMaxMinutes
            val header = Reflections.session(session.startedAt, session.reason)
            val bullet = Reflections.pauseNested(pausedMinutes, reason, maxMinutes)
            val done = lock.withLock { vault.appendPause(header, bullet) }
            log(LogTag.REFLECTION, "session pause saved=$done")
        }
    }

    /** Appends the session start header `- HH:MM → reason` to today's note. */
    fun appendSessionStarted(
        startedAt: Long,
        reason: String,
    ) {
        scope.launch(ioDispatcher) {
            val header = Reflections.session(startedAt, reason)
            val done = lock.withLock { vault.appendSessionStarted(header) }
            log(LogTag.REFLECTION, "session started=$done")
        }
    }

    /** Appends an extension note `\t- Nm → note` nested under its session header. */
    fun appendExtension(
        startedAt: Long,
        sessionReason: String,
        minutes: Int,
        extensionNote: String,
    ) {
        scope.launch(ioDispatcher) {
            val header = Reflections.session(startedAt, sessionReason)
            val bullet = Reflections.extension(minutes, extensionNote)
            val done = lock.withLock { vault.appendExtension(header, bullet) }
            log(LogTag.REFLECTION, "extension saved=$done")
        }
    }

    /**
     * Appends the end-of-session reflection for the snapshotted [session]. The header is
     * rewritten in place to `- HH:MM to HH:MM → reason` and the done text is nested beneath
     * it, so the start→end total survives the `end`/`endAndLock` the caller issues next.
     * Also records the actual elapsed minutes to daily stats: leisure minutes for a break
     * session, productive minutes otherwise.
     */
    fun appendSessionDone(
        reflection: String,
        session: Session?,
        endedAt: Long,
    ) {
        val ended = session ?: return
        val actualMinutes = ended.elapsedMinutes(endedAt)
        val rateMarker = if (ended.isBreakSession) null else Reflections.leisureRateMarker(ended.leisureRatePercent)
        if (settingsLoader().dailyStatsEnabled) {
            dailyStatsStore.recordSessionEnd(
                actualMinutes,
                ended.startedAt,
                leisure = ended.isBreakSession,
                now = endedAt,
                leisureRatePercent = ended.leisureRatePercent,
            )
            dailyStatsStore.flush()
        }
        scope.launch(ioDispatcher) {
            val startedHeader = Reflections.session(ended.startedAt, ended.reason)
            val endedHeader = Reflections.sessionTime(ended.startedAt, endedAt, ended.reason)
            val paragraphs =
                reflection
                    .trim()
                    .split(Regex("\\n\\s*\\n"))
                    .map { it.trim().replace(Regex("\\s+"), " ") }
                    .filter { it.isNotBlank() }
            val doneBullet =
                paragraphs
                    .map { "\t- $it" }
                    .joinToString("\n")
                    .ifBlank { "\t- " }
            val done =
                lock.withLock {
                    vault.appendSessionDone(startedHeader, endedHeader, doneBullet, rateMarker)
                }
            log(LogTag.REFLECTION, "session done=$done")
        }
    }

    /**
     * Runs an extension through [applyExtend] (the service's engine `handle`) and, when the
     * engine accepted it, appends the extension's reason to today's REFLECTION slot, naming
     * the starting session so the bullet stands on its own. [sessionBefore] is the live
     * session snapshot from before [applyExtend] ran; [sessionAfter] reads the live one after.
     */
    fun extendSession(
        reason: String,
        minutes: Int,
        sessionBefore: Session?,
        applyExtend: (Int) -> Unit,
        sessionAfter: () -> Session?,
    ) {
        val settings = settingsLoader()
        val safeMinutes = minutes.coerceIn(Session.MIN_MINUTES, settings.maxSessionMinutes)
        applyExtend(safeMinutes)
        val after = sessionAfter()
        if (after != null && sessionBefore != null &&
            after.extensionsUsed == sessionBefore.extensionsUsed + 1
        ) {
            appendExtension(sessionBefore.startedAt, sessionBefore.reason, safeMinutes, reason)
            if (settingsLoader().dailyStatsEnabled) {
                // Attribute the extension to the day the session started, like recordSessionEnd.
                dailyStatsStore.recordExtension(safeMinutes, now = sessionBefore.startedAt)
                dailyStatsStore.flush()
            }
        }
    }
}
