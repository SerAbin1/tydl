package io.github.serabin1.tydl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.serabin1.tydl.domain.DoneOutcome
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Ink
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide

@Composable
fun DoneScreen(
    session: Session?,
    task: String? = null,
    onTaskFinished: () -> Unit = {},
    onDone: (String) -> Unit,
    onStartAnother: (String) -> Unit = {},
    showClose: Boolean = true,
    showStartAnother: Boolean = true,
    reflectionMinWords: Int = DoneOutcome.DEFAULT_MIN_WORDS,
) {
    var askFinish by remember { mutableStateOf(task != null) }
    var reflectionText by remember { mutableStateOf("") }
    val reflection = DoneOutcome.reflection(reflectionText, reflectionMinWords)

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp),
    ) {
        Spacer(Modifier.height(48.dp))
        DoneHeader(session, askFinish)
        Spacer(Modifier.height(36.dp))
        if (askFinish) {
            DoneFinishButtons(
                onYes = {
                    askFinish = false
                    onTaskFinished()
                },
                onNo = { askFinish = false },
            )
        } else {
            DoneReflectionField(
                reflectionText = reflectionText,
                reflectionMinWords = reflectionMinWords,
                onValueChange = { reflectionText = it },
            )
            Spacer(Modifier.height(32.dp))
            DoneCloseButton(reflection, showClose, onDone)
            DoneStartAnotherButton(reflection, showStartAnother, onStartAnother)
        }
    }
}

@Composable
private fun DoneHeader(
    session: Session?,
    askFinish: Boolean,
) {
    Text(
        text = if (askFinish) "Did you finish it?" else "How did it go?",
        style = MaterialTheme.typography.labelLarge,
        color = Tide,
    )
    Spacer(Modifier.height(20.dp))
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(max = 160.dp)
                .verticalScroll(rememberScrollState()),
    ) {
        Text(
            text = session?.let { "\u201C${it.reason}\u201D" } ?: "Session ended.",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = Foam,
        )
    }
    if (askFinish) {
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Did you finish the task?",
            style = MaterialTheme.typography.bodyLarge,
            color = Mist,
        )
    }
}

@Composable
private fun DoneFinishButtons(
    onYes: () -> Unit,
    onNo: () -> Unit,
) {
    Button(
        onClick = onYes,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Tide, contentColor = Ink),
        modifier = Modifier.fillMaxWidth().height(58.dp),
    ) {
        Text("Yes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(12.dp))
    OutlinedButton(
        onClick = onNo,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().height(54.dp),
    ) {
        Text("No", style = MaterialTheme.typography.titleMedium, color = Tide)
    }
    Spacer(Modifier.height(40.dp))
}

@Composable
private fun DoneReflectionField(
    reflectionText: String,
    reflectionMinWords: Int,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = reflectionText,
        onValueChange = onValueChange,
        label = { Text("How it went") },
        supportingText = {
            Text(
                if (reflectionMinWords <= 0) "Optional." else "At least $reflectionMinWords words.",
            )
        },
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun DoneCloseButton(
    reflection: String?,
    showClose: Boolean,
    onDone: (String) -> Unit,
) {
    if (!showClose) return
    Button(
        onClick = { reflection?.let(onDone) },
        enabled = reflection != null,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Tide, contentColor = Ink),
        modifier = Modifier.fillMaxWidth().height(58.dp),
    ) {
        Text("Close", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun DoneStartAnotherButton(
    reflection: String?,
    showStartAnother: Boolean,
    onStartAnother: (String) -> Unit,
) {
    if (!showStartAnother) return
    OutlinedButton(
        onClick = { reflection?.let(onStartAnother) },
        enabled = reflection != null,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().height(54.dp),
    ) {
        Text("Start another session", style = MaterialTheme.typography.titleSmall, color = Tide)
    }
    Spacer(Modifier.height(32.dp))
}
