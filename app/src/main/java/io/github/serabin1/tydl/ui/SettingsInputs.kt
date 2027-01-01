package io.github.serabin1.tydl.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide
import java.util.Locale

@Composable
internal fun SettingsTextField(
    label: String,
    value: String,
    onCommit: (String) -> Unit,
    supportingText: String? = null,
    emptyFallback: String? = null,
) {
    var draft by remember(value) { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val commitBlur = {
        val trimmed = draft.trim()
        val next = if (trimmed.isEmpty() && emptyFallback != null) emptyFallback else trimmed
        draft = next
        if (next.isNotEmpty() && next != value) onCommit(next)
    }
    OutlinedTextField(
        value = draft,
        onValueChange = { input ->
            draft = input
            val trimmed = input.trim()
            if (trimmed.isNotEmpty() && trimmed != value) onCommit(trimmed)
        },
        label = { Text(label) },
        supportingText = supportingText?.let { text -> { Text(text) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        shape = RoundedCornerShape(14.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .onFocusChanged { state ->
                    if (focused && !state.isFocused) commitBlur()
                    focused = state.isFocused
                },
    )
}

@Composable
internal fun SettingsNumberField(
    label: String,
    value: Int,
    range: IntRange,
    suffix: String? = null,
    supportingText: String? = null,
    onCommit: (Int) -> Unit,
) {
    var draft by remember(value) { mutableStateOf(value.toString()) }
    var focused by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val error = focused && invalid
    val message = if (error) "Enter ${range.first}\u2013${range.last}" else supportingText
    OutlinedTextField(
        value = draft,
        onValueChange = { input ->
            val filtered = input.filter(Char::isDigit).take(5)
            draft = filtered
            val parsed = parseNumber(filtered, range)
            invalid = invalidNumber(filtered, range)
            if (!invalid && parsed != null && parsed != value) onCommit(parsed)
        },
        label = { Text(label) },
        suffix = suffix?.let { unit -> { Text(unit, color = Mist) } },
        supportingText = message?.let { text -> { Text(text) } },
        isError = error,
        singleLine = true,
        keyboardOptions =
            KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        shape = RoundedCornerShape(14.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .onFocusChanged { state ->
                    if (focused && !state.isFocused) {
                        draft = value.toString()
                        invalid = false
                    }
                    focused = state.isFocused
                },
    )
}

@Composable
internal fun SettingsHourRow(
    title: String,
    hour: Int,
    onHourChange: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    SettingsActionRow(
        title = title,
        subtitle = formatHour(hour, is24Hour),
        action = "Change",
        onClick = { open = true },
    )
    if (open) {
        HourPickerDialog(
            title = title,
            selected = hour,
            is24Hour = is24Hour,
            onPick = { picked ->
                open = false
                if (picked != hour) onHourChange(picked)
            },
            onDismiss = { open = false },
        )
    }
}

@Composable
private fun HourPickerDialog(
    title: String,
    selected: Int,
    is24Hour: Boolean,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                (0 until 24).chunked(4).forEachIndexed { index, hours ->
                    if (index > 0) Spacer(Modifier.height(4.dp))
                    HourChoiceRow(
                        hours = hours,
                        selected = selected,
                        is24Hour = is24Hour,
                        onPick = onPick,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Tide) } },
    )
}

@Composable
private fun HourChoiceRow(
    hours: List<Int>,
    selected: Int,
    is24Hour: Boolean,
    onPick: (Int) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        hours.forEachIndexed { index, hour ->
            if (index > 0) Spacer(Modifier.width(4.dp))
            ToggleSegment(
                label = formatHour(hour, is24Hour, compact = true),
                selected = hour == selected,
                onClick = { onPick(hour) },
            )
        }
    }
}

private fun parseNumber(
    text: String,
    range: IntRange,
): Int? = text.toIntOrNull()?.takeIf { it in range }

private fun invalidNumber(
    text: String,
    range: IntRange,
): Boolean {
    val parsed = text.toIntOrNull()
    return text.isNotEmpty() && (parsed == null || parsed !in range)
}

private fun formatHour(
    hour: Int,
    is24Hour: Boolean,
    compact: Boolean = false,
): String =
    if (is24Hour) {
        String.format(Locale.ROOT, "%02d:00", hour)
    } else {
        val suffix = if (hour < 12) "AM" else "PM"
        val display = (hour % 12).let { if (it == 0) 12 else it }
        if (compact) "$display $suffix" else "$display:00 $suffix"
    }
