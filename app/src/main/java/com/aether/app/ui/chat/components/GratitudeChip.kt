package com.aether.app.ui.chat.components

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.app.R
import com.aether.app.core.ChatMessage

/**
 * Gratitude chip shown under assistant answers - lets user say thanks.
 * Stores locally, shown as a small heart that fills when tapped.
 */
@Composable
internal fun GratitudeChip(
    message: ChatMessage,
    onGratitude: (String, Boolean) -> Unit, // messageId, isThanked
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    
    // Check if this message was already thanked (stored locally)
    val thankedKey = "gratitude_${message.id}"
    var isThanked by remember { mutableStateOf(
        context.getSharedPreferences("gratitude_prefs", android.content.Context.MODE_PRIVATE)
            .getBoolean(thankedKey, false)
    ) }
    
    // Only show for assistant messages with content
    if (message.role != com.aether.app.core.Role.ASSISTANT || message.text.isBlank()) return
    
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isThanked) scheme.primaryContainer.copy(alpha = 0.3f) else scheme.surfaceContainerHighest.copy(alpha = 0.3f),
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 16.dp)
                .clickable { 
                    isThanked = !isThanked
                    context.getSharedPreferences("gratitude_prefs", android.content.Context.MODE_PRIVATE)
                        .edit().putBoolean(thankedKey, isThanked).apply()
                    onGratitude(message.id.orEmpty(), isThanked)
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (isThanked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    null,
                    Modifier.size(20.dp),
                    tint = if (isThanked) scheme.primary else scheme.onSurfaceVariant
                )
                Text(
                    if (isThanked) stringResource(R.string.gratitude_thanked) else stringResource(R.string.gratitude_say_thanks),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (isThanked) scheme.primary else scheme.onSurfaceVariant
                )
            }
            
            if (isThanked) {
                Box(
                    Modifier.size(8.dp)
                        .background(scheme.primary, CircleShape)
                )
            }
        }
    }
}
