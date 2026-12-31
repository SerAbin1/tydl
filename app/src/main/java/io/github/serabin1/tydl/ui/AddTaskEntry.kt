package io.github.serabin1.tydl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

/**
 * The add-task popup over the prompt: type a task and append it to today's backlog. Blank text
 * keeps Add disabled. State resets on every open.
 *
 * Rendered as a dialog-shaped card inside the prompt's own window rather than an `AlertDialog`
 * for the same reason as [LeisureTimeEntry]: the prompt lives in a `TYPE_APPLICATION_OVERLAY`
 * service window, where a platform dialog window cannot attach.
 */
@Composable
fun AddTaskEntry(
    open: Boolean,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
) {
    var text by remember(open) { mutableStateOf("") }
    if (!open) return

    val canAdd = text.isNotBlank()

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
                    text = "Add task",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(16.dp))
                AddTaskField(text = text, onValueChange = { text = it })
                Spacer(Modifier.height(24.dp))
                AddTaskActions(
                    text = text,
                    canAdd = canAdd,
                    onDismiss = onDismiss,
                    onAdd = onAdd,
                )
            }
        }
    }
}

@Composable
private fun AddTaskField(
    text: String,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = text,
        onValueChange = onValueChange,
        label = { Text("Task") },
        singleLine = true,
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
            ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun AddTaskActions(
    text: String,
    canAdd: Boolean,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = onDismiss) { Text("Cancel") }
        Spacer(Modifier.width(8.dp))
        TextButton(
            enabled = canAdd,
            onClick = {
                val trimmed = text.trim()
                if (trimmed.isEmpty()) return@TextButton
                onAdd(trimmed)
                onDismiss()
            },
        ) {
            Text("Add")
        }
    }
}
