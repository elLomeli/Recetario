package com.example.recetario.core.backup

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class BackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val manager: BackupManager,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = when (manager.runBackup(canRetry = runAttemptCount < MAX_RETRIES)) {
        BackupRunResult.RetryLater -> Result.retry()
        BackupRunResult.Done, BackupRunResult.Stopped -> Result.success()
    }

    private companion object {
        const val MAX_RETRIES = 4
    }
}
