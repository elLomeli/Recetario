package com.example.recetario.core.image.domain

import java.time.Duration
import java.time.Instant

data class PendingImageRequest(val recipeId: Long, val requestedAt: Instant) {

    fun isValidAt(now: Instant): Boolean =
        !now.isBefore(requestedAt) && Duration.between(requestedAt, now) <= validity

    companion object {
        val validity: Duration = Duration.ofMinutes(30)
    }
}
