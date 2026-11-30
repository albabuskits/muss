package com.muss.app.data.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.muss.app.data.repository.MussRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val repo = MussRepository.getInstance(context.applicationContext)
                    repo.ensureLoaded()
                    SyncManager.scheduleAutoSync(context.applicationContext, repo.syncSettings.value)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
