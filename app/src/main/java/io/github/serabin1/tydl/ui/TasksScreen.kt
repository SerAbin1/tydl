package io.github.serabin1.tydl.ui

import androidx.compose.foundation.background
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
import io.github.serabin1.tydl.domain.obsidian.Task
import io.github.serabin1.tydl.domain.obsidian.ObsidianNotes
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide

@Composable
fun TasksScreen(
    tasks: List<Task>,
    todayTasksDone: Int? = null,
    yesterdayTasksDone: Int? = null,
    onTask: (Task) -> Unit,
    onRandom: (() -> List<Task>)? = null,
    onOther: () -> Unit,
    onJustTwoMinutes: () -> Unit,
) {
    // The Random button swaps the list in place; a new suggestion list resets it.
    var shownTasks by remember(tasks) { mutableStateOf(tasks) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
    ) {
        // Scrolls on its own so the bottom actions stay pinned while long task lists scroll.
        Column(
            modifier = Modifier
                .weight(1f)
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
            if (todayTasksDone != null) {
                Spacer(Modifier.height(12.dp))
                TasksStatsLine(todayTasksDone = todayTasksDone, yesterdayTasksDone = yesterdayTasksDone)
            }
            Spacer(Modifier.height(24.dp))
            shownTasks.forEach { task ->
                OutlinedButton(
                    onClick = { onTask(task) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                ) {
                    Text(
                        text = ObsidianNotes.display(task),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Tide,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            if (onRandom != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { shownTasks = onRandom() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                ) {
                    Text("Random", style = MaterialTheme.typography.titleSmall, color = Tide)
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        Column(modifier = Modifier.padding(horizontal = 28.dp)) {
            OutlinedButton(
                onClick = onOther,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                Text("Other", style = MaterialTheme.typography.titleSmall, color = Tide)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onJustTwoMinutes,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                Text("Just 2 mins", style = MaterialTheme.typography.titleSmall, color = Tide)
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

/**
 * "Finished x tasks today, y more than yesterday's z" — or the sad-puppy line when today trails
 * yesterday. When yesterday's data is missing the comparison is hidden (never shown as 0), per the
 * safety rules.
 */
@Composable
private fun TasksStatsLine(todayTasksDone: Int, yesterdayTasksDone: Int?) {
    val text = when {
        yesterdayTasksDone == null ->
            "Finished $todayTasksDone task${if (todayTasksDone == 1) "" else "s"} today."

        todayTasksDone > yesterdayTasksDone -> {
            val more = todayTasksDone - yesterdayTasksDone
            "Finished $todayTasksDone tasks today, $more more than yesterday's $yesterdayTasksDone."
        }

        todayTasksDone == yesterdayTasksDone ->
            "Finished $todayTasksDone tasks today, same as yesterday's $yesterdayTasksDone."

        else -> "\uD83D\uDC36 Finished $todayTasksDone tasks today, fewer than yesterday's $yesterdayTasksDone."
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = Mist,
    )
}
