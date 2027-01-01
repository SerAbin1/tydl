package io.github.serabin1.tydl.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.serabin1.tydl.data.TydlSettings
import io.github.serabin1.tydl.domain.SessionEndSound
import io.github.serabin1.tydl.domain.SessionSoundMoment
import io.github.serabin1.tydl.guard.SessionSoundPlayer

@Composable
internal fun SessionSoundSection(
    settings: TydlSettings,
    onSettingsChange: (TydlSettings) -> Unit,
) {
    val context = LocalContext.current
    SettingsSectionHeader("SESSION END SOUNDS")
    SettingsGroup {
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
                SoundPickerRow(
                    sound = setting.sound,
                    onSelect = { sound ->
                        onSettingsChange(settings.withSound(moment, setting.copy(sound = sound)))
                        SessionSoundPlayer.play(context, sound)
                    },
                )
            }
        }
    }
}

@Composable
private fun SoundPickerRow(
    sound: SessionEndSound,
    onSelect: (SessionEndSound) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        SettingsActionRow(
            title = "Sound",
            subtitle = sound.label,
            action = "Change",
            onClick = { expanded = true },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SessionEndSound.entries.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.label) },
                    onClick = {
                        expanded = false
                        onSelect(choice)
                    },
                )
            }
        }
    }
}
