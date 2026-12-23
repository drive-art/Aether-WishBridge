package com.aether.app.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.app.R
import com.aether.app.data.AppSettings
import com.aether.app.data.LiveCharacterSettings
import com.aether.app.data.LiveCharacterType
import com.aether.app.data.SettingsRepository
import com.aether.app.ui.common.SettingsIconBadge
import com.aether.app.ui.common.SettingsTone
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LiveCharacterSection(settings: AppSettings, repository: SettingsRepository) {
    val scope = rememberCoroutineScope()
    val uiContext = androidx.compose.ui.platform.LocalContext.current

    var liveSettings by remember(settings.liveCharacterSettings) { mutableStateOf(settings.liveCharacterSettings) }

    SettingsPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.live_character_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.live_character_description), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            // Enabled switch
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.live_character_enabled), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.live_character_enabled_hint), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = liveSettings.enabled,
                    onCheckedChange = { enabled ->
                        val newSettings = liveSettings.copy(enabled = enabled)
                        liveSettings = newSettings
                        scope.launch { repository.setLiveCharacterSettings(newSettings) }
                    }
                )
            }

            if (liveSettings.enabled) {
                // Character name input
                Column(Modifier.padding(top = 8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.live_character_name), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.live_character_name_hint), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedTextField(
                            value = liveSettings.characterName,
                            onValueChange = { newName ->
                                val newSettings = liveSettings.copy(characterName = newName)
                                liveSettings = newSettings
                                scope.launch { repository.setLiveCharacterSettings(newSettings) }
                            },
                            modifier = Modifier.width(200.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                            label = { Text(stringResource(R.string.live_character_name)) }
                        )
                    }
                }

                // Character type dropdown
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.live_character_type), style = MaterialTheme.typography.titleMedium)
                    }
                    DropdownMenuButton(text = { Text(getCharacterLabel(liveSettings.type)) }) {
                        DropdownMenu(onDismissRequest = { }) {
                            LiveCharacterType.values().forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(getCharacterLabel(type)) },
                                    onClick = {
                                        val newSettings = liveSettings.copy(type = type)
                                        liveSettings = newSettings
                                        scope.launch { repository.setLiveCharacterSettings(newSettings) }
                                    }
                                )
                            }
                        }
                    }
                }

                // Intensity slider
                Column(Modifier.padding(top = 8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.live_character_intensity), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.live_character_intensity_hint), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${liveSettings.intensity}%", style = MaterialTheme.typography.labelLarge)
                    }
                    RangeSlider(
                        modifier = Modifier.fillMaxWidth(),
                        valueRange = 0f..100f,
                        valueStart = liveSettings.intensity.toFloat(),
                        onValueChangeStart = { newValue ->
                            val newSettings = liveSettings.copy(intensity = newValue.roundToInt())
                            liveSettings = newSettings
                            scope.launch { repository.setLiveCharacterSettings(newSettings) }
                        },
                        onValueChangeEnd = { },
                        steps = 10,
                        label = { "${it.roundToInt()}%" }
                    )
                }
            }
        }
    }
}

private fun getCharacterLabel(type: LiveCharacterType): String {
    val uiContext = androidx.compose.ui.platform.LocalContext.current
    return when (type) {
        LiveCharacterType.FOX -> uiContext.getString(R.string.live_character_type_fox)
        LiveCharacterType.OWL -> uiContext.getString(R.string.live_character_type_owl)
        LiveCharacterType.ROBOT -> uiContext.getString(R.string.live_character_type_robot)
        LiveCharacterType.LETTER_A -> uiContext.getString(R.string.live_character_type_letter_a)
    }
}
