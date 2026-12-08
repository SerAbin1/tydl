package io.github.serabin1.tydl.ui

import android.Manifest
import android.app.StatusBarManager
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.serabin1.tydl.R
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.data.TydlSettingsStore
import io.github.serabin1.tydl.data.ObsidianVault
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.min
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.serabin1.tydl.data.GuardStore
import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DayKey
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.MetricSummary
import io.github.serabin1.tydl.domain.NullableMetricSummary
import io.github.serabin1.tydl.domain.SleepDisplaySummary
import io.github.serabin1.tydl.domain.HabitGraphBars
import io.github.serabin1.tydl.domain.HabitInsights
import io.github.serabin1.tydl.domain.Streak
import io.github.serabin1.tydl.domain.Reasons
import io.github.serabin1.tydl.domain.Reflections
import io.github.serabin1.tydl.domain.StatsHistory
import io.github.serabin1.tydl.domain.TaskReconciler
import io.github.serabin1.tydl.domain.TydlDay
import io.github.serabin1.tydl.domain.Trend
import io.github.serabin1.tydl.domain.log.LogEntry
import io.github.serabin1.tydl.domain.log.LogFormat
import io.github.serabin1.tydl.domain.obsidian.ObsidianNotes
import io.github.serabin1.tydl.guard.GuardService
import io.github.serabin1.tydl.guard.LockAdminReceiver
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.log.TydlLog
import io.github.serabin1.tydl.tile.DailyNoteTileService
import io.github.serabin1.tydl.ui.theme.Edge
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide
import io.github.serabin1.tydl.ui.theme.TydlTheme
import io.github.serabin1.tydl.ui.theme.Alarm
import java.util.Date

/**
 * Not a settings screen in v0.1: status, the pause escape hatch, permissions the guard cannot
 * work without, and the diagnostics needed to make unlock detection trustworthy on OEM ROMs.
 */
class MainActivity : ComponentActivity() {

    private var guardState by mutableStateOf(GuardState())
    private var lastUnlockAt by mutableStateOf(0L)
    private var overlayGranted by mutableStateOf(false)
    private var notificationsGranted by mutableStateOf(false)
    private var deviceAdminGranted by mutableStateOf(false)
    private var batteryExempt by mutableStateOf(false)
    private var fallback by mutableStateOf<String?>(null)
    private var earlyEnd by mutableStateOf(false)
    private lateinit var obsidianVault: ObsidianVault
    private lateinit var settingsStore: TydlSettingsStore
    private lateinit var dailyStatsStore: DailyStatsStore
    private var obsidianSettings by mutableStateOf(TydlSettings.defaults())
    private var showSettings by mutableStateOf(false)
    private var showQuotes by mutableStateOf(false)
    private var showLogs by mutableStateOf(false)
    private var statsRefresh by mutableStateOf(0)
    private var lastReconcile by mutableStateOf<String?>(null)

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    private val vaultPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            obsidianSettings = obsidianSettings.copy(vaultUri = treeUri.toString())
            settingsStore.save(obsidianSettings)
            TydlLog.i(LogTag.SETTINGS, "vault folder selected")
            refresh()
        }
    }

    private val templatePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            obsidianSettings = obsidianSettings.copy(templateUri = uri.toString())
            settingsStore.save(obsidianSettings)
            TydlLog.i(LogTag.SETTINGS, "template file selected")
            refresh()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        TydlLog.init(applicationContext)
        TydlLog.i(LogTag.APP, "app opened")
        GuardService.start(this)
        obsidianVault = ObsidianVault(this)
        settingsStore = TydlSettingsStore(this)
        obsidianSettings = settingsStore.load()
        dailyStatsStore = DailyStatsStore(this) { obsidianSettings.rolloverHour }
        fallback = fallbackFrom(intent)

        // Listen for guard state changes from the service (e.g., pause/resume)
        val guardPrefs = applicationContext.getSharedPreferences(GuardStore.PREFS, Context.MODE_PRIVATE)
        val guardPrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == GuardStore.KEY_STATE || key == GuardStore.KEY_LAST_UNLOCK) {
                refresh()
            }
        }
        guardPrefs.registerOnSharedPreferenceChangeListener(guardPrefsListener)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                guardPrefs.unregisterOnSharedPreferenceChangeListener(guardPrefsListener)
            }
        })

        setContent {
            TydlTheme {
                BackHandler(enabled = showLogs || showSettings || showQuotes || earlyEnd || fallback != null) {
                    when {
                        showLogs -> showLogs = false
                        showSettings -> showSettings = false
                        showQuotes -> showQuotes = false
                        earlyEnd -> earlyEnd = false
                        fallback != null -> fallback = null
                    }
                }
                when {
                    showLogs -> {
                        val logEntries by TydlLog.entries.collectAsState()
                        LogsScreen(
                            entries = logEntries,
                            vaultConfigured = obsidianSettings.vaultUri != null,
                            todayNote = obsidianVault.todayFileName(),
                            rolloverHour = obsidianSettings.rolloverHour,
                            serviceRunning = isGuardRunning(),
                            onBack = { showLogs = false },
                            onClear = { TydlLog.clear() },
                            onShare = { shareLogs(logEntries) },
                        )
                    }

                    showQuotes -> QuotesScreen(onBack = { showQuotes = false })

                    showSettings -> SettingsScreen(
                        settings = obsidianSettings,
                        dailyStats = dailyStatsStore.loadToday(),
                        dailyStatsStore = dailyStatsStore,
                        onReconcileNow = ::reconcileTasksDoneFromNotes,
                        onDeleteOlderNotes = ::deleteOlderNotesFromNotes,
                        lastReconcile = lastReconcile,
                        onPickVault = { vaultPickerLauncher.launch(null) },
                        onPickTemplate = { templatePickerLauncher.launch(arrayOf("text/*", "text/markdown", "application/octet-stream")) },
                        onAddTile = ::requestAddDailyNoteTile,
                        onViewLogs = { showLogs = true },
                        onSettingsChange = { s ->
                            logSettingsChange(obsidianSettings, s)
                            obsidianSettings = s
                            settingsStore.save(s)
                        },
                        batteryExempt = batteryExempt,
                        onAllowBattery = ::requestBatteryExemption,
                        onTestUnlock = { GuardService.simulateUnlock(this) },
                        onOpenQuotes = { showQuotes = true },
                    )

                    earlyEnd -> {
                        val session = guardState.session
                        if (session != null) {
                            EarlyEndScreen(
                                session = session,
                                task = guardState.selectedTask?.raw,
                                onStartAnother = { reflection ->
                                    GuardService.appendSessionDone(this, reflection)
                                    GuardService.end(this)
                                    GuardService.simulateUnlock(this)
                                    earlyEnd = false
                                    refresh()
                                },
                                onTaskFinished = {
                                    if (guardState.selectedTask == null) return@EarlyEndScreen
                                    GuardService.completeTask(this)
                                },
                                onDone = { reflection ->
                                    GuardService.appendSessionDone(this, reflection)
                                    GuardService.endAndLock(this)
                                    earlyEnd = false
                                    refresh()
                                },
                            )
                        } else {
                            earlyEnd = false
                            MainContent()
                        }
                    }

                    fallback == GuardService.EXTRA_SHOW_REASON_TIME -> ReasonTimeScreen(
                        onStart = { reason, minutes, addAsTask, lockIn ->
                            GuardService.startSession(
                                this,
                                reason,
                                minutes,
                                addAsTask = addAsTask,
                                lockIn = lockIn,
                            )
                            fallback = null
                            refresh()
                        },
                    onBack = { fallback = null },
                )

                    fallback == GuardService.EXTRA_SHOW_EXPIRY -> {
                        val completed = guardState.completedSession
                        val session = guardState.session
                        when {
                            completed != null -> DoneScreen(
                                session = completed,
                                task = guardState.selectedTask?.raw,
                                onTaskFinished = {
                                    if (guardState.selectedTask == null) return@DoneScreen
                                    GuardService.completeTask(this)
                                },
                                onDone = { reflection ->
                                    GuardService.appendSessionDone(this, reflection)
                                    GuardService.end(this)
                                    GuardService.simulateUnlock(this)
                                    fallback = null
                                    refresh()
                                },
                            )

                            session != null -> ExpiryScreen(
                                session = session,
                                now = System.currentTimeMillis(),
                                extensionsTodayCount = dailyStatsStore.loadToday().extensionsCount,
                                extensionsTodayMinutes = dailyStatsStore.loadToday().extensionsMinutes,
                                task = guardState.selectedTask?.raw,
                                onTaskFinished = {
                                    if (guardState.selectedTask == null) return@ExpiryScreen
                                    GuardService.completeTask(this)
                                },
                                onDone = { reflection ->
                                    GuardService.appendSessionDone(this, reflection)
                                    GuardService.endAndLock(this)
                                    fallback = null
                                    refresh()
                                },
                                onStartAnother = { reflection ->
                                    GuardService.appendSessionDone(this, reflection)
                                    GuardService.end(this)
                                    GuardService.simulateUnlock(this)
                                    fallback = null
                                    refresh()
                                },
                                onExtend = { reason, minutes ->
                                    GuardService.extend(this, reason, minutes)
                                    fallback = null
                                    refresh()
                                },
                            )

                            else -> {
                                fallback = null
                                MainContent()
                            }
                        }
                    }

                    else -> MainContent()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        fallbackFrom(intent)?.let { fallback = it }
    }

    private fun fallbackFrom(intent: Intent?): String? = when {
        intent?.getBooleanExtra(GuardService.EXTRA_SHOW_REASON_TIME, false) == true ->
            GuardService.EXTRA_SHOW_REASON_TIME
        intent?.getBooleanExtra(GuardService.EXTRA_SHOW_EXPIRY, false) == true ->
            GuardService.EXTRA_SHOW_EXPIRY
        else -> null
    }

    /** Android 13+ system prompt; the user must approve, and the call needs a foreground app. */
    private fun requestAddDailyNoteTile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val manager = getSystemService(StatusBarManager::class.java) ?: return
        manager.requestAddTileService(
            ComponentName(this, DailyNoteTileService::class.java),
            getString(R.string.tile_daily_note_label),
            Icon.createWithResource(this, R.drawable.ic_tile_daily_note),
            mainExecutor,
        ) { result ->
            val message = when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Daily note tile added"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Daily note tile is already added"
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> "Daily note tile not added"
                else -> "Could not add the daily note tile"
            }
            TydlLog.i(LogTag.SETTINGS, "tile add: $message")
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    @Composable
    private fun MainContent() {
        var daysWindow by remember { mutableStateOf(7) }
        val history = remember(statsRefresh, daysWindow, guardState, obsidianSettings.rolloverHour) {
            dailyStatsStore.loadRecent(daysWindow)
        }
        MainScreen(
            state = guardState,
            lastUnlockAt = lastUnlockAt,
            overlayGranted = overlayGranted,
            notificationsGranted = notificationsGranted,
            deviceAdminGranted = deviceAdminGranted,
            statsHistory = history,
            daysWindow = daysWindow,
            statsEnabled = obsidianSettings.dailyStatsEnabled,
            habitGraphEnabled = obsidianSettings.habitGraphEnabled,
            onPause = { minutes, reason ->
                GuardService.pause(this, minutes)
                GuardService.appendReflection(this, Reflections.pause(minutes, reason))
                refresh()
            },
            onResume = {
                GuardService.resume(this)
                refresh()
            },
            onAllowOverlay = ::openOverlaySettings,
            onAllowNotifications = {
                if (Build.VERSION.SDK_INT >= 33) {
                    requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onAllowDeviceAdmin = ::openDeviceAdminSettings,
            onEndEarly = { earlyEnd = true },
            onOpenSettings = { showSettings = true },
            onDaysWindowChange = { daysWindow = it },
        )
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val store = GuardStore(this)
        guardState = store.load()
        lastUnlockAt = store.loadLastUnlock()
        obsidianSettings = settingsStore.load()
        overlayGranted = Settings.canDrawOverlays(this)
        notificationsGranted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        deviceAdminGranted = LockAdminReceiver.isActive(this)
        batteryExempt = getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(packageName)
        statsRefresh++
    }

    /** Discrete settings only: the filename field fires per keystroke, so it stays out of the log. */
    private fun logSettingsChange(old: TydlSettings, new: TydlSettings) {
        if (old.rolloverHour != new.rolloverHour) {
            TydlLog.i(LogTag.SETTINGS, "rollover hour = ${new.rolloverHour}")
        }
        if (old.taskGate != new.taskGate) {
            TydlLog.i(LogTag.SETTINGS, "task gate = ${new.taskGate}")
        }
        if (old.randomButtonEnabled != new.randomButtonEnabled) {
            TydlLog.i(LogTag.SETTINGS, "random button = ${new.randomButtonEnabled}")
        }
        if (old.dailyStatsRetentionDays != new.dailyStatsRetentionDays) {
            TydlLog.i(LogTag.SETTINGS, "daily stats retention = ${new.dailyStatsRetentionDays?.toString() ?: "off"}")
        }
    }

    /**
     * Reconciles Obsidian-owned stats from daily notes, off the main thread (note reads go
     * through the storage provider), then shows the result in settings.
     */
    private fun reconcileTasksDoneFromNotes() {
        lifecycleScope.launch(Dispatchers.IO) {
            val summary = reconcileTasksDoneFromNotesNow()
            withContext(Dispatchers.Main) { lastReconcile = summary }
        }
    }

    private fun deleteOlderNotesFromNotes() {
        lifecycleScope.launch(Dispatchers.IO) {
            val summary = deleteOlderNotesFromNotesNow()
            withContext(Dispatchers.Main) { lastReconcile = summary }
        }
    }

    /** Does the delete work; called on the IO thread because it reads notes. */
    private fun deleteOlderNotesFromNotesNow(): String {
        val settings = settingsStore.load()
        val today = TydlDay.of(System.currentTimeMillis(), settings.rolloverHour)
        val result = io.github.serabin1.tydl.domain.obsidian.ObsidianStatsReconciliation(
            vault = obsidianVault,
            store = dailyStatsStore,
        ).deleteOlderNotes(today = today, retentionDays = settings.dailyStatsRetentionDays)
        return result.fold(
            onSuccess = { summary -> "Deleted ${summary.deletedNotes} note(s), ${summary.deletedDates.size} stat(s)" },
            onFailure = { e -> "Delete failed: ${e.message ?: "unknown"}" },
        )
    }

    /** Does the reconcile work; called on the IO thread because it reads notes. */
    private fun reconcileTasksDoneFromNotesNow(): String {
        val settings = settingsStore.load()
        if (!settings.dailyStatsEnabled) return "No days needed reconciliation"
        val today = TydlDay.of(System.currentTimeMillis(), settings.rolloverHour)
        val result = io.github.serabin1.tydl.domain.obsidian.ObsidianStatsReconciliation(
            vault = obsidianVault,
            store = dailyStatsStore,
        ).reconcile(today = today, windowDays = settings.dailyStatsRetentionDays)

        return result.fold(
            onSuccess = { summary ->
                if (summary.replaced == 0) "No days needed reconciliation"
                else "Reconciled ${summary.replaced} day(s): ${summary.reconciledDates.joinToString(", ")}"
            },
            onFailure = { e ->
                TydlLog.w(LogTag.SERVICE, "Obsidian stats reconciliation failed", e)
                "Reconciliation failed: ${e.message ?: "unknown error"}"
            },
        )
    }

    private fun shareLogs(entries: List<LogEntry>) {
        val text = entries.asReversed().joinToString("\n") { LogFormat.line(it) }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Tydl logs")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, "Share Tydl logs"))
    }

    private fun isGuardRunning(): Boolean = GuardService.isRunning()

    private fun openOverlaySettings() {
        startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName"),
            ),
        )
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName"),
            ),
        )
    }

    private fun openDeviceAdminSettings() {
        try {
            startActivity(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, LockAdminReceiver.componentName(this@MainActivity))
                    putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Tydl needs device admin so \"I'm done\" can lock your screen.",
                    )
                },
            )
        } catch (e: ActivityNotFoundException) {
            openAppSettings()
        }
    }

    private fun requestBatteryExemption() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName"),
                ),
            )
        } catch (e: ActivityNotFoundException) {
            openAppSettings()
        }
    }
}

@Composable
private fun MainScreen(
    state: GuardState,
    lastUnlockAt: Long,
    overlayGranted: Boolean,
    notificationsGranted: Boolean,
    deviceAdminGranted: Boolean,
    statsHistory: List<DailyStats>,
    daysWindow: Int,
    statsEnabled: Boolean,
    habitGraphEnabled: Boolean,
    onPause: (Int, String) -> Unit,
    onResume: () -> Unit,
    onAllowOverlay: () -> Unit,
    onAllowNotifications: () -> Unit,
    onAllowDeviceAdmin: () -> Unit,
    onEndEarly: () -> Unit,
    onOpenSettings: () -> Unit,
    onDaysWindowChange: (Int) -> Unit,
) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current
    val session = state.session

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }

    var pauseMinutesText by remember { mutableStateOf("") }
    var pauseReason by remember { mutableStateOf("") }
    var pausePanelOpen by remember { mutableStateOf(false) }
    val pauseMinutes = pauseMinutesText.toIntOrNull()
    val pauseReasonAccepted = Reasons.typed(pauseReason)
    val pauseValid = pauseMinutes != null && pauseMinutes in 1..180 && pauseReasonAccepted != null

    val sessionTitle: String
    val sessionDetail: String
    when {
        state.isPaused(now) -> {
            val until = DateFormat.getTimeFormat(context).format(Date(state.pausedUntil))
            sessionTitle = "Paused"
            sessionDetail = "No prompts until $until."
        }

        session == null -> {
            sessionTitle = "Guarding"
            sessionDetail = "You'll be asked for a reason on your next unlock."
        }

        session.isOverrun(now) -> {
            sessionTitle = "\u201C${session.reason}\u201D"
            sessionDetail = "${session.elapsedMinutes(now)} min in — time's up."
        }

        else -> {
            sessionTitle = "\u201C${session.reason}\u201D"
            sessionDetail = "${session.remainingMinutes(now)} min left."
        }
    }

    val streak = Streak.compute(statsHistory)
    val habitBars = if (habitGraphEnabled) HabitInsights.habitGraphBars(statsHistory) else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(32.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(
                    text = "DAILY STATS",
                    style = MaterialTheme.typography.labelLarge,
                    letterSpacing = 4.sp,
                    color = Tide,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "How your digital day is going.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Mist,
                )
            }
            TextButton(onClick = onOpenSettings) { Text("⚙", color = Tide, fontSize = 20.sp) }
        }

        if (statsEnabled) {
            val todayTasks = statsHistory.lastOrNull()?.tasksDone ?: 0
            val yesterdayTasks = if (statsHistory.size >= 2) statsHistory[statsHistory.size - 2].tasksDone else 0
            StreakCircle(
                streak = streak,
                todayTasks = todayTasks,
                yesterdayTasks = yesterdayTasks,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }

        Spacer(Modifier.height(20.dp))

        if (statsEnabled && statsHistory.isNotEmpty()) {
            StatsDashboard(history = statsHistory, daysWindow = daysWindow, onDaysWindowChange = onDaysWindowChange)
        } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, Edge),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Daily stats are off", style = MaterialTheme.typography.titleSmall, color = Foam)
                    Spacer(Modifier.height(4.dp))
                    Text("Enable them in settings to see trends and charts.", style = MaterialTheme.typography.bodySmall, color = Mist)
                }
            }
        }

        if (statsEnabled && habitBars != null) {
            HabitGraphCard(bars = habitBars)
        }

        Spacer(Modifier.height(24.dp))
        Text(
            text = "CURRENT SESSION",
            style = MaterialTheme.typography.labelSmall,
            letterSpacing = 3.sp,
            color = Mist,
        )
        Spacer(Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 100.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = sessionTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Foam,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(text = sessionDetail, style = MaterialTheme.typography.bodyMedium, color = Mist)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Last unlock: ${RelativeTime.describe(now, lastUnlockAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Mist,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        if (session != null && !state.isPaused(now)) {
            OutlinedButton(
                onClick = onEndEarly,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("End session early") }
            Spacer(Modifier.height(8.dp))
        }

        if (state.isPaused(now)) {
            OutlinedButton(
                onClick = onResume,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Resume the guard") }
        } else if (pausePanelOpen) {
            OutlinedTextField(
                value = pauseMinutesText,
                onValueChange = { pauseMinutesText = it.filter(Char::isDigit).take(3) },
                label = { Text("Minutes") },
                placeholder = { Text("Up to 180 min") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = pauseReason,
                onValueChange = { pauseReason = it },
                label = { Text("Reason (required)") },
                placeholder = { Text("At least ${Reasons.MIN_WORDS} words...") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val m = pauseMinutes ?: return@OutlinedButton
                    val r = pauseReasonAccepted ?: return@OutlinedButton
                    onPause(m, r)
                    pauseMinutesText = ""
                    pauseReason = ""
                    pausePanelOpen = false
                },
                enabled = pauseValid,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Pause the guard") }
        } else {
            OutlinedButton(
                onClick = { pausePanelOpen = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Pause") }
        }

        if (!overlayGranted || !notificationsGranted || !deviceAdminGranted) {
            Spacer(Modifier.height(28.dp))
            Text(
                text = "SETUP",
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 3.sp,
                color = Mist,
            )
            Spacer(Modifier.height(8.dp))
            if (!overlayGranted) {
                SetupCard(
                    title = "Display over other apps",
                    body = "Without this, Tydl can only nag you with a notification instead of showing the prompt on top of whatever you opened.",
                    action = "Allow",
                    onClick = onAllowOverlay,
                )
                Spacer(Modifier.height(10.dp))
            }
            if (!notificationsGranted) {
                SetupCard(
                    title = "Notifications",
                    body = "The guard needs a visible notification to keep running in the background.",
                    action = "Allow",
                    onClick = onAllowNotifications,
                )
                Spacer(Modifier.height(10.dp))
            }
            if (!deviceAdminGranted) {
                SetupCard(
                    title = "Device admin",
                    body = "Required for \"I'm done\" to lock your screen. Without it, Tydl can end the session but cannot turn the screen off.",
                    action = "Allow",
                    onClick = onAllowDeviceAdmin,
                )
            }
        }

        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun StreakCircle(
    streak: Int,
    todayTasks: Int,
    yesterdayTasks: Int,
    modifier: Modifier = Modifier,
) {
    val level by animateFloatAsState(
        targetValue = if (yesterdayTasks > 0) todayTasks.coerceAtMost(yesterdayTasks) / yesterdayTasks.toFloat() else 0f,
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
    )

    Box(
        modifier = modifier.size(100.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier.size(72.dp),
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = min(size.width, size.height) / 2f
            val trackWidth = 8f

            // Faint background track (no fill color — circle only)
            drawArc(
                color = Mist.copy(alpha = 0.5f),
                startAngle = 270f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(cx - radius, cy - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = trackWidth),
            )

            // Water fill arc — sweeps up from the bottom based on level
            val sweepAngle = 360f * level
            if (sweepAngle > 0) {
                drawArc(
                    color = Tide.copy(alpha = 0.6f),
                    startAngle = 270f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(cx - radius, cy - radius),
                    size = Size(radius * 2, radius * 2),
                    style = Stroke(width = trackWidth),
                )
            }
        }

        Text(
            text = streak.toString(),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
            ),
            color = Foam,
        )
    }
}

@Composable
private fun HabitGraphCard(bars: HabitGraphBars) {
    var reason by remember { mutableStateOf<String?>(null) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("HABIT GRAPH", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
            Spacer(Modifier.height(12.dp))
            HabitBar(
                label = "PEAK",
                hours = bars.peakLabel,
                fill = if (bars.hasCheckOffs) Alarm else Mist,
                textColor = Edge,
                onClick = { bars.peakReason?.let { reason = it } },
            )
            Spacer(Modifier.height(10.dp))
            HabitBar(
                label = "DEAD",
                hours = bars.deadLabel,
                fill = Edge,
                textColor = Foam,
                onClick = { bars.deadReason?.let { reason = it } },
            )
        }
    }
    reason?.let { r ->
        AlertDialog(
            onDismissRequest = { reason = null },
            confirmButton = { TextButton(onClick = { reason = null }) { Text("OK") } },
            text = { Text(r) },
        )
    }
}

/** One full-width bar with its hours written inside, so nothing has to fit 24 hour labels. */
@Composable
private fun HabitBar(label: String, hours: String, fill: Color, textColor: Color, onClick: () -> Unit = {}) {
    Text(label, style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp, color = Mist)
    Spacer(Modifier.height(4.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(onClick = onClick)
            .background(fill, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = hours,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleSmall,
            color = textColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StatsDashboard(
    history: List<DailyStats>,
    daysWindow: Int,
    onDaysWindowChange: (Int) -> Unit,
) {
    val today = history.last()
    val tasks = StatsHistory.metricSummary(history) { it.tasksDone.toDouble() }
    val sleep = StatsHistory.metricSummaryNullable(history) { it.sleepDurationHours() }
    val sleepDisplay = StatsHistory.sleepDisplaySummary(history)
    val minutes = StatsHistory.metricSummary(history) { it.totalMinutes.toDouble() }
    val sessions = StatsHistory.metricSummary(history) { it.sessions.toDouble() }
    val unlocks = StatsHistory.metricSummary(history) { it.unlocks.toDouble() }
    val extensions = StatsHistory.metricSummary(history) { it.extensionsCount.toDouble() }

    Text("TODAY", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard("Tasks done", today.tasksDone.toString(), trendLabel(tasks), trendColor(tasks.trend), Modifier.weight(1f))
        StatCard(
            "Sleep",
            sleepDisplay.sleepHours?.let { formatHours(it) } ?: "—",
            sleepTrendLabel(sleepDisplay),
            trendColor(sleepDisplay.trend),
            Modifier.weight(1f)
        )
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard("Focus time", formatMinutes(today.totalMinutes), trendLabel(minutes), trendColor(minutes.trend), Modifier.weight(1f))
        StatCard("Sessions", today.sessions.toString(), trendLabel(sessions), trendColor(sessions.trend), Modifier.weight(1f))
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard("Unlocks", today.unlocks.toString(), trendLabel(unlocks), trendColor(unlocks.trend), Modifier.weight(1f))
        StatCard("Extensions", today.extensionsCount.toString(), trendLabel(extensions), trendColor(extensions.trend), Modifier.weight(1f))
    }

    Spacer(Modifier.height(20.dp))
    Text("${daysWindow}-DAY TRENDS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))
    DaysWindowToggle(selected = daysWindow, onSelect = onDaysWindowChange)
    Spacer(Modifier.height(12.dp))
    TrendSummaryCard(tasks = tasks, sleep = sleep, minutes = minutes, daysWindow = daysWindow)

    Spacer(Modifier.height(12.dp))
    ChartCard("Tasks done", history.map { it.date.value }, tasks.values, Tide, " tasks")
    Spacer(Modifier.height(10.dp))
    ChartCard("Sleep", history.map { it.date.value }, sleep.values.map { it ?: 0.0 }, Color(0xFF8AB4F8), "h")
    Spacer(Modifier.height(10.dp))
    ChartCard("Focus minutes", history.map { it.date.value }, minutes.values, Color(0xFFF2B8A2), "m")
    Spacer(Modifier.height(10.dp))
    ChartCard("Unlocks", history.map { it.date.value }, unlocks.values, Color(0xFFB8C4FF), " unlocks")

    Spacer(Modifier.height(20.dp))
    Text("RECENT DAYS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))
    history.asReversed().forEach { day ->
        DayRow(day)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun StatCard(label: String, value: String, trend: String, trendTint: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = modifier,
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Mist)
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = Foam)
            Spacer(Modifier.height(4.dp))
            Text(trend, style = MaterialTheme.typography.labelSmall, color = trendTint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TrendSummaryCard(
    tasks: MetricSummary,
    sleep: NullableMetricSummary,
    minutes: MetricSummary,
    daysWindow: Int,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("${daysWindow}-day average", style = MaterialTheme.typography.titleSmall, color = Foam)
            Spacer(Modifier.height(8.dp))
            Text(
                "${daysWindow}d avg: ${"%.1f".format(tasks.average)} tasks • ${sleep.average?.let { "%.1f".format(it) + "h sleep" } ?: "sleep n/a"} • ${formatMinutesFromDouble(minutes.average)} focus",
                style = MaterialTheme.typography.bodyMedium,
                color = Mist,
            )
        }
    }
}

@Composable
private fun ChartCard(title: String, labels: List<String>, values: List<Double>, barColor: Color, suffix: String) {
    var touchedIndex by remember { mutableStateOf<Int?>(null) }
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Foam)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(120.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                values.forEachIndexed { i, v ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        val h = ((v / max).toFloat().coerceIn(0f, 1f) * 92).dp
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(h.coerceAtLeast(if (v > 0.0) 4.dp else 2.dp))
                                .background(if (v > 0.0) barColor else Edge, RoundedCornerShape(6.dp))
                                .clickable { touchedIndex = i },
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(labels.getOrNull(i)?.takeLast(2) ?: "", style = MaterialTheme.typography.labelSmall, color = Mist)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            touchedIndex?.let { i ->
                val v = values.getOrNull(i) ?: 0.0
                if (v > 0) {
                    val displayValue = when {
                        title == "Focus minutes" -> formatMinutesFromDouble(v)
                        title == "Sleep" -> formatHoursAsHm(v)
                        else -> formatValue(v, suffix)
                    }
                    Text("${labels.getOrNull(i)?.takeLast(2) ?: i}: $displayValue",
                        style = MaterialTheme.typography.bodySmall, color = Foam, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Last ${values.size} days", style = MaterialTheme.typography.labelSmall, color = Mist)
        }
    }
}

private fun formatValue(v: Double, suffix: String): String {
    val num = when (suffix.trim()) {
        "h" -> "%.1f".format(v)
        else -> if (v % 1.0 == 0.0) "%.0f".format(v) else "%.1f".format(v)
    }
    return "$num$suffix"
}

@Composable
private fun DayRow(day: DailyStats) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(day.date.value, style = MaterialTheme.typography.bodyMedium, color = Foam, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${day.tasksDone} tasks • ${formatMinutes(day.totalMinutes)} • ${day.sessions} sessions",
                    style = MaterialTheme.typography.bodySmall,
                    color = Mist,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(day.sleepDurationHours()?.let { formatHours(it) } ?: "no sleep", style = MaterialTheme.typography.bodySmall, color = Tide)
                Text("${day.unlocks} unlocks", style = MaterialTheme.typography.labelSmall, color = Mist)
            }
        }
    }
}

private fun trendLabel(summary: MetricSummary): String {
    val delta = summary.delta ?: return arrow(summary.trend)
    return "${arrow(summary.trend)} ${formatDelta(delta, "")}"
}

private fun sleepTrendLabel(summary: NullableMetricSummary): String {
    val delta = summary.delta ?: return if (summary.latest == null) "—" else arrow(summary.trend)
    return "${arrow(summary.trend)} ${formatDelta(delta, "h")}"
}

private fun sleepTrendLabel(summary: SleepDisplaySummary): String {
    val delta = summary.delta ?: return if (summary.sleepHours == null) "—" else arrow(summary.trend)
    return "${arrow(summary.trend)} ${formatDelta(delta, "h")}"
}

private fun arrow(trend: Trend): String = when (trend) {
    Trend.UP -> "↑"
    Trend.DOWN -> "↓"
    Trend.FLAT -> "→"
}

private fun trendColor(trend: Trend): Color = when (trend) {
    Trend.UP -> Tide
    Trend.DOWN -> Color(0xFFF2B8A2)
    Trend.FLAT -> Mist
}

private fun formatDelta(delta: Double?, unit: String): String {
    val d = delta ?: return "—"
    val sign = if (d > 0) "+" else ""
    val value = when (unit) {
        "h" -> "%.1f".format(d)
        else -> if (d % 1.0 == 0.0) "%.0f".format(d) else "%.1f".format(d)
    }
    return "$sign$value$unit"
}

private fun formatMinutes(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

private fun formatMinutesFromDouble(minutes: Double): String {
    val totalMinutes = Math.round(minutes).toInt()
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

private fun formatHours(hours: Double): String = "%.1fh".format(hours)

private fun formatHoursAsHm(hours: Double): String {
    val totalMinutes = Math.round(hours * 60).toInt()
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

@Composable
private fun DaysWindowToggle(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        ToggleSegment(label = "7d", selected = selected == 7, onClick = { onSelect(7) })
    }
}

/** Settings counterpart to [DaysWindowToggle]: off keeps every day, 7d/14d prune older ones. */
@Composable
private fun StatsRetentionToggle(
    selected: Int?,
    onSelect: (Int?) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        ToggleSegment(label = "Off", selected = selected == null, onClick = { onSelect(null) })
        Spacer(Modifier.width(4.dp))
        ToggleSegment(label = "7d", selected = selected == 7, onClick = { onSelect(7) })
    }
}

@Composable
private fun RowScope.ToggleSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .weight(1f)
            .height(40.dp)
            .background(if (selected) Tide else MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .border(if (selected) BorderStroke(0.dp, Tide) else BorderStroke(1.dp, Edge), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = if (selected) Foam else Mist)
    }
}

@Composable
private fun SettingsScreen(
    settings: TydlSettings,
    dailyStats: DailyStats,
    dailyStatsStore: DailyStatsStore,
    onReconcileNow: () -> Unit,
    onDeleteOlderNotes: () -> Unit,
    lastReconcile: String?,
    onPickVault: () -> Unit,
    onPickTemplate: () -> Unit,
    onAddTile: () -> Unit,
    onViewLogs: () -> Unit,
    onSettingsChange: (TydlSettings) -> Unit,
    batteryExempt: Boolean,
    onAllowBattery: () -> Unit,
    onTestUnlock: () -> Unit,
    onOpenQuotes: () -> Unit,
) {
    var radiusText by remember { mutableStateOf(settings.radiusMeters.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("SETTINGS", style = MaterialTheme.typography.labelLarge, letterSpacing = 4.sp, color = Tide)
        Spacer(Modifier.height(24.dp))

        Text("OBSIDIAN", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
        Spacer(Modifier.height(8.dp))
        SetupCard(
            title = "Daily notes folder",
            body = settings.vaultUri ?: "Not selected",
            action = "Choose",
            onClick = onPickVault,
        )
        Spacer(Modifier.height(10.dp))
        SetupCard(
            title = "Template file",
            body = settings.templateUri ?: "Not selected",
            action = "Choose",
            onClick = onPickTemplate,
        )
        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = settings.filenameFormat,
            onValueChange = { onSettingsChange(settings.copy(filenameFormat = it.ifBlank { TydlSettings.DEFAULT_FILENAME_FORMAT })) },
            label = { Text("Daily note filename format") },
            supportingText = { Text("Example: DD-MM-YYYY") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = settings.rolloverHour.toString(),
            onValueChange = { v ->
                val h = v.filter(Char::isDigit).toIntOrNull()?.coerceIn(0, 23) ?: settings.rolloverHour
                onSettingsChange(settings.copy(rolloverHour = h))
            },
            label = { Text("Rollover hour (0-23)") },
            supportingText = { Text("New day starts at this hour, e.g. 4 = 4 AM") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SetupCard(
                title = "Daily note tile",
                body = "Open today's note from Quick Settings, using Tydl's rollover hour.",
                action = "Add tile",
                onClick = onAddTile,
            )
            Spacer(Modifier.height(16.dp))
        }

        Text("TASK GATE", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
        Spacer(Modifier.height(8.dp))
        io.github.serabin1.tydl.domain.obsidian.TaskGate.entries.forEach { gate ->
            val selected = settings.taskGate == gate
            OutlinedButton(
                onClick = { onSettingsChange(settings.copy(taskGate = gate)) },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (selected) Tide else Edge),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            ) {
                val label = when (gate) {
                    io.github.serabin1.tydl.domain.obsidian.TaskGate.HARD -> "Hard — routine mandatory"
                    io.github.serabin1.tydl.domain.obsidian.TaskGate.SOFT -> "Soft — backlog only"
                    io.github.serabin1.tydl.domain.obsidian.TaskGate.MIXED -> "Mixed — 1 routine, 2 backlog"
                }
                Text(label, color = if (selected) Tide else Mist)
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = settings.randomButtonEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(randomButtonEnabled = it)) },
            )
            Column {
                Text("Random button", style = MaterialTheme.typography.bodyMedium, color = Foam)
                Text("Shuffle the four tasks on the R&T screen", style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }

        Spacer(Modifier.height(32.dp))
        Text("BEHAVIOUR", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = settings.awayModeEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(awayModeEnabled = it)) },
            )
            Column {
                Text("Away mode", style = MaterialTheme.typography.bodyMedium, color = Foam)
                Text("Silent when outside home radius", style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }
        Spacer(Modifier.height(8.dp))

        if (settings.awayModeEnabled) {
            SetupCard(
                title = "Set home to current location",
                body = "Location capture is not wired yet; it ships with Away mode. The radius below is saved.",
                action = "Set",
                onClick = { /* location picking handled by Away mode; stubbed for now */ },
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = radiusText,
                onValueChange = { v ->
                    radiusText = v.filter(Char::isDigit)
                    val r = radiusText.toIntOrNull()
                    if (r != null && r in 50..5000) onSettingsChange(settings.copy(radiusMeters = r))
                },
                label = { Text("Away radius (meters)") },
                supportingText = { Text("Hysteresis: ~300 m in, ~400 m out") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = settings.dailyStatsEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(dailyStatsEnabled = it)) },
            )
            Column {
                Text("Daily stats", style = MaterialTheme.typography.bodyMedium, color = Foam)
                Text("Per-day usage record stored on device", style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = settings.sleepTrackingEnabled,
                enabled = settings.dailyStatsEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(sleepTrackingEnabled = it)) },
            )
            Column {
                Text("Sleep tracking", style = MaterialTheme.typography.bodyMedium, color = Foam)
                Text("Detects sleep from screen-off gaps", style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }

        Spacer(Modifier.height(8.dp))

        Text("PRODUCTIVITY REMINDERS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = settings.behindScheduleEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(behindScheduleEnabled = it)) },
            )
            Column {
                Text("Behind at this time", style = MaterialTheme.typography.bodyMedium, color = Foam)
                Text("Fires when the hour's task check-offs fall behind yesterday", style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = settings.deadSlotsEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(deadSlotsEnabled = it)) },
            )
            Column {
                Text("Dead slot reminders", style = MaterialTheme.typography.bodyMedium, color = Foam)
                Text("Fires for hours with no task check-offs", style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = settings.goodCallEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(goodCallEnabled = it)) },
            )
            Column {
                Text("Good-call recognition", style = MaterialTheme.typography.bodyMedium, color = Foam)
                Text("A task session started inside a dead hour", style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = settings.endOfDaySummaryEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(endOfDaySummaryEnabled = it)) },
            )
            Column {
                Text("End-of-day summary", style = MaterialTheme.typography.bodyMedium, color = Foam)
                Text("Summary on rollover: today vs yesterday", style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = settings.quotesEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(quotesEnabled = it)) },
            )
            Column {
                Text("Quotes", style = MaterialTheme.typography.bodyMedium, color = Foam)
                Text("Sends a random quote notification when a break session starts", style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onOpenQuotes) { Text("Manage quotes", color = Tide) }

        Spacer(Modifier.height(8.dp))

        Text("HABIT INSIGHTS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = settings.streakEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(streakEnabled = it)) },
            )
            Column {
                Text("Streak", style = MaterialTheme.typography.bodyMedium, color = Foam)
                Text("Consecutive days with tasks done", style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = settings.habitGraphEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(habitGraphEnabled = it)) },
            )
            Column {
                Text("Habit graph", style = MaterialTheme.typography.bodyMedium, color = Foam)
                Text("Mini bar chart of task check-offs per hour", style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }

        Spacer(Modifier.height(24.dp))

        if (settings.dailyStatsEnabled) {
            Text("DAILY STATS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
            Spacer(Modifier.height(8.dp))

            Text("Auto-delete stats older than", style = MaterialTheme.typography.bodySmall, color = Mist)
            Spacer(Modifier.height(8.dp))
            StatsRetentionToggle(
                selected = settings.dailyStatsRetentionDays,
                onSelect = { days -> onSettingsChange(settings.copy(dailyStatsRetentionDays = days)) },
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onDeleteOlderNotes,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Delete Older Notes")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onReconcileNow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Reconcile now")
            }
            lastReconcile?.let { reconcile ->
                Spacer(Modifier.height(4.dp))
                Text(reconcile, style = MaterialTheme.typography.bodySmall, color = Mist)
            }
            Spacer(Modifier.height(16.dp))
        }

        Text("DIAGNOSTICS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
        Spacer(Modifier.height(8.dp))
        SetupCard(
            title = "View logs",
            body = "Every decision Tydl made: unlocks, rollovers, prompts, and errors.",
            action = "View",
            onClick = onViewLogs,
        )
        Spacer(Modifier.height(10.dp))
        if (!batteryExempt) {
            SetupCard(
                title = "Battery optimization",
                body = "Your phone is allowed to freeze Tydl to save power. Exempting it keeps the " +
                    "unlock guard alive.",
                action = "Allow",
                onClick = onAllowBattery,
            )
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onTestUnlock,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Test the unlock prompt")
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun SetupCard(
    title: String,
    body: String,
    action: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Edge),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = Foam,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = Mist,
            )
            TextButton(onClick = onClick) {
                Text(action, color = Tide)
            }
        }
    }
}
