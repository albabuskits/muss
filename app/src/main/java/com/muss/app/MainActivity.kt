package com.muss.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.muss.app.core.model.AppModule
import com.muss.app.data.repository.MussRepository
import com.muss.app.ui.admin.OwnerAdminScreen
import com.muss.app.ui.components.GithubUpdateDialog
import com.muss.app.ui.components.downloadUpdateApk
import com.muss.app.ui.components.openUrl
import com.muss.app.ui.debt.DebtScreen
import com.muss.app.ui.hub.HubScreen
import com.muss.app.ui.pro.ProScreen
import com.muss.app.ui.store.StoreScreen
import com.muss.app.ui.sync.SyncBackupScreen
import com.muss.app.ui.theme.MussTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = MussRepository.getInstance(applicationContext)

        setContent {
            val context = LocalContext.current
            var ready by remember { mutableStateOf(false) }
            var currentModule by remember { mutableStateOf(AppModule.HUB) }

            val proDb by repo.pro.collectAsState()
            val debtDb by repo.debt.collectAsState()
            val storeDb by repo.store.collectAsState()
            val licenseState by repo.licenseState.collectAsState()
            val ownerAuth by repo.ownerAuth.collectAsState()
            val syncSettings by repo.syncSettings.collectAsState()
            val syncLogs by repo.syncLogs.collectAsState()
            val availableUpdate by repo.availableUpdate.collectAsState()

            LaunchedEffect(Unit) {
                repo.ensureLoaded()
                ready = true
                repo.verifySavedLicense()
                repo.checkForUpdates(manual = false)
            }

            if (currentModule != AppModule.HUB) {
                BackHandler { currentModule = AppModule.HUB }
            }

            MussTheme(module = currentModule) {
                if (!ready) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    when (currentModule) {
                        AppModule.HUB -> HubScreen(
                            repo = repo,
                            licenseState = licenseState,
                            syncSettings = syncSettings,
                            onOpenModule = { currentModule = it }
                        )
                        AppModule.PRO -> ProScreen(
                            repo = repo,
                            db = proDb,
                            licenseState = licenseState,
                            onBackToHub = { currentModule = AppModule.HUB },
                            onOpenSyncScreen = { currentModule = AppModule.SYNC }
                        )
                        AppModule.DEBT -> DebtScreen(
                            repo = repo,
                            db = debtDb,
                            licenseState = licenseState,
                            onBackToHub = { currentModule = AppModule.HUB },
                            onOpenSyncScreen = { currentModule = AppModule.SYNC }
                        )
                        AppModule.STORE -> StoreScreen(
                            repo = repo,
                            db = storeDb,
                            onBackToHub = { currentModule = AppModule.HUB },
                            onOpenSyncScreen = { currentModule = AppModule.SYNC }
                        )
                        AppModule.ADMIN -> OwnerAdminScreen(
                            repo = repo,
                            ownerAuth = ownerAuth,
                            onBack = { currentModule = AppModule.HUB }
                        )
                        AppModule.SYNC -> SyncBackupScreen(
                            repo = repo,
                            syncSettings = syncSettings,
                            syncLogs = syncLogs,
                            onBack = { currentModule = AppModule.HUB }
                        )
                    }
                }

                availableUpdate?.let { rel ->
                    GithubUpdateDialog(
                        release = rel,
                        onDownload = {
                            downloadUpdateApk(context, rel)
                            repo.dismissUpdatePopup(ignoreThisVersion = false)
                        },
                        onOpenBrowser = { openUrl(context, rel.htmlUrl) },
                        onRemindLater = { repo.dismissUpdatePopup(ignoreThisVersion = false) },
                        onIgnoreVersion = { repo.dismissUpdatePopup(ignoreThisVersion = true) }
                    )
                }
            }
        }
    }
}
