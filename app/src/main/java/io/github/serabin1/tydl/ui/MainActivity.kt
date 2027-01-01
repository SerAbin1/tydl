package io.github.serabin1.tydl.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.StatusBarManager
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import io.github.serabin1.tydl.R
import io.github.serabin1.tydl.data.DailyStatsStore
import io.github.serabin1.tydl.data.GuardStore
import io.github.serabin1.tydl.data.ObsidianVault
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.data.TydlSettingsStore
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.LeisureTime
import io.github.serabin1.tydl.domain.SessionSoundMoment
import io.github.serabin1.tydl.domain.Streak
import io.github.serabin1.tydl.domain.TydlDay
import io.github.serabin1.tydl.domain.log.LogEntry
import io.github.serabin1.tydl.domain.log.LogFormat
import io.github.serabin1.tydl.domain.log.LogTag
import io.github.serabin1.tydl.guard.GuardActions
import io.github.serabin1.tydl.guard.LockAdminReceiver
import io.github.serabin1.tydl.guard.StreakReminderAlarms
import io.github.serabin1.tydl.log.TydlLog
import io.github.serabin1.tydl.tile.DailyNoteTileService
import io.github.serabin1.tydl.ui.theme.TydlTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val STREAK_HISTORY_DAYS = 7

/**
 * Not a settings screen in v0.1: status, the pause escape hatch, permissions the guard cannot
 * work without, and the diagnostics needed to make unlock detection trustworthy on OEM ROMs.
 */
class MainActivity : ComponentActivity() {
    private var guardState by mutableStateOf(GuardState())
    private var lastUnlockAt by mutableLongStateOf(0L)
    private var overlayGranted by mutableStateOf(false)
    private var notificationsGranted by mutableStateOf(false)
    private var deviceAdminGranted by mutableStateOf(false)
    private var exactAlarmGranted by mutableStateOf(true)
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
    private var statsRefresh by mutableIntStateOf(0)
    private var lastReconcile by mutableStateOf<String?>(null)

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    private val vaultPickerLauncher =
        registerForActivityResult(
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

    private val templatePickerLauncher =
        registerForActivityResult(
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
        GuardActions.start(this)
        obsidianVault = ObsidianVault(this)
        settingsStore = TydlSettingsStore(this)
        obsidianSettings = settingsStore.load()
        dailyStatsStore = DailyStatsStore(this) { obsidianSettings.rolloverHour }
        StreakReminderAlarms(this).sync(obsidianSettings)
        fallback = fallbackFrom(intent)

        // Listen for guard state changes from the service (e.g., pause/resume)
        val guardPrefs = applicationContext.getSharedPreferences(GuardStore.PREFS, Context.MODE_PRIVATE)
        val guardPrefsListener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == GuardStore.KEY_STATE || key == GuardStore.KEY_LAST_UNLOCK) {
                    refresh()
                }
            }
        guardPrefs.registerOnSharedPreferenceChangeListener(guardPrefsListener)
        lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    guardPrefs.unregisterOnSharedPreferenceChangeListener(guardPrefsListener)
                }
            },
        )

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

                    showQuotes -> {
                        QuotesScreen(onBack = { showQuotes = false })
                    }

                    showSettings -> {
                        SettingsScreen(
                            settings = obsidianSettings,
                            onReconcileNow = ::reconcileTasksDoneFromNotes,
                            onDeleteOlderNotes = ::deleteOlderNotesFromNotes,
                            lastReconcile = lastReconcile,
                            onPickVault = { vaultPickerLauncher.launch(null) },
                            onPickTemplate = {
                                templatePickerLauncher.launch(
                                    arrayOf("text/*", "text/markdown", "application/octet-stream"),
                                )
                            },
                            onAddTile = ::requestAddDailyNoteTile,
                            onViewLogs = { showLogs = true },
                            onSettingsChange = { s ->
                                val old = obsidianSettings
                                logSettingsChange(old, s)
                                val wasAnySoundOn = old.anySessionSoundEnabled
                                val soundChanged =
                                    SessionSoundMoment.entries.any { old.soundFor(it) != s.soundFor(it) }
                                obsidianSettings = s
                                settingsStore.save(s)
                                // The exact-alarm permission must be granted by the user before the
                                // session-end clang can fire while the phone is off.
                                if (!wasAnySoundOn && s.anySessionSoundEnabled) {
                                    requestExactAlarmPermission()
                                }
                                if (soundChanged) {
                                    GuardActions.syncSoundAlarms(this)
                                }
                                if (old.streakEnabled != s.streakEnabled ||
                                    old.streakReminderEnabled != s.streakReminderEnabled ||
                                    old.streakReminderHour != s.streakReminderHour
                                ) {
                                    StreakReminderAlarms(this).sync(s)
                                }
                                if (!old.streakReminderEnabled && s.streakReminderEnabled) {
                                    if (Build.VERSION.SDK_INT >= 33 && !notificationsGranted) {
                                        requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            },
                            onStreakThresholdChange = ::changeStreakThreshold,
                            batteryExempt = batteryExempt,
                            onAllowBattery = ::requestBatteryExemption,
                            onTestUnlock = { GuardActions.simulateUnlock(this) },
                            onOpenQuotes = { showQuotes = true },
                        )
                    }

                    earlyEnd -> {
                        val session = guardState.session
                        if (session != null) {
                            EarlyEndScreen(
                                session = session,
                                task = guardState.selectedTask?.raw,
                                reflectionMinWords = obsidianSettings.reflectionMinWords,
                                onStartAnother = { reflection ->
                                    GuardActions.appendSessionDone(this, reflection)
                                    GuardActions.end(this)
                                    GuardActions.simulateUnlock(this)
                                    earlyEnd = false
                                    refresh()
                                },
                                onTaskFinished = {
                                    if (guardState.selectedTask == null) return@EarlyEndScreen
                                    GuardActions.completeTask(this)
                                },
                                onDone = { reflection ->
                                    GuardActions.appendSessionDone(this, reflection)
                                    GuardActions.endAndLock(this)
                                    earlyEnd = false
                                    refresh()
                                },
                            )
                        } else {
                            earlyEnd = false
                            MainContent()
                        }
                    }

                    fallback == GuardActions.EXTRA_SHOW_EXPIRY -> {
                        val completed = guardState.completedSession
                        val session = guardState.session
                        val nowMs = System.currentTimeMillis()
                        when {
                            completed != null -> {
                                DoneScreen(
                                    session = completed,
                                    task = guardState.selectedTask?.raw,
                                    reflectionMinWords = obsidianSettings.reflectionMinWords,
                                    onTaskFinished = {
                                        if (guardState.selectedTask == null) return@DoneScreen
                                        GuardActions.completeTask(this)
                                    },
                                    onDone = { reflection ->
                                        GuardActions.appendSessionDone(this, reflection)
                                        GuardActions.end(this)
                                        GuardActions.simulateUnlock(this)
                                        fallback = null
                                        refresh()
                                    },
                                )
                            }

                            // Visibility derives from state, not the tap: a refused extension
                            // leaves the session overrun, so the expiry stays; a successful
                            // one persists a future end and falls through to MainContent.
                            session != null && session.isOverrun(nowMs) -> {
                                val today = dailyStatsStore.loadToday()
                                val leisureAvailable =
                                    if (
                                        session.isBreakSession && obsidianSettings.leisureTimeEnabled &&
                                        obsidianSettings.dailyStatsEnabled
                                    ) {
                                        val carried = dailyStatsStore.leisureCarryInto(today.date)
                                        val leisureTime =
                                            LeisureTime.leisureTime(
                                                carriedOverMinutes = carried,
                                                earnedMinutes = today.leisureEarnedMinutes,
                                                leisureSessionMinutes = today.leisureSessionMinutes,
                                                carryOverEnabled = obsidianSettings.leisureCarryOverEnabled,
                                            )
                                        val elapsedMinutes = session.elapsedMinutes(nowMs)
                                        (leisureTime - elapsedMinutes).coerceAtLeast(0)
                                    } else {
                                        null
                                    }
                                ExpiryScreen(
                                    session = session,
                                    now = nowMs,
                                    task = guardState.selectedTask?.raw,
                                    leisureExtensionAvailableMinutes = leisureAvailable,
                                    onTaskFinished = {
                                        if (guardState.selectedTask == null) return@ExpiryScreen
                                        GuardActions.completeTask(this)
                                    },
                                    onDone = { reflection ->
                                        GuardActions.appendSessionDone(this, reflection)
                                        GuardActions.endAndLock(this)
                                        fallback = null
                                        refresh()
                                    },
                                    onStartAnother = { reflection ->
                                        GuardActions.appendSessionDone(this, reflection)
                                        GuardActions.end(this)
                                        GuardActions.simulateUnlock(this)
                                        fallback = null
                                        refresh()
                                    },
                                    onExtend = { reason, minutes ->
                                        GuardActions.extend(this, reason, minutes, maxMinutes = obsidianSettings.maxSessionMinutes)
                                    },
                                    maxMinutes = obsidianSettings.maxSessionMinutes,
                                    maxExtensions = obsidianSettings.maxExtensions,
                                    extensionReasonMinWords = obsidianSettings.extensionReasonMinWords,
                                    reflectionMinWords = obsidianSettings.reflectionMinWords,
                                )
                            }

                            else -> {
                                fallback = null
                                MainContent()
                            }
                        }
                    }

                    else -> {
                        MainContent()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        fallbackFrom(intent)?.let { fallback = it }
    }

    private fun fallbackFrom(intent: Intent?): String? =
        when {
            intent?.getBooleanExtra(GuardActions.EXTRA_SHOW_EXPIRY, false) == true -> {
                GuardActions.EXTRA_SHOW_EXPIRY
            }

            else -> {
                null
            }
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
            val message =
                when (result) {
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
        var daysWindow by remember { mutableIntStateOf(7) }
        val todayKey = TydlDay.key(System.currentTimeMillis(), obsidianSettings.rolloverHour)
        val (history, leisureCarriedOverMinutes) =
            remember(
                statsRefresh,
                daysWindow,
                guardState,
                obsidianSettings.rolloverHour,
                obsidianSettings.leisureCarryOverEnabled,
            ) {
                val h = dailyStatsStore.loadRecent(daysWindow)
                val carried = dailyStatsStore.leisureCarryInto(todayKey)
                h to carried
            }
        MainScreen(
            state = guardState,
            lastUnlockAt = lastUnlockAt,
            overlayGranted = overlayGranted,
            notificationsGranted = notificationsGranted,
            deviceAdminGranted = deviceAdminGranted,
            exactAlarmGranted = exactAlarmGranted,
            statsHistory = history,
            daysWindow = daysWindow,
            statsEnabled = obsidianSettings.dailyStatsEnabled,
            streakEnabled = obsidianSettings.streakEnabled,
            streakThreshold = obsidianSettings.streakThreshold,
            streakBaseline = obsidianSettings.streakBaseline,
            habitGraphEnabled = obsidianSettings.habitGraphEnabled,
            leisureTimeEnabled = obsidianSettings.leisureTimeEnabled,
            leisureCarryOverEnabled = obsidianSettings.leisureCarryOverEnabled,
            leisureCarriedOverMinutes = leisureCarriedOverMinutes,
            pauseReasonMinWords = obsidianSettings.pauseReasonMinWords,
            maxExtensions = obsidianSettings.maxExtensions,
            quickPauseMinutes = obsidianSettings.quickPauseMinutes,
            pauseMaxMinutes = obsidianSettings.pauseMaxMinutes,
            onPause = { minutes, reason ->
                GuardActions.pause(this, minutes, reason)
                refresh()
            },
            onResume = {
                GuardActions.resume(this)
                refresh()
            },
            onAllowOverlay = ::openOverlaySettings,
            onAllowNotifications = {
                if (Build.VERSION.SDK_INT >= 33) {
                    requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onAllowDeviceAdmin = ::openDeviceAdminSettings,
            onAllowExactAlarm = ::requestExactAlarmPermission,
            onEndEarly = { earlyEnd = true },
            onOpenSettings = { showSettings = true },
            onDaysWindowChange = { daysWindow = it },
        )
    }

    override fun onResume() {
        super.onResume()
        refresh()
        // Returning from the exact-alarm permission screen must re-arm pending sound alarms.
        if (GuardActions.isRunning()) GuardActions.syncSoundAlarms(this)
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
        exactAlarmGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        batteryExempt =
            getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(packageName)
        statsRefresh++
    }

    private fun changeStreakThreshold(newThreshold: Int) {
        val current = obsidianSettings
        if (newThreshold == current.streakThreshold) return
        val days = dailyStatsStore.loadRecent(STREAK_HISTORY_DAYS)
        val baseline =
            Streak.baselineAfterThresholdChange(
                days = days,
                oldThreshold = current.streakThreshold,
                newThreshold = newThreshold,
                oldBaseline = current.streakBaseline,
            )
        val updated = current.copy(streakThreshold = newThreshold, streakBaseline = baseline)
        logSettingsChange(current, updated)
        obsidianSettings = updated
        settingsStore.save(updated)
    }

    /** Discrete settings only: the filename field fires per keystroke, so it stays out of the log. */
    private fun logSettingsChange(
        old: TydlSettings,
        new: TydlSettings,
    ) {
        if (old.rolloverHour != new.rolloverHour) {
            TydlLog.i(LogTag.SETTINGS, "rollover hour = ${new.rolloverHour}")
        }
        if (old.dailyStatsRetentionDays != new.dailyStatsRetentionDays) {
            TydlLog.i(LogTag.SETTINGS, "daily stats retention = ${new.dailyStatsRetentionDays?.toString() ?: "off"}")
        }
        if (old.streakThreshold != new.streakThreshold) {
            TydlLog.i(LogTag.SETTINGS, "streak threshold = ${new.streakThreshold}")
        }
        if (old.streakReminderEnabled != new.streakReminderEnabled) {
            TydlLog.i(LogTag.SETTINGS, "streak reminder = ${new.streakReminderEnabled}")
        }
        if (old.streakReminderHour != new.streakReminderHour) {
            TydlLog.i(LogTag.SETTINGS, "streak reminder hour = ${new.streakReminderHour}")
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
        val result =
            io.github.serabin1.tydl.domain.obsidian
                .ObsidianStatsReconciliation(
                    vault = obsidianVault,
                    store = dailyStatsStore,
                ).deleteOlderNotes(
                    today = today,
                    retentionDays = settings.dailyStatsRetentionDays,
                )
        return result.fold(
            onSuccess = { summary ->
                TydlLog.i(
                    LogTag.SETTINGS,
                    "delete older notes: retention=${settings.dailyStatsRetentionDays ?: "off"} " +
                        "today=$today deletedNotes=${summary.deletedNotes} deletedStats=${summary.deletedDates.size}",
                )
                "Deleted ${summary.deletedNotes} note(s), ${summary.deletedDates.size} stat(s)"
            },
            onFailure = { e ->
                TydlLog.w(LogTag.SETTINGS, "delete older notes failed", e)
                "Delete failed: ${e.message ?: "unknown"}"
            },
        )
    }

    /** Does the reconcile work; called on the IO thread because it reads notes. */
    private fun reconcileTasksDoneFromNotesNow(): String {
        val settings = settingsStore.load()
        if (!settings.dailyStatsEnabled) return "No days needed reconciliation"
        val today = TydlDay.of(System.currentTimeMillis(), settings.rolloverHour)
        val result =
            io.github.serabin1.tydl.domain.obsidian
                .ObsidianStatsReconciliation(
                    vault = obsidianVault,
                    store = dailyStatsStore,
                ).reconcile(today = today, windowDays = settings.dailyStatsRetentionDays)

        return result.fold(
            onSuccess = { summary ->
                if (summary.replaced == 0) {
                    "No days needed reconciliation"
                } else {
                    "Reconciled ${summary.replaced} day(s): ${summary.reconciledDates.joinToString(", ")}"
                }
            },
            onFailure = { e ->
                TydlLog.w(LogTag.SERVICE, "Obsidian stats reconciliation failed", e)
                "Reconciliation failed: ${e.message ?: "unknown error"}"
            },
        )
    }

    private fun shareLogs(entries: List<LogEntry>) {
        val text = entries.asReversed().joinToString("\n") { LogFormat.line(it) }
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Tydl logs")
                putExtra(Intent.EXTRA_TEXT, text)
            }
        startActivity(Intent.createChooser(intent, "Share Tydl logs"))
    }

    private fun isGuardRunning(): Boolean = GuardActions.isRunning()

    private fun openOverlaySettings() {
        startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                "package:$packageName".toUri(),
            ),
        )
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                "package:$packageName".toUri(),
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

    // User-initiated exemption: without it OEM battery savers freeze the guard service
    // and unlock detection silently stops. Core use case for this app, not a nag.
    @SuppressLint("BatteryLife")
    private fun requestBatteryExemption() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    "package:$packageName".toUri(),
                ),
            )
        } catch (e: ActivityNotFoundException) {
            openAppSettings()
        }
    }

    /** Sends the user to the "Alarms & reminders" settings so Tydl can fire exact alarms. */
    private fun requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
        } catch (e: ActivityNotFoundException) {
            openAppSettings()
        }
    }
}
