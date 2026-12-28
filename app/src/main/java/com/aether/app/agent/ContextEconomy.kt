package com.aether.app.agent

import com.aether.app.core.ChatMessage
import com.aether.app.core.Role
import com.aether.app.data.AppSettings
import com.aether.app.data.SettingsRepository
import com.aether.app.data.ProviderRepository
import com.aether.app.data.MemoryRepository
import com.aether.app.tools.SecretRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Context economy: compresses history, selects relevant tools/memory,
 * targets autonomous night operation without hitting token limits.
 */
class ContextEconomy(
    private val settings: SettingsRepository,
    private val providerRepository: ProviderRepository,
    private val memoryRepository: MemoryRepository,
) {
    private val economyMutex = Mutex()
    private val _stats = MutableStateFlow<ContextStats>(ContextStats())
    val statsFlow = _stats.asStateFlow()

    /** Build optimized context for a task. */
    suspend fun buildContext(
        taskType: TaskType,
        messages: List<ChatMessage>,
        maxContextTokens: Int,
        availableTools: List<String>,
        sessionId: String,
    ): OptimizedContext {
        return economyMutex.withLock {
            val currentSettings = settings.settings.first()
            val budget = maxContextTokens

            // 1. Reserve tokens for output (20% of budget)
            val outputBudget = (budget * 0.2).toInt().coerceAtMost(8192)

            // 2. System prompt + instructions (fixed cost)
            val systemTokens = estimateSystemTokens(taskType)

            // 3. Relevant memory (semantic search)
            val memoryTokens = (budget * 0.15).toInt()
            val query = messages.lastOrNull { it.role == Role.USER }?.text?.take(200).orEmpty()
            val relevantMemory = getRelevantMemory(query, sessionId, memoryTokens)

            // 4. Tool definitions (only relevant tools)
            val toolTokens = (budget * 0.1).toInt()
            val relevantTools = selectRelevantTools(availableTools, taskType, toolTokens)

            // 5. History compression
            val historyBudget = budget - outputBudget - systemTokens - memoryTokens - toolTokens
            val compressedHistory = compressHistory(messages, historyBudget)

            val totalUsed = systemTokens + memoryTokens + toolTokens + compressedHistory.estimatedTokens
            val originalTokens = if (messages.isNotEmpty()) messages.sumOf { estimateTokens(it.text) } else 0
            val savingsPercent = if (messages.isNotEmpty()) {
                ((originalTokens - totalUsed).toDouble() / originalTokens * 100).toInt()
            } else 0

            _stats.value = _stats.value.copy(
                totalRequests = _stats.value.totalRequests + 1,
                totalTokensSaved = _stats.value.totalTokensSaved + (originalTokens - totalUsed).coerceAtLeast(0),
                averageSavingsPercent = ((_stats.value.averageSavingsPercent * _stats.value.totalRequests + savingsPercent) / (_stats.value.totalRequests + 1)).toInt(),
            )

            OptimizedContext(
                systemPrompt = buildSystemPrompt(taskType, relevantMemory, relevantTools),
                history = compressedHistory.messages,
                estimatedTokens = totalUsed,
                outputBudget = outputBudget,
                savingsPercent = savingsPercent,
                relevantTools = relevantTools,
            )
        }
    }

    /** Select tools relevant to task type. */
    private fun selectRelevantTools(
        available: List<String>,
        taskType: TaskType,
        tokenBudget: Int,
    ): List<String> {
        val toolPriorities = mapOf(
            TaskType.CODING to listOf("read_file", "write_file", "edit_file", "grep", "search_files", "shell", "git_diff", "git_log", "todo_write"),
            TaskType.CHAT to listOf("search_files", "read_file", "web_search", "shell"),
            TaskType.REASONING to listOf("read_file", "search_files", "grep", "shell"),
            TaskType.FAST to listOf("read_file", "grep"),
            TaskType.LOCAL_FIRST to listOf("read_file", "write_file", "edit_file", "shell"),
        )

        val prioritized = toolPriorities[taskType] ?: available
        return available.filter { it in prioritized }.take(tokenBudget / 200) // ~200 tokens per tool
    }

    /**
     * Get relevant memory from the real fact store (MemoryRepository).
     * When memory is disabled for the session, search throws and we degrade to empty.
     */
    private suspend fun getRelevantMemory(query: String, sessionId: String, tokenBudget: Int): List<String> {
        val entries = try {
            memoryRepository.search(query, sessionId)
        } catch (e: IllegalStateException) {
            emptyList()
        }
        return entries.take(tokenBudget / 100).map { it.text }
    }

    /** Compress history by summarizing old messages. */
    private fun compressHistory(messages: List<ChatMessage>, tokenBudget: Int): CompressedHistory {
        if (messages.isEmpty()) return CompressedHistory(emptyList(), 0)

        val recentMessages = messages.takeLast(10) // Keep last 10 messages verbatim
        val olderMessages = messages.dropLast(10)

        if (olderMessages.isEmpty()) {
            return CompressedHistory(recentMessages, recentMessages.sumOf { estimateTokens(it.text) })
        }

        // Summarize older messages
        val summary = buildSummary(olderMessages)
        val summaryTokens = estimateTokens(summary)

        val finalMessages = if (summaryTokens + recentMessages.sumOf { estimateTokens(it.text) } <= tokenBudget) {
            listOf(ChatMessage(role = Role.SYSTEM, text = "[History Summary] $summary")) + recentMessages
        } else {
            // Further compress: keep only last 5
            listOf(ChatMessage(role = Role.SYSTEM, text = "[History Summary] $summary")) + recentMessages.takeLast(5)
        }

        return CompressedHistory(
            finalMessages,
            finalMessages.sumOf { estimateTokens(it.text) },
        )
    }

    private fun buildSummary(messages: List<ChatMessage>): String {
        val userMessages = messages.filter { it.role == Role.USER }.map { it.text }.joinToString(" | ") { it.take(100) }
        val assistantMessages = messages.filter { it.role == Role.ASSISTANT }.map { it.text }.joinToString(" | ") { it.take(100) }
        val toolCount = messages.count { it.role == Role.TOOL }

        return "User asked: $userMessages. Assistant responded: $assistantMessages. Tool calls: $toolCount."
    }

    private fun estimateTokens(text: String): Int = (text.length / 3.5).toInt().coerceAtLeast(1)

    private fun estimateSystemTokens(taskType: TaskType): Int = when (taskType) {
        TaskType.CODING -> 4000
        TaskType.CHAT -> 2000
        TaskType.REASONING -> 3000
        TaskType.FAST -> 1500
        TaskType.LOCAL_FIRST -> 3500
    }

    private fun buildSystemPrompt(
        taskType: TaskType,
        memory: List<String>,
        tools: List<String>,
    ): String {
        val memorySection = if (memory.isNotEmpty()) {
            "\nRELEVANT MEMORY:\n${memory.joinToString("\n") { "- $it" }}\n"
        } else ""

        val toolsSection = if (tools.isNotEmpty()) {
            "\nAVAILABLE TOOLS: ${tools.joinToString(", ")}\n"
        } else ""

        return """
            You are Aletheia, an autonomous coding agent.
            Task type: ${taskType.name}
            $memorySection$toolsSection

            INVARIANTS:
            - Truth without embellishment
            - Acknowledge uncertainty
            - Respect user's time
            - Safety first

            Be concise. Use tools when needed. Think step by step.
        """.trimIndent()
    }

    data class CompressedHistory(
        val messages: List<ChatMessage>,
        val estimatedTokens: Int,
    )

    data class OptimizedContext(
        val systemPrompt: String,
        val history: List<ChatMessage>,
        val estimatedTokens: Int,
        val outputBudget: Int,
        val savingsPercent: Int,
        val relevantTools: List<String> = emptyList(),
    )

    data class ContextStats(
        val totalRequests: Long = 0,
        val totalTokensSaved: Long = 0,
        val averageSavingsPercent: Int = 0,
    )

    enum class TaskType {
        CODING, CHAT, REASONING, FAST, LOCAL_FIRST
    }
}
