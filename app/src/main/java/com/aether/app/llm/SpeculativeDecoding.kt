package com.aether.app.llm

import com.aether.app.data.AppSettings
import com.aether.app.data.SettingsRepository
import com.aether.app.local.LocalModelManager
import com.aether.app.core.ChatMessage
import com.aether.app.core.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.charset.Charsets

/**
 * Speculative decoding: local model writes draft, online model revises.
 * If online unavailable, returns draft with revision markers.
 * Toggle speculativeDecodingEnabled is OFF by default; normal model output is unchanged.
 */
class SpeculativeDecoding(
    private val settings: SettingsRepository,
    private val localModelManager: LocalModelManager,
    private val providerRepository: com.aether.app.data.ProviderRepository,
    private val container: com.aether.app.AppContainer,
) {
    private val decodingMutex = Mutex()
    private val stats = MutableStateFlow<SpeculativeStats>(SpeculativeStats())
    val statsFlow = stats.asStateFlow()

    /** Generate response using speculative decoding. */
    suspend fun generate(
        prompt: String,
        providerConfig: ProviderConfig,
        apiKey: String,
        maxTokens: Int,
        temperature: Float,
    ): SpeculativeResult {
        return decodingMutex.withLock {
            val currentSettings = settings.settings.first()
            if (!currentSettings.speculativeDecodingEnabled) {
                return@withLock SpeculativeResult.Fallback("Speculative decoding disabled")
            }

            val draftModel = currentSettings.speculativeDraftModel
            val mainModel = currentSettings.speculativeMainModel

            if (draftModel.isBlank() || mainModel.isBlank()) {
                return@withLock SpeculativeResult.Fallback("Draft or main model not configured")
            }

            // Step 1: Generate draft with local model.
            val draftBuilder = StringBuilder()
            try {
                localModelManager.generate(
                    id = draftModel,
                    roles = arrayOf("user"),
                    contents = arrayOf(prompt.toByteArray(Charsets.UTF_8)),
                    outputCap = maxTokens,
                    emitBytes = { bytes -> draftBuilder.append(String(bytes, Charsets.UTF_8)) }
                )
            } catch (e: Exception) {
                return@withLock SpeculativeResult.Fallback("Draft failed: ${e.message}")
            }
            val draft = draftBuilder.toString()

            // Step 2: Revise draft with online main model.
            val providersList = providerRepository.providers.first()
            val mainProvider = providersList.firstOrNull { it.id == mainModel }
                ?: return@withLock SpeculativeResult.Fallback("Main model provider not found: $mainModel")
            val mainApiKey = providerRepository.apiKey(mainProvider.id) ?: apiKey
            val llmProvider: LlmProvider = ProviderFactory.create(mainProvider)

            val revisionPrompt = buildRevisionPrompt(originalPrompt = prompt, draft = draft)
            val messages = listOf(
                ChatMessage(role = Role.SYSTEM, text = "You are a careful reviewer. Fix issues in the draft and return only the corrected text."),
                ChatMessage(role = Role.USER, text = revisionPrompt),
            )

            val revisedBuilder = StringBuilder()
            try {
                llmProvider.streamChat(
                    config = mainProvider,
                    apiKey = mainApiKey,
                    systemPrompt = "",
                    messages = messages,
                    tools = emptyList(),
                    options = RequestOptions(maxOutputTokens = maxTokens),
                ).collect { event ->
                    if (event is StreamEvent.TextDelta) {
                        revisedBuilder.append(event.text)
                    }
                }
            } catch (e: Exception) {
                return@withLock SpeculativeResult.DraftWithMarkers(draft = draft, reason = "Revision failed: ${e.message}")
            }

            val revised = revisedBuilder.toString()
            if (revised.isNotBlank()) {
                stats.value = stats.value.copy(
                    totalRequests = stats.value.totalRequests + 1,
                    successfulRevisions = stats.value.successfulRevisions + 1,
                    tokensSaved = stats.value.tokensSaved + estimateTokensSaved(draft, revised),
                )
                return@withLock SpeculativeResult.Revised(revised)
            }

            return@withLock SpeculativeResult.DraftWithMarkers(draft = draft, reason = "Empty revision")
        }
    }

    private fun buildRevisionPrompt(originalPrompt: String, draft: String): String {
        return """
            Original task: $originalPrompt

            Draft to review and fix:
            $draft

            Please review the draft and fix any issues:
            - Logic errors
            - Syntax errors
            - Missing imports
            - Incomplete implementations
            - Security issues
            - Performance problems

            Return ONLY the corrected code/text, no explanations.
        """.trimIndent()
    }

    private fun estimateTokensSaved(draft: String, revised: String): Long {
        return (draft.length / 4).toLong() // ~4 chars per token
    }

    data class SpeculativeStats(
        val totalRequests: Long = 0,
        val successfulRevisions: Long = 0,
        val tokensSaved: Long = 0,
    )

    sealed class SpeculativeResult {
        data class Draft(val text: String) : SpeculativeResult()
        data class Revised(val text: String) : SpeculativeResult()
        data class DraftWithMarkers(val draft: String, val reason: String) : SpeculativeResult()
        data class Fallback(val reason: String) : SpeculativeResult()
    }
}

/** Provider message for online revision. */
@kotlinx.serialization.Serializable
data class ProviderMessage(
    val role: String,
    val content: String,
)
