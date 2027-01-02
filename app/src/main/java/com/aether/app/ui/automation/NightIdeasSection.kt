package com.aether.app.ui.automation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.app.automation.AutomationManager
import com.aether.app.automation.AutomationTask
import com.aether.app.automation.NightIdea
import com.aether.app.automation.NightIdeaQueue
import com.aether.app.automation.NightIdeaStatus
import com.aether.app.automation.nextPendingNightIdea

@Composable
fun NightIdeasSection(
    queue: NightIdeaQueue,
    manager: AutomationManager,
    projectId: String?,
    projectName: String?,
) {
    val ideas by queue.ideas.collectAsStateWithLifecycle()
    var title by rememberSaveable { mutableStateOf("") }
    var prompt by rememberSaveable { mutableStateOf("") }
    val next = nextPendingNightIdea(ideas)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Night ideas", style = MaterialTheme.typography.titleMedium)
            if (ideas.isEmpty()) {
                Text("No night ideas yet.")
            }
            ideas.forEach { idea ->
                Text(idea.status.name + " · " + idea.title)
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Idea") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    queue.add(NightIdea(title = title.trim(), prompt = prompt.trim()))
                    title = ""
                    prompt = ""
                },
                enabled = title.isNotBlank() && prompt.isNotBlank(),
            ) {
                Text("Add to night queue")
            }
            Button(
                onClick = {
                    if (next != null && projectId != null && projectName != null) {
                        val task = AutomationTask(
                            title = next.title,
                            prompt = next.prompt,
                            projectId = projectId,
                            projectName = projectName,
                        )
                        manager.save(task)
                        queue.update(next.id) {
                            it.copy(
                                status = NightIdeaStatus.RUNNING,
                                startedAt = System.currentTimeMillis(),
                            )
                        }
                        manager.runNow(task.id)
                    }
                },
                enabled = next != null && projectId != null && projectName != null,
            ) {
                Text("Run next idea")
            }
        }
    }
}
