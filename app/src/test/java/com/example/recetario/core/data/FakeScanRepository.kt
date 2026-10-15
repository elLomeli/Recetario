package com.example.recetario.core.data

import android.net.Uri
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.ScanError
import com.example.recetario.core.data.model.ScanJob
import com.example.recetario.core.data.model.ScanJobState
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.core.data.model.StoredFile
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeScanRepository(
    private val recipes: FakeRecipeRepository = FakeRecipeRepository(),
    var now: Instant = Instant.EPOCH,
) : ScanRepository {

    private val jobs = MutableStateFlow<Map<Long, ScanJob>>(emptyMap())
    private var nextId = 1L
    var hasRoom = true
    var failCopy = false
    var unreadablePages = false
    val enqueuedPages = mutableListOf<List<Uri>>()
    val scheduled = mutableListOf<Instant?>()
    val discarded = mutableListOf<Long>()

    fun add(
        state: ScanJobState = ScanJobState.Pending,
        resultJson: String? = null,
        retryAt: Instant? = null,
        pages: List<StoredFile> = listOf(StoredFile("00000000-0000-0000-0000-000000000001.jpg", "hash")),
    ): ScanJob {
        val job = ScanJob(nextId++, state, pages, resultJson, retryAt = retryAt, createdAt = Instant.ofEpochSecond(nextId))
        jobs.update { it + (job.id to job) }
        return job
    }

    fun job(id: Long): ScanJob? = jobs.value[id]

    override fun observeJobs(): Flow<List<ScanJob>> = jobs.map { it.values.sortedBy(ScanJob::id) }

    override suspend fun getJob(id: Long): ScanJob? = jobs.value[id]

    override suspend fun hasRoomForScan(): Boolean = hasRoom

    override suspend fun enqueue(pages: List<Uri>): Long {
        if (failCopy) throw IOException()
        enqueuedPages += pages
        scheduled += null
        return add().id
    }

    override suspend fun nextJob(): ScanJob? = jobs.value.values.sortedBy(ScanJob::id).firstOrNull {
        it.state == ScanJobState.Pending || it.state == ScanJobState.Processing ||
            (it.state == ScanJobState.WaitingQuota && it.retryAt?.isAfter(now) == false)
    }

    override suspend fun readPagesForUpload(job: ScanJob): List<ByteArray> {
        if (unreadablePages) throw IOException()
        return job.pages.map { it.name.toByteArray() }
    }

    override suspend fun markProcessing(id: Long) = set(id) { it.copy(state = ScanJobState.Processing) }

    override suspend fun markReady(id: Long, resultJson: String) =
        set(id) { it.copy(state = ScanJobState.ReadyForReview, resultJson = resultJson) }

    override suspend fun markPending(id: Long) = set(id) { it.copy(state = ScanJobState.Pending, error = null, retryAt = null) }

    override suspend fun markFailed(id: Long, error: ScanError) = set(id) { it.copy(state = ScanJobState.Error, error = error) }

    override suspend fun waitForQuota(until: Instant) {
        jobs.update { all ->
            all.mapValues { (_, job) ->
                if (job.state in queued) job.copy(state = ScanJobState.WaitingQuota, retryAt = until) else job
            }
        }
    }

    override suspend fun earliestQuotaRetry(): Instant? =
        jobs.value.values.filter { it.state == ScanJobState.WaitingQuota }.mapNotNull { it.retryAt }.minOrNull()

    override suspend fun retry(id: Long) {
        markPending(id)
        scheduled += null
    }

    override suspend fun discard(id: Long) {
        discarded += id
        jobs.update { it - id }
    }

    override suspend fun complete(id: Long, recipe: Recipe): Long? {
        val job = jobs.value[id] ?: return null
        val recipeId = recipes.save(recipe.copy(sourceType = SourceType.Digitized, scanPages = job.pages))
        jobs.update { it - id }
        return recipeId
    }

    override fun schedule(at: Instant?) {
        scheduled += at
    }

    override suspend fun resume() = Unit

    private fun set(id: Long, transform: (ScanJob) -> ScanJob) {
        jobs.update { all -> all[id]?.let { all + (id to transform(it)) } ?: all }
    }

    private companion object {
        val queued = setOf(ScanJobState.Pending, ScanJobState.Processing, ScanJobState.WaitingQuota)
    }
}
