package com.aether.app.ui.chat.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.NoteAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.aether.app.ui.common.ExpressiveIconButton
import com.aether.app.ui.theme.AetherGlassSurface

/**
 * Thought Pad - a collapsible scratchpad for user's temporary notes and thoughts.
 * Supports both per-chat and global scratchpads.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThoughtPad(
    sessionId: String?,
    onClose: () -> Unit,
    isGlobal: Boolean = false,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    
    val storageKey = if (isGlobal) "thoughtpad_global" else "thoughtpad_${sessionId ?: "global"}"
    var text by remember { mutableStateOf(
        context.getSharedPreferences("thoughtpad_prefs", android.content.Context.MODE_PRIVATE)
            .getString(storageKey, "")
    ) }
    var expanded by remember { mutableStateOf(false) }
    
    val hasText = text.isNotBlank()
    
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Toggle button in composer leading area
        ExpressiveIconButton(
            onClick = { expanded = !expanded },
            glassDecoration = false,
            modifier = Modifier
                .width(44.dp)
                .semantics { 
                    contentDescription = if (expanded) stringResource(R.string.thoughtpad_close) else stringResource(R.string.thoughtpad_open) 
                },
            shape = RoundedCornerShape(12.dp),
            colors = ExpressiveIconButton.defaultColors(
                containerColor = if (expanded) scheme.primaryContainer else Color.Transparent,
                contentColor = if (expanded) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            ),
        ) {
            Icon(
                if (expanded) Icons.Outlined.Lightbulb else Icons.Outlined.NoteAlt,
                null,
                Modifier.size(20.dp),
                tint = if (expanded) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
            )
        }
        
        // Expanded scratchpad
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(androidx.compose.animation.core.spring(0.7f, 400f)) + fadeIn(androidx.compose.animation.core.tween(150)),
            exit = shrinkVertically(androidx.compose.animation.core.spring(0.9f, 500f)) + fadeOut(androidx.compose.animation.core.tween(100)),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                colors = CardDefaults.cardColors(
                    containerColor = scheme.surfaceContainerHighest.copy(alpha = 0.5f),
                ),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Lightbulb, null, Modifier.size(20.dp), tint = scheme.primary)
                            Text(
                                stringResource(if (isGlobal) R.string.thoughtpad_global_title else R.string.thoughtpad_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = scheme.onSurface
                            )
                        }
                        ExpressiveIconButton(
                            onClick = { expanded = false; onClose() },
                            glassDecoration = false,
                            modifier = Modifier.semantics { contentDescription = stringResource(R.string.thoughtpad_close) },
                        ) {
                            Icon(Icons.Outlined.Close, null, Modifier.size(18.dp))
                        }
                    }
                    
                    BasicTextField(
                        value = text,
                        onValueChange = { newText ->
                            text = newText
                            context.getSharedPreferences("thoughtpad_prefs", android.content.Context.MODE_PRIVATE)
                                .edit().putString(storageKey, newText).apply()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp)
                            .padding(8.dp)
                            .background(
                                color = scheme.surfaceContainer.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(12.dp)
                            ),
                        singleLine = false,
                        keyboardOptions = KeyboardOptions.Default.copy(imeAction = android.view.inputmethod.EditorInfo.IME_ACTION_NONE),
                        textStyle = MaterialTheme.typography.bodyMedium,
                    )
                    
                    if (hasText) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                stringResource(R.string.thoughtpad_saved_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Global Thought Pad button for sidebar / main screen - opens full-screen global scratchpad.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlobalThoughtPadButton(
    onOpen: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ExpressiveIconButton(
        onClick = onOpen,
        glassDecoration = false,
        modifier = Modifier
            .size(44.dp)
            .semantics { contentDescription = stringResource(R.string.thoughtpad_global_open) },
        shape = RoundedCornerShape(12.dp),
    ) {
        Icon(Icons.Outlined.Lightbulb, null, Modifier.size(22.dp), tint = scheme.onSurfaceVariant)
    }
}

/**
 * Full-screen global thought pad dialog/sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlobalThoughtPadSheet(
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    
    val storageKey = "thoughtpad_global"
    var text by remember { mutableStateOf(
        context.getSharedPreferences("thoughtpad_prefs", android.content.Context.MODE_PRIVATE)
            .getString(storageKey, "")
    ) }
    val hasText = text.isNotBlank()
    
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Lightbulb, null, Modifier.size(24.dp), tint = scheme.primary)
                Text(
                    stringResource(R.string.thoughtpad_global_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.onSurface
                )
            }
            ExpressiveIconButton(
                onClick = onClose,
                glassDecoration = false,
            ) {
                Icon(Icons.Outlined.Close, null, Modifier.size(20.dp))
            }
        }
        
        BasicTextField(
            value = text,
            onValueChange = { newText ->
                text = newText
                context.getSharedPreferences("thoughtpad_prefs", android.content.Context.MODE_PRIVATE)
                    .edit().putString(storageKey, newText).apply()
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp)
                .padding(12.dp)
                .background(
                    color = scheme.surfaceContainer.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(16.dp)
                ),
            singleLine = false,
            keyboardOptions = KeyboardOptions.Default.copy(imeAction = android.view.inputmethod.EditorInfo.IME_ACTION_NONE),
            textStyle = MaterialTheme.typography.bodyMedium,
        )
        
        if (hasText) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    stringResource(R.string.thoughtpad_saved_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
}
