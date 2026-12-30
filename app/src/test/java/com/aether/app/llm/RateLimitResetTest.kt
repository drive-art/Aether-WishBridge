package com.aether.app.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RateLimitResetTest {
    @Test fun `rate limit reset millis appears in error text`() {
        val e = ApiException(429, "quota", null, System.currentTimeMillis() + 3_600_000L)
        assertTrue(e.message!!.contains("Rate limit resets at"))
    }

    @Test fun `reset time is human local not epoch ms`() {
        val e = ApiException(429, "quota", null, 1_700_000_000_000L)
        assertTrue(e.message!!.contains("Rate limit resets at"))
        assertFalse(e.message!!.contains("epoch"))
        assertTrue(e.message!!.matches(Regex(".*Rate limit resets at \\d{2} [A-Z][a-z]{2} \\d{4}, \\d{2}:\\d{2}\\.*.*")))
    }

    @Test fun `reset header accepts seconds and milliseconds as the same instant`() {
        val seconds = ApiException(429, "quota", null, 1_700_000_000L).message!!
        val millis = ApiException(429, "quota", null, 1_700_000_000_000L).message!!
        assertEquals(seconds, millis)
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
