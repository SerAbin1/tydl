package io.github.serabin1.tydl.guard

import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import io.github.serabin1.tydl.data.GuardStore
import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.TydlSettingsStore
import io.github.serabin1.tydl.data.ObsidianVault
import io.github.serabin1.tydl.domain.Behind
import io.github.serabin1.tydl.domain.DaySummary
import io.github.serabin1.tydl.domain.DoneOutcome
import io.github.serabin1.tydl.domain.GoodCall
import io.github.serabin1.tydl.domain.HabitInsights
import io.github.serabin1.tydl.domain.PickedTask
import io.github.serabin1.tydl.domain.PromptPlanner
import io.github.serabin1.tydl.domain.PromptScreen
import io.github.serabin1.tydl.domain.GuardEffect
import io.github.serabin1.tydl.domain.GuardEngine
import io.github.serabin1.tydl.domain.NoteCache
import io.github.serabin1.tydl.domain.GuardEvent
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.QuickPause
import io.github.serabin1.tydl.domain.Reflections
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.domain.SleepTracker
import io.github.serabin1.tydl.domain.Streak
import io.github.serabin1.tydl.domain.StatsRetention
import io.github.serabin1.tydl.domain.TydlDay
import io.github.serabin1.tydl.domain.describe
import io.github.serabin1.tydl.domain.getTydlDay
import io.github.serabin1.tydl.domain.obsidian.DailyNoteRollover
import io.github.serabin1.tydl.domain.obsidian.ObsidianNotes
import io.github.serabin1.tydl.domain.obsidian.Task
import io.github.serabin1.tydl.domain.obsidian.RolloverResult
import io.github.serabin1.tydl.domain.obsidian.RolloverSnapshot
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog
import io.github.serabin1.tydl.ui.DoneScreen
import io.github.serabin1.tydl.ui.ExpiryScreen
import io.github.serabin1.tydl.ui.LockInScreen
import io.github.serabin1.tydl.ui.MainActivity
import io.github.serabin1.tydl.ui.ReasonTimeScreen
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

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

    /** Tasks picked from the vault for the current prompt, if the vault is configured. */
    private var suggestedTasks: List<Task> = emptyList()

    /** Unchecked routine and backlog tasks the Random button shuffles, filled with the note read. */
    private var randomPool: List<Task> = emptyList()
    /** A task the user tapped; pre-fills reason but keeps friction (time still required). */
    private var pendingTask: Task? = null

    /** Checked routine tasks in today's note (note is the record of truth); computed in loadSuggestedTasks. */
    private var todayFinishedCount: Int = 0

    /** Checked routine tasks in yesterday's note, or null when no readable note exists. */
    private var yesterdayFinishedCount: Int? = null

    /** The template quote, read once; the template is a single file. */
    private var templateQuote: String? = null
    private var templateQuoteLoaded = false

    /** Daily-note rollover; idempotent and re-evaluated against the vault on every trigger. */
    private lateinit var rollover: DailyNoteRollover

    /** The last completed rollover pass, and when it ran; a recent pass is reused. */
    private var lastRolloverSnapshot: RolloverSnapshot? = null
    private var lastRolloverAt = 0L
    /** Triggers of one unlock burst arrive together, so a pass finished moments ago is reused. */
    private val rolloverPassMutex = Mutex()

    // v3.0.0 productivity reminders and habit insights state.
    /** v3.0.0 behind-at-time schedule cursor: last wall-clock hour checked and its day key. */
    private var behindCheckedDayKey: String? = null
    private var behindCheckedHour: Int = -1

    /** v3.0.0 dead hours already reminded about, so each is reported once. */
    private val deadSlotNotifiedHours: MutableSet<Int> = mutableSetOf()

    /** v3.0.0 Tydl day the end-of-day summary was already fired for. */
    private var lastSummaryDayKey: String? = null

    /** Serializes note read-modify-writes so reflections and reason-as-task both survive. */
    private val noteWriteMutex = Mutex()

    /** Memoizes vault note reads by filename (yesterday's note is read on every prompt). */
    private val noteCache = NoteCache()

    private lateinit var vault: ObsidianVault

    /**
     * A bounded buffer of recent screen on/off events, used to compute overnight sleep. Capped so
     * a long-running process never grows it without bound. Only kept when sleep tracking is on.
     */
    private val screenEvents = ArrayDeque<SleepTracker.ScreenEvent>()
    private val sleepLock = Any()

    /** Interrupts the deadline loop when something other than the clock changes what to wait for. */
    private val wakeSignal = Channel<Unit>(Channel.CONFLATED)

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> {
                    TydlLog.i(LogTag.UNLOCK, "USER_PRESENT (keyguardLocked=${keyguard.isKeyguardLocked})")
                    recordScreenEvent(SleepTracker.ScreenState.UNLOCKED_ON)
                    cancelKeyguardPoll("user present")
                    maybeRollover("user present")
                    onUnlock()
                }

                Intent.ACTION_SCREEN_ON -> {
                    val locked = keyguard.isKeyguardLocked
                    TydlLog.i(LogTag.UNLOCK, "SCREEN_ON (keyguardLocked=$locked)")
                    recordScreenEvent(
                        if (locked) SleepTracker.ScreenState.LOCKED_ON
                        else SleepTracker.ScreenState.UNLOCKED_ON,
                    )
                    maybeRollover("screen on")
                    if (!locked) {
                        cancelKeyguardPoll("screen on unlocked")
                        onUnlock()
                    } else {
                        startKeyguardPoll()
                    }
                    // Whether a deadline can be shown at all depends on the screen and keyguard.
                    wakeSignal.trySend(Unit)
                }

                Intent.ACTION_SCREEN_OFF -> {
                    TydlLog.i(LogTag.UNLOCK, "SCREEN_OFF (keyguardLocked=${keyguard.isKeyguardLocked})")
                    recordScreenEvent(SleepTracker.ScreenState.OFF)
                    cancelKeyguardPoll("screen off")
                    handle(GuardEvent.ScreenOff(now()))
                    wakeSignal.trySend(Unit)
                }

                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED -> {
                    TydlLog.i(LogTag.SERVICE, "${intent.action}: clock changed")
                    maybeRollover("clock changed")
                    wakeSignal.trySend(Unit)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        store = GuardStore(this)
        dailyStatsStore = DailyStatsStore(this) { settingsStore.load().rolloverHour }
        keyguard = getSystemService(KeyguardManager::class.java)
        power = getSystemService(PowerManager::class.java)
        vault = ObsidianVault(this)
        rollover = DailyNoteRollover(vault)
        state = store.load()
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
        maybeRollover("service created")
        startDeadlineLoop()
        checkReminders()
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
        val deadline = if (canShow) GuardEngine.nextWakeAt(state, now()) else null
        val reminder = if (canShow) nextReminderWake() else null
        return listOfNotNull(deadline, reminder).minOrNull()
    }

    /**
     * The next v3.0.0 reminder instant worth waking for, or null when none is pending. The wake
     * clock carries the behind-at-time hour boundary alongside the guard's own session deadline;
     * whichever comes first wins.
     */
    private fun nextReminderWake(): Long? {
        val settings = settingsStore.load() ?: return null
        if (!settings.dailyStatsEnabled) return null
        val nowMs = now()
        var wake: Long? = null
        fun earlier(candidate: Long?) {
            if (candidate != null && (wake == null || candidate < wake!!)) wake = candidate
        }
        if (settings.behindScheduleEnabled) {
            val hourMs = 3_600_000L
            earlier((nowMs / hourMs + 1) * hourMs)
        }
        return wake
    }

    /**
     * v3.0.0 reminders, all derived from stored stats: behind-at-time, dead-slot reminders,
     * good-call recognition and the end-of-day summary. Re-evaluated on every event so the wake
     * the clock just delivered is the moment the reminders are decided on.
     */
    private fun checkReminders() {
        val settings = settingsStore.load() ?: return
        if (!settings.dailyStatsEnabled) return
        val nowMs = now()

        // Behind-at-time: the wall-clock hour moved on; compare this hour with yesterday.
        if (settings.behindScheduleEnabled) {
            val hour = currentWallClockHour(nowMs)
            val dayKey = TydlDay.key(nowMs, settings.rolloverHour).value
            if (dayKey != behindCheckedDayKey || hour != behindCheckedHour) {
                behindCheckedDayKey = dayKey
                behindCheckedHour = hour
                val todayStats = dailyStatsStore.load(TydlDay.key(nowMs, settings.rolloverHour))
                val yesterdayStats = dailyStatsStore.load(TydlDay.previousKey(nowMs, settings.rolloverHour))
                val behind = Behind.check(hour = hour, today = todayStats, yesterday = yesterdayStats)
                if (behind != null) {
                    TydlLog.i(LogTag.BEHIND, "behind at ${behind.hour}:00 yesterday=${behind.yesterdayTasks} today=${behind.todayTasks}")
                    GuardNotifications.reminder(this, title = "Behind", text = Behind.message(behind))
                }
            }
        }

        // Dead-slot reminders: hours with no task check-off over the habit window.
        if (settings.deadSlotsEnabled) checkDeadSlots()

        // Good-call recognition: a task session started inside a dead hour.
        val task = state.selectedTask
        if (settings.goodCallEnabled && task != null) {
            val deadHours = HabitInsights.deadHours(dailyStatsStore.loadRecent(HABIT_WINDOW_DAYS, nowMs))
            val session = state.session
            val sessionHour = session?.startedAt?.let { currentWallClockHour(it) } ?: -1
            if (GoodCall.recognize(taskSession = true, deadHours = deadHours, hour = sessionHour)) {
                TydlLog.i(LogTag.GOOD_CALL, "good call: task session started in dead hour=$sessionHour")
                GuardNotifications.reminder(
                    this,
                    title = "Good call",
                    text = "Task session started inside a dead hour (${HabitInsights.deadHourRange(deadHours)}).",
                )
            }
        }

        // End-of-day summary, fired once per Tydl day on rollover.
        maybeFireDaySummary()
    }

    /** v3.0.0: hours with zero task check-offs over the habit window, reminded about once each. */
    private fun checkDeadSlots() {
        val settings = settingsStore.load() ?: return
        if (!settings.deadSlotsEnabled) return
        val deadHours = HabitInsights.deadHours(dailyStatsStore.loadRecent(HABIT_WINDOW_DAYS, now()))
        if (deadHours.isEmpty()) return
        val fresh = deadHours.filterNot { it in deadSlotNotifiedHours }
        if (fresh.isEmpty()) return
        fresh.forEach { deadSlotNotifiedHours.add(it) }
        val range = HabitInsights.deadHourRange(deadHours)
        TydlLog.i(LogTag.DEAD_SLOT, "dead hours: $range")
        GuardNotifications.reminder(
            this,
            title = "Dead slot",
            text = "you never do tasks at this time ($range), do now and break that",
        )
    }

    /** v3.0.0: end-of-day summary comparing today with yesterday, once per Tydl day. */
    private fun maybeFireDaySummary() {
        val settings = settingsStore.load() ?: return
        if (!settings.endOfDaySummaryEnabled) return
        val dayKey = TydlDay.key(now(), settings.rolloverHour).value
        if (dayKey == lastSummaryDayKey) return
        lastSummaryDayKey = dayKey
        val todayStats = dailyStatsStore.load(TydlDay.key(now(), settings.rolloverHour))
        val yesterdayStats = dailyStatsStore.load(TydlDay.previousKey(now(), settings.rolloverHour))
        val summary = DaySummary.text(todayStats, yesterdayStats) ?: return
        TydlLog.i(LogTag.SUMMARY, "day summary: $summary")
        GuardNotifications.reminder(this, title = "Day summary", text = summary)
    }

    /** The wall-clock hour of an instant, in the device's zone. */
    private fun currentWallClockHour(at: Long): Int =
        java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).hour

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // A plain start (app open, boot, sticky restart) is also a rollover trigger.
        if (intent?.action == null) maybeRollover("service start")
        val command = intent ?: return START_STICKY
        when (command.action) {
            ACTION_START -> {
                val minutes = command.getIntExtra(EXTRA_MINUTES, Session.DEFAULT_MINUTES)
                val enteredReason = command.getStringExtra(EXTRA_REASON).orEmpty()
                val taskText = command.getStringExtra(EXTRA_TASK)
                val taskDisplay = command.getStringExtra(EXTRA_TASK_DISPLAY)
                // startSession only sets this flag for a typed reason, never for a picked task,
                // so the reason cannot be written back as a duplicate. Unlike before it does not
                // depend on taskText: a reason saved as a task is also the task this session
                // remembers so it can be checked off when done.
                val addAsTask = command.getBooleanExtra(EXTRA_ADD_AS_TASK, false)
                val lockIn = command.getBooleanExtra(EXTRA_LOCK_IN, false)
                val sessionReason = ObsidianNotes.sessionReason(taskText, enteredReason, addAsTask)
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
                // A reason marked in R&T becomes a backlog task in today's note. The note write
                // is off the main thread and never blocks or cancels the session. It shares the
                // reflection write's lock so the two read-modify-writes cannot clobber each other.
                if (addAsTask && enteredReason.isNotBlank()) {
                    scope.launch(Dispatchers.IO) {
                        ensureOnce("reason as task")
                        val saved = noteWriteMutex.withLock { vault.addTask(enteredReason) }
                        TydlLog.i(LogTag.TASKS, "reason saved as task=$saved")
                    }
                }
            }

            ACTION_END -> handle(GuardEvent.End)
            ACTION_EXTEND -> extendSession(
                reason = command.getStringExtra(EXTRA_REASON).orEmpty(),
                minutes = command.getIntExtra(EXTRA_MINUTES, Session.EXTENSION_MINUTES),
            )
            ACTION_PAUSE -> handle(
                GuardEvent.Paused(
                    until = command.getLongExtra(EXTRA_UNTIL, 0L),
                    promptOnPauseEnd = command.getBooleanExtra(EXTRA_PROMPT_ON_END, false),
                ),
            )
            ACTION_RESUME -> handle(GuardEvent.Resume)
            ACTION_UNLOCK -> {
                TydlLog.i(LogTag.UNLOCK, "manual unlock requested")
                onUnlock()
            }
            ACTION_COMPLETE_TASK -> completeTask()
            ACTION_APPEND_REFLECTION -> appendReflection(command.getStringExtra(EXTRA_REFLECTION).orEmpty())
            ACTION_APPEND_SESSION_DONE -> appendSessionDone(command.getStringExtra(EXTRA_REFLECTION).orEmpty())
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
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
        handle(GuardEvent.Unlocked(at))
    }

    private val settingsStore by lazy { TydlSettingsStore(this) }

    /** Feeds a screen/keyguard event into the sleep buffer when it could complete a gap. */
    private fun recordScreenEvent(state: SleepTracker.ScreenState) {
        val settings = settingsStore.load()
        if (!settings.dailyStatsEnabled || !settings.sleepTrackingEnabled) return
        val at = now()
        val sleep = synchronized(sleepLock) {
            screenEvents.addLast(SleepTracker.ScreenEvent(at, state))
            while (screenEvents.size > SCREEN_EVENT_CAP) screenEvents.removeFirst()
            SleepTracker.computeSleep(screenEvents.toList())
        }
        if (sleep != null) {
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
                    // The keyguard came down while the screen was already lit; no SCREEN_ON or
                    // USER_PRESENT may follow, so this is the wake event for sleep tracking.
                    recordScreenEvent(SleepTracker.ScreenState.UNLOCKED_ON)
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
        checkReminders()
        val step = GuardEngine.reduce(state, event)
        val changed = step.state != state
        if (changed) {
            state = step.state
            store.save(state)
        }
        // Cheap and silent, and it keeps a paused guard from claiming to be paused after it ends.
        notifyGuard()
        TydlLog.i(
            LogTag.SESSION,
            "event=${event.describe()} effect=${step.effect.describe()} state=${stateLabel()}",
        )
        when (step.effect) {
            GuardEffect.ShowReasonTime -> showReasonTime()
            GuardEffect.ShowExpiry -> {
                dismissLockIn()
                showExpiry()
            }
            GuardEffect.ShowDone -> {
                dismissLockIn()
                showDone()
            }
            GuardEffect.ShowLockInTimer -> showLockInTimer()
            GuardEffect.None -> Unit
        }
        val now = now()
        if (state.session != null) {
            dismissReasonTime()
            // The prompt is over once a session is live: its loaded suggestions are stale.
            clearPrompt()
        }
        if (state.session?.isOverrun(now) != true) dismissExpiry()
        if (state.completedSession == null) dismissDone()
        if (changed) wakeSignal.trySend(Unit)
    }

    private fun showReasonTime() {
        whenUnlocked("prompt") {
            scope.launch {
                // A picked task only needs the reason/time form; no vault read at all.
                if (PromptPlanner.needsVault(hasPendingTask = pendingTask != null)) {
                    val snapshot = withContext(Dispatchers.IO) { ensureOnce("prompt") }
                    suggestedTasks = loadSuggestedTasks(snapshot)
                }
                val hasPendingTask = pendingTask != null
                val hasSuggestions = suggestedTasks.isNotEmpty()
                when (PromptPlanner.screen(
                    hasPendingTask = hasPendingTask,
                    hasSuggestions = hasSuggestions,
                )) {
                    PromptScreen.Tasks -> showTasks(suggestedTasks)
                    PromptScreen.ReasonTime -> showReasonTimeForm()
                }
            }
        }
    }

    private fun showReasonTimeForm() {
        if (!Settings.canDrawOverlays(this)) {
            TydlLog.i(LogTag.REASON_TIME, "no overlay permission, using notification")
            notifyAlert(
                title = "State your reason",
                text = "Tap to tell Tydl why you unlocked.",
                extra = EXTRA_SHOW_REASON_TIME,
            )
        } else {
            val task = pendingTask
            val showBack = task != null || suggestedTasks.isNotEmpty()
            overlays.show(
                OverlayScreen.ReasonTime(
                    initialReason = task?.let { ObsidianNotes.display(it) } ?: "",
                    task = task,
                    showBack = showBack,
                )
            )
            TydlLog.i(LogTag.REASON_TIME, "overlay shown")
        }
    }

    private fun loadSuggestedTasks(snapshot: RolloverSnapshot): List<Task> {
        todayFinishedCount = 0
        yesterdayFinishedCount = null
        randomPool = emptyList()
        val content = snapshot.content ?: run {
            TydlLog.i(LogTag.TASKS, "no today note (result=${snapshot.result})")
            return emptyList()
        }
        val today = snapshot.fileName ?: ""
        val note = ObsidianNotes.parse(content, today)
        val settings = settingsStore.load()
        // The random pool only matters when the Random button is on; build it then.
        randomPool = if (settings.randomButtonEnabled) ObsidianNotes.randomCandidates(note) else emptyList()
        val gate = vault.taskGate()
        val base = ObsidianNotes.suggestions(note, gate)
        val shown = base.map { it.text }.toSet()
        val candidates = note.carryOverTasks.filter { !it.checked && it.text !in shown }
        val randomIndex = if (candidates.isNotEmpty()) java.util.Random().nextInt(candidates.size) else null
        val suggestions = ObsidianNotes.suggestionsWithRandom(
            note,
            gate,
            randomCandidateIndex = randomIndex,
        )
        todayFinishedCount = note.routineTasks.count { it.checked }
        val statsEnabled = settings.dailyStatsEnabled
        yesterdayFinishedCount = if (statsEnabled) computeYesterdayFinishedCount() else null

        TydlLog.i(
            LogTag.TASKS,
            "${suggestions.size} suggestions from $today gate=${vault.taskGate()}",
        )
        return suggestions
    }

    private fun templateQuoteOrDefault(): String {
        if (!templateQuoteLoaded) {
            templateQuote = vault.readTemplate()?.let { ObsidianNotes.templateQuote(it) }
            templateQuoteLoaded = true
        }
        return templateQuote ?: "Consistency Before Greatness"
    }

    /** Checked routine tasks in yesterday's (previous Tydl day) note, or null when no readable note exists. */
    private fun computeYesterdayFinishedCount(): Int? = runCatching {
        val format = vault.filenameFormat()
        val rolloverHour = settingsStore.load().rolloverHour
        val prevDate = TydlDay.of(now(), rolloverHour).minusDays(1)
        val prevName = ObsidianNotes.dailyNoteName(format, prevDate)
        val content = noteCache.read(prevName) { vault.readNote(prevName) } ?: return@runCatching null
        ObsidianNotes.parse(content).routineTasks.count { it.checked }
    }.getOrNull()

    /**
     * User tapped a task in the Tasks list: pre-fill the reason/time form for it.
     *
     * The suggestion list stays, so Back returns to the Tasks list without reloading.
     */
    private fun pickTask(task: Task) {
        pendingTask = task
        showReasonTimeForm()
    }

    /** User clicked "Other": the form with no task, with the suggestions kept for Back. */
    private fun otherReason() {
        pendingTask = null
        showReasonTimeForm()
    }

    private fun justTwoMinutes() {
        clearPrompt()
        dismissReasonTime()
        dismissTasks()
        quickPause(this@GuardService)
        TydlLog.i(LogTag.SESSION, "just 2 mins requested")
    }

    /** The prompt session is over: its loaded suggestions and picked task are gone. */
    private fun clearPrompt() {
        suggestedTasks = emptyList()
        randomPool = emptyList()
        pendingTask = null
        todayFinishedCount = 0
        yesterdayFinishedCount = null
    }

    private fun showTasks(tasks: List<Task>) {
        val settings = settingsStore.load()
        val statsEnabled = settings.dailyStatsEnabled
        overlays.show(
            OverlayScreen.Tasks(
                tasks = tasks,
                todayDone = if (statsEnabled) todayFinishedCount else null,
                yesterdayDone = if (statsEnabled) yesterdayFinishedCount else null,
                randomEnabled = settings.randomButtonEnabled,
            )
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
        when (screen) {
            is OverlayScreen.Tasks -> TasksScreen(
                tasks = screen.tasks,
                todayTasksDone = screen.todayDone,
                yesterdayTasksDone = screen.yesterdayDone,
                onRandom = if (screen.randomEnabled) {
                    {
                        ObsidianNotes.randomTasks(
                            randomPool,
                            seed = java.util.Random().nextLong(),
                        )
                    }
                } else null,
                onTask = ::pickTask,
                onOther = ::otherReason,
                onJustTwoMinutes = ::justTwoMinutes,
            )

            is OverlayScreen.ReasonTime -> ReasonTimeScreen(
                initialReason = screen.initialReason,
                onStart = { reason, minutes, addAsTask, lockIn ->
                    overlays.dismissIf { it is OverlayScreen.ReasonTime }
                    val task = screen.task
                    startSession(
                        this@GuardService,
                        reason,
                        minutes,
                        task?.text,
                        task?.let { ObsidianNotes.display(it) },
                        addAsTask,
                        lockIn,
                    )
                    pendingTask = null
                },
                onBack = if (screen.showBack) {
                    {
                        pendingTask = null
                        // Re-show tasks with the same suggestions (or reload if empty)
                        if (suggestedTasks.isNotEmpty()) {
                            showTasks(suggestedTasks)
                        } else {
                            showReasonTime()
                        }
                    }
                } else null,
            )

            is OverlayScreen.LockIn -> LockInScreen(
                session = screen.session,
                onEndEarly = { handle(GuardEvent.EndEarly) },
            )

            is OverlayScreen.Expiry -> ExpiryScreen(
                session = screen.session,
                now = screen.now,
                extensionsTodayCount = screen.extensionsTodayCount,
                extensionsTodayMinutes = screen.extensionsTodayMinutes,
                quote = screen.quote,
                task = screen.task,
                onTaskFinished = { completeTask() },
                onDone = { reflection ->
                    appendSessionDone(reflection)
                    endAndLock(this@GuardService)
                    overlays.dismissIf { it is OverlayScreen.Expiry }
                },
                onStartAnother = { reflection ->
                    appendSessionDone(reflection)
                    end(this@GuardService)
                    simulateUnlock(this@GuardService)
                    overlays.dismissIf { it is OverlayScreen.Expiry }
                },
                onExtend = { reason, minutes ->
                    extend(this@GuardService, reason, minutes)
                    overlays.dismissIf { it is OverlayScreen.Expiry }
                },
            )

            is OverlayScreen.Done -> DoneScreen(
                session = screen.session,
                task = screen.task,
                onTaskFinished = { completeTask() },
                onDone = { reflection ->
                    appendSessionDone(reflection)
                    end(this@GuardService)
                    simulateUnlock(this@GuardService)
                    overlays.dismissIf { it is OverlayScreen.Done }
                },
                showStartAnother = false,
            )
        }
    }

    /** Checks the picked task off in today's note when the user confirms the session is done. */
    fun completeTask() {
        val taskText = state.selectedTask?.raw ?: return
        scope.launch(Dispatchers.IO) {
            ensureOnce("task check-off")
            val done = noteWriteMutex.withLock { vault.completeTask(taskText) }
            if (done && settingsStore.load().dailyStatsEnabled) {
                dailyStatsStore.recordTaskDone(now = now())
                dailyStatsStore.flush()
            }
            TydlLog.i(LogTag.TASKS, "task check-off done=$done")
        }
    }

    /** Appends the how-it-went reflection to today's note, if the vault is configured. */
    fun appendReflection(reflection: String) {
        scope.launch(Dispatchers.IO) {
            ensureOnce("reflection")
            val done = noteWriteMutex.withLock { vault.appendReflection(reflection) }
            TydlLog.i(LogTag.REFLECTION, "reflection saved=$done")
        }
    }

    /** Appends the session start header `- HH:MM → reason` to today's note. */
    private fun appendSessionStarted(startedAt: Long, reason: String) {
        scope.launch(Dispatchers.IO) {
            ensureOnce("session start")
            val header = Reflections.session(startedAt, reason)
            val done = noteWriteMutex.withLock { vault.appendSessionStarted(header) }
            TydlLog.i(LogTag.REFLECTION, "session started=$done")
        }
    }

    /** Appends an extension note `\t- Nm → note` nested under its session header. */
    private fun appendExtension(startedAt: Long, sessionReason: String, minutes: Int, extensionNote: String) {
        scope.launch(Dispatchers.IO) {
            ensureOnce("extension")
            val header = Reflections.session(startedAt, sessionReason)
            val bullet = Reflections.extension(minutes, extensionNote)
            val done = noteWriteMutex.withLock { vault.appendExtension(header, bullet) }
            TydlLog.i(LogTag.REFLECTION, "extension saved=$done")
        }
    }

    /**
     * Appends the end-of-session reflection. Snapshots the live (or completed) session synchronously
     * so the start→end total and done text survive the `end`/`endAndLock` that follows. The header
     * is rewritten in place to `- HH:MM to HH:MM → reason` and the done text is nested beneath it.
     * Also records the actual elapsed focus minutes to daily stats.
     */
    private fun appendSessionDone(reflection: String) {
        val session = state.session ?: state.completedSession ?: return
        val endedAt = now()
        val actualMinutes = session.elapsedMinutes(endedAt)
        if (settingsStore.load().dailyStatsEnabled) {
            dailyStatsStore.recordSessionEnd(actualMinutes, session.startedAt, endedAt)
            dailyStatsStore.flush()
        }
        scope.launch(Dispatchers.IO) {
            ensureOnce("session done")
            val startedHeader = Reflections.session(session.startedAt, session.reason)
            val endedHeader = Reflections.sessionTime(session.startedAt, endedAt, session.reason)
            val doneBullet = "\t- ${reflection.trim()}"
            val done = noteWriteMutex.withLock {
                vault.appendSessionDone(startedHeader, endedHeader, doneBullet)
            }
            TydlLog.i(LogTag.REFLECTION, "session done=$done")
        }
    }

    /**
     * Extends a live session and, when the engine accepted it, appends the extension's reason to
     * today's REFLECTION slot, naming the starting reason so the bullet stands on its own.
     */
    private fun extendSession(reason: String, minutes: Int) {
        val safeMinutes = minutes.coerceIn(Session.MIN_MINUTES, Session.MAX_MINUTES_PER_GRANT)
        val before = state.session
        handle(GuardEvent.Extend(now(), safeMinutes, reason))
        val applied = state.session != null &&
            before != null &&
            state.session!!.extensionsUsed == before.extensionsUsed + 1
        if (applied) {
            appendExtension(before.startedAt, before.reason, safeMinutes, reason)
            if (settingsStore.load().dailyStatsEnabled) {
                dailyStatsStore.recordExtension(safeMinutes)
                dailyStatsStore.flush()
            }
        }
    }

    private fun showExpiry() = whenUnlocked("expiry") {
        val session = state.session ?: return@whenUnlocked
        // An unlock and a deadline can both ask for the expiry; don't rebuild it while it shows.
        if (overlays.isShowing { it is OverlayScreen.Expiry }) {
            TydlLog.i(LogTag.SESSION, "expiry overlay already showing")
            return@whenUnlocked
        }
        val todayStats = if (settingsStore.load().dailyStatsEnabled) dailyStatsStore.loadToday() else null
        if (!Settings.canDrawOverlays(this)) {
            TydlLog.i(LogTag.SESSION, "expiry: no overlay permission, using notification")
            notifyAlert(
                title = "Time's up",
                text = "\"${session.reason}\" is past its minutes.",
                extra = EXTRA_SHOW_EXPIRY,
            )
        } else {
            val task = state.selectedTask?.raw
            val quote = templateQuoteOrDefault()
            overlays.show(
                OverlayScreen.Expiry(
                    session = session,
                    now = now(),
                    extensionsTodayCount = todayStats?.extensionsCount ?: 0,
                    extensionsTodayMinutes = todayStats?.extensionsMinutes ?: 0,
                    quote = quote,
                    task = task,
                )
            )
            TydlLog.i(LogTag.SESSION, "expiry overlay shown")
        }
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
                extra = EXTRA_SHOW_EXPIRY,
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

    /** Clears only the prompt screen, so the reason/time form can be re-shown for another task. */
    private fun dismissReasonTime() = overlays.dismissIf { it is OverlayScreen.ReasonTime }

    /** Clears only the expiry screen, so a re-show keeps whatever the user typed in. */
    private fun dismissExpiry() = overlays.dismissIf { it is OverlayScreen.Expiry }

    /** Clears only the done screen, so a re-show keeps whatever the user typed in. */
    private fun dismissDone() = overlays.dismissIf { it is OverlayScreen.Done }

    /** Clears only the tasks screen. */
    private fun dismissTasks() = overlays.dismissIf { it is OverlayScreen.Tasks }

    /** Clears only the lock-in screen. */
    private fun dismissLockIn() = overlays.dismissIf { it is OverlayScreen.LockIn }

    private fun notifyGuard() {
        // Lock-in sessions mute notifications: the timer overlay is the interface, so neither the
        // ongoing guard notice nor alerts interrupt the countdown.
        if (state.session?.lockIn == true) return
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

    private fun now(): Long = System.currentTimeMillis()

    /** Never includes the reason or task text: the log is for decisions, not user prose. */
    private fun stateLabel(): String = when {
        state.isPaused(now()) -> "paused"
        state.session != null -> "active"
        else -> "none"
    }

    /**
     * Triggers the idempotent daily-note rollover off the main thread. Every trigger (screen on,
     * unlock, app start, clock change, prompt) calls this; [ensureOnce] coalesces a burst of
     * triggers into at most one pass per window.
     */
    private fun maybeRollover(reason: String) {
        pruneDailyStats()
        if (!vault.isConfigured()) return
        // Queued on the pass mutex; a burst of triggers runs at most one pass.
        scope.launch(Dispatchers.IO) { ensureOnce(reason) }
    }

    /** Applies the rolling retention window; a no-op once the stored dates are inside it. */
    private fun pruneDailyStats() {
        val settings = settingsStore.load()
        if (!settings.dailyStatsEnabled || settings.dailyStatsRetentionDays == null) return
        val toDelete = StatsRetention.datesToDelete(
            dates = dailyStatsStore.dates(),
            today = getTydlDay(at = now(), rolloverHour = settings.rolloverHour),
            retentionDays = settings.dailyStatsRetentionDays,
        )
        if (toDelete.isEmpty()) return
        dailyStatsStore.clearDates(toDelete)
        TydlLog.i(
            LogTag.SERVICE,
            "daily stats retention (${settings.dailyStatsRetentionDays}d): deleted ${toDelete.size} day(s)",
        )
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

        // Reconcile Obsidian-owned stats for today from the same note the caller will read.
        if (snapshot.result !is RolloverResult.Failed &&
            snapshot.result !is RolloverResult.NotConfigured &&
            snapshot.content != null
        ) {
            val settings = settingsStore.load()
            if (settings.dailyStatsEnabled) {
                val reconstructed = ObsidianNotes.reconstructDayStats(snapshot.content)
                val today = TydlDay.key(System.currentTimeMillis(), settings.rolloverHour)
                dailyStatsStore.replaceObsidianStats(
                    date = today,
                    tasksDone = reconstructed.tasksDone,
                    sessions = reconstructed.sessionsCompleted,
                    totalMinutes = reconstructed.totalMinutes,
                    extensionsCount = reconstructed.extensionsCount,
                    extensionsMinutes = reconstructed.extensionsMinutes,
                    taskDoneByHour = reconstructed.taskDoneByHour,
                )
                TydlLog.i(
                    LogTag.ROLLOVER,
                    "reconciled obsidian stats for today=$today tasksDone=${reconstructed.tasksDone}",
                )
            }
        }

        return snapshot
    }

    /**
     * One pass per burst: if a pass for the current day finished recently, reuse it instead of
     * running the same pass again.
     */
    private suspend fun ensureOnce(reason: String): RolloverSnapshot {
        return rolloverPassMutex.withLock {
            val nowMs = now()
            val last = lastRolloverSnapshot
            if (last != null && last.fileName != null && last.fileName == vault.todayFileName() &&
                nowMs - lastRolloverAt < ROLLOVER_REUSE_MS
            ) {
                return@withLock last
            }
            val snapshot = ensureRollover(reason)
            lastRolloverSnapshot = snapshot
            lastRolloverAt = nowMs
            snapshot
        }
    }

    companion object {
        @Volatile
        private var running = false

        /** Same process as the activity, so this is cheaper and more reliable than dumpsys. */
        fun isRunning(): Boolean = running

        private const val ACTION_START = "io.github.serabin1.tydl.action.START"
        private const val ACTION_END = "io.github.serabin1.tydl.action.END"
        private const val ACTION_EXTEND = "io.github.serabin1.tydl.action.EXTEND"
        private const val ACTION_PAUSE = "io.github.serabin1.tydl.action.PAUSE"
        private const val ACTION_RESUME = "io.github.serabin1.tydl.action.RESUME"
        private const val ACTION_UNLOCK = "io.github.serabin1.tydl.action.UNLOCK"
        private const val EXTRA_LOCK_IN = "lock_in"
        private const val ACTION_COMPLETE_TASK = "io.github.serabin1.tydl.action.COMPLETE_TASK"
        private const val ACTION_APPEND_REFLECTION = "io.github.serabin1.tydl.action.APPEND_REFLECTION"
        private const val ACTION_APPEND_SESSION_DONE = "io.github.serabin1.tydl.action.APPEND_SESSION_DONE"
        private const val EXTRA_REFLECTION = "reflection"
        private const val EXTRA_REASON = "reason"
        private const val EXTRA_MINUTES = "minutes"
        private const val EXTRA_UNTIL = "until"
        private const val EXTRA_PROMPT_ON_END = "prompt_on_end"
        private const val EXTRA_TASK = "task"
        private const val EXTRA_TASK_DISPLAY = "task_display"
        private const val EXTRA_ADD_AS_TASK = "add_as_task"
        const val EXTRA_SHOW_REASON_TIME = "show_prompt"
        const val EXTRA_SHOW_EXPIRY = "show_expiry"
        private const val UNLOCK_DEBOUNCE_MS = 1_500L
        private const val KEYGUARD_RETRY_MS = 600L
        private const val MAX_UNLOCK_ATTEMPTS = 3
        private const val KEYGUARD_POLL_INTERVAL_MS = 500L
        private const val KEYGUARD_POLL_TIMEOUT_MS = 30_000L
        /** Keep ~2 days of screen events so overnight sleep can be recomputed across midnight. */
        private const val SCREEN_EVENT_CAP = 256
        /** The habit window for dead-slot analysis and the habit graph: 14 days. */
        private const val HABIT_WINDOW_DAYS = 14
        /** A pass finished within this window is reused by the next trigger instead of re-run. */
        private const val ROLLOVER_REUSE_MS = 5_000L

        fun start(context: Context) {
            send(context, Intent(context, GuardService::class.java))
        }

        fun startSession(
            context: Context,
            reason: String,
            minutes: Int,
            taskText: String? = null,
            taskDisplay: String? = null,
            addAsTask: Boolean = false,
            lockIn: Boolean = false,
        ) {
            // A picked task is already in the backlog; never write its reason back as a second task.
            val reasonAsTask = addAsTask && taskText == null
            val resolvedTask = ObsidianNotes.sessionTask(taskText, reason, reasonAsTask)
            send(
                context,
                base(context)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_REASON, reason)
                    .putExtra(EXTRA_MINUTES, minutes)
                    .putExtra(EXTRA_TASK, resolvedTask)
                    .putExtra(EXTRA_TASK_DISPLAY, taskDisplay ?: resolvedTask)
                    .putExtra(EXTRA_ADD_AS_TASK, reasonAsTask)
                    .putExtra(EXTRA_LOCK_IN, lockIn),
            )
        }

        /** Starts a session for a suggested task; the task text is remembered for completion. */
        fun startTask(context: Context, task: Task) = startSession(
            context,
            ObsidianNotes.display(task),
            Session.DEFAULT_MINUTES,
            task.text,
            ObsidianNotes.display(task),
        )

        fun end(context: Context) = send(context, base(context).setAction(ACTION_END))

        /** Ends the session and warns if the screen could not be locked. */
        fun endAndLock(context: Context) {
            end(context)
            val warning = DoneOutcome.warning(LockAdminReceiver.lockScreen(context))
            if (warning != null) {
                GuardNotifications.warn(context, "Couldn't lock the screen", warning)
            }
        }

        fun extend(
            context: Context,
            reason: String,
            minutes: Int = Session.EXTENSION_MINUTES,
        ) = send(
            context,
            base(context)
                .setAction(ACTION_EXTEND)
                .putExtra(EXTRA_MINUTES, minutes.coerceIn(Session.MIN_MINUTES, Session.MAX_MINUTES_PER_GRANT))
                .putExtra(EXTRA_REASON, reason),
        )

        fun pause(context: Context, minutes: Int) = send(
            context,
            base(context).setAction(ACTION_PAUSE).putExtra(
                EXTRA_UNTIL,
                System.currentTimeMillis() + minutes * 60_000L,
            ),
        )

        fun resume(context: Context) = send(
            context,
            base(context).setAction(ACTION_RESUME),
        )

        /** The R&T escape hatch: two quiet minutes, then the prompt comes back on its own. */
        fun quickPause(context: Context) = send(
            context,
            base(context)
                .setAction(ACTION_PAUSE)
                .putExtra(EXTRA_UNTIL, QuickPause.until(System.currentTimeMillis()))
                .putExtra(EXTRA_PROMPT_ON_END, true),
        )

        /** Diagnostics: run the unlock path without locking the phone. */
        fun simulateUnlock(context: Context) = send(
            context,
            base(context).setAction(ACTION_UNLOCK),
        )

        /** Checks the picked task off in today's note via the running service (mutex + rollover). */
        fun completeTask(context: Context) = send(context, base(context).setAction(ACTION_COMPLETE_TASK))

        /** Appends the how-it-went reflection via the running service (mutex + rollover). */
        fun appendReflection(context: Context, reflection: String) = send(
            context,
            base(context).setAction(ACTION_APPEND_REFLECTION).putExtra(EXTRA_REFLECTION, reflection),
        )

        /** Appends the end-of-session reflection (start→end total + done text) via the running service. */
        fun appendSessionDone(context: Context, reflection: String) = send(
            context,
            base(context).setAction(ACTION_APPEND_SESSION_DONE).putExtra(EXTRA_REFLECTION, reflection),
        )

        private fun base(context: Context) = Intent(context, GuardService::class.java)

        private fun send(context: Context, intent: Intent) {
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                TydlLog.w(LogTag.ERROR, "could not start the guard", e)
            }
        }
    }
}
