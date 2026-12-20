package io.github.serabin1.tydl.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.domain.PromptAction
import io.github.serabin1.tydl.domain.Reasons
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.domain.obsidian.Task
import io.github.serabin1.tydl.domain.obsidian.TaskDisplay
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide

/**
 * The unlock prompt: one continuous list of [actions]. Task buttons keep their Obsidian order;
 * Lazy, Add task and Just 1 min sit at random positions among them, so none has a memorisable
 * spot. The Lazy, Add task and Reason+Time popup state lives here.
 */
@Composable
fun TasksScreen(
    actions: List<PromptAction>,
    lazyTime: Int,
    maxMinutes: Int = Session.MAX_MINUTES_PER_GRANT,
    minReasonWords: Int = Reasons.DEFAULT_MIN_WORDS,
    onTask: (Task, String, Int, Boolean) -> Unit,
    onAddTask: (String) -> Unit,
    onLazy: (minutes: Int, reason: String) -> Unit,
    onJustAMinute: () -> Unit,
    onTurnOffPhone: () -> Unit,
) {
    var showLazy by remember { mutableStateOf(false) }
    var showAddTask by remember { mutableStateOf(false) }
    var showReasonTime by remember { mutableStateOf(false) }
    var pendingTask by remember { mutableStateOf<Task?>(null) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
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
                    is PromptAction.TaskAction -> PromptActionButton(onClick = {
                        pendingTask = action.task
                        showReasonTime = true
                    }) {
                        Text(
                            text = TaskDisplay.display(action.task),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Tide,
                        )
                    }

                    PromptAction.AddTaskAction -> PromptActionButton(onClick = { showAddTask = true }) {
                        Text("Add task", style = MaterialTheme.typography.titleSmall, color = Tide)
                    }

                    PromptAction.LazyAction -> PromptActionButton(onClick = { showLazy = true }) {
                        // Always tappable: at 0 (or in debt) the popup opens with Start disabled.
                        val remainingMinutes = lazyTime.coerceAtLeast(0)
                        val lazyColor = if (remainingMinutes == 0) Mist else Tide
                        Text(
                            text = if (lazyTime < 0) {
                                "Lazy · ${formatMinutes(-lazyTime)} in debt"
                            } else {
                                "Lazy · ${formatMinutes(remainingMinutes)} left"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = lazyColor,
                        )
                    }

                    PromptAction.JustAMinuteAction ->
                        PromptActionButton(onClick = onJustAMinute) {
                            Text(
                                "Just 1 min",
                                style = MaterialTheme.typography.titleSmall,
                                color = Tide,
                            )
                        }
                }
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(32.dp))
        }
        LazyTimeEntry(
            open = showLazy,
            lazyTime = lazyTime,
            maxMinutes = maxMinutes,
            minReasonWords = minReasonWords,
            onDismiss = { showLazy = false },
            onStart = onLazy,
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
    }
}

@Composable
private fun PowerButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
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

@Composable
private fun PromptActionButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
    ) {
        content()
    }
}