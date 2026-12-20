package io.github.serabin1.tydl.guard

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import io.github.serabin1.tydl.data.GuardStore
import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.data.TydlSettingsStore
import io.github.serabin1.tydl.data.QuoteStore
import io.github.serabin1.tydl.data.ObsidianVault
import io.github.serabin1.tydl.domain.LazyTime
import io.github.serabin1.tydl.domain.PickedTask
import io.github.serabin1.tydl.domain.PromptActions
import io.github.serabin1.tydl.domain.GuardEffect
import io.github.serabin1.tydl.domain.GuardEngine
import io.github.serabin1.tydl.domain.GuardEvent
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.domain.SleepTracker
import io.github.serabin1.tydl.domain.TydlDay
import io.github.serabin1.tydl.domain.UnlockStartKind
import io.github.serabin1.tydl.domain.UnlockTimings
import io.github.serabin1.tydl.domain.UnlockTrace
import io.github.serabin1.tydl.domain.describe
import io.github.serabin1.tydl.domain.obsidian.DailyNoteRollover
import io.github.serabin1.tydl.domain.obsidian.NoteMutations
import io.github.serabin1.tydl.domain.obsidian.TaskDisplay
import io.github.serabin1.tydl.domain.obsidian.Task
import io.github.serabin1.tydl.domain.obsidian.TodayTasks
import io.github.serabin1.tydl.domain.obsidian.RolloverResult
import io.github.serabin1.tydl.domain.obsidian.RolloverSnapshot
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog
import io.github.serabin1.tydl.ui.DoneScreen
import io.github.serabin1.tydl.ui.ExpiryScreen
import io.github.serabin1.tydl.ui.LockInScreen
import io.github.serabin1.tydl.ui.MainActivity
import io.github.serabin1.tydl.ui.TasksScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val UNLOCK_DEBOUNCE_MS = 1_500L
private const val KEYGUARD_RETRY_MS = 600L
private const val MAX_UNLOCK_ATTEMPTS = 3
private const val KEYGUARD_POLL_INTERVAL_MS = 500L
private const val KEYGUARD_POLL_TIMEOUT_MS = 30_000L
private const val SESSION_END_ALARM_REQUEST_CODE = 42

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
    private lateinit var keyguard: KeyguardManager
    private lateinit var power: PowerManager
    private var state = GuardState()

    /** Debounces SCREEN_ON + USER_PRESENT arriving for the same unlock. */
    private var lastUnlockAt = 0L
    private var keyguardPollJob: Job? = null

    /** Unlock timing runs: one id per trigger, and whether an overlay frame already drew here. */
    private var nextUnlockRunId = 0
    private var hasShownOverlayInProcess = false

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

    // Sleep tracking state: candidate screen-off time and the last wake day sleep was recorded
    // for, persisted so a service recreation or process death does not lose the night's sleep.
    private var sleepState = SleepTracker.State()

    /** Interrupts the deadline loop when something other than the clock changes what to wait for. */
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> {
                    val run = beginUnlock(
                        trigger = "USER_PRESENT",
                        t0Ms = SystemClock.elapsedRealtime(),
                        processStartMs = Process.getStartElapsedRealtime(),
                    )
                    TydlLog.i(LogTag.UNLOCK, "USER_PRESENT (keyguardLocked=${keyguard.isKeyguardLocked})")
                    onScreenEvent(SleepTracker.ScreenState.UNLOCKED_ON)
                    cancelKeyguardPoll("user present")
                    onUnlock(run)
                }

                Intent.ACTION_SCREEN_ON -> {
                    val t0Ms = SystemClock.elapsedRealtime()
                    val processStartMs = Process.getStartElapsedRealtime()
                    val locked = keyguard.isKeyguardLocked
                    if (!locked) {
                        val run = beginUnlock("SCREEN_ON", t0Ms, processStartMs)
                        TydlLog.i(LogTag.UNLOCK, "SCREEN_ON (keyguardLocked=$locked)")
                        onScreenEvent(SleepTracker.ScreenState.UNLOCKED_ON)
                        cancelKeyguardPoll("screen on unlocked")
                        onUnlock(run)
                    } else {
                        TydlLog.i(LogTag.UNLOCK, "SCREEN_ON (keyguardLocked=$locked)")
                        onScreenEvent(SleepTracker.ScreenState.LOCKED_ON)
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
                Intent.ACTION_TIMEZONE_CHANGED -> {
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
        reminders = Reminders(this, dailyStatsStore, { settingsStore.load() }, { now() })
        noteWriter = NoteWriter(vault, scope, dailyStatsStore, { settingsStore.load() }, { now() })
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
        reminders.checkReminders(state.session?.isBreakSession == true)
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A plain start (app open, boot, sticky restart) is also a rollover trigger.
        val command = intent ?: return START_STICKY
        when (command.action) {
            GuardActions.ACTION_START -> {
                val minutes = command.getIntExtra(GuardActions.EXTRA_MINUTES, 5)
                val enteredReason = command.getStringExtra(GuardActions.EXTRA_REASON).orEmpty()
                val taskText = command.getStringExtra(GuardActions.EXTRA_TASK)
                val taskDisplay = command.getStringExtra(GuardActions.EXTRA_TASK_DISPLAY)
                val lockIn = command.getBooleanExtra(GuardActions.EXTRA_LOCK_IN, false)
                val lazyExempt = command.getBooleanExtra(GuardActions.EXTRA_LAZY_EXEMPT, false)
                // Lazy means no resolved task text; productive (task) sessions are never gated.
                val settings = settingsStore.load()
                val requestedMinutes =
                    minutes.coerceIn(Session.MIN_MINUTES, settings.maxSessionMinutes)
                val at = now()
                val todayKey = TydlDay.key(at, settings.rolloverHour)
                val carried = dailyStatsStore.lazyCarryInto(todayKey, settings.lazyTimeRatioPercent)
                val today = dailyStatsStore.loadToday()
                val check = checkLazyStart(
                    taskText = taskText,
                    requestedMinutes = requestedMinutes,
                    settings = settings,
                    carriedOverMinutes = carried,
                    productiveMinutes = today.focusMinutes,
                    lazySessionMinutes = today.lazySessionMinutes,
                    lazyExempt = lazyExempt,
                )
                val remainingMinutes = check.remainingMinutes
                if (!check.allowed) {
                    TydlLog.i(
                        LogTag.SESSION,
                        "lazy start refused remaining=$remainingMinutes requested=$requestedMinutes",
                    )
                    if (Settings.canDrawOverlays(this)) {
                        showReasonTime()
                    } else {
                        TydlLog.i(LogTag.REASON_TIME, "no overlay permission, skipping refused lazy prompt")
                    }
                } else {
                    val sessionReason = NoteMutations.sessionReason(taskText, enteredReason)
                        .ifBlank { "Break: Unspecified" }
                    handle(
                        GuardEvent.Start(
                            reason = sessionReason,
                            minutes = minutes,
                            now = now(),
                            task = taskText?.let { PickedTask(raw = it, display = taskDisplay ?: it) },
                            lockIn = lockIn,
                        ),
                    )
                    // The session header is written up front: matching it later to the nth checked
                    // task breaks when sessions overlap or tasks are checked off in another order.
                    state.session?.let { appendSessionStarted(it.startedAt, it.reason) }
                }
            }

            GuardActions.ACTION_END -> handle(GuardEvent.End)
            GuardActions.ACTION_EXTEND -> extendSession(
                reason = command.getStringExtra(GuardActions.EXTRA_REASON).orEmpty(),
                minutes = command.getIntExtra(GuardActions.EXTRA_MINUTES, 5),
            )
            GuardActions.ACTION_PAUSE -> handle(
                GuardEvent.Paused(
                    until = command.getLongExtra(GuardActions.EXTRA_UNTIL, 0L),
                    promptOnPauseEnd = command.getBooleanExtra(GuardActions.EXTRA_PROMPT_ON_END, false),
                ),
            )
            GuardActions.ACTION_RESUME -> handle(GuardEvent.Resume)
            GuardActions.ACTION_UNLOCK -> {
                val run = beginUnlock(
                    trigger = "MANUAL",
                    t0Ms = SystemClock.elapsedRealtime(),
                    processStartMs = Process.getStartElapsedRealtime(),
                )
                TydlLog.i(LogTag.UNLOCK, "manual unlock requested")
                onUnlock(run)
            }
            GuardActions.ACTION_COMPLETE_TASK -> completeTask()
            GuardActions.ACTION_APPEND_REFLECTION -> appendReflection(command.getStringExtra(GuardActions.EXTRA_REFLECTION).orEmpty())
            GuardActions.ACTION_APPEND_SESSION_DONE -> appendSessionDone(command.getStringExtra(GuardActions.EXTRA_REFLECTION).orEmpty())
        }
        return START_STICKY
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

    private fun onUnlock(run: UnlockRun) {
        // The keyguard coming down changes whether a deadline can be shown, even when the
        // unlock itself changes no state (a live session, for instance).
        wakeSignal.trySend(Unit)
        val at = now()
        if (at - lastUnlockAt < UNLOCK_DEBOUNCE_MS) {
            val elapsed = at - lastUnlockAt
            TydlLog.i(LogTag.UNLOCK, "unlock debounced ($elapsed ms)")
            TydlLog.i(LogTag.UNLOCK, UnlockTrace.formatSkipped(run.runId, "debounced ($elapsed ms)"))
            return
        }
        lastUnlockAt = at
        store.saveLastUnlock(at)
        if (settingsStore.load().dailyStatsEnabled) {
            dailyStatsStore.recordUnlock(at)
            dailyStatsStore.flush()
        }
        if (!debugHardcodedTasks()) checkDailyRollover(at)
        handle(GuardEvent.Unlocked(at), run)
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
        val step = SleepTracker.reduce(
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
                "sleep detected: ${SleepTracker.formatDuration(sleep.wakeTime - sleep.sleepStart)}",
            )
        }
    }

    /** Polls the keyguard after a locked SCREEN_ON until it unlocks or times out. */
    private fun startKeyguardPoll() {
        cancelKeyguardPoll("restart")
        keyguardPollJob = scope.launch {
            TydlLog.i(LogTag.UNLOCK, "keyguard poll started")
            val deadline = now() + KEYGUARD_POLL_TIMEOUT_MS
            while (isActive && now() < deadline) {
                delay(KEYGUARD_POLL_INTERVAL_MS)
                if (!keyguard.isKeyguardLocked) {
                    TydlLog.i(LogTag.UNLOCK, "keyguard poll success")
                    val run = beginUnlock(
                        trigger = "KEYGUARD_POLL",
                        t0Ms = SystemClock.elapsedRealtime(),
                        processStartMs = Process.getStartElapsedRealtime(),
                    )
                    // The keyguard came down while the screen was already lit; no SCREEN_ON or
                    // USER_PRESENT may follow, so this is the wake event for sleep tracking.
                    onScreenEvent(SleepTracker.ScreenState.UNLOCKED_ON)
                    onUnlock(run)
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

    private fun handle(event: GuardEvent, unlockRun: UnlockRun? = null) {
        reminders.checkReminders(state.session?.isBreakSession == true)
        val settings = settingsStore.load()
        // A start or extend opens a fresh expiry episode: allow the end sound to clang again.
        if (SessionSoundPlayer.startsNewExpiryEpisode(event)) settingsStore.resetSessionEndSounded()
        val step = GuardEngine.reduce(state, event, settings.minReasonWords, settings.maxExtensions)
        val changed = step.state != state
        if (changed) {
            state = step.state
            store.save(state)
        }
        // Schedule / reschedule the exact alarm when a session starts or is extended.
        if (settings.sessionEndSoundEnabled) {
            when (event) {
                is GuardEvent.Start -> state.session?.let { scheduleSessionEndAlarm(it) }
                is GuardEvent.Extend -> {
                    cancelSessionEndAlarm()
                    state.session?.let { scheduleSessionEndAlarm(it) }
                }
                else -> Unit
            }
        }
        // Cancel the alarm when the session is closed (manually or to done).
        if (event is GuardEvent.End || event is GuardEvent.EndEarly) {
            cancelSessionEndAlarm()
        }
        val nonTaskSession = state.session?.isBreakSession == true
        if (event is GuardEvent.Start && nonTaskSession && settings.quotesEnabled) {
            if (kotlin.random.Random.nextFloat() < 0.7f) {
                quoteStore.load().randomOrNull()?.let { q ->
                    GuardNotifications.reminder(this, title = "Quote", text = q)
                }
            }
        }
        // Cheap and silent, and it keeps a paused guard from claiming to be paused after it ends.
        notifyGuard()
        TydlLog.i(
            LogTag.SESSION,
            "event=${event.describe()} effect=${step.effect.describe()} state=${stateLabel()}",
        )
        when (step.effect) {
            GuardEffect.ShowReasonTime -> showReasonTime(unlockRun)
            GuardEffect.ShowExpiry -> {
                dismissLockIn()
                maybePlaySessionEndSound(settings)
                showExpiry()
            }
            GuardEffect.ShowDone -> {
                dismissLockIn()
                showDone()
            }
            GuardEffect.ShowLockInTimer -> showLockInTimer()
            GuardEffect.None -> Unit
        }
        if (unlockRun != null && step.effect != GuardEffect.ShowReasonTime) {
            TydlLog.i(
                LogTag.UNLOCK,
                UnlockTrace.formatSkipped(unlockRun.runId, "effect=${step.effect.describe()}"),
            )
        }
        val now = now()
        // The expiry cannot show over the keyguard: clear it on screen-off so the next unlock
        // rebuilds a fresh one from the retained overrun session.
        if (event is GuardEvent.ScreenOff || state.session?.isOverrun(now) != true) dismissExpiry()
        if (state.completedSession == null) dismissDone()
        if (changed) wakeSignal.trySend(Unit)
    }

    private fun showReasonTime(unlockRun: UnlockRun? = null) {
        whenUnlocked("prompt") {
            if (unlockRun != null && debugHardcodedTasks()) {
                val skipAt = SystemClock.elapsedRealtime()
                val tasks = UnlockTrace.HARDCODED_TASKS
                unlockRun.method = "hardcoded"
                unlockRun.tReadStartMs = skipAt
                unlockRun.tReadEndMs = skipAt
                unlockRun.tParseDoneMs = skipAt
                TydlLog.i(
                    LogTag.UNLOCK,
                    UnlockTrace.formatReadSkippedHardcoded(unlockRun.runId, unlockRun.t0Ms, skipAt, tasks.size),
                )
                if (!Settings.canDrawOverlays(this@GuardService)) {
                    TydlLog.i(LogTag.REASON_TIME, "no overlay permission, skipping reason prompt")
                    TydlLog.i(LogTag.UNLOCK, UnlockTrace.formatSkipped(unlockRun.runId, "no overlay permission"))
                } else {
                    showTasks(tasks, unlockRun)
                }
                return@whenUnlocked
            }
            scope.launch(Dispatchers.IO) {
                val tasks = readTodayPendingTasks(unlockRun)
                withContext(Dispatchers.Main) {
                    if (!Settings.canDrawOverlays(this@GuardService)) {
                        TydlLog.i(LogTag.REASON_TIME, "no overlay permission, skipping reason prompt")
                        unlockRun?.let {
                            TydlLog.i(LogTag.UNLOCK, UnlockTrace.formatSkipped(it.runId, "no overlay permission"))
                        }
                    } else {
                        showTasks(tasks, unlockRun)
                    }
                }
            }
        }
    }

    /** True only in debug builds with the diagnostics toggle on: skip the read to time overlay only. */
    private fun debugHardcodedTasks(): Boolean =
        (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
            settingsStore.load().debugHardcodedTasks

    /** Reads today's note and returns its unchecked tasks, or empty when there is no note. */
    private suspend fun readTodayPendingTasks(run: UnlockRun? = null): List<Task> {
        val snapshot = todayTasks.pendingTasks { fileName, method, atMs ->
            if (run != null) {
                run.method = method
                run.tReadStartMs = atMs
                TydlLog.i(
                    LogTag.UNLOCK,
                    UnlockTrace.formatReadStart(run.runId, run.t0Ms, atMs, method, fileName),
                )
            }
        }
        if (run != null) {
            run.tReadEndMs = snapshot.readEndMs
            run.tParseDoneMs = snapshot.parseDoneMs
            TydlLog.i(
                LogTag.UNLOCK,
                UnlockTrace.formatReadEnd(
                    run.runId,
                    run.t0Ms,
                    snapshot.readStartMs,
                    snapshot.readEndMs,
                    snapshot.readMethod,
                    found = snapshot.content != null,
                    chars = snapshot.content?.length ?: 0,
                ),
            )
            TydlLog.i(
                LogTag.UNLOCK,
                UnlockTrace.formatParseDone(
                    run.runId,
                    run.t0Ms,
                    snapshot.readEndMs,
                    snapshot.parseDoneMs,
                    snapshot.tasks.size,
                ),
            )
        }
        if (snapshot.content == null) {
            TydlLog.i(LogTag.TASKS, "no today note")
            return emptyList()
        }
        TydlLog.i(LogTag.TASKS, "${snapshot.tasks.size} tasks from ${snapshot.fileName}")
        return snapshot.tasks
    }

    /**
     * User confirmed the reason/time form (from the Reason+Time popup in TasksScreen):
     * starts the session for [task] with the given [reason], [minutes], and [lockIn].
     */
    private fun pickTask(task: Task, reason: String, minutes: Int, lockIn: Boolean) {
        overlays.dismissIf { it is OverlayScreen.Tasks }
        GuardActions.startSession(
            this@GuardService,
            reason,
            minutes,
            taskText = task.text,
            taskDisplay = TaskDisplay.display(task),
            lockIn = lockIn,
            lazyExempt = false,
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
            val tasks = readTodayPendingTasks()
            withContext(Dispatchers.Main) {
                if (overlays.isShowing { it is OverlayScreen.Tasks }) {
                    showTasks(tasks)
                }
            }
        }
    }

    private fun showTasks(tasks: List<Task>, run: UnlockRun? = null) {
        val settings = settingsStore.load()
        val actions = PromptActions.build(
            tasks = tasks,
            lazyEnabled = settings.lazyTimeEnabled,
            seed = kotlin.random.Random.nextLong(),
        )
        val lazyTime = if (settings.lazyTimeEnabled) currentLazyTime(settings) else 0
        val screen = OverlayScreen.Tasks(
            actions = actions,
            lazyTime = lazyTime,
            maxMinutes = settings.maxSessionMinutes,
            minReasonWords = settings.minReasonWords,
        )
        if (run == null) {
            overlays.show(screen)
            return
        }
        overlays.show(
            screen,
            onAddView = { reused ->
                val at = SystemClock.elapsedRealtime()
                run.tAddViewMs = at
                TydlLog.i(
                    LogTag.UNLOCK,
                    UnlockTrace.formatAddView(run.runId, run.t0Ms, at, reused),
                )
            },
            onFirstFrame = {
                val at = SystemClock.elapsedRealtime()
                run.tFirstFrameMs = at
                hasShownOverlayInProcess = true
                TydlLog.i(LogTag.UNLOCK, UnlockTrace.formatFirstFrame(run.runId, run.t0Ms, at))
                TydlLog.i(LogTag.UNLOCK, UnlockTrace.formatSummary(run.timings()))
            },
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
            is OverlayScreen.Tasks -> TasksScreen(
                actions = screen.actions,
                lazyTime = screen.lazyTime,
                maxMinutes = screen.maxMinutes,
                minReasonWords = screen.minReasonWords,
                onTask = ::pickTask,
                onAddTask = ::addTaskFromPrompt,
                onLazy = { minutes, reason ->
                    overlays.dismissIf { it is OverlayScreen.Tasks }
                    GuardActions.startSession(
                        this@GuardService,
                        reason,
                        minutes,
                        taskText = null,
                        lazyExempt = false,
                    )
                },
                onJustAMinute = ::justAMinute,
                onTurnOffPhone = { GuardActions.turnOffPhone(this@GuardService) },
            )

            is OverlayScreen.LockIn -> LockInScreen(
                session = screen.session,
                onEndEarly = { handle(GuardEvent.EndEarly) },
            )

            is OverlayScreen.Expiry -> ExpiryScreen(
                session = screen.session,
                now = screen.now,
                task = screen.task,
                lazyExtensionAvailableMinutes = screen.lazyExtensionAvailableMinutes,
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
                minReasonWords = settings.minReasonWords,
                doneTextRequired = settings.doneTextRequired,
            )

            is OverlayScreen.Done -> DoneScreen(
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
                doneTextRequired = settings.doneTextRequired,
            )
        }
    }

    /** Checks the picked task off in today's note when the user confirms the session is done. */
    fun completeTask() = noteWriter.completeTask(state.selectedTask?.raw)

    /** Appends the how-it-went reflection to today's note, if the vault is configured. */
    fun appendReflection(reflection: String) = noteWriter.appendReflection(reflection)

    /** Appends the session start header `- HH:MM → reason` to today's note. */
    private fun appendSessionStarted(startedAt: Long, reason: String) =
        noteWriter.appendSessionStarted(startedAt, reason)

    /**
     * Appends the end-of-session reflection. Snapshots the live (or completed) session
     * synchronously so the start→end total and done text survive the `end`/`endAndLock`
     * that follows.
     */
    private fun appendSessionDone(reflection: String) =
        noteWriter.appendSessionDone(reflection, state.session ?: state.completedSession, now())

    /**
     * Extends a live session and, when the engine accepted it, appends the extension's reason to
     * today's REFLECTION slot, naming the starting reason so the bullet stands on its own.
     */
    private fun extendSession(reason: String, minutes: Int) {
        val live = state.session
        val settings = settingsStore.load()
        // Lazy (Break) extensions are gated against the day's remaining lazy time, reserving
        // the running session's elapsed minutes. Only when daily stats are enabled: stats
        // are the ledger (see ACTION_START). Productive sessions are never gated.
        if (live != null && live.isBreakSession && settings.lazyTimeEnabled && settings.dailyStatsEnabled) {
            val safeMinutes = minutes.coerceIn(Session.MIN_MINUTES, settings.maxSessionMinutes)
            val elapsedMinutes = live.elapsedMinutes(now())
            val lazyTime = currentLazyTime(settings)
            val extensionAvailable = (lazyTime - elapsedMinutes).coerceAtLeast(0)
            if (!LazyTime.canAfford(extensionAvailable, safeMinutes)) {
                TydlLog.i(
                    LogTag.SESSION,
                    "lazy extension refused lazyTime=$lazyTime elapsed=$elapsedMinutes " +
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
                            notice = "Not enough lazy time: $extensionAvailable min left.",
                        )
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
        val intent = Intent(this, SessionEndAlarmReceiver::class.java).apply {
            action = SessionEndAlarmReceiver.ACTION_SESSION_END_ALARM
            putExtra(SessionEndAlarmReceiver.EXTRA_ENDS_AT, session.endsAt)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            SESSION_END_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (!alarmManager.canScheduleExactAlarms()) {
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
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, SessionEndAlarmReceiver::class.java).apply {
            action = "io.github.serabin1.tydl.action.SESSION_END_ALARM"
        }
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            SESSION_END_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        pendingIntent?.let {
            alarmManager.cancel(it)
            TydlLog.i(LogTag.SESSION, "session-end alarm cancelled")
        }
    }

    /** Plays the session-end tick/cling at most once per expiry episode, if enabled. */
    private fun maybePlaySessionEndSound(settings: TydlSettings) {
        if (!SessionSoundPlayer.shouldPlay(settings, settingsStore.isSessionEndSounded())) return
        if (SessionSoundPlayer.play(this@GuardService, settings.sessionEndSound)) {
            settingsStore.markSessionEndSounded()
        }
    }

    private fun showExpiry() = whenUnlocked("expiry") {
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
     * Snapshots everything the expiry screen shows, including how many lazy minutes a Break
     * session may still extend by (null when ungated: productive session, or lazy/stats off).
     * The snapshot goes stale as elapsed grows; the extend gate re-checks authoritatively.
     */
    private fun expiryScreen(session: Session, notice: String? = null): OverlayScreen.Expiry {
        val settings = settingsStore.load()
        val lazyAvailable = if (
            session.isBreakSession && settings.lazyTimeEnabled && settings.dailyStatsEnabled
        ) {
            val elapsedMinutes = session.elapsedMinutes(now())
            val lazyTime = currentLazyTime(settings)
            (lazyTime - elapsedMinutes).coerceAtLeast(0)
        } else {
            null
        }
        return OverlayScreen.Expiry(
            session = session,
            now = now(),
            task = state.selectedTask?.raw,
            lazyExtensionAvailableMinutes = lazyAvailable,
            notice = notice,
            maxMinutes = settings.maxSessionMinutes,
            maxExtensions = settings.maxExtensions,
        )
    }

    private fun showDone() = whenUnlocked("done") {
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
    private fun whenUnlocked(label: String, attempt: Int = 0, block: () -> Unit) {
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

    private fun notifyAlert(title: String, text: String, extra: String) {
        // Lock-in sessions mute notifications: the timer overlay is the interface, so no alert
        // (expiry prompt, nag) interrupts the countdown.
        if (state.session?.lockIn == true) return
        getSystemService(android.app.NotificationManager::class.java)
            .notify(
                GuardNotifications.ID_ALERT,
                GuardNotifications.alert(this, title, text, MainActivity::class.java, extra),
            )
    }

    /** One unlock's trace state: checkpoints captured along the unlock-to-first-frame path. */
    private class UnlockRun(
        val runId: Int,
        val trigger: String,
        val t0Ms: Long,
        val processStartMs: Long,
        val startKind: UnlockStartKind,
    ) {
        var method: String = "SAF"
        var tReadStartMs: Long = t0Ms
        var tReadEndMs: Long = t0Ms
        var tParseDoneMs: Long = t0Ms
        var tAddViewMs: Long = 0L
        var tFirstFrameMs: Long = 0L

        fun timings(): UnlockTimings = UnlockTimings(
            runId = runId,
            trigger = trigger,
            method = method,
            startKind = startKind,
            t0Ms = t0Ms,
            processStartMs = processStartMs,
            tReadStartMs = tReadStartMs,
            tReadEndMs = tReadEndMs,
            tParseDoneMs = tParseDoneMs,
            tAddViewMs = tAddViewMs,
            tFirstFrameMs = tFirstFrameMs,
        )
    }

    private fun beginUnlock(trigger: String, t0Ms: Long, processStartMs: Long): UnlockRun {
        val runId = ++nextUnlockRunId
        val startKind = UnlockTrace.startKind(hasShownOverlayInProcess)
        TydlLog.i(
            LogTag.UNLOCK,
            UnlockTrace.formatTrigger(runId, t0Ms, trigger, processStartMs, startKind),
        )
        return UnlockRun(runId, trigger, t0Ms, processStartMs, startKind)
    }

    private fun now(): Long = System.currentTimeMillis()

    /** Today's signed lazy-time balance, folding earlier Tydl days in. */
    private fun currentLazyTime(settings: TydlSettings): Int {
        val today = dailyStatsStore.loadToday()
        val carried = dailyStatsStore.lazyCarryInto(today.date, settings.lazyTimeRatioPercent)
        return LazyTime.lazyTime(
            carriedOverMinutes = carried,
            productiveMinutes = today.focusMinutes,
            lazySessionMinutes = today.lazySessionMinutes,
            ratioPercent = settings.lazyTimeRatioPercent,
        )
    }

    /** Never includes the reason or task text: the log is for decisions, not user prose. */
    private fun stateLabel(): String = when {
        state.isPaused(now()) -> "paused"
        state.session != null -> "active"
        else -> "none"
    }

    private suspend fun ensureRollover(reason: String): RolloverSnapshot {
        val started = System.currentTimeMillis()
        val snapshot = try {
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
