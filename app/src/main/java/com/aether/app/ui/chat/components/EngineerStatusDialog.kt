package com.aether.app.ui.chat.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.app.R
import com.aether.app.agent.TaskResult
import com.aether.app.data.CharacterState
import com.aether.app.data.LiveCharacterSettings
import com.aether.app.data.LiveCharacterType
import com.aether.app.data.SystemMonitor
import com.aether.app.ui.common.LiveCharacterIcon

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EngineerStatusDialog(
    characterName: String,
    characterType: LiveCharacterType,
    intensity: Int,
    systemMonitor: SystemMonitor?,
    isTaskRunning: Boolean,
    lastTaskResult: TaskResult?,
    onDismiss: () -> Unit,
) {
    val uiContext = androidx.compose.ui.platform.LocalContext.current

    // Collect system metrics for display
    val cpuUsage by systemMonitor?.cpuUsage?.collectAsStateWithLifecycle(initialValue = 0f) ?: 0f
    val temperature by systemMonitor?.temperature?.collectAsStateWithLifecycle(initialValue = 25) ?: 25
    val thermalStatus by systemMonitor?.thermalStatus?.collectAsStateWithLifecycle(initialValue = com.aether.app.data.ThermalStatus.NORMAL) ?: com.aether.app.data.ThermalStatus.NORMAL
    val batteryLevel by systemMonitor?.batteryLevel?.collectAsStateWithLifecycle(initialValue = 100) ?: 100
    val isCharging by systemMonitor?.isCharging?.collectAsStateWithLifecycle(initialValue = false) ?: false

    // Derive character state
    val characterState = com.aether.app.data.deriveCharacterState(
        cpuUsage = cpuUsage,
        temperature = temperature,
        thermalStatus = thermalStatus,
        isAppActive = true,
        isTaskRunning = isTaskRunning,
        lastTaskResult = lastTaskResult
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.engineer_status_title), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) {
                    Icon(androidx.compose.material.icons.Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(24.dp))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .width(320.dp)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Character display with name
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiveCharacterIcon(
                        type = characterType,
                        intensity = intensity,
                        characterName = characterName,
                        modifier = Modifier.size(80.dp),
                        systemMonitor = systemMonitor,
                        isTaskRunning = isTaskRunning,
                        lastTaskResult = lastTaskResult
                    )
                    Text(
                        text = characterName,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = getCharacterTypeLabel(characterType, uiContext),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Divider()

                // System metrics
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(stringResource(R.string.engineer_status_system), style = MaterialTheme.typography.titleSmall)
                    
                    MetricRow(
                        label = stringResource(R.string.engineer_status_cpu),
                        value = "${cpuUsage.roundToInt()}%",
                        color = when {
                            cpuUsage > 80 -> MaterialTheme.colorScheme.error
                            cpuUsage > 50 -> MaterialTheme.colorScheme.warning
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                    
                    MetricRow(
                        label = stringResource(R.string.engineer_status_temp),
                        value = "$temperature°C",
                        color = when {
                            temperature >= 50 -> MaterialTheme.colorScheme.error
                            temperature >= 40 -> MaterialTheme.colorScheme.warning
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                    
                    MetricRow(
                        label = stringResource(R.string.engineer_status_thermal),
                        value = thermalStatus.name,
                        color = when (thermalStatus) {
                            com.aether.app.data.ThermalStatus.CRITICAL -> MaterialTheme.colorScheme.error
                            com.aether.app.data.ThermalStatus.SERIOUS -> MaterialTheme.colorScheme.warning
                            com.aether.app.data.ThermalStatus.WARNING -> MaterialTheme.colorScheme.warning
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                    
                    MetricRow(
                        label = stringResource(R.string.engineer_status_battery),
                        value = "$batteryLevel%${if (isCharging) " ⚡" else ""}",
                        color = when {
                            batteryLevel < 20 && !isCharging -> MaterialTheme.colorScheme.warning
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                    
                    MetricRow(
                        label = stringResource(R.string.engineer_status_state),
                        value = getCharacterStateLabel(characterState, uiContext),
                        color = when (characterState) {
                            CharacterState.ERROR -> MaterialTheme.colorScheme.error
                            CharacterState.THINKING -> MaterialTheme.colorScheme.primary
                            CharacterState.WORKING -> MaterialTheme.colorScheme.secondary
                            CharacterState.HAPPY -> MaterialTheme.colorScheme.success
                            CharacterState.TIRED, CharacterState.WARMING -> MaterialTheme.colorScheme.warning
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                Divider()

                // Character settings summary
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(stringResource(R.string.engineer_status_settings), style = MaterialTheme.typography.titleSmall)
                    
                    SettingRow(
                        label = stringResource(R.string.engineer_status_intensity),
                        value = "$intensity%"
                    )
                    
                    SettingRow(
                        label = stringResource(R.string.engineer_status_type),
                        value = getCharacterTypeLabel(characterType, uiContext)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.engineer_status_close))
            }
        }
    )
}

@Composable
private fun MetricRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = color)
    )
}

@Composable
private fun SettingRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun getCharacterTypeLabel(type: LiveCharacterType, context: android.content.Context): String = when (type) {
    LiveCharacterType.FOX -> context.getString(R.string.live_character_type_fox)
    LiveCharacterType.OWL -> context.getString(R.string.live_character_type_owl)
    LiveCharacterType.ROBOT -> context.getString(R.string.live_character_type_robot)
    LiveCharacterType.LETTER_A -> context.getString(R.string.live_character_type_letter_a)
}

private fun getCharacterStateLabel(state: CharacterState, context: android.content.Context): String = when (state) {
    CharacterState.SLEEPING -> context.getString(R.string.engineer_status_state_sleeping)
    CharacterState.IDLE -> context.getString(R.string.engineer_status_state_idle)
    CharacterState.THINKING -> context.getString(R.string.engineer_status_state_thinking)
    CharacterState.WORKING -> context.getString(R.string.engineer_status_state_working)
    CharacterState.WARMING -> context.getString(R.string.engineer_status_state_warming)
    CharacterState.TIRED -> context.getString(R.string.engineer_status_state_tired)
    CharacterState.HAPPY -> context.getString(R.string.engineer_status_state_happy)
    CharacterState.ERROR -> context.getString(R.string.engineer_status_state_error)
}
