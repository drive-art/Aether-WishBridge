package com.aether.app.llm

import com.aether.app.agent.TaskRecord
import com.aether.app.data.AppSettings
import com.aether.app.data.ProviderErrorKind
import com.aether.app.data.SettingsRepository
import com.aether.app.data.ProviderRepository
import com.aether.app.tools.SecretRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/**
 * Automatic provider switching based on error classification.
 * Maintains a priority chain of providers and switches on specific errors.
 */
internal class ProviderAutoSwitch(
    private val settings: SettingsRepository,
    private val providerRepository: ProviderRepository,
    private val container: com.aether.app.AppContainer,
) {
    private val switchMutex = Mutex()
    private val switchHistory = MutableStateFlow<List<ProviderSwitchEvent>>(emptyList())
    val switchHistoryFlow = switchHistory.asStateFlow()

    private val providerPauseUntil = ConcurrentHashMap<String, Long>()
    private val providerFailureCount = ConcurrentHashMap<String, Int>()

    /** Check if provider is paused due to rate limiting. */
    private fun isProviderPaused(providerId: String): Boolean {
        val pauseUntil = providerPauseUntil[providerId] ?: 0L
        return System.currentTimeMillis() < pauseUntil
    }

    /** Pause a provider for rate limiting. */
    private fun pauseProvider(providerId: String, durationMs: Long) {
        providerPauseUntil[providerId] = System.currentTimeMillis() + durationMs
    }

    /** Record a failure for a provider. */
    private fun recordFailure(providerId: String) {
        providerFailureCount[providerId] = providerFailureCount.getOrDefault(providerId, 0) + 1
    }

    /** Reset failure count on success. */
    private fun resetFailures(providerId: String) {
        providerFailureCount[providerId] = 0
    }

    /**
     * Classify an error and determine if we should switch providers.
     */
    fun classifyError(error: Throwable): ProviderErrorKind? {
        val msg = error.message?.lowercase() ?: ""
        val cause = error.cause?.message?.lowercase() ?: ""

        // Rate limit errors (429, quota exceeded)
        if (msg.contains("429") || msg.contains("rate limit") || msg.contains("quota exceeded") ||
            msg.contains("too many requests") || msg.contains("rate_limit") ||
            cause.contains("429") || cause.contains("rate limit")) {
            return ProviderErrorKind.RATE_LIMIT
        }

        // Network errors
        if (error is java.io.IOException ||
            msg.contains("timeout") || msg.contains("connection") ||
            msg.contains("network") || msg.contains("unreachable") ||
            msg.contains("dns") || msg.contains("socket") ||
            cause.contains("timeout") || cause.contains("connection")) {
            return ProviderErrorKind.NETWORK
        }

        // Garbage response (validation failed, malformed)
        if (msg.contains("invalid") || msg.contains("malformed") ||
            msg.contains("parse") || msg.contains("validation") ||
            msg.contains("unexpected") || msg.contains("garbage") ||
            msg.contains("json") && (msg.contains("parse") || msg.contains("invalid"))) {
            return ProviderErrorKind.GARBAGE_RESPONSE
        }

        return null
    }

    /**
     * Attempt to switch to the next provider in the chain.
     * Returns the new provider config if successful.
     */
    suspend fun trySwitch(
        currentProviderId: String,
        currentModel: String,
        error: Throwable,
        taskRecord: TaskRecord?,
    ): ProviderConfig? {
        return switchMutex.withLock {
            val currentSettings = settings.settings.first()

            // Check if auto-switch is enabled
            if (!currentSettings.providerAutoSwitchEnabled) return null
            if (currentSettings.providerSwitchChain.isEmpty()) return null

            // Classify the error
            val errorKind = classifyError(error) ?: return null

            // Find current position in chain
            val chain = currentSettings.providerSwitchChain
            val currentIndex = chain.indexOf(currentProviderId)
            if (currentIndex < 0) return null // Not in chain

            // Determine next provider based on error kind
            val nextIndex = when (errorKind) {
                ProviderErrorKind.RATE_LIMIT -> {
                    // Immediate switch, pause current provider
                    pauseProvider(currentProviderId, 60_000) // 1 minute
                    recordFailure(currentProviderId)
                    currentIndex + 1
                }
                ProviderErrorKind.NETWORK -> {
                    // Retry current once, then switch
                    val failures = providerFailureCount[currentProviderId] ?: 0
                    if (failures < 2) {
                        recordFailure(currentProviderId)
                        null // Don't switch yet
                    } else {
                        currentIndex + 1
                    }
                }
                ProviderErrorKind.GARBAGE_RESPONSE -> {
                    // Switch immediately
                    recordFailure(currentProviderId)
                    currentIndex + 1
                }
            }

            if (nextIndex == null) return null // Not switching yet
            if (nextIndex >= chain.size) return null // End of chain

            // Try each subsequent provider until one works
            for (i in nextIndex until chain.size) {
                val nextProviderId = chain[i]
                if (isProviderPaused(nextProviderId)) continue

                val provider = providerRepository.providers.first().firstOrNull { it.id == nextProviderId }
                if (provider == null || !provider.enabled) continue

                // Check if provider supports the model using catalog
                val catalog = providerRepository.catalog(nextProviderId)
                val modelSupported = catalog.any { it.id == currentModel } || provider.model == currentModel

                if (!modelSupported) continue

                // Save task state before switch
                val savedState = taskRecord?.let { saveTaskState(it, "Provider auto-switch: $errorKind") }

                // Perform switch
                settings.setActiveProvider(nextProviderId)

                // Record event
                val event = ProviderSwitchEvent(
                    timestamp = System.currentTimeMillis(),
                    fromProvider = currentProviderId,
                    toProvider = nextProviderId,
                    errorKind = errorKind,
                    reason = error.message ?: "Unknown error",
                    success = true,
                )
                switchHistory.value = (switchHistory.value + event).takeLast(50)

                resetFailures(nextProviderId)
                return provider
            }

            // No provider worked
            val event = ProviderSwitchEvent(
                timestamp = System.currentTimeMillis(),
                fromProvider = currentProviderId,
                toProvider = "none",
                errorKind = errorKind,
                reason = "No available provider in chain",
                success = false,
            )
            switchHistory.value = (switchHistory.value + event).takeLast(50)

            return null
        }
    }

    /** Save task state to file before provider switch. */
    private fun saveTaskState(record: TaskRecord, reason: String): TaskStateSnapshot {
        val file = java.io.File(container.appContext.filesDir, "task-state-${java.util.UUID.randomUUID()}.json")
        val snapshot = TaskStateSnapshot(
            taskRecord = record,
            savedAt = System.currentTimeMillis(),
            reason = reason,
        )
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        file.writeText(json.encodeToString(TaskStateSnapshot.serializer(), snapshot))
        return snapshot
    }

    /** Get switch history for UI. */
    suspend fun getHistory(): List<ProviderSwitchEvent> = switchHistory.value
}

/** Provider switch event for history. */
@kotlinx.serialization.Serializable
data class ProviderSwitchEvent(
    val timestamp: Long,
    val fromProvider: String,
    val toProvider: String,
    val errorKind: com.aether.app.data.ProviderErrorKind,
    val reason: String,
    val success: Boolean,
)

/** Task state snapshot saved before provider switch. */
@kotlinx.serialization.Serializable
data class TaskStateSnapshot(
    val taskRecord: com.aether.app.agent.TaskRecord,
    val savedAt: Long,
    val reason: String,
)
