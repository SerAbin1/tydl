package io.github.serabin1.tydl.guard

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.GuardStore
import io.github.serabin1.tydl.data.ObsidianNoteStore
import io.github.serabin1.tydl.data.ObsidianVault
import io.github.serabin1.tydl.data.QuoteStore
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.data.TydlSettingsStore
import io.github.serabin1.tydl.domain.DurationFormat
import io.github.serabin1.tydl.domain.GuardEffect
import io.github.serabin1.tydl.domain.GuardEngine
import io.github.serabin1.tydl.domain.GuardEvent
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.GuardStep
import io.github.serabin1.tydl.domain.LeisureTime
import io.github.serabin1.tydl.domain.PickedTask
import io.github.serabin1.tydl.domain.PromptActions
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.domain.SessionSoundMoment
import io.github.serabin1.tydl.domain.SleepTracker
import io.github.serabin1.tydl.domain.TydlDay
import io.github.serabin1.tydl.domain.describe
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.domain.obsidian.DailyNoteRollover
import io.github.serabin1.tydl.domain.obsidian.NoteMutations
import io.github.serabin1.tydl.domain.obsidian.RolloverResult
import io.github.serabin1.tydl.domain.obsidian.RolloverSnapshot
import io.github.serabin1.tydl.domain.obsidian.Task
import io.github.serabin1.tydl.domain.obsidian.TaskDisplay
import io.github.serabin1.tydl.domain.obsidian.TodayTasks
import io.github.serabin1.tydl.domain.obsidian.TodayTasksSnapshot
import io.github.serabin1.tydl.log.TydlLog
import io.github.serabin1.tydl.ui.DoneScreen
import io.github.serabin1.tydl.ui.ExpiryScreen
import io.github.serabin1.tydl.ui.LockInScreen
import io.github.serabin1.tydl.ui.MainActivity
import io.github.serabin1.tydl.ui.TasksScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime

private const val UNLOCK_DEBOUNCE_MS = 1_500L
private const val KEYGUARD_RETRY_MS = 600L
private const val MAX_UNLOCK_ATTEMPTS = 3
private const val KEYGUARD_POLL_INTERVAL_MS = 500L
private const val KEYGUARD_POLL_TIMEOUT_MS = 30_000L
private const val SESSION_END_ALARM_REQUEST_CODE = 42
private const val PAUSE_END_ALARM_REQUEST_CODE = 43

/**
 * Owns the only state that matters and turns [GuardEvent]s into screens.
 *
 * It runs as a foreground service so it survives app switches and process eviction, keeps a
 * persistent status notification, and reacts to unlocks. All policy lives in [GuardEngine];
 * this class is the imperative shell: broadcasts in, overlays out.
 */
class GuardService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var store: GuardStore
    private lateinit var dailyStatsStore: DailyStatsStore
    private lateinit var reminders: Reminders
    private lateinit var noteWriter: NoteWriter
    private lateinit var sessionNotes: SessionNotes
    private lateinit var keyguard: KeyguardManager
    private lateinit var power: PowerManager
    private var state = GuardState()

    /** Debounces SCREEN_ON + USER_PRESENT arriving for the same unlock. */
    private var lastUnlockAt = 0L
    private var keyguardPollJob: Job? = null

    /** One window for all screens; transitions are recompositions inside it. */
    private val overlays by lazy {
        OverlayHost(this, getSystemService(WindowManager::class.java)) { screen ->
            OverlayContent(screen)
        }
    }

    /** Daily-note rollover; runs once per day on first unlock after rollover hour. */
    private lateinit var rollover: DailyNoteRollover

    private lateinit var vault: ObsidianVault

    /** Task read behind the unlock prompt; also waits for the rollover started at unlock. */
    private lateinit var todayTasks: TodayTasks

    /** Exact alarms for inline `(@DD-MM-YYYY HH:mm)` task reminders. */
    private lateinit var reminderAlarms: TaskReminderAlarms

    // Sleep tracking state: candidate screen-off time and the last wake day sleep was recorded
    // for, persisted so a service recreation or process death does not lose the night's sleep.
    private var sleepState = SleepTracker.State()

    /** Interrupts the deadline loop when something other than the clock changes what to wait for. */
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)

    private val unlockReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                when (intent.action) {
                    Intent.ACTION_USER_PRESENT -> {
                        TydlLog.i(LogTag.UNLOCK, "USER_PRESENT (keyguardLocked=${keyguard.isKeyguardLocked})")
                        onScreenEvent(SleepTracker.ScreenState.UNLOCKED_ON)
                        cancelKeyguardPoll("user present")
                        onUnlock()
                    }

                    Intent.ACTION_SCREEN_ON -> {
                        val locked = keyguard.isKeyguardLocked
                        TydlLog.i(LogTag.UNLOCK, "SCREEN_ON (keyguardLocked=$locked)")
                        onScreenEvent(if (locked) SleepTracker.ScreenState.LOCKED_ON else SleepTracker.ScreenState.UNLOCKED_ON)
                        if (!locked) {
                            cancelKeyguardPoll("screen on unlocked")
                            onUnlock()
                        } else {
                            startKeyguardPoll()
                        }
                        wakeSignal.trySend(Unit)
                    }

                    Intent.ACTION_SCREEN_OFF -> {
                        TydlLog.i(LogTag.UNLOCK, "SCREEN_OFF (keyguardLocked=${keyguard.isKeyguardLocked})")
                        onScreenEvent(SleepTracker.ScreenState.OFF)
                        cancelKeyguardPoll("screen off")
                        handle(GuardEvent.ScreenOff(now()))
                        wakeSignal.trySend(Unit)
                    }

                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    -> {
                        TydlLog.i(LogTag.SERVICE, "${intent.action}: clock changed")
                        wakeSignal.trySend(Unit)
                    }
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        GuardActions.running = true
        store = GuardStore(this)
        dailyStatsStore = DailyStatsStore(this) { settingsStore.load().rolloverHour }
        keyguard = getSystemService(KeyguardManager::class.java)
        power = getSystemService(PowerManager::class.java)
        vault = ObsidianVault(this)
        rollover = DailyNoteRollover(vault)
        todayTasks = TodayTasks(vault)
        reminderAlarms = TaskReminderAlarms(this)
        reminders = Reminders(this, dailyStatsStore, { settingsStore.load() }, { now() })
        noteWriter = NoteWriter(ObsidianNoteStore(vault), scope, dailyStatsStore, { settingsStore.load() }, { now() })
        sessionNotes = SessionNotes(noteWriter)
        state = store.load()
        sleepState = store.loadSleepState()
        TydlLog.i(LogTag.SERVICE, "service created; state=${stateLabel()}")
        GuardNotifications.ensureChannels(this)
        ContextCompat.registerReceiver(
            this,
            unlockReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        startForeground(
            GuardNotifications.ID_GUARD,
            GuardNotifications.guard(this, state),
        )
        TydlLog.i(LogTag.SERVICE, "foreground started")
        startDeadlineLoop()
    }

    /**
     * One coroutine for the service's whole life. It sleeps until the next deadline the domain
     * named, or until a state change makes that deadline wrong — whichever comes first. There is
     * no heartbeat: with nothing pending it blocks on [wakeSignal] instead of waking on a timer.
     */
    private fun startDeadlineLoop() {
        scope.launch {
            while (isActive) {
                val at = nextWake()
                if (at == null) {
                    TydlLog.i(LogTag.SERVICE, "no deadline pending; waiting for a state change")
                    wakeSignal.receive()
                    continue
                }
                val wait = (at - now()).coerceAtLeast(0L)
                TydlLog.i(LogTag.SERVICE, "next deadline in $wait ms")
                val signalled = withTimeoutOrNull(wait) { wakeSignal.receive() }
                if (signalled == null) {
                    TydlLog.i(LogTag.SERVICE, "deadline reached")
                    handle(GuardEvent.DeadlineReached(now()))
                }
            }
        }
    }

    /**
     * A deadline is only worth waking for when the expiry can actually be drawn: the overlay
     * cannot appear over the keyguard, and the unlock broadcast covers the overdue case anyway.
     */
    private fun nextWake(): Long? {
        val canShow = power.isInteractive && !keyguard.isKeyguardLocked
        return if (canShow) GuardEngine.nextWakeAt(state, now()) else null
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // A plain start (app open, boot, sticky restart) is also a rollover trigger.
        val command = intent ?: return START_STICKY
        when (command.action) {
            GuardActions.ACTION_START -> {
                startSession(command)
            }

            GuardActions.ACTION_END -> {
                handle(GuardEvent.End)
            }

            GuardActions.ACTION_EXTEND -> {
                extendSession(
                    reason = command.getStringExtra(GuardActions.EXTRA_REASON).orEmpty(),
                    minutes = command.getIntExtra(GuardActions.EXTRA_MINUTES, 5),
                )
            }

            GuardActions.ACTION_PAUSE -> {
                pauseSession(command)
            }

            GuardActions.ACTION_RESUME -> {
                handle(GuardEvent.Resume(now()))
            }

            GuardActions.ACTION_UNLOCK -> {
                TydlLog.i(LogTag.UNLOCK, "manual unlock requested")
                onUnlock()
            }

            GuardActions.ACTION_COMPLETE_TASK -> {
                completeTask()
            }

            GuardActions.ACTION_APPEND_REFLECTION -> {
                appendReflection(command.getStringExtra(GuardActions.EXTRA_REFLECTION).orEmpty())
            }

            GuardActions.ACTION_APPEND_SESSION_DONE -> {
                appendSessionDone(command.getStringExtra(GuardActions.EXTRA_REFLECTION).orEmpty())
            }

            GuardActions.ACTION_SYNC_SOUND_ALARMS -> {
                syncSoundAlarms()
            }
        }
        return START_STICKY
    }

    private fun startSession(command: Intent) {
        val minutes = command.getIntExtra(GuardActions.EXTRA_MINUTES, 5)
        val enteredReason = command.getStringExtra(GuardActions.EXTRA_REASON).orEmpty()
        val taskText = command.getStringExtra(GuardActions.EXTRA_TASK)
        val taskDisplay = command.getStringExtra(GuardActions.EXTRA_TASK_DISPLAY)
        val lockIn = command.getBooleanExtra(GuardActions.EXTRA_LOCK_IN, false)
        val leisureExempt = command.getBooleanExtra(GuardActions.EXTRA_LEISURE_EXEMPT, false)
        // Leisure means no resolved task text; productive (task) sessions are never gated.
        val settings = settingsStore.load()
        val requestedMinutes =
            minutes.coerceIn(Session.MIN_MINUTES, settings.maxSessionMinutes)
        val at = now()
        val todayKey = TydlDay.key(at, settings.rolloverHour)
        val carried = dailyStatsStore.leisureCarryInto(todayKey)
        val today = dailyStatsStore.loadToday()
        val check =
            checkLeisureStart(
                taskText = taskText,
                requestedMinutes = requestedMinutes,
                settings = settings,
                carriedOverMinutes = carried,
                earnedMinutes = today.leisureEarnedMinutes,
                leisureSessionMinutes = today.leisureSessionMinutes,
                leisureExempt = leisureExempt,
            )
        val remainingMinutes = check.remainingMinutes
        if (!check.allowed) {
            TydlLog.i(
                LogTag.SESSION,
                "leisure start refused remaining=$remainingMinutes requested=$requestedMinutes",
            )
            if (Settings.canDrawOverlays(this)) {
                showReasonTime()
            } else {
                TydlLog.i(LogTag.REASON_TIME, "no overlay permission, skipping refused leisure prompt")
            }
        } else {
            val sessionReason =
                NoteMutations
                    .sessionReason(taskText, enteredReason)
                    .ifBlank { "Break: Unspecified" }
            handle(
                GuardEvent.Start(
                    reason = sessionReason,
                    minutes = minutes,
                    now = now(),
                    task = taskText?.let { PickedTask(raw = it, display = taskDisplay ?: it) },
                    lockIn = lockIn,
                    leisureRatePercent = settings.leisureTimeRatioPercent,
                ),
            )
            // The session header is written up front: matching it later to the nth checked
            // task breaks when sessions overlap or tasks are checked off in another order.
            state.session?.let { sessionNotes.sessionStarted(it) }
        }
    }

    private fun pauseSession(command: Intent) {
        val recordReflection = command.getBooleanExtra(GuardActions.EXTRA_RECORD_REFLECTION, true)
        val reason = command.getStringExtra(GuardActions.EXTRA_REASON).orEmpty()
        val minutes = command.getIntExtra(GuardActions.EXTRA_MINUTES, 0)
        val until = command.getLongExtra(GuardActions.EXTRA_UNTIL, 0L)
        val pausedAt = if (minutes > 0 && until > 0L) until - minutes * Session.MINUTE_MS else now()
        handle(
            GuardEvent.Paused(
                now = pausedAt,
                until = until,
                recordReflection = recordReflection,
                reason = reason,
                minutes = minutes,
            ),
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        GuardActions.running = false
        TydlLog.i(LogTag.SERVICE, "service destroyed")
        cancelKeyguardPoll("destroy")
        scope.cancel()
        overlays.dismiss()
        try {
            unregisterReceiver(unlockReceiver)
        } catch (e: IllegalArgumentException) {
            TydlLog.w(LogTag.ERROR, "receiver already gone", e)
        }
        super.onDestroy()
    }

    private fun onUnlock() {
        // The keyguard coming down changes whether a deadline can be shown, even when the
        // unlock itself changes no state (a live session, for instance).
        wakeSignal.trySend(Unit)
        val at = now()
        if (at - lastUnlockAt < UNLOCK_DEBOUNCE_MS) {
            TydlLog.i(LogTag.UNLOCK, "unlock debounced (${at - lastUnlockAt} ms)")
            return
        }
        lastUnlockAt = at
        store.saveLastUnlock(at)
        if (settingsStore.load().dailyStatsEnabled) {
            dailyStatsStore.recordUnlock(at)
            dailyStatsStore.flush()
        }
        checkDailyRollover(at)
        handle(GuardEvent.Unlocked(at))
    }

    /** Runs daily rollover on first unlock after rollover hour. */
    private fun checkDailyRollover(at: Long) {
        val settings = settingsStore.load()
        val todayKey = TydlDay.key(at, settings.rolloverHour).value
        val prefs = getSharedPreferences("tydl_rollover", MODE_PRIVATE)
        if (prefs.getString("last_rollover_day", "") != todayKey) {
            todayTasks.startRollover(scope) { ensureRollover("daily rollover") }
            prefs.edit { putString("last_rollover_day", todayKey) }
            reminders.maybeFireDaySummary()
        }
    }

    private val settingsStore by lazy { TydlSettingsStore(this) }
    private val quoteStore by lazy { QuoteStore(this) }

    /** Handles screen/keyguard event for sleep tracking - computes once per wake day. */
    private fun onScreenEvent(state: SleepTracker.ScreenState) {
        val settings = settingsStore.load()
        if (!settings.dailyStatsEnabled || !settings.sleepTrackingEnabled) return
        val at = now()
        val step =
            SleepTracker.reduce(
                sleepState,
                SleepTracker.ScreenEvent(at, state),
                TydlDay.key(at, settings.rolloverHour).value,
                settings.minSleepGapHours,
            )
        sleepState = step.state
        store.saveSleepState(sleepState)
        step.sleep?.let { sleep ->
            dailyStatsStore.recordSleep(sleep.sleepStart, sleep.wakeTime)
            dailyStatsStore.flush()
            TydlLog.i(
                LogTag.SLEEP,
                "sleep detected: ${DurationFormat.minutes((sleep.wakeTime - sleep.sleepStart) / 60_000L)}",
            )
        }
    }

    /** Polls the keyguard after a locked SCREEN_ON until it unlocks or times out. */
    private fun startKeyguardPoll() {
        cancelKeyguardPoll("restart")
        keyguardPollJob =
            scope.launch {
                TydlLog.i(LogTag.UNLOCK, "keyguard poll started")
                val deadline = now() + KEYGUARD_POLL_TIMEOUT_MS
                while (isActive && now() < deadline) {
                    delay(KEYGUARD_POLL_INTERVAL_MS)
                    if (!keyguard.isKeyguardLocked) {
                        TydlLog.i(LogTag.UNLOCK, "keyguard poll success")
                        // The keyguard came down while the screen was already lit; no SCREEN_ON or
                        // USER_PRESENT may follow, so this is the wake event for sleep tracking.
                        onScreenEvent(SleepTracker.ScreenState.UNLOCKED_ON)
                        onUnlock()
                        return@launch
                    }
                    if (!power.isInteractive) {
                        TydlLog.i(LogTag.UNLOCK, "keyguard poll stopped: screen off")
                        return@launch
                    }
                }
                TydlLog.i(LogTag.UNLOCK, "keyguard poll timeout")
            }
    }

    private fun cancelKeyguardPoll(reason: String) {
        keyguardPollJob?.let {
            if (it.isActive) {
                it.cancel()
                TydlLog.i(LogTag.UNLOCK, "keyguard poll cancelled: $reason")
            }
        }
        keyguardPollJob = null
    }

    private fun handle(event: GuardEvent) {
        val settings = settingsStore.load()
        // A start or extend opens a fresh expiry episode: allow the end sound to clang again.
        if (SessionSoundPlayer.startsNewExpiryEpisode(event)) settingsStore.resetSessionEndSounded()
        if (SessionSoundPlayer.startsNewPauseEpisode(event)) settingsStore.resetPauseEndSounded()
        val step = GuardEngine.reduce(state, event, settings.extensionReasonMinWords, settings.maxExtensions)
        val changed = step.state != state
        if (changed) {
            state = step.state
            store.save(state)
        }
        updateSoundAlarms(event, step, settings)
        sessionNotes.onGuardEvent(event, step)
        maybeShowStartQuote(event, settings)
        // Cheap and silent, and it keeps a paused guard from claiming to be paused after it ends.
        notifyGuard()
        TydlLog.i(
            LogTag.SESSION,
            "event=${event.describe()} effect=${step.effect.describe()} state=${stateLabel()}",
        )
        applyEffect(step.effect, settings)
        maybePlayPauseEndedSound(step, settings)
        dismissStaleOverlays(event)
        if (changed) wakeSignal.trySend(Unit)
    }

    /** Keeps the exact session-end and pause-end alarms in step with the live state. */
    private fun updateSoundAlarms(
        event: GuardEvent,
        step: GuardStep,
        settings: TydlSettings,
    ) {
        if (event is GuardEvent.Start) {
            cancelPauseEndAlarm()
            cancelSessionEndAlarm()
            state.session?.let { armSessionEndAlarm(it, settings) }
        }
        if (event is GuardEvent.Extend) {
            cancelSessionEndAlarm()
            state.session?.let { armSessionEndAlarm(it, settings) }
        }
        if (event is GuardEvent.Paused) {
            cancelSessionEndAlarm()
            armPauseEndAlarm(event, settings)
        }
        if (step.pauseEnded != null) {
            cancelPauseEndAlarm()
            cancelSessionEndAlarm()
            state.session?.let { armSessionEndAlarm(it, settings) }
        }
        if (event is GuardEvent.End || event is GuardEvent.EndEarly) {
            cancelSessionEndAlarm()
            cancelPauseEndAlarm()
        }
    }

    private fun armSessionEndAlarm(
        session: Session,
        settings: TydlSettings,
    ) {
        val moment = SessionSoundMoment.forSession(session)
        if (settings.soundFor(moment).enabled && !session.isPaused && !session.isOverrun(now())) {
            scheduleSessionEndAlarm(session)
        } else {
            cancelSessionEndAlarm()
        }
    }

    private fun armPauseEndAlarm(
        event: GuardEvent.Paused,
        settings: TydlSettings,
    ) {
        val moment = SessionSoundMoment.forPauseEnd(withSession = state.session != null)
        if (event.recordReflection && state.isPaused(now()) && settings.soundFor(moment).enabled) {
            schedulePauseEndAlarm(state.pausedUntil)
        } else {
            cancelPauseEndAlarm()
        }
    }

    /** Recomputes both exact sound alarms from the current state and settings. */
    private fun syncSoundAlarms() {
        val settings = settingsStore.load()
        val at = now()
        val session = state.session
        val paused = state.isPaused(at)
        syncSessionEndAlarm(session, paused, at, settings)
        syncPauseEndAlarm(withSession = session != null, paused = paused, settings = settings)
        TydlLog.i(LogTag.SESSION, "sound alarms synced (session=${session != null}, paused=$paused)")
    }

    private fun syncSessionEndAlarm(
        session: Session?,
        paused: Boolean,
        at: Long,
        settings: TydlSettings,
    ) {
        if (session == null) return cancelSessionEndAlarm()
        if (paused || session.isOverrun(at)) return cancelSessionEndAlarm()
        if (!settings.soundFor(SessionSoundMoment.forSession(session)).enabled) return cancelSessionEndAlarm()
        scheduleSessionEndAlarm(session)
    }

    private fun syncPauseEndAlarm(
        withSession: Boolean,
        paused: Boolean,
        settings: TydlSettings,
    ) {
        val moment = SessionSoundMoment.forPauseEnd(withSession)
        if (!paused || !state.pauseRecordsReflection || !settings.soundFor(moment).enabled) {
            return cancelPauseEndAlarm()
        }
        schedulePauseEndAlarm(state.pausedUntil)
    }

    private fun maybeShowStartQuote(
        event: GuardEvent,
        settings: TydlSettings,
    ) {
        val nonTaskSession = state.session?.isBreakSession == true
        if (event is GuardEvent.Start && nonTaskSession && settings.quotesEnabled) {
            if (kotlin.random.Random.nextFloat() < 0.5f) {
                quoteStore.load().randomOrNull()?.let { q ->
                    GuardNotifications.reminder(this, title = "Quote", text = q)
                }
            }
        }
    }

    private fun applyEffect(
        effect: GuardEffect,
        settings: TydlSettings,
    ) {
        when (effect) {
            GuardEffect.ShowReasonTime -> {
                showReasonTime()
            }

            GuardEffect.ShowExpiry -> {
                dismissLockIn()
                maybePlaySessionEndSound(settings)
                showExpiry()
            }

            GuardEffect.ShowDone -> {
                dismissLockIn()
                showDone()
            }

            GuardEffect.ShowLockInTimer -> {
                showLockInTimer()
            }

            GuardEffect.None -> {
                Unit
            }
        }
    }

    private fun dismissStaleOverlays(event: GuardEvent) {
        val now = now()
        // The expiry cannot show over the keyguard: clear it on screen-off so the next unlock
        // rebuilds a fresh one from the retained overrun session.
        if (event is GuardEvent.ScreenOff || state.session?.isOverrun(now) != true) dismissExpiry()
        if (state.completedSession == null) dismissDone()
    }

    private fun showReasonTime() {
        whenUnlocked("prompt") {
            scope.launch(Dispatchers.IO) {
                val snapshot = readTodayPendingTasks()
                withContext(Dispatchers.Main) {
                    if (!Settings.canDrawOverlays(this@GuardService)) {
                        TydlLog.i(LogTag.REASON_TIME, "no overlay permission, skipping reason prompt")
                    } else {
                        showTasks(snapshot)
                    }
                }
            }
        }
    }

    /** Reads today's note and returns its snapshot, with the tasks parsed (including reminders). */
    private suspend fun readTodayPendingTasks(): TodayTasksSnapshot {
        val snapshot = todayTasks.pendingTasks()
        if (snapshot.content == null) {
            TydlLog.i(LogTag.TASKS, "no today note")
        } else {
            TydlLog.i(LogTag.TASKS, "${snapshot.tasks.size} tasks from ${snapshot.fileName}")
        }
        return snapshot
    }

    /**
     * User confirmed the reason/time form (from the Reason+Time popup in TasksScreen):
     * starts the session for [task] with the given [reason], [minutes], and [lockIn].
     */
    private fun pickTask(
        task: Task,
        reason: String,
        minutes: Int,
        lockIn: Boolean,
    ) {
        overlays.dismissIf { it is OverlayScreen.Tasks }
        GuardActions.startSession(
            this@GuardService,
            reason,
            minutes,
            taskText = task.text,
            taskDisplay = TaskDisplay.display(task),
            lockIn = lockIn,
            leisureExempt = false,
        )
    }

    private fun justAMinute() {
        dismissTasks()
        val settings = settingsStore.load()
        GuardActions.quickPause(this@GuardService, settings.quickPauseMinutes)
        TydlLog.i(LogTag.SESSION, "just ${settings.quickPauseMinutes} min requested")
    }

    /**
     * Writes the new task into today's backlog (serialized with the other note writes), then
     * reloads the prompt's task list while the tasks screen is still showing.
     */
    private fun addTaskFromPrompt(text: String) {
        scope.launch(Dispatchers.IO) {
            val added = noteWriter.addTask(text)
            TydlLog.i(LogTag.TASKS, "task added=$added")
            val snapshot = readTodayPendingTasks()
            withContext(Dispatchers.Main) {
                if (overlays.isShowing { it is OverlayScreen.Tasks }) {
                    showTasks(snapshot)
                }
            }
        }
    }

    /** Writes/removes a reminder, then redraws the prompt so bells and alarms resync. */
    private fun setTaskReminderFromPrompt(
        task: Task,
        at: LocalDateTime?,
    ) {
        scope.launch(Dispatchers.IO) {
            val saved = noteWriter.setTaskReminder(task.text, at)
            TydlLog.i(LogTag.TASKS, "task reminder ${if (at != null) "set" else "removed"} saved=$saved")
            if (saved && at == null) reminderAlarms.cancel(task.text)
            val snapshot = readTodayPendingTasks()
            withContext(Dispatchers.Main) {
                if (overlays.isShowing { it is OverlayScreen.Tasks }) {
                    showTasks(snapshot)
                } else {
                    reminderAlarms.sync(snapshot.tasks)
                }
            }
        }
    }

    private fun showTasks(snapshot: TodayTasksSnapshot) {
        // Every overlay draw resyncs reminders: bells come from the parsed tasks, and future
        // reminders are re-set as exact alarms. No file watcher or periodic checks.
        reminderAlarms.sync(snapshot.tasks)
        val settings = settingsStore.load()
        val actions =
            PromptActions.build(
                tasks = snapshot.tasks,
                leisureEnabled = settings.leisureTimeEnabled,
                seed = kotlin.random.Random.nextLong(),
            )
        val leisureTime = if (settings.leisureTimeEnabled) currentLeisureTime(settings) else 0
        overlays.show(
            OverlayScreen.Tasks(
                actions = actions,
                leisureTime = leisureTime,
                maxMinutes = settings.maxSessionMinutes,
                leisureReasonMinWords = settings.leisureReasonMinWords,
            ),
        )
    }

    /**
     * Lock-in timer overlay: the session runs timer-only. The countdown reads the session's end
     * time; when it elapses the engine's deadline ends the session exactly like any other, into
     * the normal expiry flow. The end-early control closes the session into the done flow.
     */
    private fun showLockInTimer() {
        val session = state.session ?: return
        overlays.show(OverlayScreen.LockIn(session = session))
    }

    /**
     * Renders the current [OverlayScreen] inside the one overlay window.
     */
    @Composable
    private fun OverlayContent(screen: OverlayScreen) {
        val settings = settingsStore.load()
        when (screen) {
            is OverlayScreen.Tasks -> TasksOverlay(screen)
            is OverlayScreen.LockIn -> LockInOverlay(screen)
            is OverlayScreen.Expiry -> ExpiryOverlay(screen, settings)
            is OverlayScreen.Done -> DoneOverlay(screen, settings)
        }
    }

    @Composable
    private fun TasksOverlay(screen: OverlayScreen.Tasks) {
        TasksScreen(
            actions = screen.actions,
            leisureTime = screen.leisureTime,
            maxMinutes = screen.maxMinutes,
            leisureReasonMinWords = screen.leisureReasonMinWords,
            onTask = ::pickTask,
            onAddTask = ::addTaskFromPrompt,
            onSetReminder = { task, at -> setTaskReminderFromPrompt(task, at) },
            onRemoveReminder = { task -> setTaskReminderFromPrompt(task, null) },
            onLeisure = { minutes, reason ->
                overlays.dismissIf { it is OverlayScreen.Tasks }
                GuardActions.startSession(
                    this@GuardService,
                    reason,
                    minutes,
                    taskText = null,
                    leisureExempt = false,
                )
            },
            onJustAMinute = ::justAMinute,
            onTurnOffPhone = { GuardActions.turnOffPhone(this@GuardService) },
        )
    }

    @Composable
    private fun LockInOverlay(screen: OverlayScreen.LockIn) {
        LockInScreen(
            session = screen.session,
            onEndEarly = { handle(GuardEvent.EndEarly) },
        )
    }

    @Composable
    private fun ExpiryOverlay(
        screen: OverlayScreen.Expiry,
        settings: TydlSettings,
    ) {
        ExpiryScreen(
            session = screen.session,
            now = screen.now,
            task = screen.task,
            leisureExtensionAvailableMinutes = screen.leisureExtensionAvailableMinutes,
            notice = screen.notice,
            onTaskFinished = { completeTask() },
            onDone = { reflection ->
                appendSessionDone(reflection)
                GuardActions.endAndLock(this@GuardService)
                overlays.dismissIf { it is OverlayScreen.Expiry }
            },
            onStartAnother = { reflection ->
                appendSessionDone(reflection)
                GuardActions.end(this@GuardService)
                GuardActions.simulateUnlock(this@GuardService)
                overlays.dismissIf { it is OverlayScreen.Expiry }
            },
            // No dismiss here: handle(Extend) dismisses expiry only once the session is
            // no longer overrun, so a refused extension leaves the prompt up instead of
            // looking like a successful one (see extendSession).
            onExtend = { reason, minutes ->
                GuardActions.extend(this@GuardService, reason, minutes, maxMinutes = screen.maxMinutes)
            },
            maxMinutes = screen.maxMinutes,
            maxExtensions = screen.maxExtensions,
            extensionReasonMinWords = settings.extensionReasonMinWords,
            reflectionMinWords = settings.reflectionMinWords,
        )
    }

    @Composable
    private fun DoneOverlay(
        screen: OverlayScreen.Done,
        settings: TydlSettings,
    ) {
        DoneScreen(
            session = screen.session,
            task = screen.task,
            onTaskFinished = { completeTask() },
            onDone = { reflection ->
                appendSessionDone(reflection)
                GuardActions.end(this@GuardService)
                GuardActions.simulateUnlock(this@GuardService)
                overlays.dismissIf { it is OverlayScreen.Done }
            },
            showStartAnother = false,
            reflectionMinWords = settings.reflectionMinWords,
        )
    }

    /** Checks the picked task off in today's note when the user confirms the session is done. */
    fun completeTask() {
        val raw = state.selectedTask?.raw
        if (raw != null) reminderAlarms.cancel(raw)
        noteWriter.completeTask(raw)
    }

    /** Appends the how-it-went reflection to today's note, if the vault is configured. */
    fun appendReflection(reflection: String) = noteWriter.appendReflection(reflection)

    /**
     * Appends the end-of-session reflection. Snapshots the live (or completed) session
     * synchronously so the start→end total and done text survive the `end`/`endAndLock`
     * that follows.
     */
    private fun appendSessionDone(reflection: String) {
        sessionNotes.sessionDone(reflection, state.session ?: state.completedSession, now())
    }

    /**
     * Extends a live session and, when the engine accepted it, appends the extension's reason to
     * today's REFLECTION slot, naming the starting reason so the bullet stands on its own.
     */
    private fun extendSession(
        reason: String,
        minutes: Int,
    ) {
        val live = state.session
        val settings = settingsStore.load()
        // Leisure (Break) extensions are gated against the day's remaining leisure time, reserving
        // the running session's elapsed minutes. Only when daily stats are enabled: stats
        // are the ledger (see ACTION_START). Productive sessions are never gated.
        if (live != null && live.isBreakSession && settings.leisureGatingEnabled) {
            val safeMinutes = minutes.coerceIn(Session.MIN_MINUTES, settings.maxSessionMinutes)
            val elapsedMinutes = live.elapsedMinutes(now())
            val leisureTime = currentLeisureTime(settings)
            val extensionAvailable = (leisureTime - elapsedMinutes).coerceAtLeast(0)
            if (!LeisureTime.canAfford(extensionAvailable, safeMinutes)) {
                TydlLog.i(
                    LogTag.SESSION,
                    "leisure extension refused leisureTime=$leisureTime elapsed=$elapsedMinutes " +
                        "available=$extensionAvailable requested=$safeMinutes",
                )
                // The session is unchanged and still overrun, so the expiry stays up —
                // refreshed with the corrected availability and an inline explanation,
                // rather than dismissing into a false success. The extend popup closes
                // on confirm, so any typed reason/minutes are discarded and the notice is
                // shown on the Choice screen. (In the activity fallback there is no
                // overlay to refresh; state-derived visibility there keeps it up.)
                if (overlays.isShowing { it is OverlayScreen.Expiry }) {
                    overlays.show(
                        expiryScreen(
                            live,
                            notice = "Not enough leisure time: ${DurationFormat.minutes(extensionAvailable.toLong())} left.",
                        ),
                    )
                }
                return
            }
        }
        noteWriter.extendSession(
            reason = reason,
            minutes = minutes,
            sessionBefore = state.session,
            applyExtend = { safeMinutes -> handle(GuardEvent.Extend(now(), safeMinutes, reason)) },
            sessionAfter = { state.session },
        )
    }

    /** Schedules an exact alarm to clang at the session's expiry instant, even if the phone is off. */
    private fun scheduleSessionEndAlarm(session: Session) {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent =
            Intent(this, SessionSoundAlarmReceiver::class.java).apply {
                action = SessionSoundAlarmReceiver.ACTION_SESSION_END_ALARM
                putExtra(SessionSoundAlarmReceiver.EXTRA_SCHEDULED_AT, session.endsAt)
            }
        val pendingIntent =
            PendingIntent.getBroadcast(
                this,
                SESSION_END_ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            TydlLog.w(LogTag.SESSION, "exact-alarm permission revoked; session-end alarm NOT scheduled")
            return
        }
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            session.endsAt,
            pendingIntent,
        )
        TydlLog.i(LogTag.SESSION, "session-end alarm scheduled at ${session.endsAt} (in ${session.endsAt - now()}ms)")
    }

    /** Cancels any pending session-end alarm (session closed or extended). */
    private fun cancelSessionEndAlarm() {
        cancelAlarm(
            SessionSoundAlarmReceiver.ACTION_SESSION_END_ALARM,
            SESSION_END_ALARM_REQUEST_CODE,
            "session-end",
        )
    }

    /** Schedules an exact alarm to clang at the pause deadline, even if the phone is off. */
    private fun schedulePauseEndAlarm(until: Long) {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent =
            Intent(this, SessionSoundAlarmReceiver::class.java).apply {
                action = SessionSoundAlarmReceiver.ACTION_PAUSE_END_ALARM
                putExtra(SessionSoundAlarmReceiver.EXTRA_SCHEDULED_AT, until)
            }
        val pendingIntent =
            PendingIntent.getBroadcast(
                this,
                PAUSE_END_ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            TydlLog.w(LogTag.SESSION, "exact-alarm permission revoked; pause-end alarm NOT scheduled")
            return
        }
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            until,
            pendingIntent,
        )
        TydlLog.i(LogTag.SESSION, "pause-end alarm scheduled at $until (in ${until - now()}ms)")
    }

    /** Cancels any pending pause-end alarm (resumed, expired or closed). */
    private fun cancelPauseEndAlarm() {
        cancelAlarm(
            SessionSoundAlarmReceiver.ACTION_PAUSE_END_ALARM,
            PAUSE_END_ALARM_REQUEST_CODE,
            "pause-end",
        )
    }

    private fun cancelAlarm(
        action: String,
        requestCode: Int,
        label: String,
    ) {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent =
            Intent(this, SessionSoundAlarmReceiver::class.java).apply {
                this.action = action
            }
        val pendingIntent =
            PendingIntent.getBroadcast(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
        pendingIntent?.let {
            alarmManager.cancel(it)
            TydlLog.i(LogTag.SESSION, "$label alarm cancelled")
        }
    }

    /** Plays the session-end tick/cling at most once per expiry episode, if enabled. */
    private fun maybePlaySessionEndSound(settings: TydlSettings) {
        val session = state.session ?: return
        val moment = SessionSoundMoment.forSession(session)
        val sound =
            SessionSoundPlayer.soundToPlay(settings, moment, settingsStore.isSessionEndSounded())
                ?: return
        if (SessionSoundPlayer.play(this@GuardService, sound)) {
            settingsStore.markSessionEndSounded()
        }
    }

    /** Plays the pause-end tick/cling at most once per pause, for manual pauses only. */
    private fun maybePlayPauseEndedSound(
        step: GuardStep,
        settings: TydlSettings,
    ) {
        val pauseEnded = step.pauseEnded ?: return
        val sound =
            SessionSoundPlayer.pauseEndedSound(settings, pauseEnded, settingsStore.isPauseEndSounded())
                ?: return
        if (SessionSoundPlayer.play(this@GuardService, sound)) {
            settingsStore.markPauseEndSounded()
        }
    }

    private fun showExpiry() =
        whenUnlocked("expiry") {
            val session = state.session ?: return@whenUnlocked
            // An unlock and a deadline can both ask for the expiry; don't rebuild it while it shows.
            if (overlays.isShowing { it is OverlayScreen.Expiry }) {
                TydlLog.i(LogTag.SESSION, "expiry overlay already showing")
                return@whenUnlocked
            }
            if (!Settings.canDrawOverlays(this)) {
                TydlLog.i(LogTag.SESSION, "expiry: no overlay permission, using notification")
                notifyAlert(
                    title = "Time's up",
                    text = "\"${session.reason}\" is past its minutes.",
                    extra = GuardActions.EXTRA_SHOW_EXPIRY,
                )
            } else {
                overlays.show(expiryScreen(session))
                TydlLog.i(LogTag.SESSION, "expiry overlay shown")
            }
        }

    /**
     * Snapshots everything the expiry screen shows, including how many leisure minutes a Break
     * session may still extend by (null when ungated: productive session, or leisure/stats off).
     * The snapshot goes stale as elapsed grows; the extend gate re-checks authoritatively.
     */
    private fun expiryScreen(
        session: Session,
        notice: String? = null,
    ): OverlayScreen.Expiry {
        val settings = settingsStore.load()
        val leisureAvailable =
            if (session.isBreakSession && settings.leisureGatingEnabled) {
                val elapsedMinutes = session.elapsedMinutes(now())
                val leisureTime = currentLeisureTime(settings)
                (leisureTime - elapsedMinutes).coerceAtLeast(0)
            } else {
                null
            }
        return OverlayScreen.Expiry(
            session = session,
            now = now(),
            task = state.selectedTask?.raw,
            leisureExtensionAvailableMinutes = leisureAvailable,
            notice = notice,
            maxMinutes = settings.maxSessionMinutes,
            maxExtensions = settings.maxExtensions,
        )
    }

    private fun showDone() =
        whenUnlocked("done") {
            val session = state.completedSession ?: return@whenUnlocked
            // Unlocks while a done screen is showing (the done screen cannot be dismissed) must not
            // rebuild it and wipe what the user typed into the reflection.
            if (overlays.isShowing { it is OverlayScreen.Done }) {
                TydlLog.i(LogTag.SESSION, "done overlay already showing")
                return@whenUnlocked
            }
            if (!Settings.canDrawOverlays(this)) {
                notifyAlert(
                    title = "Session ended",
                    text = "Tap to record how it went.",
                    extra = GuardActions.EXTRA_SHOW_EXPIRY,
                )
            } else {
                overlays.show(OverlayScreen.Done(session = session, task = state.selectedTask?.raw))
                TydlLog.i(LogTag.SESSION, "done overlay shown")
            }
        }

    /**
     * On biometric unlock the keyguard flag can lag behind USER_PRESENT, so retry briefly
     * instead of silently dropping the prompt.
     */
    private fun whenUnlocked(
        label: String,
        attempt: Int = 0,
        block: () -> Unit,
    ) {
        if (!keyguard.isKeyguardLocked) {
            block()
            return
        }
        TydlLog.i(LogTag.UNLOCK, "$label: keyguard still locked (attempt $attempt)")
        if (attempt < MAX_UNLOCK_ATTEMPTS) {
            scope.launch {
                delay(KEYGUARD_RETRY_MS)
                whenUnlocked(label, attempt + 1, block)
            }
        }
    }

    /** Clears only the expiry screen, so a re-show keeps whatever the user typed in. */
    private fun dismissExpiry() = overlays.dismissIf { it is OverlayScreen.Expiry }

    /** Clears only the done screen, so a re-show keeps whatever the user typed in. */
    private fun dismissDone() = overlays.dismissIf { it is OverlayScreen.Done }

    /** Clears only the tasks screen. */
    private fun dismissTasks() = overlays.dismissIf { it is OverlayScreen.Tasks }

    /** Clears only the lock-in screen. */
    private fun dismissLockIn() = overlays.dismissIf { it is OverlayScreen.LockIn }

    private fun notifyGuard() {
        // Always posted, even for lock-in sessions: this notice is silent, low-importance and
        // only-alert-once, so updating its (static) text never interrupts the countdown — but
        // skipping it leaves the shade showing a stale "Tydl is guarding" for the whole session
        // (and after an extension, when the timer overlay is gone). Alerts stay muted for
        // lock-in (see notifyAlert), since those actually interrupt.
        getSystemService(android.app.NotificationManager::class.java)
            .notify(GuardNotifications.ID_GUARD, GuardNotifications.guard(this, state))
    }

    private fun notifyAlert(
        title: String,
        text: String,
        extra: String,
    ) {
        // Lock-in sessions mute notifications: the timer overlay is the interface, so no alert
        // (expiry prompt, nag) interrupts the countdown.
        if (state.session?.lockIn == true) return
        getSystemService(android.app.NotificationManager::class.java)
            .notify(
                GuardNotifications.ID_ALERT,
                GuardNotifications.alert(this, title, text, MainActivity::class.java, extra),
            )
    }

    private fun now(): Long = System.currentTimeMillis()

    /** Today's signed leisure-time balance, folding earlier Tydl days in. */
    private fun currentLeisureTime(settings: TydlSettings): Int {
        val today = dailyStatsStore.loadToday()
        val carried = dailyStatsStore.leisureCarryInto(today.date)
        return LeisureTime.leisureTime(
            carriedOverMinutes = carried,
            earnedMinutes = today.leisureEarnedMinutes,
            leisureSessionMinutes = today.leisureSessionMinutes,
            carryOverEnabled = settings.leisureCarryOverEnabled,
        )
    }

    /** Never includes the reason or task text: the log is for decisions, not user prose. */
    private fun stateLabel(): String =
        when {
            state.isPaused(now()) -> "paused"
            state.session != null -> "active"
            else -> "none"
        }

    private suspend fun ensureRollover(reason: String): RolloverSnapshot {
        val started = System.currentTimeMillis()
        val snapshot =
            try {
                rollover.ensureTodaySnapshot()
            } catch (e: Exception) {
                TydlLog.w(LogTag.ROLLOVER, "rollover ($reason) threw", e)
                RolloverSnapshot(RolloverResult.Failed(e.message ?: "exception"), null, null)
            }
        TydlLog.i(
            LogTag.ROLLOVER,
            "rollover ($reason): ${snapshot.result.describe()} " +
                "(today=${snapshot.fileName ?: "none"}, ${System.currentTimeMillis() - started}ms)",
        )
        reminders.pruneDailyStats()
        return snapshot
    }
}
