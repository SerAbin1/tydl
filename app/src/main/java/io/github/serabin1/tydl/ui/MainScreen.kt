package io.github.serabin1.tydl.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.serabin1.tydl.domain.DailyStats
import io.github.serabin1.tydl.domain.DurationFormat
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.HabitInsights
import io.github.serabin1.tydl.domain.Reasons
import io.github.serabin1.tydl.domain.Streak
import io.github.serabin1.tydl.ui.theme.Edge
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide
import kotlinx.coroutines.delay
import java.util.Date
import kotlin.math.min

@Composable
fun MainScreen(
    state: GuardState,
    lastUnlockAt: Long,
    overlayGranted: Boolean,
    notificationsGranted: Boolean,
    deviceAdminGranted: Boolean,
    exactAlarmGranted: Boolean = true,
    statsHistory: List<DailyStats>,
    daysWindow: Int,
    statsEnabled: Boolean,
    streakEnabled: Boolean,
    streakThreshold: Int,
    streakBaseline: Streak.Baseline? = null,
    habitGraphEnabled: Boolean,
    leisureTimeEnabled: Boolean,
    leisureCarryOverEnabled: Boolean = true,
    leisureCarriedOverMinutes: Int = 0,
    pauseReasonMinWords: Int = Reasons.DEFAULT_MIN_WORDS,
    maxExtensions: Int = io.github.serabin1.tydl.domain.Session.MAX_EXTENSIONS,
    quickPauseMinutes: Int = io.github.serabin1.tydl.domain.QuickPause.DEFAULT_MINUTES,
    pauseMaxMinutes: Int = io.github.serabin1.tydl.domain.Reflections.DEFAULT_PAUSE_MAX_MINUTES,
    onPause: (Int, String) -> Unit,
    onResume: () -> Unit,
    onAllowOverlay: () -> Unit,
    onAllowNotifications: () -> Unit,
    onAllowDeviceAdmin: () -> Unit,
    onAllowExactAlarm: () -> Unit = {},
    onEndEarly: () -> Unit,
    onOpenSettings: () -> Unit,
    onDaysWindowChange: (Int) -> Unit,
) {
    val now = rememberNow()
    val status = sessionStatus(state, now, LocalContext.current)
    val streak =
        if (streakEnabled) {
            Streak.compute(statsHistory, threshold = streakThreshold, baseline = streakBaseline)
        } else {
            0
        }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(32.dp))
        HeaderSection(statsEnabled, streakEnabled, streak, streakThreshold, statsHistory, onOpenSettings)
        StatsSection(
            statsEnabled = statsEnabled,
            statsHistory = statsHistory,
            habitGraphEnabled = habitGraphEnabled,
            daysWindow = daysWindow,
            onDaysWindowChange = onDaysWindowChange,
            leisureTimeEnabled = leisureTimeEnabled,
            leisureCarryOverEnabled = leisureCarryOverEnabled,
            leisureCarriedOverMinutes = leisureCarriedOverMinutes,
        )
        CurrentSessionSection(state, status, now, lastUnlockAt, onEndEarly)
        PausePanel(state.isPaused(now), pauseReasonMinWords, quickPauseMinutes, pauseMaxMinutes, onPause, onResume)
        SetupSection(
            overlayGranted = overlayGranted,
            notificationsGranted = notificationsGranted,
            deviceAdminGranted = deviceAdminGranted,
            exactAlarmGranted = exactAlarmGranted,
            onAllowOverlay = onAllowOverlay,
            onAllowNotifications = onAllowNotifications,
            onAllowDeviceAdmin = onAllowDeviceAdmin,
            onAllowExactAlarm = onAllowExactAlarm,
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun PausePanel(
    isPaused: Boolean,
    pauseReasonMinWords: Int,
    quickPauseMinutes: Int,
    pauseMaxMinutes: Int,
    onPause: (Int, String) -> Unit,
    onResume: () -> Unit,
) {
    var pauseMinutesText by remember { mutableStateOf("") }
    var pauseReason by remember { mutableStateOf("") }
    var pausePanelOpen by remember { mutableStateOf(false) }
    val pauseMinutes = pauseMinutesText.toIntOrNull()
    val pauseReasonAccepted = Reasons.typed(pauseReason, pauseReasonMinWords)
    val pauseValid = pauseMinutes != null && pauseMinutes in 1..pauseMaxMinutes && pauseReasonAccepted != null
    val optionalReason = pauseReasonMinWords <= 0
    val reasonHint =
        if (optionalReason) "Optional: why you're pausing." else "At least $pauseReasonMinWords words..."
    if (isPaused) {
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
            placeholder = { Text("Up to $pauseMaxMinutes min") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = pauseReason,
            onValueChange = { pauseReason = it },
            label = { Text(if (optionalReason) "Reason (optional)" else "Reason (required)") },
            placeholder = { Text(reasonHint) },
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
        ) { Text("Pause the guard for $quickPauseMinutes min") }
    }
}

private data class SessionStatus(
    val title: String,
    val detail: String,
)

private fun sessionStatus(
    state: GuardState,
    now: Long,
    context: Context,
): SessionStatus {
    val session = state.session
    return when {
        state.isPaused(now) -> {
            val until = DateFormat.getTimeFormat(context).format(Date(state.pausedUntil))
            SessionStatus("Paused", "No prompts until $until.")
        }

        session == null -> {
            SessionStatus("Guarding", "You'll be asked for a reason on your next unlock.")
        }

        session.isOverrun(now) -> {
            SessionStatus(
                "\u201C${session.reason}\u201D",
                "${DurationFormat.minutes(session.elapsedMinutes(now).toLong())} in — time's up.",
            )
        }

        else -> {
            SessionStatus(
                "\u201C${session.reason}\u201D",
                "${DurationFormat.minutes(session.remainingMinutes(now).toLong())} left.",
            )
        }
    }
}

@Composable
private fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
private fun ColumnScope.HeaderSection(
    statsEnabled: Boolean,
    streakEnabled: Boolean,
    streak: Int,
    streakThreshold: Int,
    statsHistory: List<DailyStats>,
    onOpenSettings: () -> Unit,
) {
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
    if (statsEnabled && streakEnabled) {
        val todayTasks = statsHistory.lastOrNull()?.checkedTasks ?: 0
        StreakCircle(
            streak = streak,
            todayTasks = todayTasks,
            threshold = streakThreshold,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun StatsSection(
    statsEnabled: Boolean,
    statsHistory: List<DailyStats>,
    habitGraphEnabled: Boolean,
    daysWindow: Int,
    onDaysWindowChange: (Int) -> Unit,
    leisureTimeEnabled: Boolean,
    leisureCarryOverEnabled: Boolean,
    leisureCarriedOverMinutes: Int,
) {
    val habitRanking = if (habitGraphEnabled) HabitInsights.habitRanking(statsHistory) else null
    if (statsEnabled && statsHistory.isNotEmpty()) {
        StatsDashboard(
            history = statsHistory,
            daysWindow = daysWindow,
            onDaysWindowChange = onDaysWindowChange,
            leisureTimeEnabled = leisureTimeEnabled,
            leisureCarryOverEnabled = leisureCarryOverEnabled,
            leisureCarriedOverMinutes = leisureCarriedOverMinutes,
        )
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

    if (statsEnabled && habitRanking != null) {
        HabitGraphCard(ranking = habitRanking)
    }
}

@Composable
private fun CurrentSessionSection(
    state: GuardState,
    status: SessionStatus,
    now: Long,
    lastUnlockAt: Long,
    onEndEarly: () -> Unit,
) {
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
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 100.dp)
                        .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = status.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Foam,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(text = status.detail, style = MaterialTheme.typography.bodyMedium, color = Mist)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Last unlock: ${RelativeTime.describe(now, lastUnlockAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = Mist,
            )
        }
    }

    Spacer(Modifier.height(12.dp))
    if (state.session != null && !state.isPaused(now)) {
        OutlinedButton(
            onClick = onEndEarly,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("End session early") }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SetupSection(
    overlayGranted: Boolean,
    notificationsGranted: Boolean,
    deviceAdminGranted: Boolean,
    exactAlarmGranted: Boolean,
    onAllowOverlay: () -> Unit,
    onAllowNotifications: () -> Unit,
    onAllowDeviceAdmin: () -> Unit,
    onAllowExactAlarm: () -> Unit,
) {
    val needsSetup =
        listOf(overlayGranted, notificationsGranted, deviceAdminGranted, exactAlarmGranted)
            .any { !it }
    if (needsSetup) {
        Spacer(Modifier.height(28.dp))
        Text(
            text = "SETUP",
            style = MaterialTheme.typography.labelSmall,
            letterSpacing = 3.sp,
            color = Mist,
        )
        Spacer(Modifier.height(8.dp))
        if (!overlayGranted) {
            PermissionSetupCard(
                title = "Display over other apps",
                body =
                    "Without this, Tydl can only nag you with a notification instead of showing " +
                        "the prompt on top of whatever you opened.",
                onClick = onAllowOverlay,
            )
            Spacer(Modifier.height(10.dp))
        }
        if (!notificationsGranted) {
            PermissionSetupCard(
                title = "Notifications",
                body = "The guard needs a visible notification to keep running in the background.",
                onClick = onAllowNotifications,
            )
            Spacer(Modifier.height(10.dp))
        }
        if (!deviceAdminGranted) {
            PermissionSetupCard(
                title = "Device admin",
                body =
                    "Required for \"I'm done\" to lock your screen. Without it, Tydl can end " +
                        "the session but cannot turn the screen off.",
                onClick = onAllowDeviceAdmin,
            )
            Spacer(Modifier.height(10.dp))
        }
        if (!exactAlarmGranted) {
            PermissionSetupCard(
                title = "Exact alarms",
                body = "Needed so task reminders and the session-end sound fire at the exact time, even when the phone is idle.",
                onClick = onAllowExactAlarm,
            )
        }
    }
}

@Composable
private fun PermissionSetupCard(
    title: String,
    body: String,
    onClick: () -> Unit,
) {
    SetupCard(
        title = title,
        body = body,
        action = "Allow",
        onClick = onClick,
    )
}
