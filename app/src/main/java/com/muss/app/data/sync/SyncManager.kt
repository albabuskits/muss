package com.muss.app.data.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.muss.app.core.model.SyncScheduleMode
import com.muss.app.core.model.SyncSettings
import java.io.File
import java.util.Calendar
import java.util.concurrent.TimeUnit

object SyncManager {
    private const val PERIODIC_WORK_NAME = "muss_auto_sync_periodic"
    private const val DAILY_WORK_NAME = "muss_auto_sync_daily"
    const val DEFAULT_LOCAL_FILENAME = "muss_auto_backup.json"

    fun localSyncFile(context: Context): File {
        val baseDir = context.getExternalFilesDir(null) ?: context.filesDir
        val dir = File(baseDir, "MUSS_Sync").apply { mkdirs() }
        return File(dir, DEFAULT_LOCAL_FILENAME)
    }

    fun takePersistableUriPermission(context: Context, uri: Uri): String {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        val docFile = DocumentFile.fromSingleUri(context, uri)
        return docFile?.name ?: uri.lastPathSegment ?: "ملف الجهاز"
    }

    fun writeBackupToTargets(
        context: Context,
        jsonText: String,
        targetUriStr: String
    ): Pair<Boolean, String> {
        val localFile = localSyncFile(context)
        localFile.writeText(jsonText, Charsets.UTF_8)

        if (targetUriStr.isBlank()) {
            return true to "تمت المزامنة إلى: ${localFile.absolutePath}"
        }

        return try {
            val uri = Uri.parse(targetUriStr)
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(jsonText.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return false to "تعذر فتح ملف المزامنة المختار"
            true to "تمت المزامنة بنجاح مع الملف المختار"
        } catch (e: Exception) {
            false to "فشلت الكتابة للملف المختار (${e.localizedMessage ?: "خطأ غير معروف"})؛ تم الحفظ محلياً فقط"
        }
    }

    fun readTextFromUri(context: Context, uri: Uri): String {
        return context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
            it.readText()
        } ?: throw IllegalStateException("تعذر قراءة الملف")
    }

    fun writeTextToUri(context: Context, uri: Uri, text: String) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: throw IllegalStateException("تعذر الكتابة إلى الملف")
    }

    fun scheduleAutoSync(context: Context, settings: SyncSettings) {
        val wm = WorkManager.getInstance(context)
        if (!settings.enabled) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(DAILY_WORK_NAME)
            return
        }

        // 1) Periodic interval schedule
        if (settings.scheduleMode == SyncScheduleMode.INTERVAL || settings.scheduleMode == SyncScheduleMode.BOTH) {
            val mins = settings.intervalMinutes.coerceAtLeast(15).toLong()
            val req = PeriodicWorkRequestBuilder<SyncWorker>(mins, TimeUnit.MINUTES)
                .setConstraints(Constraints.NONE)
                .build()
            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        } else {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
        }

        // 2) Exact chosen daily times schedule
        if (settings.scheduleMode == SyncScheduleMode.DAILY_TIMES || settings.scheduleMode == SyncScheduleMode.BOTH) {
            val delayMillis = nextDailyTriggerDelayMillis(settings.dailyTimes)
            if (delayMillis != null) {
                val dailyReq = OneTimeWorkRequestBuilder<SyncWorker>()
                    .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                    .setConstraints(Constraints.NONE)
                    .build()
                wm.enqueueUniqueWork(
                    DAILY_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    dailyReq
                )
            } else {
                wm.cancelUniqueWork(DAILY_WORK_NAME)
            }
        } else {
            wm.cancelUniqueWork(DAILY_WORK_NAME)
        }
    }

    fun nextDailyTriggerDelayMillis(times: List<String>, nowMillis: Long = System.currentTimeMillis()): Long? {
        if (times.isEmpty()) return null
        val parsed = times.mapNotNull { str ->
            val parts = str.trim().split(":")
            if (parts.size != 2) return@mapNotNull null
            val h = parts[0].toIntOrNull()?.coerceIn(0, 23) ?: return@mapNotNull null
            val m = parts[1].toIntOrNull()?.coerceIn(0, 59) ?: return@mapNotNull null
            h to m
        }.distinct()
        if (parsed.isEmpty()) return null

        var bestDelay = Long.MAX_VALUE
        for ((h, m) in parsed) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, h)
                set(Calendar.MINUTE, m)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= nowMillis + 5_000L) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            val delay = cal.timeInMillis - nowMillis
            if (delay < bestDelay) bestDelay = delay
        }
        return if (bestDelay == Long.MAX_VALUE) null else bestDelay
    }
}
