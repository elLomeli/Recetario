package com.example.recetario.core.image.domain

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingImageRequestTest {

    private val requestedAt = Instant.parse("2026-10-12T18:00:00Z")
    private val request = PendingImageRequest(recipeId = 7, requestedAt = requestedAt)

    @Test
    fun validFromTheRequestUntilThirtyMinutes() {
        assertTrue(request.isValidAt(requestedAt))
        assertTrue(request.isValidAt(requestedAt.plus(Duration.ofMinutes(30))))
    }

    @Test
    fun expiresAfterThirtyMinutes() {
        assertFalse(request.isValidAt(requestedAt.plus(Duration.ofMinutes(30)).plusMillis(1)))
    }

    @Test
    fun invalidWhenTheClockIsBeforeTheRequest() {
        assertFalse(request.isValidAt(requestedAt.minusSeconds(1)))
    }
}
