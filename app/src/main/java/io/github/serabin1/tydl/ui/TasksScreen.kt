package io.github.serabin1.tydl.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.domain.DurationFormat
import io.github.serabin1.tydl.domain.PromptAction
import io.github.serabin1.tydl.domain.Reasons
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.domain.obsidian.Task
import io.github.serabin1.tydl.domain.obsidian.TaskDisplay
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The unlock prompt: one continuous list of [actions]. Task buttons keep their Obsidian order;
 * Leisure, Add task and Just 1 min sit at random positions among them, so none has a memorisable
 * spot. The Leisure, Add task and Reason+Time popup state lives here.
 */
@Composable
fun TasksScreen(
    actions: List<PromptAction>,
    leisureTime: Int,
    maxMinutes: Int = Session.MAX_MINUTES_PER_GRANT,
    minReasonWords: Int = Reasons.DEFAULT_MIN_WORDS,
    onTask: (Task, String, Int, Boolean) -> Unit,
    onAddTask: (String) -> Unit,
    onSetReminder: (Task, LocalDateTime) -> Unit = { _, _ -> },
    onRemoveReminder: (Task) -> Unit = {},
    onLeisure: (minutes: Int, reason: String) -> Unit,
    onJustAMinute: () -> Unit,
    onTurnOffPhone: () -> Unit,
) {
    var showLeisure by remember { mutableStateOf(false) }
    var showAddTask by remember { mutableStateOf(false) }
    var showReasonTime by remember { mutableStateOf(false) }
    var pendingTask by remember { mutableStateOf<Task?>(null) }
    var optionsTask by remember { mutableStateOf<Task?>(null) }
    var reminderTask by remember { mutableStateOf<Task?>(null) }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp),
        ) {
            Spacer(Modifier.height(48.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                PowerButton(onClick = onTurnOffPhone)
            }
            Spacer(Modifier.height(24.dp))
            actions.forEach { action ->
                when (action) {
                    is PromptAction.TaskAction -> {
                        PromptActionButton(
                            onClick = {
                                pendingTask = action.task
                                showReasonTime = true
                            },
                            onLongClick = { optionsTask = action.task },
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = TaskDisplay.display(action.task),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Tide,
                                )
                                action.task.reminder?.let { at ->
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "\uD83D\uDD14 ${reminderLabel(at)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Mist,
                                    )
                                }
                            }
                        }
                    }

                    PromptAction.AddTaskAction -> {
                        PromptActionButton(onClick = { showAddTask = true }) {
                            Text("Add task", style = MaterialTheme.typography.titleSmall, color = Tide)
                        }
                    }

                    PromptAction.LeisureAction -> {
                        PromptActionButton(onClick = { showLeisure = true }) {
                            // Always tappable: at 0 (or in debt) the popup opens with Start disabled.
                            val remainingMinutes = leisureTime.coerceAtLeast(0)
                            val leisureColor = if (remainingMinutes == 0) Mist else Tide
                            Text(
                                text =
                                    if (leisureTime < 0) {
                                        "Leisure · ${DurationFormat.minutes(-leisureTime.toLong())} in debt"
                                    } else {
                                        "Leisure · ${DurationFormat.minutes(remainingMinutes.toLong())} left"
                                    },
                                style = MaterialTheme.typography.titleSmall,
                                color = leisureColor,
                            )
                        }
                    }

                    PromptAction.JustAMinuteAction -> {
                        PromptActionButton(onClick = onJustAMinute) {
                            Text(
                                "Just 1 min",
                                style = MaterialTheme.typography.titleSmall,
                                color = Tide,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(32.dp))
        }
        LeisureTimeEntry(
            open = showLeisure,
            leisureTime = leisureTime,
            maxMinutes = maxMinutes,
            minReasonWords = minReasonWords,
            onDismiss = { showLeisure = false },
            onStart = onLeisure,
        )
        AddTaskEntry(
            open = showAddTask,
            onDismiss = { showAddTask = false },
            onAdd = onAddTask,
        )
        ReasonTimeEntry(
            open = showReasonTime,
            initialReason = pendingTask?.let { TaskDisplay.display(it) } ?: "",
            maxMinutes = maxMinutes,
            minReasonWords = minReasonWords,
            onDismiss = {
                showReasonTime = false
                pendingTask = null
            },
            onStart = { reason, minutes, lockIn ->
                val task = pendingTask ?: return@ReasonTimeEntry
                onTask(task, reason, minutes, lockIn)
                showReasonTime = false
                pendingTask = null
            },
        )
        optionsTask?.let { task ->
            TaskOptionsMenu(
                task = task,
                onDismiss = { optionsTask = null },
                onReminder = {
                    optionsTask = null
                    reminderTask = task
                },
                onRemoveReminder = {
                    optionsTask = null
                    onRemoveReminder(task)
                },
            )
        }
        ReminderEntry(
            task = reminderTask,
            onDismiss = { reminderTask = null },
            onSave = { task, at ->
                reminderTask = null
                onSetReminder(task, at)
            },
        )
    }
}

@Composable
private fun TaskOptionsMenu(
    task: Task,
    onDismiss: () -> Unit,
    onReminder: () -> Unit,
    onRemoveReminder: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = TaskDisplay.display(task),
                    style = MaterialTheme.typography.titleMedium,
                    color = Foam,
                )
                Spacer(Modifier.height(8.dp))
                if (task.reminder == null) {
                    TextButton(
                        onClick = onReminder,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Reminder", color = Tide) }
                } else {
                    TextButton(
                        onClick = onReminder,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Edit reminder", color = Tide) }
                    TextButton(
                        onClick = onRemoveReminder,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Remove reminder", color = MaterialTheme.colorScheme.error) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        }
    }
}

private fun reminderLabel(at: LocalDateTime): String {
    val today = LocalDate.now()
    val formatter =
        if (at.toLocalDate() == today) {
            DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        } else {
            DateTimeFormatter.ofPattern("dd-MM HH:mm", Locale.ROOT)
        }
    return formatter.format(at)
}

@Composable
private fun PowerButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        modifier =
            Modifier
                .size(56.dp)
                .semantics { contentDescription = "Turn off phone" },
    ) {
        Canvas(Modifier.size(26.dp)) {
            val strokeWidth = 2.5.dp.toPx()
            val radius = (size.minDimension - strokeWidth) / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawArc(
                color = Tide,
                startAngle = -50f,
                sweepAngle = 280f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
            drawLine(
                color = Tide,
                start = Offset(center.x, center.y - radius),
                end = Offset(center.x, center.y),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PromptActionButton(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = MaterialTheme.colorScheme.background,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = if (onLongClick != null) "Task options" else null,
                ),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}
