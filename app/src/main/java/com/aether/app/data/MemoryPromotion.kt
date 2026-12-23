package com.aether.app.data

import com.aether.app.agent.MemoryNotes
import com.aether.app.tools.SecretRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

/**
 * Manages memory promotion based on usage count.
 * Facts used 5+ times are promoted to permanent memory with owner notification.
 */
internal class MemoryPromotion(
    private val container: com.aether.app.AppContainer,
    private val settings: SettingsRepository,
    private val memoryNotes: MemoryNotes,
) {
    private val promotionMutex = Mutex()
    private val promotionHistory = MutableStateFlow<List<PromotionEvent>>(emptyList())
    val promotionHistoryFlow = promotionHistory.asStateFlow()

    /** Check and promote facts that exceed the threshold. */
    suspend fun checkAndPromote(): List<PromotedFact> {
        return promotionMutex.withLock {
            val threshold = settings.settings.first().memoryPromotionThreshold
            // DISABLED: MemoryNotes.getAllFacts() not available in Separation 1
            // val facts = memoryNotes.getAllFacts()
            val facts = emptyList<MemoryFact>()

            val promoted = facts
                .filter { it.usageCount >= threshold && !it.isPermanent }
                .map { promoteFact(it) }

            if (promoted.isNotEmpty()) {
                // Notify owner - DISABLED: container.telegram/notifications not available in Separation 1
                // notifyOwner(promoted)
            }

            promoted
        }
    }

    /** Promote a single fact to permanent memory. */
    private fun promoteFact(fact: MemoryFact): PromotedFact {
        // Update the fact to permanent - DISABLED: MemoryNotes.setPermanent() not available in Separation 1
        // memoryNotes.setPermanent(fact.id, true)

        val event = PromotedFact(
            factId = fact.id,
            factText = fact.text,
            usageCount = fact.usageCount,
            promotedAt = System.currentTimeMillis(),
        )

        promotionHistory.value = (promotionHistory.value + PromotionEvent(
            timestamp = System.currentTimeMillis(),
            promotedFacts = listOf(event),
            ownerNotified = false, // DISABLED: notification not available
        )).takeLast(50)

        return event
    }

    /** Notify owner about promoted facts. */
    // DISABLED: container.telegram/notifications not available in Separation 1
    // private fun notifyOwner(promoted: List<PromotedFact>) {
    //     val message = "📝 Memory promotion: ${promoted.size} fact(s) promoted to permanent memory:\n" +
    //         promoted.map { "  • ${it.factText.take(80)}... (used ${it.usageCount}x)" }.joinToString("\n") +
    //         "\n\nUse /memory to review or demote."
    //
    //     // Send via Telegram if enabled
    //     if (container.telegram.setup.state.value.enabled) {
    //         container.telegram.sendMessage(message)
    //     }
    //
    //     // Also show as in-app notification
    //     container.notifications.postMemoryPromotion(promoted)
    // }

    /** Allow owner to demote a fact back to normal. */
    suspend fun demoteFact(factId: String): Boolean {
        return promotionMutex.withLock {
            // DISABLED: MemoryNotes.getFact()/setPermanent() not available in Separation 1
            // val fact = memoryNotes.getFact(factId)
            // if (fact == null || !fact.isPermanent) return false
            //
            // memoryNotes.setPermanent(factId, false)
            //
            // promotionHistory.value = (promotionHistory.value + PromotionEvent(
            //     timestamp = System.currentTimeMillis(),
            //     promotedFacts = emptyList(),
            //     ownerNotified = false,
            //     demotedFactId = factId,
            // )).takeLast(50)
            //
            // true
            false
        }
    }

    /** Get promotion history. */
    suspend fun getHistory(): List<PromotionEvent> = promotionHistory.value
}

/** Memory fact with usage tracking. */
@kotlinx.serialization.Serializable
data class MemoryFact(
    val id: String,
    val text: String,
    val createdAt: Long,
    val usageCount: Int = 0,
    val isPermanent: Boolean = false,
    val tags: Set<String> = emptySet(),
)

/** Event when a fact is promoted. */
@kotlinx.serialization.Serializable
data class PromotedFact(
    val factId: String,
    val factText: String,
    val usageCount: Int,
    val promotedAt: Long,
)

/** Promotion event for history. */
@kotlinx.serialization.Serializable
data class PromotionEvent(
    val timestamp: Long,
    val promotedFacts: List<PromotedFact>,
    val ownerNotified: Boolean,
    val demotedFactId: String? = null,
)
