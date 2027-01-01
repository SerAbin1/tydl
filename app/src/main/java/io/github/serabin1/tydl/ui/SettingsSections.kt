package io.github.serabin1.tydl.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.LeisureTime
import io.github.serabin1.tydl.domain.SessionEndSound
import io.github.serabin1.tydl.domain.SessionSoundMoment
import io.github.serabin1.tydl.guard.SessionSoundPlayer
import io.github.serabin1.tydl.ui.theme.Mist
import io.github.serabin1.tydl.ui.theme.Tide

@Composable
private fun IntSettingField(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    onValueChange: (Int) -> Unit,
) {
    OutlinedTextField(
        value = value.toString(),
        onValueChange = { v ->
            val parsed = v.filter(Char::isDigit).toIntOrNull()?.coerceIn(min, max) ?: value
            onValueChange(parsed)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun BehaviourSection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    Spacer(Modifier.height(32.dp))
    Text("BEHAVIOUR", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))

    AwayModeSettings(settings, onSettingsChange)

    SettingsToggleRow(
        title = "Daily stats",
        checked = settings.dailyStatsEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(dailyStatsEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    SettingsToggleRow(
        title = "Sleep tracking",
        checked = settings.sleepTrackingEnabled,
        enabled = settings.dailyStatsEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(sleepTrackingEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    SessionLimitsFields(settings, onSettingsChange)
    SessionSoundSettingsSection(settings, onSettingsChange)
}

@Composable
private fun AwayModeSettings(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    var radiusText by remember { mutableStateOf(settings.radiusMeters.toString()) }
    SettingsToggleRow(
        title = "Away mode",
        checked = settings.awayModeEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(awayModeEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    if (settings.awayModeEnabled) {
        SetupCard(
            title = "Set home to current location",
            body = "Location capture is not wired yet; it ships with Away mode. The radius below is saved.",
            action = "Set",
            onClick = { /* location picking handled by Away mode; stubbed for now */ },
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = radiusText,
            onValueChange = { v ->
                radiusText = v.filter(Char::isDigit)
                val r = radiusText.toIntOrNull()
                if (r != null && r in 50..5000) onSettingsChange(settings.copy(radiusMeters = r))
            },
            label = { Text("Away radius (meters)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SessionLimitsFields(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    IntSettingField(
        label = "Max session minutes",
        value = settings.maxSessionMinutes,
        min = 1,
        max = 180,
        onValueChange = { onSettingsChange(settings.copy(maxSessionMinutes = it)) },
    )
    Spacer(Modifier.height(8.dp))
    IntSettingField(
        label = "Max extensions per session",
        value = settings.maxExtensions,
        min = 1,
        max = 5,
        onValueChange = { onSettingsChange(settings.copy(maxExtensions = it)) },
    )
    Spacer(Modifier.height(8.dp))
    IntSettingField(
        label = "Quick pause minutes",
        value = settings.quickPauseMinutes,
        min = 1,
        max = 10,
        onValueChange = { onSettingsChange(settings.copy(quickPauseMinutes = it)) },
    )
    Spacer(Modifier.height(8.dp))
    IntSettingField(
        label = "Min sleep gap (hours)",
        value = settings.minSleepGapHours,
        min = 1,
        max = 8,
        onValueChange = { onSettingsChange(settings.copy(minSleepGapHours = it)) },
    )
    Spacer(Modifier.height(8.dp))
    IntSettingField(
        label = "Pause max minutes",
        value = settings.pauseMaxMinutes,
        min = 1,
        max = 480,
        onValueChange = { onSettingsChange(settings.copy(pauseMaxMinutes = it)) },
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SessionSoundSettingsSection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    val context = LocalContext.current
    Text("SESSION END SOUNDS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))
    SessionSoundMoment.entries.forEach { moment ->
        val setting = settings.soundFor(moment)
        SettingsToggleRow(
            title = moment.label,
            checked = setting.enabled,
            onCheckedChange = { enabled ->
                onSettingsChange(settings.withSound(moment, setting.copy(enabled = enabled)))
            },
        )
        if (setting.enabled) {
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                SessionEndSound.entries.forEach { sound ->
                    ToggleSegment(
                        label = sound.label,
                        selected = setting.sound == sound,
                        onClick = {
                            onSettingsChange(settings.withSound(moment, setting.copy(sound = sound)))
                            // Audition the pick right away.
                            SessionSoundPlayer.play(context, sound)
                        },
                    )
                    Spacer(Modifier.width(4.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
internal fun ProductivitySection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
    onOpenQuotes: () -> Unit,
) {
    Text("PRODUCTIVITY REMINDERS", style = MaterialTheme.typography.labelSmall, letterSpacing = 3.sp, color = Mist)
    Spacer(Modifier.height(8.dp))

    SettingsToggleRow(
        title = "Leisure time",
        checked = settings.leisureTimeEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(leisureTimeEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    if (settings.leisureTimeEnabled) {
        OutlinedTextField(
            value = settings.leisureTimeRatioPercent.toString(),
            onValueChange = { v ->
                val ratio = LeisureTime.parseRatioPercent(v.filter(Char::isDigit))
                if (ratio != null) onSettingsChange(settings.copy(leisureTimeRatioPercent = ratio))
            },
            label = { Text("Leisure earn rate (%)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        SettingsToggleRow(
            title = "Carry over leisure time",
            checked = settings.leisureCarryOverEnabled,
            onCheckedChange = { onSettingsChange(settings.copy(leisureCarryOverEnabled = it)) },
        )
        Spacer(Modifier.height(16.dp))
    }

    SettingsToggleRow(
        title = "End-of-day summary",
        checked = settings.endOfDaySummaryEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(endOfDaySummaryEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))

    SettingsToggleRow(
        title = "Quotes",
        checked = settings.quotesEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(quotesEnabled = it)) },
    )
    Spacer(Modifier.height(8.dp))
    TextButton(onClick = onOpenQuotes) { Text("Manage quotes", color = Tide) }

    Spacer(Modifier.height(16.dp))
    ReasonMinimumFields(settings, onSettingsChange)
}

@Composable
private fun ReasonMinimumFields(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    IntSettingField(
        label = "Leisure reason min words (0 = optional)",
        value = settings.leisureReasonMinWords,
        min = 0,
        max = 20,
        onValueChange = { onSettingsChange(settings.copy(leisureReasonMinWords = it)) },
    )
    Spacer(Modifier.height(8.dp))
    IntSettingField(
        label = "Pause reason min words (0 = optional)",
        value = settings.pauseReasonMinWords,
        min = 0,
        max = 20,
        onValueChange = { onSettingsChange(settings.copy(pauseReasonMinWords = it)) },
    )
    Spacer(Modifier.height(8.dp))
    IntSettingField(
        label = "Extension reason min words (0 = optional)",
        value = settings.extensionReasonMinWords,
        min = 0,
        max = 20,
        onValueChange = { onSettingsChange(settings.copy(extensionReasonMinWords = it)) },
    )
    Spacer(Modifier.height(8.dp))
    IntSettingField(
        label = "Reflection min words (0 = optional)",
        value = settings.reflectionMinWords,
        min = 0,
        max = 20,
        onValueChange = { onSettingsChange(settings.copy(reflectionMinWords = it)) },
    )
    Spacer(Modifier.height(8.dp))
}
