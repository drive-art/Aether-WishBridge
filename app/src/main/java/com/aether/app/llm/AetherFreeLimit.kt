package com.aether.app.llm

/** Only Aether's anonymous Kilo transport creates these user-facing notices. */
internal object AetherFreeLimit {
    const val QUOTA_CODE = "aether_free_quota_exhausted"
    const val RATE_CODE = "aether_free_rate_limited"
    const val QUOTA_DAILY_CODE = "free-models-per-day"
    const val OPENROUTER_FREE_TIER_DAILY = "openrouter_free_tier_daily"
    private val DAILY_CODES = setOf(QUOTA_DAILY_CODE, OPENROUTER_FREE_TIER_DAILY)
    private val DAILY_TEXT = Regex("free[- ]models[- ]per[- ]day|openrouter[- ]free[- ]tier[- ]daily|daily free quota|daily limit|key limit exceeded|key[- ]limit (?:reached|exceeded)", RegexOption.IGNORE_CASE)
    private const val QUOTA_DAILY_TITLE = "Daily free quota limit has been exhausted."
    private const val QUOTA_TITLE = "Aether free quota limit has been exhausted."
    private const val RATE_TITLE = "Aether free models are temporarily rate limited."
    private val quotaText = Regex("free[- ]model (?:usage )?limit (?:reached|exceeded)|" +
        "rate limit exceeded for free models|free[- ]model.{0,40}quota.{0,20}(?:exhausted|exceeded)", RegexOption.IGNORE_CASE)
    private val waitText = Regex("(?:^|\\n)Try again in ([0-9]+) seconds\\.")
    enum class Kind { QUOTA, QUOTA_DAILY, TEMPORARY }
    data class Notice(val kind: Kind, val retryAfterSeconds: Long? = null, val resetText: String? = null)

    fun normalize(failure: StreamEvent.Failure): StreamEvent.Failure {
        val dailyCode = failure.errorCode?.lowercase() in DAILY_CODES
        val daily = dailyCode || DAILY_TEXT.containsMatchIn(failure.message) ||
            isDailyQuota(failure.errorCode, failure.message)
        val quota = failure.errorCode.equals("PROMOTION_MODEL_LIMIT_REACHED", ignoreCase = true) ||
            failure.errorCode == QUOTA_CODE || quotaText.containsMatchIn(failure.message) || daily
        if (!quota && failure.code != null && failure.code != 429) return failure
        val kind = if (daily) Kind.QUOTA_DAILY else if (quota) Kind.QUOTA else Kind.TEMPORARY
        val resetText = failure.message?.let { resetAtLocal(it) }
        val notice = Notice(kind, failure.retryAfterSeconds, resetText)
        val errorCode = when {
            daily -> failure.errorCode?.lowercase()?.takeIf { it in DAILY_CODES } ?: QUOTA_DAILY_CODE
            quota -> QUOTA_CODE
            else -> RATE_CODE
        }
        return failure.copy(message = message(notice), code = 429,
            errorCode = errorCode,
            retryable = if (quota || daily) false else failure.retryable)
    }

    /** True for the account-wide daily free quota: another model on the same provider cannot help. */
    fun isDailyQuota(errorCode: String?, message: String?): Boolean =
        errorCode?.lowercase() in DAILY_CODES || DAILY_TEXT.containsMatchIn(message ?: "")

    fun message(notice: Notice): String = buildString {
        append(if (notice.kind == Kind.QUOTA_DAILY) QUOTA_DAILY_TITLE else if (notice.kind == Kind.QUOTA) QUOTA_TITLE else RATE_TITLE)
        notice.retryAfterSeconds?.let {
            if (notice.kind == Kind.QUOTA_DAILY) append("\nThe daily free allowance resets in ")
            else append("\nTry again in ")
            append(it).append(" seconds.")
        }
        notice.resetText?.let { append("\n$it") }
        append(if (notice.kind == Kind.QUOTA_DAILY)
            "\nThe daily free allowance is shared by every free model on the account. Please switch providers to continue."
            else if (notice.kind == Kind.QUOTA)
                "\nThe free allowance renews over an hourly window. Please wait for it to reset, or switch providers to continue."
                else "\nPlease try again shortly, or switch providers to continue.")
    }

    /**
     * True when resuming cannot help until the hourly allowance renews, so the
     * paused card and Continue are hidden. A temporary rate limit clears within
     * a minute or so, so it keeps them. Also recognizes a saved raw Kilo 429
     * from before friendly notices were introduced.
     */
    fun suppressRecovery(reason: String?, provider: ProviderConfig? = null): Boolean {
        notice(reason)?.let { return it.kind == Kind.QUOTA || it.kind == Kind.QUOTA_DAILY }
        if (reason == null || provider?.id != AetherProvider.ID) return false
        val promotion = reason.contains("PROMOTION_MODEL_LIMIT_REACHED", ignoreCase = true)
        if (!promotion && AetherProvider.pool[provider.model]?.baseUrl != AetherProvider.KILO_BASE_URL) return false
        val status = Regex("""(?:"(?:status|code)"\s*:\s*"?|\bHTTP\s+|^\s*)([45]\d{2})\b""")
            .find(reason)?.groupValues?.get(1)?.toIntOrNull()
        val failure = normalize(StreamEvent.Failure(reason, status,
            errorCode = if (promotion) "PROMOTION_MODEL_LIMIT_REACHED" else null))
        return failure.errorCode == QUOTA_CODE
    }

    /** Stable friendly prefixes survive the shared retry, recovery and notification paths. */
    fun notice(message: String?): Notice? {
        if (message == null) return null
        val kind = when {
            message.contains(QUOTA_DAILY_TITLE) -> Kind.QUOTA_DAILY
            message.contains(QUOTA_TITLE) -> Kind.QUOTA
            message.contains(RATE_TITLE) -> Kind.TEMPORARY
            else -> return null
        }
        return Notice(kind, waitText.find(message)?.groupValues?.get(1)?.toLongOrNull())
    }

    /**
     * X-RateLimit-Reset is an epoch deadline in seconds. Returns seconds until
     * reset, or null when the header is absent or unusable; never invents a time.
     */
    fun resetSecondsFromHeaders(headers: Map<String, String?>): Long? {
        val raw = headers.entries.firstOrNull { it.key.equals("X-RateLimit-Reset", ignoreCase = true) }
            ?.value?.trim()?.toLongOrNull() ?: return null
        val remaining = raw - System.currentTimeMillis() / 1_000
        return remaining.takeIf { it > 0 }
    }

    /**
     * Parses an ISO-8601 reset instant from free-form text (e.g. "resets 2026-12-31T00:00:00Z").
     * Returns epoch millis, or null when no ISO instant is present. Never invents a time.
     */
    fun resetAtLocal(text: String?): String? {
        val source = text ?: return null
        val resetText = Regex(
            """\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?(?:Z|[+-]\d{2}:\d{2})"""
        ).find(source)?.value ?: return null
        val instant = runCatching {
            java.time.Instant.parse(resetText)
        }.getOrNull() ?: return null
        val local = instant.atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("dd MMM uuuu, HH:mm", java.util.Locale.ENGLISH))
        return "The daily free quota resets at $local local time."
    }
}
