package com.example.recetario.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.example.recetario.core.data.model.ScanJobState
import java.time.Instant
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanDao {

    @Transaction
    @Query("SELECT * FROM scan_jobs ORDER BY created_at ASC, id ASC")
    fun observeJobs(): Flow<List<ScanJobWithPages>>

    @Transaction
    @Query("SELECT * FROM scan_jobs WHERE id = :id")
    suspend fun getJob(id: Long): ScanJobWithPages?

    @Transaction
    @Query(
        """
        SELECT * FROM scan_jobs
        WHERE state IN ('pendiente', 'procesando') OR (state = 'esperando_cuota' AND retry_at <= :now)
        ORDER BY created_at ASC, id ASC
        LIMIT 1
        """,
    )
    suspend fun nextJob(now: Instant): ScanJobWithPages?

    @Query("SELECT MIN(retry_at) FROM scan_jobs WHERE state = 'esperando_cuota'")
    suspend fun earliestRetryAt(): Instant?

    @Query("SELECT COUNT(*) FROM scan_jobs WHERE state IN ('pendiente', 'procesando')")
    suspend fun countRunnable(): Int

    @Insert
    suspend fun insertJob(job: ScanJobEntity): Long

    @Insert
    suspend fun insertPages(pages: List<ScanPageEntity>)

    @Query(
        """
        UPDATE scan_jobs SET state = :state, attempts = attempts + :attemptIncrement, result_json = :resultJson,
            error_kind = :errorKind, retry_at = :retryAt, updated_at = :now
        WHERE id = :id
        """,
    )
    suspend fun update(
        id: Long,
        state: ScanJobState,
        now: Instant,
        resultJson: String?,
        errorKind: String?,
        retryAt: Instant?,
        attemptIncrement: Int,
    )

    @Query(
        """
        UPDATE scan_jobs SET state = 'esperando_cuota', retry_at = :retryAt, updated_at = :now
        WHERE state IN ('pendiente', 'procesando', 'esperando_cuota')
        """,
    )
    suspend fun waitForQuota(retryAt: Instant, now: Instant)

    @Query("DELETE FROM scan_jobs WHERE id = :id")
    suspend fun deleteJob(id: Long): Int

    @Transaction
    suspend fun enqueue(job: ScanJobEntity, pages: List<ScanPageEntity>): Long {
        val id = insertJob(job)
        insertPages(pages.mapIndexed { index, page -> page.copy(id = 0, jobId = id, recipeId = null, position = index) })
        return id
    }
}
