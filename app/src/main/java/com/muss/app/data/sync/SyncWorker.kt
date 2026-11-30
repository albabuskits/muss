package com.muss.app.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.muss.app.data.repository.MussRepository

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val repo = MussRepository.getInstance(applicationContext)
            repo.ensureLoaded()
            repo.performSyncNow(kind = "AUTO")
            val settings = repo.syncSettings.value
            SyncManager.scheduleAutoSync(applicationContext, settings)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
