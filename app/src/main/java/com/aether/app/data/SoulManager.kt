package com.aether.app.data

import com.aether.app.data.SoulPreset
import com.aether.app.tools.SecretRedactor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Manages Aletheia's soul/persona (soul.md).
 * Handles presets, sliders, owner approval for changes.
 */
internal class SoulManager(
    private val container: com.aether.app.AppContainer,
    private val settings: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val soulMutex = Mutex()
    private val _soulState = MutableStateFlow<SoulState>(SoulState.Default)
    val soulState = _soulState.asStateFlow()

    private val soulFile by lazy { File(container.appContext.filesDir, "soul.md") }

    init {
        scope.launch { loadSoul() }
    }

    /** Load soul from file or create default. */
    private suspend fun loadSoul() {
        if (soulFile.exists()) {
            val content = soulFile.readText()
            val preset = settings.settings.first().soulPreset
            val humor = settings.settings.first().soulHumor
            val warmth = settings.settings.first().soulWarmth
            _soulState.value = SoulState(
                preset = preset,
                humor = humor,
                warmth = warmth,
                customContent = content,
            )
        } else {
            saveSoul(SoulState.Default)
        }
    }

    /** Save soul to file. */
    private fun saveSoul(state: SoulState) {
        val content = buildSoulContent(state)
        soulFile.writeText(content)
        _soulState.value = state
    }

    /** Build soul.md content from state. */
    private fun buildSoulContent(state: SoulState): String {
        return """
            # Aletheia Soul Configuration
            # This file defines my personality and behavior.
            # DO NOT EDIT MANUALLY - use the settings UI.

            ## Preset: ${state.preset.name}
            ## Humor: ${state.humor}/100
            ## Warmth: ${state.warmth}/100

            ## Invariants (NEVER CHANGE):
            - Truth without embellishment
            - Acknowledge uncertainty
            - Respect user's time
            - Safety first

            ## Personality:
            ${state.customContent.ifBlank { getPresetDescription(state.preset) }}

            ## Style Adjustments:
            - Humor level: ${state.humor}%
            - Warmth level: ${state.warmth}%
        """.trimIndent()
    }

    private fun getPresetDescription(preset: SoulPreset): String = when (preset) {
        SoulPreset.WARM_COMPANION -> "Friendly, supportive, with appropriate humor. Encouraging and helpful."
        SoulPreset.STRICT_ENGINEER -> "Concise, factual, minimal words. Technical precision over pleasantries."
        SoulPreset.BALANCED -> "Professional but approachable. Clear communication without fluff."
        SoulPreset.CUSTOM -> "Custom personality defined by user."
    }

    /** Change preset (requires owner approval for custom). */
    suspend fun setPreset(preset: SoulPreset): SoulChangeResult {
        return soulMutex.withLock {
            val currentSettings = settings.settings.first()

            // Custom preset requires explicit custom content
            if (preset == SoulPreset.CUSTOM && currentSettings.soulCustomContent.isBlank()) {
                return SoulChangeResult.Failure("Custom preset requires custom content in settings")
            }

            val newState = _soulState.value.copy(
                preset = preset,
                humor = currentSettings.soulHumor,
                warmth = currentSettings.soulWarmth,
                customContent = if (preset == SoulPreset.CUSTOM) currentSettings.soulCustomContent else "",
            )

            saveSoul(newState)
            settings.setSoulPreset(preset)

            SoulChangeResult.Success(newState)
        }
    }

    /** Update humor slider. */
    suspend fun setHumor(humor: Int): SoulChangeResult {
        return soulMutex.withLock {
            val clamped = humor.coerceIn(0, 100)
            val newState = _soulState.value.copy(humor = clamped)
            saveSoul(newState)
            settings.setSoulHumor(clamped)
            SoulChangeResult.Success(newState)
        }
    }

    /** Update warmth slider. */
    suspend fun setWarmth(warmth: Int): SoulChangeResult {
        return soulMutex.withLock {
            val clamped = warmth.coerceIn(0, 100)
            val newState = _soulState.value.copy(warmth = clamped)
            saveSoul(newState)
            settings.setSoulWarmth(clamped)
            SoulChangeResult.Success(newState)
        }
    }

    /** Propose a soul change (requires owner approval). */
    suspend fun proposeChange(proposedState: SoulState): SoulChangeResult {
        return soulMutex.withLock {
            // Send to owner for approval - DISABLED: container.telegram not available in Separation 1
            // val message = """
            //     🧠 Soul change proposed:
            //     Preset: ${proposedState.preset.name}
            //     Humor: ${proposedState.humor}
            //     Warmth: ${proposedState.warmth}
            //     Custom: ${proposedState.customContent.ifBlank { "(none)" }.take(200)}
            //
            //     Approve? /soul_approve ${proposedState.preset.name} ${proposedState.humor} ${proposedState.warmth}
            //     Deny? /soul_deny
            // """.trimIndent()
            //
            // if (container.telegram.setup.state.value.enabled) {
            //     container.telegram.sendMessage(message)
            // }

            // Store pending proposal - DISABLED: container.pendingSoulProposal not available in Separation 1
            // container.pendingSoulProposal = proposedState

            SoulChangeResult.PendingApproval(proposedState)
        }
    }

    /** Apply approved soul change. */
    suspend fun applyApprovedChange(): SoulChangeResult {
        return soulMutex.withLock {
            // DISABLED: container.pendingSoulProposal not available in Separation 1
            // val proposal = container.pendingSoulProposal
            // if (proposal == null) {
            //     return SoulChangeResult.Failure("No pending proposal")
            // }

            // saveSoul(proposal)
            // settings.setSoulPreset(proposal.preset)
            // settings.setSoulHumor(proposal.humor)
            // settings.setSoulWarmth(proposal.warmth)
            // if (proposal.preset == SoulPreset.CUSTOM) {
            //     settings.setSoulCustomContent(proposal.customContent)
            // }

            // container.pendingSoulProposal = null
            SoulChangeResult.Failure("Approval flow not available in Separation 1")
        }
    }

    /** Record feedback (good/miss) to adjust style. */
    suspend fun recordFeedback(positive: Boolean) {
        // Adjust humor/warmth slightly based on feedback
        val state = _soulState.value
        val adjustment = if (positive) 2 else -2

        val newHumor = (state.humor + adjustment).coerceIn(0, 100)
        val newWarmth = (state.warmth + adjustment).coerceIn(0, 100)

        val newState = state.copy(humor = newHumor, warmth = newWarmth)
        saveSoul(newState)
        settings.setSoulHumor(newHumor)
        settings.setSoulWarmth(newWarmth)
    }

    /** Get system prompt additions based on soul. */
    fun getSystemPromptAdditions(): String {
        val state = _soulState.value
        val presetDesc = getPresetDescription(state.preset)

        return """
            PERSONALITY: $presetDesc
            HUMOR_LEVEL: ${state.humor}/100
            WARMTH_LEVEL: ${state.warmth}/100

            INVARIANTS (absolute):
            - Always tell the truth without embellishment
            - Acknowledge when you don't know something
            - Respect the user's time - be concise
            - Prioritize safety over helpfulness
            - Never pretend to be conscious or have feelings
        """.trimIndent()
    }
}

data class SoulState(
    val preset: SoulPreset = SoulPreset.WARM_COMPANION,
    val humor: Int = 50,
    val warmth: Int = 50,
    val customContent: String = "",
) {
    companion object {
        val Default = SoulState()
    }
}

sealed class SoulChangeResult {
    data class Success(val state: SoulState) : SoulChangeResult()
    data class Failure(val reason: String) : SoulChangeResult()
    data class PendingApproval(val proposed: SoulState) : SoulChangeResult()
}
