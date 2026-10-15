package com.example.recetario.core.data

import android.content.Context
import android.net.Uri
import android.os.storage.StorageManager
import androidx.room.withTransaction
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.recetario.core.ai.ScanWorker
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.ScanError
import com.example.recetario.core.data.model.ScanJob
import com.example.recetario.core.data.model.ScanJobState
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.core.data.model.StoredFile
import com.example.recetario.core.database.FileRef
import com.example.recetario.core.database.RecetarioDatabase
import com.example.recetario.core.database.ScanDao
import com.example.recetario.core.database.ScanJobEntity
import com.example.recetario.core.database.ScanJobWithPages
import com.example.recetario.core.database.ScanPageEntity
import com.example.recetario.core.image.PageCompressor
import com.example.recetario.core.quota.LimitState
import com.example.recetario.core.quota.QuotaMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomScanRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: RecetarioDatabase,
    private val dao: ScanDao,
    private val recipeRepository: RecipeRepository,
    private val fileStore: RecipeFileStore,
    private val pageCompressor: PageCompressor,
    private val quotaMonitor: QuotaMonitor,
    private val workManager: WorkManager,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ScanRepository {

    override fun observeJobs(): Flow<List<ScanJob>> =
        dao.observeJobs().map { jobs -> jobs.map { it.toScanJob() } }.distinctUntilChanged()

    override suspend fun getJob(id: Long): ScanJob? = dao.getJob(id)?.toScanJob()

    override suspend fun hasRoomForScan(): Boolean = withContext(ioDispatcher) {
        val storage = context.getSystemService(StorageManager::class.java)
        val freeBytes = try {
            storage.getAllocatableBytes(storage.getUuidForPath(context.filesDir))
        } catch (e: IOException) {
            context.filesDir.usableSpace
        }
        freeBytes >= MIN_FREE_BYTES
    }

    override suspend fun enqueue(pages: List<Uri>): Long {
        require(pages.isNotEmpty())
        val files = copyPages(pages)
        val stored = files.map { StoredFile(name = it.name, sha256 = fileStore.sha256(it)) }
        val now = clock.instant()
        val quotaReset = (quotaMonitor.state.value.gemini as? LimitState.Reached)?.resetsAt?.toInstant()
        val waiting = quotaReset != null && quotaReset.isAfter(now)
        val id = dao.enqueue(
            job = ScanJobEntity(
                state = if (waiting) ScanJobState.WaitingQuota else ScanJobState.Pending,
                attempts = 0,
                resultJson = null,
                errorKind = null,
                retryAt = if (waiting) quotaReset else null,
                createdAt = now,
                updatedAt = now,
            ),
            pages = stored.map {
                ScanPageEntity(recipeId = null, jobId = null, position = 0, file = FileRef(it.name, it.sha256, null))
            },
        )
        schedule()
        return id
    }

    override suspend fun nextJob(): ScanJob? = dao.nextJob(clock.instant())?.toScanJob()

    override suspend fun readPagesForUpload(job: ScanJob): List<ByteArray> =
        job.pages.map { page ->
            val file = fileStore.scanFile(page.name)
            if (!file.isFile) throw FileNotFoundException()
            pageCompressor.compressForUpload(file)
        }

    override suspend fun markProcessing(id: Long) = update(id, ScanJobState.Processing, attemptIncrement = 1)

    override suspend fun markReady(id: Long, resultJson: String) =
        update(id, ScanJobState.ReadyForReview, resultJson = resultJson)

    override suspend fun markPending(id: Long) = update(id, ScanJobState.Pending)

    override suspend fun markFailed(id: Long, error: ScanError) = update(id, ScanJobState.Error, error = error)

    override suspend fun waitForQuota(until: Instant) = dao.waitForQuota(until, clock.instant())

    override suspend fun earliestQuotaRetry(): Instant? = dao.earliestRetryAt()

    override suspend fun retry(id: Long) {
        markPending(id)
        schedule()
    }

    override suspend fun discard(id: Long) {
        val job = dao.getJob(id) ?: return
        dao.deleteJob(id)
        fileStore.delete(job.pages.map { it.file.name })
    }

    override suspend fun complete(id: Long, recipe: Recipe): Long? = database.withTransaction {
        val job = dao.getJob(id)?.toScanJob() ?: return@withTransaction null
        val recipeId = recipeRepository.save(recipe.copy(sourceType = SourceType.Digitized, scanPages = job.pages))
        dao.deleteJob(id)
        recipeId
    }

    override fun schedule(at: Instant?) {
        workManager.enqueueUniqueWork(QUEUE_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, workRequest(at))
    }

    override suspend fun resume() {
        dao.earliestRetryAt()?.takeIf { it.isAfter(clock.instant()) }?.let {
            quotaMonitor.reportGeminiLimit(it.atZone(clock.zone))
        }
        workManager.enqueueUniqueWork(QUEUE_NAME, ExistingWorkPolicy.KEEP, workRequest(null))
    }

    private fun workRequest(at: Instant?): OneTimeWorkRequest = OneTimeWorkRequestBuilder<ScanWorker>()
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
        .apply {
            if (at != null) {
                setInitialDelay(Duration.between(clock.instant(), at).coerceAtLeast(Duration.ZERO))
            }
        }
        .build()

    private suspend fun update(
        id: Long,
        state: ScanJobState,
        resultJson: String? = null,
        error: ScanError? = null,
        attemptIncrement: Int = 0,
    ) = dao.update(
        id = id,
        state = state,
        now = clock.instant(),
        resultJson = resultJson,
        errorKind = error?.key,
        retryAt = null,
        attemptIncrement = attemptIncrement,
    )

    private suspend fun copyPages(pages: List<Uri>): List<File> = withContext(ioDispatcher) {
        val copied = mutableListOf<File>()
        try {
            pages.forEach { uri ->
                val file = fileStore.newScanFile()
                copied += file
                val input = context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException()
                input.use { source -> file.outputStream().use { source.copyTo(it) } }
            }
            copied
        } catch (e: IOException) {
            copied.forEach(File::delete)
            throw e
        } finally {
            deleteTemporaryPages(pages)
        }
    }

    private fun deleteTemporaryPages(pages: List<Uri>) {
        val cacheDir = context.cacheDir.canonicalFile
        pages.filter { it.scheme == "file" }
            .mapNotNull { uri -> uri.path?.let { File(it).canonicalFile } }
            .filter { it.toPath().startsWith(cacheDir.toPath()) }
            .forEach(File::delete)
    }

    private fun ScanJobWithPages.toScanJob(): ScanJob = ScanJob(
        id = job.id,
        state = job.state,
        pages = pages.sortedBy { it.position }.map { StoredFile(it.file.name, it.file.sha256, it.file.driveId) },
        resultJson = job.resultJson,
        error = ScanError.fromKey(job.errorKind),
        retryAt = job.retryAt,
        createdAt = job.createdAt,
    )

    companion object {
        const val QUEUE_NAME = "scan_queue"
        private const val BACKOFF_SECONDS = 30L
        private const val MIN_FREE_BYTES = 100L * 1024 * 1024
    }
}
