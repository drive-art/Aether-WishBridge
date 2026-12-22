package com.aether.app.llm

import com.aether.app.data.AppSettings
import com.aether.app.data.SettingsRepository
import com.aether.app.local.LocalModelManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Mutex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Speculative decoding: local model writes draft, online model revises.
 * If online unavailable, returns draft with revision markers.
 */
internal class SpeculativeDecoding(
    private val settings: SettingsRepository,
    private val localModelManager: LocalModelManager,
    private val providerRepository: ProviderRepository,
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
                return SpeculativeResult.Fallback("Speculative decoding disabled")
            }

            val draftModel = currentSettings.speculativeDraftModel
            val mainModel = currentSettings.speculativeMainModel

            if (draftModel.isBlank() || mainModel.isBlank()) {
                return SpeculativeResult.Fallback("Draft or main model not configured")
            }

            // Step 1: Generate draft with local model
            val draftResult = generateDraft(prompt, draftModel, maxTokens, temperature)
            if (draftResult is SpeculativeResult.Fallback) {
                return draftResult
            }

            val draft = (draftResult as SpeculativeResult.Draft).text

            // Step 2: Revise with online model
            val onlineProvider = providerRepository.providers.firstOrNull { it.id == mainModel.split("|").first() }
            if (onlineProvider == null) {
                return SpeculativeResult.DraftWithMarkers(draft, "Online provider not available")
            }

            val revisionPrompt = buildRevisionPrompt(prompt, draft)
            val revisedResult = generateRevision(revisionPrompt, onlineProvider, apiKey, maxTokens, temperature)

            if (revisedResult is SpeculativeResult.Fallback) {
                // Online failed - return draft with markers
                return SpeculativeResult.DraftWithMarkers(draft, "Online revision failed: ${revisedResult.reason}")
            }

            val revised = (revisedResult as SpeculativeResult.Revised).text

            // Update stats
            stats.value = stats.value.copy(
                totalRequests = stats.value.totalRequests + 1,
                successfulRevisions = stats.value.successfulRevisions + 1,
                tokensSaved = stats.value.tokensSaved + estimateTokensSaved(draft, revised),
            )

            return SpeculativeResult.Revised(revised)
        }
    }

    private suspend fun generateDraft(prompt: String, model: String, maxTokens: Int, temperature: Float): SpeculativeResult {
        // Use local model for draft
        return try {
            val result = localModelManager.generate(
                model = model,
                prompt = prompt,
                maxTokens = maxTokens,
                temperature = temperature,
            )
            SpeculativeResult.Draft(result.text)
        } catch (e: Exception) {
            SpeculativeResult.Fallback("Draft generation failed: ${e.message}")
        }
    }

    private suspend fun generateRevision(
        prompt: String,
        provider: ProviderConfig,
        apiKey: String,
        maxTokens: Int,
        temperature: Float,
    ): SpeculativeResult {
        // Use online provider for revision
        return try {
            val client = provider.createClient(apiKey)
            val response = client.complete(
                messages = listOf(
                    ProviderMessage(role = "system", content = "You are a code reviewer. Fix issues in the draft, keep the structure."),
                    ProviderMessage(role = "user", content = prompt),
                ),
                maxTokens = maxTokens,
                temperature = temperature,
            )
            SpeculativeResult.Revised(response.choices[0].message.content)
        } catch (e: Exception) {
            SpeculativeResult.Fallback("Revision failed: ${e.message}")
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
        // Rough estimate: tokens saved = draft length (since we don't send draft to online)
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
