package com.aether.app.llm

import com.aether.app.core.ChatMessage
import com.aether.app.data.db.AetherDao
import com.aether.app.data.db.CloudRequestEventEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** Records one cloud generation request per provider/model subscription. */
interface LlmRequestRecorder {
    suspend fun record(providerId: String, model: String)
}

object NoopLlmRequestRecorder : LlmRequestRecorder {
    override suspend fun record(providerId: String, model: String) = Unit
}

class CountingLlmProvider(
    private val recorder: LlmRequestRecorder,
    private val delegate: LlmProvider,
) : LlmProvider {
    override fun streamChat(
        config: ProviderConfig,
        apiKey: String,
        systemPrompt: String,
        messages: List<ChatMessage>,
        tools: List<ToolSchema>,
        options: RequestOptions,
    ): Flow<StreamEvent> = flow {
        try {
            recorder.record(config.id, config.model)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Counting must never break generation.
        }
        emitAll(delegate.streamChat(config, apiKey, systemPrompt, messages, tools, options))
    }
}

/** Connects the factory recorder to Room for the app process. */
class DatabaseLlmRequestRecorder(private val dao: AetherDao) : LlmRequestRecorder {
    override suspend fun record(providerId: String, model: String) {
        dao.insertCloudRequest(
            CloudRequestEventEntity(
                providerId = providerId,
                model = model,
                createdAt = System.currentTimeMillis(),
            )
        )
    }
}
