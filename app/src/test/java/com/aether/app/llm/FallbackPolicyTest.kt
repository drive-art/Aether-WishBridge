package com.aether.app.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FallbackPolicyTest {
    private val local = FallbackTarget("local", "model")
    private val cloud = FallbackTarget("cloud", "model")
    private val policy = FallbackPolicy(
        enabled = true,
        targets = listOf(cloud, local),
        allowLocalQuotaFallback = true,
        preferredLocalProviderId = "local",
    )

    @Test fun `preferred local is used instead of first local`() {
        assertTrue(policy.localQuotaFallback(setOf("cloud", "local")) == LocalQuotaFallbackChoice.USE)
        assertEquals(local, policy.preferredLocalTarget(setOf("cloud", "local")))
    }

    @Test fun `missing preferred local stops without substituting`() {
        val withoutPreferred = policy.copy(preferredLocalProviderId = null)
        assertEquals(LocalQuotaFallbackChoice.STOP_NOT_SET,
            withoutPreferred.localQuotaFallback(setOf("cloud", "local")))
        assertNull(withoutPreferred.preferredLocalTarget(setOf("cloud", "local")))
    }

    @Test fun `disabled preferred local stops without substituting`() {
        assertEquals(LocalQuotaFallbackChoice.STOP_DISABLED,
            policy.localQuotaFallback(setOf("cloud")))
        assertNull(policy.preferredLocalTarget(setOf("cloud")))
    }
}
