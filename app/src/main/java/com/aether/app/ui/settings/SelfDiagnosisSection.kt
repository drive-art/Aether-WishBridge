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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.Error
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
import com.aether.app.data.SelfDiagnosisJournal
import com.aether.app.data.HealthReport
import com.aether.app.ui.common.ExpressiveIconButton
import kotlinx.coroutines.launch

@Composable
internal fun SelfDiagnosisSection(
    journal: SelfDiagnosisJournal,
    onRunDiagnosis: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val reports by journal.reports.collectAsStateWithLifecycle()
    val currentSnapshot by journal.currentSnapshot.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    
    val latestReport = reports.lastOrNull()
    
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Main card with current status
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = when (latestReport?.severity) {
                    HealthReport.Severity.HEALTHY -> scheme.primaryContainer.copy(alpha = 0.2f)
                    HealthReport.Severity.WARNING -> scheme.tertiaryContainer.copy(alpha = 0.2f)
                    HealthReport.Severity.CRITICAL -> scheme.errorContainer.copy(alpha = 0.2f)
                    null -> scheme.surfaceContainerHighest.copy(alpha = 0.3f)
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
                                    color = when (latestReport?.severity) {
                                        HealthReport.Severity.HEALTHY -> scheme.primary.copy(alpha = 0.2f)
                                        HealthReport.Severity.WARNING -> scheme.tertiary.copy(alpha = 0.2f)
                                        HealthReport.Severity.CRITICAL -> scheme.error.copy(alpha = 0.2f)
                                        null -> scheme.surfaceContainerHighest.copy(alpha = 0.3f)
                                    },
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (latestReport?.severity) {
                                    HealthReport.Severity.HEALTHY -> Icons.Outlined.CheckCircle
                                    HealthReport.Severity.WARNING -> Icons.Outlined.Warning
                                    HealthReport.Severity.CRITICAL -> Icons.Outlined.Error
                                    null -> Icons.Outlined.Info
                                },
                                contentDescription = null,
                                Modifier.size(24.dp),
                                tint = when (latestReport?.severity) {
                                    HealthReport.Severity.HEALTHY -> scheme.primary
                                    HealthReport.Severity.WARNING -> scheme.tertiary
                                    HealthReport.Severity.CRITICAL -> scheme.error
                                    null -> scheme.onSurfaceVariant
                                }
                            )
                        }
                        
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                stringResource(R.string.self_diagnosis_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = scheme.onSurface
                            )
                            Text(
                                latestReport?.summary ?: stringResource(R.string.self_diagnosis_no_data),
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
                            ExpressiveIconButton(
                                onClick = {
                                    running = true
                                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                        journal.collectSnapshot()
                                        journal.generateReport()
                                        running = false
                                    }
                                },
                                glassDecoration = false,
                                modifier = Modifier
                                    .size(40.dp)
                                    .semantics { contentDescription = stringResource(R.string.self_diagnosis_refresh) },
                            ) {
                                Icon(Icons.Outlined.Refresh, null, Modifier.size(20.dp))
                            }
                            
                            ExpressiveIconButton(
                                onClick = { expanded = !expanded },
                                glassDecoration = false,
                                modifier = Modifier
                                    .size(40.dp)
                                    .semantics { contentDescription = if (expanded) stringResource(R.string.self_diagnosis_collapse) else stringResource(R.string.self_diagnosis_expand) },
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
                
                if (expanded && latestReport != null) {
                    androidx.compose.material3.HorizontalDivider()
                    
                    // Details
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(latestReport.details) { detail ->
                            DetailRow(detail)
                        }
                    }
                    
                    // Suggested actions
                    if (latestReport.suggestedActions.isNotEmpty()) {
                        androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 8.dp, bottom = 8.dp))
                        Text(
                            stringResource(R.string.self_diagnosis_suggested_actions),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = scheme.onSurface
                        )
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(latestReport.suggestedActions) { action ->
                                ActionRow(
                                    action = action,
                                    onApprove = {
                                        // TODO: Implement action execution with approval
                                        // For now just show toast
                                        android.widget.Toast.makeText(
                                            context,
                                            "Action approved: ${action.title} - requires implementation",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }
                        }
                    }
                    
                    // History link
                    if (reports.size > 1) {
                        androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 8.dp))
                        TextButton(
                            onClick = { showDetails = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.self_diagnosis_view_history), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(detail: HealthReport.Detail) {
    val scheme = MaterialTheme.colorScheme
    val (icon, iconColor, bgColor) = when (detail.status) {
        HealthReport.Detail.Status.OK -> Icons.Outlined.CheckCircle to scheme.primary to scheme.primaryContainer.copy(alpha = 0.2f)
        HealthReport.Detail.Status.WARNING -> Icons.Outlined.Warning to scheme.tertiary to scheme.tertiaryContainer.copy(alpha = 0.2f)
        HealthReport.Detail.Status.CRITICAL -> Icons.Outlined.Error to scheme.error to scheme.errorContainer.copy(alpha = 0.2f)
    }
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(32.dp)
                    .background(iconColor.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, Modifier.size(18.dp), tint = iconColor)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(detail.metric, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium), color = scheme.onSurface)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(detail.value, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                    Text("(${detail.threshold})", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ActionRow(
    action: HealthReport.SuggestedAction,
    onApprove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = scheme.surfaceContainerHighest.copy(alpha = 0.3f),
        ),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(action.title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium), color = scheme.onSurface)
                Text(action.description, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (action.autoFixAvailable) {
                    Text(stringResource(R.string.self_diagnosis_auto_fix_available), style = MaterialTheme.typography.labelSmall, color = scheme.primary)
                }
            }
            if (action.requiresApproval) {
                com.aether.app.ui.common.FilledTonalButton(
                    onClick = onApprove,
                    modifier = Modifier.height(36.dp),
                ) {
                    Text(stringResource(R.string.self_diagnosis_approve), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
