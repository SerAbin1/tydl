package io.github.serabin1.tydl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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

private class ReminderDraft(
    val task: Task,
    today: LocalDate,
) {
    private val initial = task.reminder
    private val initialDate = initial?.toLocalDate()
    private val initialIsCustom =
        initialDate != null &&
            initialDate != today &&
            initialDate != today.plusDays(1)

    var timeText by mutableStateOf(initial?.format(TIME_FORMAT) ?: "")
    var choice by mutableStateOf(
        when {
            initialDate == today.plusDays(1) -> DateChoice.Tomorrow
            initialIsCustom -> DateChoice.Custom
            else -> DateChoice.Today
        },
    )
    var customDate by mutableStateOf(initialDate ?: today)
    var showCalendar by mutableStateOf(initialIsCustom)

    val isEditing: Boolean = initial != null

    fun chosenDate(today: LocalDate): LocalDate =
        when (choice) {
            DateChoice.Today -> today
            DateChoice.Tomorrow -> today.plusDays(1)
            DateChoice.Custom -> customDate
        }
}

@Composable
private fun ReminderModal(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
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
            Column(modifier = Modifier.padding(24.dp), content = content)
        }
    }
}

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
    val draft = remember(task) { ReminderDraft(task, today) }
    val validation = TaskReminders.validate(draft.timeText, draft.chosenDate(today), LocalDateTime.now())

    ReminderModal(onDismiss) {
        Text(
            text = if (draft.isEditing) "Edit reminder" else "Reminder",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = TaskDisplay.display(task),
            style = MaterialTheme.typography.bodyMedium,
            color = Mist,
        )
        Spacer(Modifier.height(16.dp))
        ReminderTimeField(draft, validation)
        Spacer(Modifier.height(12.dp))
        ReminderDateSection(draft, today)
        Spacer(Modifier.height(16.dp))
        ReminderActions(draft, today, validation, onDismiss, onSave)
    }
}

@Composable
private fun ReminderTimeField(
    draft: ReminderDraft,
    validation: TaskReminders.ReminderInput,
) {
    val error = (validation as? TaskReminders.ReminderInput.Invalid)?.error
    OutlinedTextField(
        value = draft.timeText,
        onValueChange = { draft.timeText = it.take(8) },
        label = { Text("Time") },
        placeholder = { Text("HH:mm") },
        singleLine = true,
        isError = error != null && draft.timeText.isNotBlank(),
        supportingText = {
            when {
                draft.timeText.isBlank() -> {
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
}

@Composable
private fun ReminderDateSection(
    draft: ReminderDraft,
    today: LocalDate,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        ToggleSegment("Today", draft.choice == DateChoice.Today) {
            draft.choice = DateChoice.Today
            draft.showCalendar = false
        }
        Spacer(Modifier.width(4.dp))
        ToggleSegment("Tomorrow", draft.choice == DateChoice.Tomorrow) {
            draft.choice = DateChoice.Tomorrow
            draft.showCalendar = false
        }
        Spacer(Modifier.width(4.dp))
        ToggleSegment("Custom", draft.choice == DateChoice.Custom) {
            draft.choice = DateChoice.Custom
            draft.showCalendar = true
        }
    }
    if (draft.choice == DateChoice.Custom) {
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = { draft.showCalendar = !draft.showCalendar },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Date: ${draft.customDate.format(DATE_FORMAT)}")
        }
        if (draft.showCalendar) {
            Spacer(Modifier.height(8.dp))
            InlineDatePicker(
                selected = draft.customDate,
                today = today,
                onSelect = { draft.customDate = it },
            )
        }
    }
}

@Composable
private fun ReminderActions(
    draft: ReminderDraft,
    today: LocalDate,
    validation: TaskReminders.ReminderInput,
    onDismiss: () -> Unit,
    onSave: (Task, LocalDateTime) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = onDismiss) { Text("Cancel") }
        Spacer(Modifier.width(8.dp))
        TextButton(
            enabled = validation is TaskReminders.ReminderInput.Valid,
            onClick = {
                val current = TaskReminders.validate(draft.timeText, draft.chosenDate(today), LocalDateTime.now())
                if (current is TaskReminders.ReminderInput.Valid) {
                    onSave(draft.task, current.at)
                    onDismiss()
                }
            },
        ) {
            Text(if (draft.isEditing) "Save" else "Set")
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
