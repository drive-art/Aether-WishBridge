package com.aether.app.llm

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

@Serializable
data class FallbackTarget(val providerId: String, val model: String)

@Serializable
data class FallbackPolicy(
    val enabled: Boolean = false,
    val targets: List<FallbackTarget> = emptyList(),
    val retries: Int = 3,
    val sameProviderOnly: Boolean = false,
    val allowLocalQuotaFallback: Boolean = false,
    val preferredLocalProviderId: String? = null,
) {
    fun valid(): Boolean = retries in 0..5 && targets.size <= MAX_TARGETS &&
        targets.distinct().size == targets.size && targets.all {
            it.providerId.isNotBlank() && it.providerId.length <= 500 && it.model.isNotBlank() && it.model.length <= 500
        }
    companion object {
        const val MAX_TARGETS = 4
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(raw: String?): FallbackPolicy = raw?.let {
            runCatching { json.decodeFromString(serializer(), it).also { policy -> require(policy.valid()) } }.getOrNull()
        } ?: FallbackPolicy()
        fun encode(policy: FallbackPolicy): String {
            require(policy.valid()) { "Choose up to four unique models and zero to five retries." }
            return json.encodeToString(serializer(), policy)
        }
    }
}

enum class LocalQuotaFallbackChoice { USE, STOP_NOT_SET, STOP_DISABLED, STOP_NOT_CONFIGURED }

/** The preferred local provider must be in the chain and enabled; otherwise stop, never substitute another local. */
fun FallbackPolicy.localQuotaFallback(availableLocalProviderIds: Set<String>): LocalQuotaFallbackChoice {
    if (!allowLocalQuotaFallback) return LocalQuotaFallbackChoice.USE
    val preferred = preferredLocalProviderId ?: return LocalQuotaFallbackChoice.STOP_NOT_SET
    val target = targets.firstOrNull {
        it.providerId == preferred && com.aether.app.local.LocalModelCatalog.isLocal(it.providerId)
    } ?: return LocalQuotaFallbackChoice.STOP_NOT_CONFIGURED
    return if (preferred in availableLocalProviderIds) LocalQuotaFallbackChoice.USE else LocalQuotaFallbackChoice.STOP_DISABLED
}

fun FallbackPolicy.preferredLocalTarget(availableLocalProviderIds: Set<String>): FallbackTarget? =
    if (localQuotaFallback(availableLocalProviderIds) == LocalQuotaFallbackChoice.USE)
        targets.firstOrNull {
            it.providerId == preferredLocalProviderId && com.aether.app.local.LocalModelCatalog.isLocal(it.providerId)
        }
    else null

@Serializable
enum class FallbackMode { DEFAULT, CUSTOM, OFF }

/** Null preserves opt-in ChatGPT account rotation when no chain was configured. */
fun effectiveFallback(default: FallbackPolicy, mode: FallbackMode, custom: FallbackPolicy?): FallbackPolicy? = when (mode) {
    FallbackMode.DEFAULT -> default.takeIf { it.enabled && it.valid() }
    FallbackMode.CUSTOM -> custom?.takeIf { it.valid() } ?: FallbackPolicy()
    FallbackMode.OFF -> FallbackPolicy()
}

/** Run-owned consent; reread before switching so disabling routing takes effect immediately. */
class FallbackRun(val primary: ProviderConfig? = null, val policy: suspend () -> FallbackPolicy?) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<FallbackRun>
}
