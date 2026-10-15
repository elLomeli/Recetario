package com.example.recetario.core.backup.domain

import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Test

class DriveErrorClassifierTest {

    private fun body(reason: String) = """{"error":{"code":403,"errors":[{"domain":"usageLimits","reason":"$reason"}]}}"""

    @Test
    fun aFullDriveIsRecognized() {
        assertEquals(DriveFailure.StorageFull, DriveErrorClassifier.classify(403, body("storageQuotaExceeded")))
    }

    @Test
    fun rateLimitsAndServerErrorsAreRetried() {
        assertEquals(DriveFailure.Retryable, DriveErrorClassifier.classify(403, body("userRateLimitExceeded")))
        assertEquals(DriveFailure.Retryable, DriveErrorClassifier.classify(403, body("rateLimitExceeded")))
        assertEquals(DriveFailure.Retryable, DriveErrorClassifier.classify(429, ""))
        assertEquals(DriveFailure.Retryable, DriveErrorClassifier.classify(503, "<html>Service Unavailable</html>"))
    }

    @Test
    fun anExpiredTokenIsRenewed() {
        assertEquals(DriveFailure.ExpiredToken, DriveErrorClassifier.classify(401, body("authError")))
    }

    @Test
    fun aMissingPermissionAsksToReconnect() {
        assertEquals(DriveFailure.NeedsConsent, DriveErrorClassifier.classify(403, body("insufficientFilePermissions")))
    }

    @Test
    fun otherErrorsAreReportedAsTheyAre() {
        assertEquals(DriveFailure.Other, DriveErrorClassifier.classify(404, body("notFound")))
        assertEquals(DriveFailure.Other, DriveErrorClassifier.classify(400, "no es json"))
    }

    @Test
    fun theBackoffDoublesOnEveryAttempt() {
        assertEquals(listOf(2.seconds, 4.seconds, 8.seconds, 16.seconds), (0..3).map(DriveErrorClassifier::backoff))
    }
}
