package com.aether.app.local

import com.aether.app.agent.TaskRecord
import com.aether.app.data.AppSettings
import com.aether.app.data.ModelSelectionMode
import com.aether.app.llm.ProviderConfig
// import com.aether.app.llm.ProviderRepository  // DISABLED: not available in Separation 1
import com.aether.app.tools.SecretRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.io.File
import java.util.UUID

/**
 * Manages model loading, switching with transactions, and automatic model selection.
 * Handles the model layer for autonomous operation.
 */
internal class ModelManager(
    private val container: com.aether.app.AppContainer,
    private val settings: com.aether.app.data.SettingsRepository,
    // private val providerRepository: ProviderRepository,  // DISABLED: not available in Separation 1
    private val localModelManager: LocalModelManager,
) {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val switchMutex = Mutex()
    private val switchHistory = MutableStateFlow<List<ModelSwitchEvent>>(emptyList())
    val switchHistoryFlow = switchHistory.asStateFlow()

    /** Current model switch state for UI. */
    private val _switchState = MutableStateFlow<ModelSwitchState>(ModelSwitchState.Idle)
    val switchState = _switchState.asStateFlow()

    /** Attempt counter for death-loop protection. */
    private var switchAttemptsThisSession = 0
    private var sessionStartTime = System.currentTimeMillis()

    /** Check if we should reset the attempt counter (new session). */
    private fun checkSessionReset() {
        val now = System.currentTimeMillis()
        if (now - sessionStartTime > 30 * 60 * 1000) { // 30 minutes
            switchAttemptsThisSession = 0
            sessionStartTime = now
        }
    }

    /**
     * Switch to a new model with transactional semantics.
     * Saves task state before switch, restores on failure.
     */
    suspend fun switchModel(
        taskRecord: TaskRecord?,
        newProviderId: String,
        newModel: String,
        reason: String,
    ): ModelSwitchResult {
        return switchMutex.withLock {
            checkSessionReset()

            // Death-loop protection: max 3 attempts per session
            if (switchAttemptsThisSession >= 3) {
                return ModelSwitchResult.Failure(
                    "Too many model switches in this session (3). Manual intervention required."
                )
            }

            switchAttemptsThisSession++
            _switchState.value = ModelSwitchState.Switching(newProviderId, newModel)

            val currentSettings = settings.settings.first()
            val oldProviderId = currentSettings.activeProviderId
            val oldModel = currentSettings.activeModel

            // Save task state if there's an active task
            val savedTaskState = taskRecord?.let { saveTaskState(it, reason) }

            try {
                // DISABLED: providerRepository not available in Separation 1
                // val provider = providerRepository.providers.firstOrNull { it.id == newProviderId }
                //     ?: throw IllegalArgumentException("Provider not found: $newProviderId")
                //
                // // Verify model is available
                // val modelAvailable = provider.models.any { it.id == newModel } ||
                //     provider.supportsModel(newModel)
                //
                // if (!modelAvailable) {
                //     throw IllegalArgumentException("Model $newModel not available on provider $newProviderId")
                // }
                //
                // // For local models, ensure it's loaded
                // if (provider.type == com.aether.app.llm.ProviderType.LOCAL) {
                //     localModelManager.ensureModelLoaded(newModel).getOrThrow()
                // }

                // Update settings
                settings.setActiveProvider(newProviderId)
                settings.setActiveModel(newModel)

                // Record successful switch
                val event = ModelSwitchEvent(
                    timestamp = System.currentTimeMillis(),
                    fromProvider = oldProviderId ?: "none",
                    fromModel = oldModel ?: "none",
                    toProvider = newProviderId,
                    toModel = newModel,
                    reason = reason,
                    success = true,
                    error = null,
                )
                switchHistory.value = (switchHistory.value + event).takeLast(50)

                _switchState.value = ModelSwitchState.Idle
                return ModelSwitchResult.Success(savedTaskState)

            } catch (e: Exception) {
                // Rollback on failure
                if (oldProviderId != null) {
                    settings.setActiveProvider(oldProviderId)
                    if (oldModel != null) settings.setActiveModel(oldModel)
                }

                // Restore task state
                savedTaskState?.let { restoreTaskState(it) }

                val event = ModelSwitchEvent(
                    timestamp = System.currentTimeMillis(),
                    fromProvider = oldProviderId ?: "none",
                    fromModel = oldModel ?: "none",
                    toProvider = newProviderId,
                    toModel = newModel,
                    reason = reason,
                    success = false,
                    error = e.message,
                )
                switchHistory.value = (switchHistory.value + event).takeLast(50)

                _switchState.value = ModelSwitchState.Idle
                return ModelSwitchResult.Failure("Switch failed: ${e.message}. Rolled back to previous model.")
            }
        }
    }

    /** Save task state to file before model switch. */
    private fun saveTaskState(record: TaskRecord, reason: String): TaskStateSnapshot {
        val file = File(container.appContext.filesDir, "task-state-${UUID.randomUUID()}.json")
        val snapshot = TaskStateSnapshot(
            taskRecord = record,
            savedAt = System.currentTimeMillis(),
            reason = reason,
        )
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        file.writeText(json.encodeToString(TaskStateSnapshot.serializer(), snapshot))
        return snapshot
    }

    /** Restore task state from file after failed model switch. */
    private fun restoreTaskState(snapshot: TaskStateSnapshot) {
        // The task state is already in the TaskRecord, just ensure it's consistent
        // The RunManager will handle continuation from the saved state
    }

    /**
     * Automatically select the best model for a task based on task type and available providers.
     * Only used when modelSelectionMode == AUTOMATIC.
     */
    suspend fun autoSelectModel(
        taskType: TaskType,
        preferredProviders: List<String> = emptyList(),
    ): ProviderConfig? {
        // DISABLED: providerRepository not available in Separation 1
        // val currentSettings = settings.settings.first()
        // val providers = providerRepository.providers
        //     .filter { it.enabled }
        //     .filter { preferredProviders.isEmpty() || it.id in preferredProviders }
        //
        // return when (taskType) {
        //     TaskType.CODING -> providers
        //         .filter { it.supportsTools }
        //         .maxByOrNull { it.priority }
        //     TaskType.CHAT -> providers
        //         .filter { it.supportsChat }
        //         .maxByOrNull { it.priority }
        //     TaskType.REASONING -> providers
        //         .filter { it.supportsReasoning }
        //         .maxByOrNull { it.priority }
        //     TaskType.FAST -> providers
        //         .filter { it.latencyMs != null }
        //         .minByOrNull { it.latencyMs ?: Long.MAX_VALUE }
        //     TaskType.LOCAL_FIRST -> providers
        //         .filter { it.type == com.aether.app.llm.ProviderType.LOCAL }
        //         .maxByOrNull { it.priority }
        // }?.also { settings.setActiveProvider(it.id) }
        return null
    }

    /** Get current model info for UI. */
    data class CurrentModel(
        val providerId: String?,
        val model: String?,
        val mode: ModelSelectionMode,
    )

    suspend fun getCurrentModel(): CurrentModel {
        val s = settings.settings.first()
        return CurrentModel(s.activeProviderId, s.activeModel, s.modelSelectionMode)
    }
}

/** Type of task for automatic model selection. */
enum class TaskType {
    CODING, CHAT, REASONING, FAST, LOCAL_FIRST
}

/** Result of a model switch attempt. */
sealed class ModelSwitchResult {
    data class Success(val savedTaskState: TaskStateSnapshot?) : ModelSwitchResult()
    data class Failure(val reason: String) : ModelSwitchResult()
}

/** State of model switching for UI. */
sealed class ModelSwitchState {
    object Idle : ModelSwitchState()
    data class Switching(val providerId: String, val model: String) : ModelSwitchState()
    data class Error(val message: String) : ModelSwitchState()
}

/** Event recorded in switch history. */
@Serializable
data class ModelSwitchEvent(
    val timestamp: Long,
    val fromProvider: String,
    val fromModel: String,
    val toProvider: String,
    val toModel: String,
    val reason: String,
    val success: Boolean,
    val error: String?,
)

/** Snapshot of task state saved before model switch. */
@Serializable
data class TaskStateSnapshot(
    val taskRecord: TaskRecord,
    val savedAt: Long,
    val reason: String,
)
