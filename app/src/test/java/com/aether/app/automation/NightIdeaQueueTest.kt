package com.aether.app.automation

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NightIdeaQueueTest {
    @Test fun ideaSurvivesSerialization() {
        val idea = NightIdea(id = "a", title = "Speed", prompt = "Check startup",
            category = NightIdeaCategory.SPEED, createdAt = 123)
        val restored = Json.decodeFromString(NightIdea.serializer(),
            Json.encodeToString(NightIdea.serializer(), idea))
        assertEquals(idea, restored)
    }

    @Test fun nextPendingKeepsQueueOrder() {
        val done = NightIdea(id = "a", title = "A", prompt = "A", status = NightIdeaStatus.COMPLETED)
        val paused = NightIdea(id = "b", title = "B", prompt = "B", status = NightIdeaStatus.PAUSED)
        val first = NightIdea(id = "c", title = "C", prompt = "C")
        val second = NightIdea(id = "d", title = "D", prompt = "D")
        assertEquals(first, nextPendingNightIdea(listOf(done, paused, first, second)))
        assertNull(nextPendingNightIdea(listOf(done, paused)))
    }
}
