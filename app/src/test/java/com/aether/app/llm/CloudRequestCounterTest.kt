package com.aether.app.llm

import com.aether.app.chatgpt.ChatGptProtocol
import com.aether.app.chatgpt.ChatGptProvider
import com.aether.app.core.ChatMessage
import com.aether.app.local.LocalModelCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Before

class CloudRequestCounterTest {
    private val config = ProviderConfig(
        id = "provider-1",
        name = "Provider",
        type = ProviderType.OPENAI_COMPAT,
        baseUrl = "https://example.test",
        model = "model-1",
    )

    @Before fun setUp() {
        ProviderFactory.chatGptProvider = ChatGptProvider({ _, _ -> "" })
        ProviderFactory.localProvider = FakeLlmProvider(emptyList())
    }

    @Test
    fun `one subscription records one request`() = runBlocking {
        val recorder = RecordingRecorder()
        val provider = CountingLlmProvider({ recorder }, FakeLlmProvider(listOf(StreamEvent.TextDelta("hi"))))

        val events = provider.streamChat(config, "key", "system", emptyList(), emptyList(), RequestOptions()).toList()

        assertEquals(1, recorder.calls.size)
        assertEquals("provider-1", recorder.calls.single().first)
        assertEquals("model-1", recorder.calls.single().second)
        assertEquals(1, events.size)
        assertEquals("hi", (events.single() as StreamEvent.TextDelta).text)
    }

    @Test
    fun `two subscriptions record two requests`() = runBlocking {
        val recorder = RecordingRecorder()
        val provider = CountingLlmProvider({ recorder }, FakeLlmProvider(listOf(StreamEvent.TextDelta("hi"))))

        val first = provider.streamChat(config, "key", "system", emptyList(), emptyList(), RequestOptions()).toList()
        val second = provider.streamChat(config, "key", "system", emptyList(), emptyList(), RequestOptions()).toList()

        assertEquals(1, first.size)
        assertEquals(1, second.size)
        assertEquals(2, recorder.calls.size)
    }

    @Test
    fun `recorder failure does not break the stream`() = runBlocking {
        val provider = CountingLlmProvider({ FailingRecorder() }, FakeLlmProvider(listOf(StreamEvent.TextDelta("hi"))))

        val events = provider.streamChat(config, "key", "system", emptyList(), emptyList(), RequestOptions()).toList()

        assertEquals(1, events.size)
        assertEquals("hi", (events.single() as StreamEvent.TextDelta).text)
    }
}

private class RecordingRecorder : LlmRequestRecorder {
    val calls = mutableListOf<Pair<String, String>>()
    override suspend fun record(providerId: String, model: String) {
        calls += providerId to model
    }
}

private class FailingRecorder : LlmRequestRecorder {
    override suspend fun record(providerId: String, model: String) {
        throw IllegalStateException("recorder failed")
    }
}

private class FakeLlmProvider(private val events: List<StreamEvent>) : LlmProvider {
    override fun streamChat(
        config: ProviderConfig,
        apiKey: String,
        systemPrompt: String,
        messages: List<ChatMessage>,
        tools: List<ToolSchema>,
        options: RequestOptions,
    ): Flow<StreamEvent> = flow {
        events.forEach { emit(it) }
    }
}

@Test fun `recorder is read at call time so a late attach counts`() = runBlocking {
    val late = RecordingRecorder()
    val provider = ProviderFactory.create(ProviderConfig("provider-late2", "Late2", ProviderType.OPENAI_COMPAT, "https://example.test", "model-late2"))
    ProviderFactory.recorder = late

    val events = provider.streamChat(
        ProviderConfig("provider-late2", "Late2", ProviderType.OPENAI_COMPAT, "https://example.test", "model-late2"),
        "key", "system", emptyList(), emptyList(), RequestOptions(),
    ).toList()

    assertEquals(1, late.calls.size)
    assertEquals("model-late2", late.calls.single().second)
    assertTrue(events.isNotEmpty())
}

@Test fun `failure key limit exceeded becomes a daily quota`() = runBlocking {
    val body = "{\"error\":{\"message\":\"Key limit exceeded (daily limit). $1 of $2 used; resets 2026-12-31T00:00:00.000Z.\\nLimit: Per-API key limit.\",\"code\":\"insufficient_quota\"}}"
    val provider = CountingLlmProvider({ RecordingRecorder() },
        FakeLlmProvider(listOf(StreamEvent.Failure(body, 422))))

    val events = provider.streamChat(config, "key", "system", emptyList(), emptyList(), RequestOptions()).toList()

    assertEquals(1, events.size)
    val failure = events.single() as StreamEvent.Failure
    assertEquals(AetherFreeLimit.QUOTA_DAILY_CODE, failure.errorCode)
    assertFalse(failure.retryable!!)
}

@Test fun `recorder replaced after the provider was built counts the new one`() = runBlocking {
    val first = RecordingRecorder()
    val second = RecordingRecorder()
    val provider = CountingLlmProvider({ ProviderFactory.recorder }, FakeLlmProvider(listOf(StreamEvent.TextDelta("hi"))))
    ProviderFactory.recorder = first
    provider.streamChat(config, "key", "system", emptyList(), emptyList(), RequestOptions()).toList()
    ProviderFactory.recorder = second
    provider.streamChat(config, "key", "system", emptyList(), emptyList(), RequestOptions()).toList()

    assertEquals(1, first.calls.size)
    assertEquals(1, second.calls.size)
}

@Test fun `chatgpt and aether branches are wrapped in counting, local is not`() {
    val recorder = RecordingRecorder()
    ProviderFactory.recorder = recorder

    val chatGpt = ProviderFactory.create(ProviderConfig("chatgpt-1", "ChatGPT", ProviderType.OPENAI_COMPAT, "https://chatgpt.test", "gpt-4"))
    val aether = ProviderFactory.create(ProviderConfig(AetherProvider.ID, "Aether", ProviderType.OPENAI_COMPAT, AetherProvider.BASE_URL, AetherProvider.DEFAULT_MODEL))
    val local = ProviderFactory.create(ProviderConfig("local-1", "Local", ProviderType.OPENAI_COMPAT, "local://x", "local-model"))

    assertTrue(chatGpt is CountingLlmProvider)
    assertTrue(aether is CountingLlmProvider)
    assertTrue(local !is CountingLlmProvider)
}

@Test fun `provider built before the database recorder is attached still counts`() = runBlocking {
    val recorder = RecordingRecorder()
    val early = ProviderFactory.create(ProviderConfig("provider-late", "Late", ProviderType.OPENAI_COMPAT, "https://example.test", "model-late"))
    ProviderFactory.recorder = recorder

    val events = early.streamChat(
        ProviderConfig("provider-late", "Late", ProviderType.OPENAI_COMPAT, "https://example.test", "model-late"),
        "key", "system", emptyList(), emptyList(), RequestOptions(),
    ).toList()

    assertEquals(1, recorder.calls.size)
    assertEquals("model-late", recorder.calls.single().second)
    assertEquals(1, events.size)
}
}
