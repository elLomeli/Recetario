package com.example.recetario.core.ai

import com.example.recetario.core.data.ScanRepository
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.data.model.ScanError
import com.example.recetario.core.data.model.ScanJob
import com.example.recetario.core.quota.QuotaMonitor
import com.example.recetario.core.quota.domain.QuotaLimit
import com.example.recetario.core.quota.domain.QuotaResetCalculator
import java.io.IOException
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

sealed interface QueueOutcome {
    data object Done : QueueOutcome
    data object RetryLater : QueueOutcome
    data class WaitUntil(val at: Instant) : QueueOutcome
}

class ScanProcessor @Inject constructor(
    private val scans: ScanRepository,
    private val transcriber: RecipeTranscriber,
    private val quotaMonitor: QuotaMonitor,
    private val preferences: UserPreferencesRepository,
    private val clock: Clock,
) {

    suspend fun processQueue(): QueueOutcome {
        while (true) {
            val job = scans.nextJob()
                ?: return scans.earliestQuotaRetry()?.let { QueueOutcome.WaitUntil(it) } ?: QueueOutcome.Done
            process(job)?.let { return it }
        }
    }

    private suspend fun process(job: ScanJob): QueueOutcome? {
        scans.markProcessing(job.id)
        val pages = try {
            scans.readPagesForUpload(job)
        } catch (e: IOException) {
            scans.markFailed(job.id, ScanError.PagesMissing)
            return null
        }
        return try {
            val raw = transcribeWithRetry(pages)
            scans.markReady(job.id, raw)
            preferences.recordRead(QuotaResetCalculator.geminiQuotaDay(clock.instant()))
            quotaMonitor.clearGeminiLimit()
            null
        } catch (failure: AiFailure) {
            handle(job, failure)
        } catch (e: IOException) {
            scans.markPending(job.id)
            QueueOutcome.RetryLater
        }
    }

    private suspend fun handle(job: ScanJob, failure: AiFailure): QueueOutcome? = when (failure) {
        is AiFailure.Quota -> when (failure.limit) {
            QuotaLimit.NoFreeTier -> {
                quotaMonitor.reportGeminiLimit(null)
                scans.markFailed(job.id, ScanError.NoFreeTier)
                QueueOutcome.Done
            }
            is QuotaLimit.PerMinute -> {
                scans.markPending(job.id)
                QueueOutcome.RetryLater
            }
            QuotaLimit.Daily, is QuotaLimit.Unknown -> {
                val reset = QuotaResetCalculator.nextGeminiReset(clock.instant(), clock.zone)
                scans.waitForQuota(reset.toInstant())
                quotaMonitor.reportGeminiLimit(reset)
                QueueOutcome.WaitUntil(reset.toInstant())
            }
        }
        is AiFailure.DeviceNotVerified -> {
            scans.markFailed(job.id, ScanError.DeviceNotVerified)
            QueueOutcome.Done
        }
        is AiFailure.NotConfigured -> {
            scans.markFailed(job.id, ScanError.NotConfigured)
            QueueOutcome.Done
        }
        is AiFailure.Rejected -> {
            scans.markFailed(job.id, ScanError.Rejected)
            null
        }
        is AiFailure.EmptyResponse -> {
            scans.markFailed(job.id, ScanError.Unreadable)
            null
        }
        is AiFailure.Temporary -> {
            scans.markPending(job.id)
            QueueOutcome.RetryLater
        }
    }

    private suspend fun transcribeWithRetry(pages: List<ByteArray>): String {
        var attempt = 0
        while (true) {
            try {
                return transcriber.transcribe(pages)
            } catch (failure: AiFailure.Quota) {
                val retryAfter = when (val limit = failure.limit) {
                    is QuotaLimit.PerMinute -> limit.retryAfter
                    is QuotaLimit.Unknown -> limit.retryAfter
                    else -> throw failure
                }
                attempt++
                if (attempt >= MAX_ATTEMPTS) {
                    throw if (failure.limit is QuotaLimit.Unknown) AiFailure.Quota(QuotaLimit.Daily, failure) else failure
                }
                delay(retryAfter ?: backoff(attempt))
            }
        }
    }

    private fun backoff(attempt: Int): Duration = BASE_BACKOFF * (1 shl (attempt - 1))

    companion object {
        const val MAX_ATTEMPTS = 3
        val BASE_BACKOFF = 15.seconds
    }
}
