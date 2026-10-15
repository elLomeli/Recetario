package com.example.recetario.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.recetario.core.data.model.ScanJobState
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScanDaoTest {

    private lateinit var database: RecetarioDatabase
    private lateinit var dao: ScanDao

    private val now = Instant.ofEpochSecond(1_000)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RecetarioDatabase::class.java,
        ).build()
        dao = database.scanDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun job(state: ScanJobState = ScanJobState.Pending, createdAt: Long = 0, retryAt: Instant? = null) = ScanJobEntity(
        state = state,
        attempts = 0,
        resultJson = null,
        errorKind = null,
        retryAt = retryAt,
        createdAt = Instant.ofEpochSecond(createdAt),
        updatedAt = Instant.ofEpochSecond(createdAt),
    )

    private fun page(name: String) = ScanPageEntity(recipeId = null, jobId = null, position = 0, file = FileRef(name, "hash", null))

    @Test
    fun enqueuedPagesKeepTheirOrder() = runTest {
        val id = dao.enqueue(job(), listOf(page("b.jpg"), page("a.jpg")))

        val stored = dao.getJob(id)

        assertEquals(listOf("b.jpg", "a.jpg"), stored?.pages?.sortedBy { it.position }?.map { it.file.name })
        assertEquals(listOf(id), dao.observeJobs().first().map { it.job.id })
    }

    @Test
    fun theNextJobIsTheOldestOneThatCanRun() = runTest {
        dao.enqueue(job(ScanJobState.ReadyForReview, createdAt = 1), listOf(page("1.jpg")))
        dao.enqueue(job(ScanJobState.Error, createdAt = 2), listOf(page("2.jpg")))
        dao.enqueue(job(ScanJobState.WaitingQuota, createdAt = 3, retryAt = now.plusSeconds(60)), listOf(page("3.jpg")))
        val pending = dao.enqueue(job(ScanJobState.Pending, createdAt = 4), listOf(page("4.jpg")))
        val processing = dao.enqueue(job(ScanJobState.Processing, createdAt = 0), listOf(page("5.jpg")))

        assertEquals(processing, dao.nextJob(now)?.job?.id)
        dao.deleteJob(processing)
        assertEquals(pending, dao.nextJob(now)?.job?.id)
    }

    @Test
    fun waitingJobsRunAgainAfterTheirRetryTime() = runTest {
        val waiting = dao.enqueue(job(ScanJobState.WaitingQuota, retryAt = now), listOf(page("1.jpg")))

        assertNull(dao.nextJob(now.minusSeconds(1)))
        assertEquals(waiting, dao.nextJob(now)?.job?.id)
        assertEquals(now, dao.earliestRetryAt())
    }

    @Test
    fun theDailyLimitPausesQueuedJobsButNotFinishedOnes() = runTest {
        val pending = dao.enqueue(job(ScanJobState.Pending), listOf(page("1.jpg")))
        val ready = dao.enqueue(job(ScanJobState.ReadyForReview), listOf(page("2.jpg")))
        val resetAt = now.plusSeconds(3_600)

        dao.waitForQuota(resetAt, now)

        assertEquals(ScanJobState.WaitingQuota, dao.getJob(pending)?.job?.state)
        assertEquals(resetAt, dao.getJob(pending)?.job?.retryAt)
        assertEquals(ScanJobState.ReadyForReview, dao.getJob(ready)?.job?.state)
        assertNull(dao.nextJob(now))
    }

    @Test
    fun updatesStoreTheResultAndCountAttempts() = runTest {
        val id = dao.enqueue(job(), listOf(page("1.jpg")))

        dao.update(id, ScanJobState.Processing, now, null, null, null, attemptIncrement = 1)
        dao.update(id, ScanJobState.ReadyForReview, now, "{}", null, null, attemptIncrement = 0)

        val stored = dao.getJob(id)?.job
        assertEquals(ScanJobState.ReadyForReview, stored?.state)
        assertEquals("{}", stored?.resultJson)
        assertEquals(1, stored?.attempts)
    }

    @Test
    fun queuedPagesCountAsReferencedFilesUntilTheJobIsDeleted() = runTest {
        val id = dao.enqueue(job(), listOf(page("1.jpg")))

        assertTrue("1.jpg" in database.recipeDao().referencedFileNames())

        dao.deleteJob(id)
        assertTrue(database.recipeDao().referencedFileNames().isEmpty())
    }
}
