package com.aether.app.agent

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex

/**
 * Per-workspace execution lock.
 *
 * Keys are canonical workspace paths. Several paths of one chat workspace
 * (ChatWorkspaceFs bindings) are taken in sorted order and released in reverse,
 * so two chats cannot acquire the same set in opposite orders.
 */
class WorkspaceExecutionLock {

    class Handle(val paths: List<String>, internal val mutexes: List<Mutex>)

    private val locks = ConcurrentHashMap<String, Mutex>()

    private fun canonical(path: String): String =
        runCatching { File(path).canonicalPath }
            .getOrElse { File(path).absoluteFile.normalize().path }

    private fun mutex(path: String): Mutex = locks.computeIfAbsent(canonical(path)) { Mutex() }

    private fun ordered(paths: List<String>): List<String> =
        paths.map(::canonical).distinct().sorted()

    fun tryLock(paths: List<String>): Handle? {
        val orderedPaths = ordered(paths)
        val acquired = mutableListOf<Mutex>()
        for (mutex in orderedPaths.map(::mutex)) {
            if (!mutex.tryLock()) {
                acquired.asReversed().forEach { it.unlock() }
                return null
            }
            acquired += mutex
        }
        return Handle(orderedPaths, acquired)
    }

    suspend fun acquire(paths: List<String>): Handle {
        val orderedPaths = ordered(paths)
        val acquired = mutableListOf<Mutex>()
        try {
            for (mutex in orderedPaths.map(::mutex)) {
                mutex.lock()
                acquired += mutex
            }
        } catch (c: CancellationException) {
            acquired.asReversed().forEach { it.unlock() }
            throw c
        }
        return Handle(orderedPaths, acquired)
    }

    fun release(handle: Handle) {
        handle.mutexes.asReversed().forEach { it.unlock() }
    }

    suspend fun <T> withLock(paths: List<String>, block: suspend () -> T): T {
        val handle = acquire(paths)
        return try {
            block()
        } finally {
            release(handle)
        }
    }
}
