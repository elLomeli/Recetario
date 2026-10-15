package com.example.recetario.core.ai

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.recetario.core.data.FakeScanRepository
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.data.model.ScanError
import com.example.recetario.core.data.model.ScanJobState
import com.example.recetario.core.quota.LimitState
import com.example.recetario.core.quota.QuotaMonitor
import com.example.recetario.core.quota.domain.QuotaLimit
import com.example.recetario.core.quota.domain.QuotaResetCalculator
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ScanProcessorTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val now = Instant.parse("2026-10-14T18:00:00Z")
    private val zone = ZoneId.of("America/Mexico_City")
    private val nextReset = ZonedDateTime.parse("2026-10-15T01:00:00-06:00[America/Mexico_City]")
    private val scans = FakeScanRepository(now = now)
    private val transcriber = FakeTranscriber()
    private val quotaMonitor = QuotaMonitor()
    private lateinit var preferences: UserPreferencesRepository

    private fun TestScope.processor(): ScanProcessor {
        preferences = UserPreferencesRepository(
            PreferenceDataStoreFactory.create(
                scope = backgroundScope,
                produceFile = { File(folder.root, "test.preferences_pb") },
            ),
        )
        return ScanProcessor(scans, transcriber, quotaMonitor, preferences, Clock.fixed(now, zone))
    }

    private fun quota(limit: QuotaLimit) = AiFailure.Quota(limit)

    @Test
    fun aSuccessfulReadWaitsForReview() = runTest {
        val job = scans.add()
        transcriber.results += Result.success(JSON)

        assertEquals(QueueOutcome.Done, processor().processQueue())

        assertEquals(ScanJobState.ReadyForReview, scans.job(job.id)?.state)
        assertEquals(JSON, scans.job(job.id)?.resultJson)
        assertEquals(1, preferences.preferences.first().dailyUsage.readsOn(QuotaResetCalculator.geminiQuotaDay(now)))
        assertEquals(LimitState.Available, quotaMonitor.state.value.gemini)
    }

    @Test
    fun theQueueIsProcessedOneRecipeAtATimeInOrder() = runTest {
        val first = scans.add()
        val second = scans.add()
        transcriber.results += listOf(Result.success("uno"), Result.success("dos"))

        processor().processQueue()

        assertEquals("uno", scans.job(first.id)?.resultJson)
        assertEquals("dos", scans.job(second.id)?.resultJson)
        assertEquals(listOf(1, 1), transcriber.pageCounts)
    }

    @Test
    fun thePerMinuteLimitIsRetriedSilentlyWithBackoff() = runTest {
        val job = scans.add()
        transcriber.results += listOf(
            Result.failure(quota(QuotaLimit.PerMinute(null))),
            Result.failure(quota(QuotaLimit.PerMinute(2.seconds))),
            Result.success(JSON),
        )

        assertEquals(QueueOutcome.Done, processor().processQueue())

        assertEquals(ScanJobState.ReadyForReview, scans.job(job.id)?.state)
        assertEquals(3, transcriber.pageCounts.size)
        assertEquals((ScanProcessor.BASE_BACKOFF + 2.seconds).inWholeMilliseconds, currentTime)
    }

    @Test
    fun aPerMinuteLimitThatLastsIsRetriedLaterWithoutLosingTheScan() = runTest {
        val job = scans.add()
        repeat(ScanProcessor.MAX_ATTEMPTS) { transcriber.results += Result.failure(quota(QuotaLimit.PerMinute(null))) }

        assertEquals(QueueOutcome.RetryLater, processor().processQueue())

        assertEquals(ScanJobState.Pending, scans.job(job.id)?.state)
        assertEquals(ScanProcessor.MAX_ATTEMPTS, transcriber.pageCounts.size)
        assertEquals(LimitState.Available, quotaMonitor.state.value.gemini)
    }

    @Test
    fun theDailyLimitPausesTheWholeQueueUntilMidnightInCalifornia() = runTest {
        val first = scans.add()
        val second = scans.add()
        transcriber.results += Result.failure(quota(QuotaLimit.Daily))

        assertEquals(QueueOutcome.WaitUntil(nextReset.toInstant()), processor().processQueue())

        assertEquals(1, transcriber.pageCounts.size)
        listOf(first, second).forEach {
            assertEquals(ScanJobState.WaitingQuota, scans.job(it.id)?.state)
            assertEquals(nextReset.toInstant(), scans.job(it.id)?.retryAt)
        }
        assertEquals(LimitState.Reached(nextReset), quotaMonitor.state.value.gemini)
    }

    @Test
    fun anUnclearLimitCountsAsDailyAfterThreeAttempts() = runTest {
        val job = scans.add()
        repeat(ScanProcessor.MAX_ATTEMPTS) { transcriber.results += Result.failure(quota(QuotaLimit.Unknown(null))) }

        assertEquals(QueueOutcome.WaitUntil(nextReset.toInstant()), processor().processQueue())

        assertEquals(ScanProcessor.MAX_ATTEMPTS, transcriber.pageCounts.size)
        assertEquals(ScanJobState.WaitingQuota, scans.job(job.id)?.state)
    }

    @Test
    fun aFailedDeviceCheckIsNotRetriedInALoop() = runTest {
        val first = scans.add()
        val second = scans.add()
        transcriber.results += Result.failure(AiFailure.DeviceNotVerified())

        assertEquals(QueueOutcome.Done, processor().processQueue())

        assertEquals(1, transcriber.pageCounts.size)
        assertEquals(ScanError.DeviceNotVerified, scans.job(first.id)?.error)
        assertEquals(ScanJobState.Pending, scans.job(second.id)?.state)
    }

    @Test
    fun aModelWithoutFreeTierStopsTheQueue() = runTest {
        val job = scans.add()
        transcriber.results += Result.failure(quota(QuotaLimit.NoFreeTier))

        assertEquals(QueueOutcome.Done, processor().processQueue())

        assertEquals(ScanError.NoFreeTier, scans.job(job.id)?.error)
        assertEquals(LimitState.Reached(null), quotaMonitor.state.value.gemini)
    }

    @Test
    fun rejectedPagesDoNotStopTheRestOfTheQueue() = runTest {
        val first = scans.add()
        val second = scans.add()
        transcriber.results += listOf(Result.failure(AiFailure.Rejected()), Result.success(JSON))

        assertEquals(QueueOutcome.Done, processor().processQueue())

        assertEquals(ScanError.Rejected, scans.job(first.id)?.error)
        assertEquals(ScanJobState.ReadyForReview, scans.job(second.id)?.state)
    }

    @Test
    fun temporaryProblemsAreRetriedLater() = runTest {
        val job = scans.add()
        transcriber.results += Result.failure(AiFailure.Temporary())

        assertEquals(QueueOutcome.RetryLater, processor().processQueue())

        assertEquals(ScanJobState.Pending, scans.job(job.id)?.state)
    }

    @Test
    fun missingPagesFailTheScanWithoutCallingGemini() = runTest {
        val job = scans.add()
        scans.unreadablePages = true

        assertEquals(QueueOutcome.Done, processor().processQueue())

        assertEquals(ScanError.PagesMissing, scans.job(job.id)?.error)
        assertEquals(0, transcriber.pageCounts.size)
    }

    @Test
    fun scansWaitingForQuotaScheduleTheNextRun() = runTest {
        val retryAt = now.plusSeconds(3_600)
        scans.add(state = ScanJobState.WaitingQuota, retryAt = retryAt)

        assertEquals(QueueOutcome.WaitUntil(retryAt), processor().processQueue())

        assertEquals(0, transcriber.pageCounts.size)
    }

    @Test
    fun scansWaitingForQuotaResumeAfterTheReset() = runTest {
        val job = scans.add(state = ScanJobState.WaitingQuota, retryAt = now.minusSeconds(1))
        transcriber.results += Result.success(JSON)

        assertEquals(QueueOutcome.Done, processor().processQueue())

        assertEquals(ScanJobState.ReadyForReview, scans.job(job.id)?.state)
        assertNull(scans.job(job.id)?.error)
    }

    private class FakeTranscriber : RecipeTranscriber {
        val results = ArrayDeque<Result<String>>()
        val pageCounts = mutableListOf<Int>()

        override suspend fun transcribe(jpegPages: List<ByteArray>): String {
            pageCounts += jpegPages.size
            return results.removeFirst().getOrThrow()
        }
    }

    private companion object {
        const val JSON = """{"titulo":"Flan"}"""
    }
}
