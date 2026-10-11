package com.example.recetario.core.quota.domain

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Test

class QuotaErrorClassifierTest {

    @Test
    fun dailyQuotaIdIsClassifiedAsDaily() {
        val message = "Quota exceeded for metric: generativelanguage.googleapis.com/generate_content_free_tier_requests, " +
            "limit: 20, quotaId: GenerateRequestsPerDayPerProjectPerModel-FreeTier. Please retry in 41.5s."

        assertEquals(QuotaLimit.Daily, QuotaErrorClassifier.classify(message))
    }

    @Test
    fun perMinuteQuotaIdKeepsTheRetryHint() {
        val message = "Quota exceeded, limit: 10, quotaId: GenerateRequestsPerMinutePerProjectPerModel-FreeTier. " +
            "Please retry in 12.3s."

        assertEquals(QuotaLimit.PerMinute(12.3.seconds), QuotaErrorClassifier.classify(message))
    }

    @Test
    fun humanReadablePeriodsAreRecognized() {
        assertEquals(QuotaLimit.Daily, QuotaErrorClassifier.classify("Requests per day exhausted"))
        assertEquals(QuotaLimit.Daily, QuotaErrorClassifier.classify("Daily limit reached"))
        assertEquals(QuotaLimit.PerMinute(null), QuotaErrorClassifier.classify("Too many requests per minute"))
    }

    @Test
    fun zeroLimitMeansThereIsNoFreeTier() {
        val message = "Quota exceeded for metric: generate_content_free_tier_requests, limit: 0, model: gemini-x"

        assertEquals(QuotaLimit.NoFreeTier, QuotaErrorClassifier.classify(message))
    }

    @Test
    fun fractionalLimitIsNotMistakenForZero() {
        assertEquals(QuotaLimit.Unknown(null), QuotaErrorClassifier.classify("limit: 0.5 exceeded"))
    }

    @Test
    fun messageWithoutPeriodIsUnknownWithRetryHint() {
        val message = "You exceeded your current quota. Please retry in 500ms."

        assertEquals(QuotaLimit.Unknown(500.milliseconds), QuotaErrorClassifier.classify(message))
    }

    @Test
    fun missingMessageIsUnknown() {
        assertEquals(QuotaLimit.Unknown(null), QuotaErrorClassifier.classify(null))
    }
}
