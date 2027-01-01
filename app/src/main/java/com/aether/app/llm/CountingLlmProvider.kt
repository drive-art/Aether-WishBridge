package com.aether.app.llm

import com.aether.app.core.ChatMessage
import com.aether.app.data.db.AetherDao
import com.aether.app.data.db.CloudRequestEventEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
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
    private val recorderProvider: () -> LlmRequestRecorder,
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
        if (kotlin.coroutines.coroutineContext[com.aether.app.agent.TaskBudget]?.reserveNetworkCalls(1) == 0) {
            emit(StreamEvent.Failure("Network request budget exhausted."))
            return@flow
        }
        try {
            recorderProvider().record(config.id, config.model)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Counting must never break generation.
        }
        emitAll(delegate.streamChat(config, apiKey, systemPrompt, messages, tools, options))
    }.catch { failure ->
        // ApiException is the raw transport failure; normalize it so every path
        // (including ApiException outside the delegate flow) reports the same
        // quota/rate kind instead of a generic error.
        if (failure is CancellationException) throw failure
        val event = StreamEvent.Failure(
            failure.message.orEmpty(),
            (failure as? ApiException)?.code,
            (failure as? ApiException)?.errorCode,
            retryAfterSeconds = (failure as? ApiException)?.retryAfterSeconds
        )
        emit(AetherFreeLimit.normalize(event))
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
