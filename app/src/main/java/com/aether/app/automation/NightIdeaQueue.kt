package com.aether.app.automation

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
enum class NightIdeaCategory { IDEA, SPEED, BOTTLENECKS, SECURITY }

@Serializable
enum class NightIdeaStatus { PENDING, RUNNING, COMPLETED, FAILED, PAUSED }

@Serializable
data class NightIdea(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val prompt: String,
    val category: NightIdeaCategory = NightIdeaCategory.IDEA,
    val status: NightIdeaStatus = NightIdeaStatus.PENDING,
    val createdAt: Long = System.currentTimeMillis(),
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
    val result: String? = null,
)

fun nextPendingNightIdea(ideas: List<NightIdea>): NightIdea? =
    ideas.firstOrNull { it.status == NightIdeaStatus.PENDING }

class NightIdeaQueue(context: Context) {
    private val prefs = context.getSharedPreferences("night_ideas", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(NightIdea.serializer())
    private val lock = Any()

    private val _ideas = MutableStateFlow(load())
    val ideas: StateFlow<List<NightIdea>> = _ideas

    fun add(idea: NightIdea) = synchronized(lock) {
        save(_ideas.value + idea)
    }

    fun update(id: String, transform: (NightIdea) -> NightIdea): NightIdea? = synchronized(lock) {
        val current = _ideas.value.firstOrNull { it.id == id } ?: return@synchronized null
        val next = transform(current)
        save(_ideas.value.map { if (it.id == id) next else it })
        next
    }

    fun delete(id: String) = synchronized(lock) {
        save(_ideas.value.filterNot { it.id == id })
    }

    fun nextPending(): NightIdea? = nextPendingNightIdea(_ideas.value)

    private fun save(next: List<NightIdea>) {
        check(prefs.edit().putString("ideas", json.encodeToString(serializer, next)).commit()) { "Could not save night ideas" }
        _ideas.value = next
    }

    private fun load(): List<NightIdea> = prefs.getString("ideas", null)?.let { raw ->
        runCatching { json.decodeFromString(serializer, raw) }.getOrNull()
    }.orEmpty()
}
