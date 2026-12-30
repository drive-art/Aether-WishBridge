package com.aether.app.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RateLimitResetTest {
    @Test fun `rate limit reset millis appears in error text`() {
        val e = ApiException(429, "quota", null, System.currentTimeMillis() + 3_600_000L)
        assertTrue(e.message!!.contains("Rate limit resets at"))
    }

    @Test fun `missing reset header does not invent a time`() {
        val e = ApiException(429, "quota")
        assertFalse(e.message!!.contains("Rate limit resets at"))
        assertFalse(e.message!!.contains("already passed"))
    }

    @Test fun `local quota fallback is opt in and survives encoding`() {
        assertFalse(FallbackPolicy().allowLocalQuotaFallback)
        val encoded = FallbackPolicy.encode(FallbackPolicy(allowLocalQuotaFallback = true))
        assertTrue(FallbackPolicy.decode(encoded)!!.allowLocalQuotaFallback)
    }
}
