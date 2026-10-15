package com.example.recetario.core.backup.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class DriveFailure { ExpiredToken, StorageFull, Retryable, NeedsConsent, Other }

@Serializable
private data class DriveErrorBody(val error: DriveError? = null)

@Serializable
private data class DriveError(val errors: List<DriveErrorReason> = emptyList())

@Serializable
private data class DriveErrorReason(val reason: String? = null)

object DriveErrorClassifier {

    private const val UNAUTHORIZED = 401
    private const val FORBIDDEN = 403
    private const val TOO_MANY_REQUESTS = 429
    private const val SERVER_ERROR = 500
    private val BASE_BACKOFF = 2.seconds
    private val rateLimitReasons = setOf("rateLimitExceeded", "userRateLimitExceeded")
    private val json = Json { ignoreUnknownKeys = true }

    fun classify(code: Int, body: String): DriveFailure {
        val reasons = try {
            json.decodeFromString(DriveErrorBody.serializer(), body).error?.errors.orEmpty().mapNotNull { it.reason }
        } catch (e: SerializationException) {
            emptyList()
        } catch (e: IllegalArgumentException) {
            emptyList()
        }
        return when {
            code == UNAUTHORIZED -> DriveFailure.ExpiredToken
            "storageQuotaExceeded" in reasons -> DriveFailure.StorageFull
            code == TOO_MANY_REQUESTS || code >= SERVER_ERROR -> DriveFailure.Retryable
            reasons.any { it in rateLimitReasons } -> DriveFailure.Retryable
            code == FORBIDDEN -> DriveFailure.NeedsConsent
            else -> DriveFailure.Other
        }
    }

    fun backoff(attempt: Int): Duration = BASE_BACKOFF * (1 shl attempt)
}
