package com.aether.app.ui.chat.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aether.app.R
import com.aether.app.core.ChatMessage

/**
 * Continuation hints shown under an assistant answer: suggested follow-up files,
 * commits, and links the user might want to explore next.
 * 
 * TODO: Currently a stub - requires backend integration to extract file/commit/link
 * references from the assistant's response. The generation metadata doesn't yet
 * contain structured continuation hints. When the LLM provider returns tool calls
 * with file paths, git commits, or URLs, we should parse and surface them here.
 */
@Composable
internal fun ContinuationHints(
    message: ChatMessage,
    onOpenFile: (String) -> Unit,
    onOpenCommit: (String) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    // Stub: no structured continuation hints available yet in generation metadata
    // Return early - component renders nothing until backend provides data
    // TODO: Parse tool calls from message.toolCalls for file operations, git commits, web searches
    if (message.toolCalls.isEmpty()) return
    
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    
    // Extract from tool calls (basic implementation)
    val hints = remember(message.toolCalls) {
        extractHintsFromToolCalls(message.toolCalls)
    }
    
    if (hints.isEmpty()) return
    
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Files section
        if (hints.files.isNotEmpty()) {
            HintSection(
                title = stringResource(R.string.continuation_files),
                icon = Icons.Outlined.FileCopy,
                items = hints.files.take(5),
                onClick = { onOpenFile(it) },
                emptyText = stringResource(R.string.continuation_no_files),
            )
        }
        
        // Commits section
        if (hints.commits.isNotEmpty()) {
            HintSection(
                title = stringResource(R.string.continuation_commits),
                icon = Icons.Outlined.FolderOpen,
                items = hints.commits.take(5),
                onClick = { onOpenCommit(it) },
                emptyText = stringResource(R.string.continuation_no_commits),
            )
        }
        
        // Links section
        if (hints.links.isNotEmpty()) {
            HintSection(
                title = stringResource(R.string.continuation_links),
                icon = Icons.Outlined.Link,
                items = hints.links.take(5),
                onClick = { onOpenLink(it) },
                emptyText = stringResource(R.string.continuation_no_links),
            )
        }
    }
}

@Composable
private fun HintSection(
    @StringRes title: Int,
    icon: androidx.compose.material.icons.outlined.ImageVector,
    items: List<String>,
    onClick: (String) -> Unit,
    @StringRes emptyText: Int,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    
    if (items.isEmpty()) return
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = scheme.surfaceContainerHighest.copy(alpha = 0.5f),
        ),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(icon, null, Modifier.size(16.dp), tint = scheme.primary)
                    Text(
                        stringResource(title),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.onSurface
                    )
                }
            }
            
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items.forEach { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp, horizontal = 8.dp)
                            .background(
                                color = scheme.surfaceContainer.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable(onClick = { onClick(item) }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(icon, null, Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
                        Text(
                            item,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Outlined.Code, null, Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private data class ContinuationHints(
    val files: List<String> = emptyList(),
    val commits: List<String> = emptyList(),
    val links: List<String> = emptyList(),
    val isEmpty: Boolean
        get() = files.isEmpty() && commits.isEmpty() && links.isEmpty()
)

private fun extractHintsFromToolCalls(toolCalls: List<com.aether.app.core.ToolCallData>): ContinuationHints {
    val files = mutableSetOf<String>()
    val commits = mutableSetOf<String>()
    val links = mutableSetOf<String>()
    
    for (call in toolCalls) {
        // Extract file paths from tool arguments/results
        call.arguments?.let { args ->
            // Common file tool patterns
            args.jsonObject?.keys?.forEach { key ->
                if (key.lowercase().contains("path") || key.lowercase().contains("file")) {
                    args.jsonObject[key]?.jsonPrimitive?.content?.let { files.add(it) }
                }
            }
        }
        
        // Extract from tool results
        call.result?.let { result ->
            // Git commit hashes (short)
            result.toRegex("\\b[0-9a-f]{7,40}\\b").findAll().forEach { commit ->
                commits.add(it.value)
            }
            // URLs
            result.toRegex("https?://[^\\s\"'>]+").findAll().forEach { url ->
                links.add(it.value)
            }
            // File paths
            result.toRegex("(/[\\w./-]+\\.[\\w]+)").findAll().forEach { path ->
                files.add(it.value)
            }
        }
    }
    
    return ContinuationHints(
        files = files.toList(),
        commits = commits.toList(),
        links = links.toList(),
    )
}
