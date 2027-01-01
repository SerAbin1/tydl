package io.github.serabin1.tydl.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.LeisureTime

@Composable
internal fun FocusGuardSection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    SettingsSectionHeader("FOCUS GUARD")
    SettingsGroup {
        AwayModeSettings(settings, onSettingsChange)
    }
    Spacer(Modifier.height(12.dp))
    SettingsGroup {
        SessionLimitsFields(settings, onSettingsChange)
    }
    Spacer(Modifier.height(12.dp))
    SettingsGroup {
        ReasonMinimumFields(settings, onSettingsChange)
    }
}

@Composable
private fun AwayModeSettings(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    SettingsToggleRow(
        title = "Away mode",
        checked = settings.awayModeEnabled,
        onCheckedChange = { onSettingsChange(settings.copy(awayModeEnabled = it)) },
    )
    if (settings.awayModeEnabled) {
        SettingsNumberField(
            label = "Away radius",
            value = settings.radiusMeters,
            range = 50..5000,
            suffix = "m",
            onCommit = { onSettingsChange(settings.copy(radiusMeters = it)) },
        )
    }
}

@Composable
private fun SessionLimitsFields(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    SettingsNumberField(
        label = "Max session",
        value = settings.maxSessionMinutes,
        range = 1..180,
        suffix = "min",
        onCommit = { onSettingsChange(settings.copy(maxSessionMinutes = it)) },
    )
    SettingsStepperRow(
        title = "Max extensions",
        value = settings.maxExtensions,
        range = 1..5,
        onValueChange = { onSettingsChange(settings.copy(maxExtensions = it)) },
    )
    SettingsStepperRow(
        title = "Quick pause",
        value = settings.quickPauseMinutes,
        range = 1..10,
        unit = "min",
        onValueChange = { onSettingsChange(settings.copy(quickPauseMinutes = it)) },
    )
    SettingsNumberField(
        label = "Max pause",
        value = settings.pauseMaxMinutes,
        range = 1..480,
        suffix = "min",
        onCommit = { onSettingsChange(settings.copy(pauseMaxMinutes = it)) },
    )
}

@Composable
private fun ReasonMinimumFields(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    SettingsStepperRow(
        title = "Leisure reason",
        value = settings.leisureReasonMinWords,
        range = 0..20,
        unit = "words",
        onValueChange = { onSettingsChange(settings.copy(leisureReasonMinWords = it)) },
    )
    SettingsStepperRow(
        title = "Pause reason",
        value = settings.pauseReasonMinWords,
        range = 0..20,
        unit = "words",
        onValueChange = { onSettingsChange(settings.copy(pauseReasonMinWords = it)) },
    )
    SettingsStepperRow(
        title = "Extension reason",
        value = settings.extensionReasonMinWords,
        range = 0..20,
        unit = "words",
        onValueChange = { onSettingsChange(settings.copy(extensionReasonMinWords = it)) },
    )
    SettingsStepperRow(
        title = "Reflection",
        value = settings.reflectionMinWords,
        range = 0..20,
        unit = "words",
        onValueChange = { onSettingsChange(settings.copy(reflectionMinWords = it)) },
    )
}

@Composable
internal fun RemindersSection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
    onOpenQuotes: () -> Unit,
) {
    SettingsSectionHeader("REMINDERS")
    SettingsGroup {
        SettingsToggleRow(
            title = "Leisure time",
            checked = settings.leisureTimeEnabled,
            onCheckedChange = { onSettingsChange(settings.copy(leisureTimeEnabled = it)) },
        )
        if (settings.leisureTimeEnabled) {
            SettingsNumberField(
                label = "Leisure earn rate",
                value = settings.leisureTimeRatioPercent,
                range = LeisureTime.MIN_RATIO_PERCENT..LeisureTime.MAX_RATIO_PERCENT,
                suffix = "%",
                onCommit = { onSettingsChange(settings.copy(leisureTimeRatioPercent = it)) },
            )
            SettingsToggleRow(
                title = "Carry over leisure time",
                checked = settings.leisureCarryOverEnabled,
                onCheckedChange = { onSettingsChange(settings.copy(leisureCarryOverEnabled = it)) },
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    SettingsGroup {
        SettingsToggleRow(
            title = "End-of-day summary",
            checked = settings.endOfDaySummaryEnabled,
            onCheckedChange = { onSettingsChange(settings.copy(endOfDaySummaryEnabled = it)) },
        )
        SettingsToggleRow(
            title = "Quotes",
            checked = settings.quotesEnabled,
            onCheckedChange = { onSettingsChange(settings.copy(quotesEnabled = it)) },
        )
        SettingsActionRow(
            title = "Manage quotes",
            action = "Open",
            onClick = onOpenQuotes,
        )
    }
}

@Composable
internal fun HabitInsightsSection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
    onStreakThresholdChange: (Int) -> Unit,
) {
    SettingsSectionHeader("HABIT INSIGHTS")
    SettingsGroup {
        SettingsToggleRow(
            title = "Streak",
            checked = settings.streakEnabled,
            onCheckedChange = { onSettingsChange(settings.copy(streakEnabled = it)) },
        )
        if (settings.streakEnabled) {
            StreakSettingsSection(settings, onSettingsChange, onStreakThresholdChange)
        }
        SettingsToggleRow(
            title = "Habit graph",
            checked = settings.habitGraphEnabled,
            onCheckedChange = { onSettingsChange(settings.copy(habitGraphEnabled = it)) },
        )
    }
}
