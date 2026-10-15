package com.example.recetario.core.ai

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.recetario.core.data.ScanRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class ScanWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val processor: ScanProcessor,
    private val scans: ScanRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = when (val outcome = processor.processQueue()) {
        QueueOutcome.Done -> Result.success()
        QueueOutcome.RetryLater -> Result.retry()
        is QueueOutcome.WaitUntil -> {
            scans.schedule(outcome.at)
            Result.success()
        }
    }
}
