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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.serabin1.tydl.domain.PromptAction
import io.github.serabin1.tydl.domain.obsidian.Task
import io.github.serabin1.tydl.domain.obsidian.TaskDisplay
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide

/**
 * The unlock prompt: one continuous, already-shuffled list of [actions]. Tasks, Random, Lazy
 * and Just 2 mins sit together in the order the shell built them — there is no fixed bottom
 * section, so Just 2 mins has no memorisable position. The Lazy popup state lives here.
 */
@Composable
fun TasksScreen(
    actions: List<PromptAction>,
    lazyRemainingMinutes: Int,
    lazySignedRemainingMinutes: Int = lazyRemainingMinutes,
    onTask: (Task) -> Unit,
    onRandom: (() -> Unit)?,
    onLazy: (minutes: Int, reason: String) -> Unit,
    onJustTwoMinutes: () -> Unit,
) {
    var showLazy by remember { mutableStateOf(false) }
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
            Text(
                text = "WHAT ARE YOU DOING?",
                style = MaterialTheme.typography.labelLarge,
                letterSpacing = 6.sp,
                color = Tide,
            )
            Spacer(Modifier.height(24.dp))
            actions.forEach { action ->
                when (action) {
                    is PromptAction.TaskAction -> PromptActionButton(onClick = { onTask(action.task) }) {
                        Text(
                            text = TaskDisplay.display(action.task),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Tide,
                        )
                    }

                    PromptAction.RandomAction -> PromptActionButton(onClick = { onRandom?.invoke() }) {
                        Text("Random", style = MaterialTheme.typography.titleSmall, color = Tide)
                    }

                    PromptAction.LazyAction -> PromptActionButton(onClick = { showLazy = true }) {
                        // Always tappable: at 0 (or in debt) the popup opens with Start disabled.
                        val lazyColor = if (lazyRemainingMinutes == 0) Mist else Tide
                        Text(
                            text = if (lazySignedRemainingMinutes < 0) {
                                "Lazy · ${formatMinutes(lazySignedRemainingMinutes)} in debt"
                            } else {
                                "Lazy · ${formatMinutes(lazyRemainingMinutes)} left"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = lazyColor,
                        )
                    }

                    PromptAction.JustTwoMinutesAction ->
                        PromptActionButton(onClick = onJustTwoMinutes) {
                            Text(
                                "Just 2 mins",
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
            remainingMinutes = lazyRemainingMinutes,
            signedRemainingMinutes = lazySignedRemainingMinutes,
            onDismiss = { showLazy = false },
            onStart = onLazy,
        )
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
