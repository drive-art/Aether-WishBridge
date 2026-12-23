package com.aether.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.app.R
import com.aether.app.data.AppSettings
import com.aether.app.data.RollbackManager
import com.aether.app.ui.common.ExpressiveIconButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun RollbackSection(
    rollbackManager: RollbackManager,
    currentSettings: AppSettings,
    onConfirmVersion: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val state by rollbackManager.state.observeAsState(initialValue = RollbackManager.RollbackState())
    var expanded by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var showConfirm by remember { mutableStateOf(false) }
    
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Main card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = when {
                    state.rollbackCompleted -> scheme.primaryContainer.copy(alpha = 0.2f)
                    state.isInTrialPeriod -> scheme.tertiaryContainer.copy(alpha = 0.2f)
                    state.hasSnapshot -> scheme.primaryContainer.copy(alpha = 0.1f)
                    else -> scheme.surfaceContainerHighest.copy(alpha = 0.3f)
                },
            ),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Status icon
                        Box(
                            Modifier.size(40.dp)
                                .background(
                                    color = when {
                                        state.rollbackCompleted -> scheme.primary.copy(alpha = 0.2f)
                                        state.isInTrialPeriod -> scheme.tertiary.copy(alpha = 0.2f)
                                        state.hasSnapshot -> scheme.primary.copy(alpha = 0.1f)
                                        else -> scheme.surfaceContainerHighest.copy(alpha = 0.3f)
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    state.rollbackCompleted -> Icons.Outlined.CheckCircle
                                    state.isInTrialPeriod -> Icons.Outlined.Warning
                                    state.hasSnapshot -> Icons.Outlined.Backup
                                    else -> Icons.Outlined.Info
                                },
                                contentDescription = null,
                                Modifier.size(24.dp),
                                tint = when {
                                    state.rollbackCompleted -> scheme.primary
                                    state.isInTrialPeriod -> scheme.tertiary
                                    state.hasSnapshot -> scheme.primary
                                    else -> scheme.onSurfaceVariant
                                }
                            )
                        }
                        
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                stringResource(R.string.rollback_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = scheme.onSurface
                            )
                            Text(
                                when {
                                    state.rollbackCompleted -> stringResource(R.string.rollback_completed)
                                    state.isInTrialPeriod -> stringResource(R.string.rollback_trial_active)
                                    state.hasSnapshot -> stringResource(R.string.rollback_snapshot_ready)
                                    else -> stringResource(R.string.rollback_no_snapshot)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    
                    // Action buttons
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (running) {
                            ProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = scheme.primary
                            )
                        } else {
                            if (state.isInTrialPeriod) {
                                // Confirm new version button
                                com.aether.app.ui.common.FilledTonalButton(
                                    onClick = { showConfirm = true },
                                    modifier = Modifier.height(36.dp),
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.rollback_confirm_version), style = MaterialTheme.typography.labelLarge)
                                }
                                
                                // Rollback button
                                com.aether.app.ui.common.OutlinedTonalButton(
                                    onClick = { 
                                        running = true
                                        CoroutineScope(Dispatchers.IO).launch {
                                            val result = rollbackManager.requestRollback()
                                            running = false
                                            resultMessage = result.message
                                        }
                                    },
                                    modifier = Modifier.height(36.dp),
                                ) {
                                    Icon(Icons.Outlined.Restore, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.rollback_button), style = MaterialTheme.typography.labelLarge)
                                }
                            } else if (state.hasSnapshot && !state.rollbackCompleted) {
                                // Capture new snapshot
                                ExpressiveIconButton(
                                    onClick = { 
                                        running = true
                                        CoroutineScope(Dispatchers.IO).launch {
                                            rollbackManager.capturePreUpdateSnapshot(currentSettings)
                                            running = false
                                            resultMessage = "Snapshot updated"
                                        }
                                    },
                                    glassDecoration = false,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .semantics { contentDescription = stringResource(R.string.rollback_capture_snapshot) },
                                ) {
                                    Icon(Icons.Outlined.Backup, null, Modifier.size(20.dp))
                                }
                            } else if (state.rollbackCompleted) {
                                // Clear history
                                ExpressiveIconButton(
                                    onClick = { 
                                        rollbackManager.clearSnapshot()
                                        resultMessage = "History cleared"
                                    },
                                    glassDecoration = false,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .semantics { contentDescription = stringResource(R.string.rollback_clear) },
                                ) {
                                    Icon(Icons.Outlined.Delete, null, Modifier.size(20.dp))
                                }
                            }
                            
                            ExpressiveIconButton(
                                onClick = { expanded = !expanded },
                                glassDecoration = false,
                                modifier = Modifier
                                    .size(40.dp)
                                    .semantics { contentDescription = if (expanded) stringResource(R.string.rollback_collapse) else stringResource(R.string.rollback_expand) },
                            ) {
                                Icon(
                                    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    null,
                                    Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
                
                if (expanded) {
                    androidx.compose.material3.HorizontalDivider()
                    
                    // Snapshot info
                    if (state.hasSnapshot) {
                        val snapshot = rollbackManager.getSnapshot()
                        snapshot?.let { snap ->
                            InfoRow("Snapshot version", "${snap.versionName} (${snap.versionCode})")
                            InfoRow("Captured", SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(snap.timestamp)))
                            InfoRow("Trial ends", if (state.isInTrialPeriod) 
                                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(state.trialPeriodEnds))
                                else "Trial ended"
                            )
                        }
                        
                        // Changes comparison
                        androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 8.dp, bottom = 8.dp))
                        Text(
                            stringResource(R.string.rollback_changes),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = scheme.onSurface
                        )
                        
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(rollbackManager.getHumanReadableChanges(currentSettings)) { change ->
                                Text(change, style = MaterialTheme.typography.bodySmall, color = scheme.onSurface, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                            }
                        }
                    }
                    
                    // Result message
                    resultMessage?.let { msg ->
                        androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 8.dp))
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), tint = scheme.primary)
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = scheme.onSurface, modifier = Modifier.weight(1f))
                        }
                    }
                    
                    // Confirm dialog trigger
                    if (showConfirm) {
                        androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 16.dp, bottom = 8.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            com.aether.app.ui.common.FilledTonalButton(
                                onClick = { 
                                    rollbackManager.confirmNewVersion()
                                    onConfirmVersion()
                                    showConfirm = false
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.rollback_confirm_yes))
                            }
                            com.aether.app.ui.common.OutlinedTonalButton(
                                onClick = { showConfirm = false },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(stringResource(R.string.rollback_confirm_no))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
