package io.github.serabin1.tydl.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.domain.LockInTimer
import io.github.serabin1.tydl.domain.Session
import io.github.serabin1.tydl.ui.theme.Foam
import io.github.serabin1.tydl.ui.theme.Mist
import kotlinx.coroutines.delay

/**
 * The lock-in timer overlay: a timer-only session counts down big in the middle, with a small,
 * dimmed end-early control at the bottom. No prompts, task pickers or pause — just the clock.
 *
 * One full-screen surface owns the background and both controls. A second opaque full-screen
 * box would cover the clock, so the timer and the button are aligned children of the same box.
 *
 * The countdown reads the session's end time; when it elapses the engine ends the session into
 * the normal expiry flow, exactly like a session that ran out.
 */
@Composable
fun LockInScreen(
    session: Session,
    onEndEarly: () -> Unit,
) {
    var timer by remember(session) { mutableStateOf(LockInTimer.of(session, System.currentTimeMillis())) }

    LaunchedEffect(session) {
        while (true) {
            val next = LockInTimer.of(session, System.currentTimeMillis())
            timer = next
            if (next.finished) break
            delay(1000)
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 28.dp, vertical = 24.dp),
    ) {
        Text(
            text = timer.clock,
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.SemiBold,
            color = Foam,
            modifier = Modifier.align(Alignment.Center),
        )

        OutlinedButton(
            onClick = onEndEarly,
            shape = RoundedCornerShape(14.dp),
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .alpha(0.65f),
        ) {
            Text(
                text = "End session early",
                style = MaterialTheme.typography.titleMedium,
                color = Mist,
            )
        }
    }
}
