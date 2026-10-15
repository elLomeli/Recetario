package com.example.recetario.core.data

import android.net.Uri
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.ScanError
import com.example.recetario.core.data.model.ScanJob
import java.time.Instant
import kotlinx.coroutines.flow.Flow

interface ScanRepository {

    fun observeJobs(): Flow<List<ScanJob>>

    suspend fun getJob(id: Long): ScanJob?

    suspend fun hasRoomForScan(): Boolean

    suspend fun enqueue(pages: List<Uri>): Long

    suspend fun nextJob(): ScanJob?

    suspend fun readPagesForUpload(job: ScanJob): List<ByteArray>

    suspend fun markProcessing(id: Long)

    suspend fun markReady(id: Long, resultJson: String)

    suspend fun markPending(id: Long)

    suspend fun markFailed(id: Long, error: ScanError)

    suspend fun waitForQuota(until: Instant)

    suspend fun earliestQuotaRetry(): Instant?

    suspend fun retry(id: Long)

    suspend fun discard(id: Long)

    suspend fun complete(id: Long, recipe: Recipe): Long?

    fun schedule(at: Instant? = null)

    suspend fun resume()
}
