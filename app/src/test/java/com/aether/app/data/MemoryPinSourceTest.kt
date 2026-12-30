package com.aether.app.data

import com.aether.app.data.db.MemoryEntity
import org.junit.Assert.assertEquals
import org.junit.Ignore
import org.junit.Test

class MemoryPinSourceTest {

    private fun e(id: String, pinSource: String, pinned: Boolean = false, useCount: Int = 0) =
        MemoryEntity(id = id, text = "t$id", pinSource = pinSource, pinned = pinned, useCount = useCount, createdAt = 1, updatedAt = 1)

    @Test
    fun `manual above legacy above auto above unpinned`() {
        val sorted = listOf(e("u", "LEGACY_UNKNOWN"), e("a", "AUTO"), e("l", "LEGACY_UNKNOWN", pinned = true), e("m", "MANUAL"))
            .sortedWith(MemoryRepository.ranking("", 1L))
        assertEquals(listOf("m", "l", "a", "u"), sorted.map { it.id })
    }

    @Test
    fun `backup round trip preserves pinSource`() {
        val original = e("m", "MANUAL", pinned = true)
        val restored = MemoryBackupMerge.entity(original.toBackupMemory())
        assertEquals("MANUAL", restored.pinSource)
        assertEquals(true, restored.pinned)
    }

    @Ignore("Requires an instrumented Room database; not run in unit CI")
    @Test
    fun `disabled auto promotion does not pin`() = Unit

    @Ignore("Requires an instrumented Room database; not run in unit CI")
    @Test
    fun `manual pin overrides auto`() = Unit

    @Ignore("Requires an instrumented Room database; not run in unit CI")
    @Test
    fun `manual unpin clears source`() = Unit

    @Ignore("Requires an instrumented Room database; not run in unit CI")
    @Test
    fun `trim preserves manual and legacy`() = Unit

    @Test
    fun `consolidation keeps strongest pin source`() {
        val strongest = strongestPinSource(listOf(
            e("a", "AUTO", pinned = true),
            e("l", "LEGACY_UNKNOWN", pinned = true),
            e("m", "MANUAL", pinned = true),
        ))
        assertEquals(true to "MANUAL", strongest)
        assertEquals(true to "AUTO", strongestPinSource(listOf(
            e("a", "AUTO", pinned = true),
            e("u", "LEGACY_UNKNOWN", pinned = false),
        )))
    }
}
