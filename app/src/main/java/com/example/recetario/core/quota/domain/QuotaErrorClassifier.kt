package com.example.recetario.core.quota.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

sealed interface QuotaLimit {
    data class PerMinute(val retryAfter: Duration?) : QuotaLimit
    data object Daily : QuotaLimit
    data object NoFreeTier : QuotaLimit
    data class Unknown(val retryAfter: Duration?) : QuotaLimit
}

object QuotaErrorClassifier {

    private val noFreeTierPattern = Regex("""limit:\s*0(?![\d.])""", RegexOption.IGNORE_CASE)
    private val dailyPattern = Regex("""per[\s_-]*day|daily""", RegexOption.IGNORE_CASE)
    private val perMinutePattern = Regex("""per[\s_-]*minute""", RegexOption.IGNORE_CASE)
    private val retryPattern = Regex("""retry in\s+(\d+(?:\.\d+)?)\s*(ms|s)\b""", RegexOption.IGNORE_CASE)

    fun classify(message: String?): QuotaLimit {
        val text = message.orEmpty()
        return when {
            noFreeTierPattern.containsMatchIn(text) -> QuotaLimit.NoFreeTier
            dailyPattern.containsMatchIn(text) -> QuotaLimit.Daily
            perMinutePattern.containsMatchIn(text) -> QuotaLimit.PerMinute(retryAfter(text))
            else -> QuotaLimit.Unknown(retryAfter(text))
        }
    }

    private fun retryAfter(text: String): Duration? {
        val match = retryPattern.find(text) ?: return null
        val amount = match.groupValues[1].toDouble()
        return if (match.groupValues[2].equals("ms", ignoreCase = true)) amount.milliseconds else amount.seconds
    }
}
