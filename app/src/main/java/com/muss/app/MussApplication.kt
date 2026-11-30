package com.muss.app

import android.app.Application
import com.muss.app.data.repository.MussRepository
import com.muss.app.data.sync.SyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MussApplication : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val repo = MussRepository.getInstance(this)
        appScope.launch {
            repo.ensureLoaded()
            SyncManager.scheduleAutoSync(this@MussApplication, repo.syncSettings.value)
        }
    }
}
