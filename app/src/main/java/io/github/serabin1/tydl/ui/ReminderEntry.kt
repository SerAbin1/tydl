package io.github.serabin1.tydl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.domain.obsidian.Task
import io.github.serabin1.tydl.domain.obsidian.TaskDisplay
import io.github.serabin1.tydl.domain.obsidian.TaskReminders
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class DateChoice { Today, Tomorrow, Custom }

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ROOT)

private fun monthFormatter(): DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

/**
 * In-overlay reminder editor: typed `HH:mm` time plus Today / Tomorrow / Custom date.
 * Past times are blocked by [TaskReminders.validate]. Like the other popups, it renders inside
 * the prompt's own service window instead of using a platform dialog window.
 */
@Composable
fun ReminderEntry(
    task: Task?,
    onDismiss: () -> Unit,
    onSave: (Task, LocalDateTime) -> Unit,
) {
    if (task == null) return

    val today = LocalDate.now()
    val initial = task.reminder
    val initialDate = initial?.toLocalDate()
    val initialIsCustom =
        initialDate != null &&
            initialDate != today &&
            initialDate != today.plusDays(1)

    var timeText by remember(task) { mutableStateOf(initial?.format(TIME_FORMAT) ?: "") }
    var choice by remember(task) {
        mutableStateOf(
            when {
                initialDate == today.plusDays(1) -> DateChoice.Tomorrow
                initialIsCustom -> DateChoice.Custom
                else -> DateChoice.Today
            },
        )
    }
    var customDate by remember(task) { mutableStateOf(initialDate ?: today) }
    var showCalendar by remember(task) { mutableStateOf(initialIsCustom) }

    val chosenDate =
        when (choice) {
            DateChoice.Today -> today
            DateChoice.Tomorrow -> today.plusDays(1)
            DateChoice.Custom -> customDate
        }
    val validation = TaskReminders.validate(timeText, chosenDate, LocalDateTime.now())
    val error = (validation as? TaskReminders.ReminderInput.Invalid)?.error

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
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = if (initial == null) "Reminder" else "Edit reminder",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = TaskDisplay.display(task),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Mist,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = timeText,
                    onValueChange = { timeText = it.take(8) },
                    label = { Text("Time") },
                    placeholder = { Text("HH:mm") },
                    singleLine = true,
                    isError = error != null && timeText.isNotBlank(),
                    supportingText = {
                        when {
                            timeText.isBlank() -> {
                                Text("24-hour time, e.g. 14:30")
                            }

                            error == TaskReminders.ReminderInputError.INVALID_TIME -> {
                                Text("Use 24-hour HH:mm, e.g. 14:30")
                            }

                            error == TaskReminders.ReminderInputError.PAST -> {
                                Text("That time has already passed")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    ToggleSegment("Today", choice == DateChoice.Today) {
                        choice = DateChoice.Today
                        showCalendar = false
                    }
                    Spacer(Modifier.width(4.dp))
                    ToggleSegment("Tomorrow", choice == DateChoice.Tomorrow) {
                        choice = DateChoice.Tomorrow
                        showCalendar = false
                    }
                    Spacer(Modifier.width(4.dp))
                    ToggleSegment("Custom", choice == DateChoice.Custom) {
                        choice = DateChoice.Custom
                        showCalendar = true
                    }
                }
                if (choice == DateChoice.Custom) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showCalendar = !showCalendar },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Date: ${customDate.format(DATE_FORMAT)}")
                    }
                    if (showCalendar) {
                        Spacer(Modifier.height(8.dp))
                        InlineDatePicker(
                            selected = customDate,
                            today = today,
                            onSelect = { customDate = it },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        enabled = validation is TaskReminders.ReminderInput.Valid,
                        onClick = {
                            val current = TaskReminders.validate(timeText, chosenDate, LocalDateTime.now())
                            if (current is TaskReminders.ReminderInput.Valid) {
                                onSave(task, current.at)
                                onDismiss()
                            }
                        },
                    ) {
                        Text(if (initial == null) "Set" else "Save")
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineDatePicker(
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    val offset = month.atDay(1).dayOfWeek.value - 1
    val days = month.lengthOfMonth()
    val cells: List<LocalDate?> = List(offset) { null } + (1..days).map { month.atDay(it) }
    val rows = cells.chunked(7).map { it + List(7 - it.size) { null } }

    Column(modifier = Modifier.fillMaxWidth()) {
        CalendarHeader(
            month = month,
            onPrevious = { month = month.minusMonths(1) },
            onNext = { month = month.plusMonths(1) },
        )
        CalendarWeekdays()
        CalendarRows(
            rows = rows,
            selected = selected,
            today = today,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun CalendarHeader(
    month: YearMonth,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onPrevious) { Text("<") }
        Text(
            text = month.format(monthFormatter()),
            style = MaterialTheme.typography.bodyMedium,
            color = Foam,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onNext) { Text(">") }
    }
}

@Composable
private fun CalendarWeekdays() {
    Row(modifier = Modifier.fillMaxWidth()) {
        listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { label ->
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Mist,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CalendarRows(
    rows: List<List<LocalDate?>>,
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    rows.forEach { row ->
        Row(modifier = Modifier.fillMaxWidth()) {
            row.forEach { date ->
                CalendarDayCell(date, selected, today, onSelect)
            }
        }
    }
}

@Composable
private fun RowScope.CalendarDayCell(
    date: LocalDate?,
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    val selectable = date != null && !date.isBefore(today)
    val isSelected = date == selected
    Box(
        modifier =
            Modifier
                .weight(1f)
                .height(36.dp)
                .padding(2.dp)
                .background(
                    if (isSelected) Tide else Color.Transparent,
                    RoundedCornerShape(8.dp),
                ).then(
                    if (date != null && selectable) {
                        Modifier.clickable { onSelect(date) }
                    } else {
                        Modifier
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (date != null) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodySmall,
                color =
                    when {
                        isSelected -> Foam
                        !selectable -> Mist.copy(alpha = 0.35f)
                        else -> Foam
                    },
            )
        }
    }
}
