package com.aether.app.agent

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceExecutionLockTest {

    private val workspaceA = "/workspace/a"
    private val workspaceB = "/workspace/b"

    @Test
    fun `tryLock refuses busy workspace without disturbing owner`() {
        val lock = WorkspaceExecutionLock()
        val owner = lock.tryLock(listOf(workspaceA))
        assertTrue(owner != null)
        val contender = lock.tryLock(listOf(workspaceA))
        assertTrue(contender == null)
        lock.release(requireNotNull(owner))
        val next = lock.tryLock(listOf(workspaceA))
        assertTrue(next != null)
        next?.let(lock::release)
    }

    @Test
    fun `second run waits for first to release and then runs`() = runBlocking {
        val lock = WorkspaceExecutionLock()
        val events = CopyOnWriteArrayList<String>()
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()

        val first = launch {
            lock.withLock(listOf(workspaceA)) {
                events += "first"
                firstStarted.complete(Unit)
                releaseFirst.await()
            }
        }
        firstStarted.await()

        val second = launch {
            lock.withLock(listOf(workspaceA)) { events += "second" }
        }
        delay(100)
        assertEquals(listOf("first"), events)

        releaseFirst.complete(Unit)
        first.join()
        second.join()
        assertEquals(listOf("first", "second"), events)
    }

    @Test
    fun `different workspaces run in parallel`() = runBlocking {
        val lock = WorkspaceExecutionLock()
        val events = CopyOnWriteArrayList<String>()

        val first = launch {
            lock.withLock(listOf(workspaceA)) {
                events += "a"
                delay(300)
            }
        }
        val second = launch {
            lock.withLock(listOf(workspaceB)) { events += "b" }
        }

        withTimeout(5_000) {
            first.join()
            second.join()
        }
        assertTrue(events.containsAll(listOf("a", "b")))
    }

    @Test
    fun `cancelling a waiting run does not break the queue`() = runBlocking {
        val lock = WorkspaceExecutionLock()
        val events = CopyOnWriteArrayList<String>()
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()

        val first = launch {
            lock.withLock(listOf(workspaceA)) {
                events += "first"
                firstStarted.complete(Unit)
                releaseFirst.await()
            }
        }
        firstStarted.await()

        val second = launch {
            lock.withLock(listOf(workspaceA)) { events += "second" }
        }
        delay(100)
        second.cancel()

        releaseFirst.complete(Unit)
        first.join()
        second.join()

        val third = launch {
            lock.withLock(listOf(workspaceA)) { events += "third" }
        }
        third.join()

        assertEquals(listOf("first", "third"), events)
        assertTrue(second.isCancelled)
    }
}
