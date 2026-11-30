package com.muss.app.data.sync

import com.muss.app.core.model.DebtDatabase
import com.muss.app.core.model.ProDatabase
import com.muss.app.core.model.StoreDatabase
import com.muss.app.core.model.SyncSettings
import com.muss.app.core.model.UnifiedBackup
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject

sealed class ImportBackupResult {
    data class Unified(val data: UnifiedBackup) : ImportBackupResult()
    data class ProOnly(val data: ProDatabase) : ImportBackupResult()
    data class DebtOnly(val data: DebtDatabase) : ImportBackupResult()
    data class StoreOnly(val data: StoreDatabase) : ImportBackupResult()
}

object BackupSerializer {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
        isLenient = true
    }

    val compactJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
        isLenient = true
    }

    fun exportUnified(
        pro: ProDatabase,
        debt: DebtDatabase,
        store: StoreDatabase,
        syncSettings: SyncSettings?
    ): String {
        val backup = UnifiedBackup(
            format = "muss-android-v1",
            version = 1,
            exportedAt = System.currentTimeMillis(),
            pro = pro,
            debt = debt,
            store = store,
            syncSettings = syncSettings
        )
        return json.encodeToString(backup)
    }

    fun parseBackup(raw: String): ImportBackupResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) throw IllegalArgumentException("النص فارغ")
        val obj = JSONObject(trimmed)

        return when {
            obj.optString("format") == "muss-android-v1" || (obj.has("pro") && obj.has("debt")) -> {
                ImportBackupResult.Unified(json.decodeFromString<UnifiedBackup>(trimmed))
            }
            obj.has("sales") && obj.has("products") -> {
                ImportBackupResult.ProOnly(json.decodeFromString<ProDatabase>(trimmed))
            }
            obj.has("people") && obj.has("tx") -> {
                ImportBackupResult.DebtOnly(json.decodeFromString<DebtDatabase>(trimmed))
            }
            obj.has("products") && (obj.has("cfg") || obj.has("orders")) -> {
                ImportBackupResult.StoreOnly(json.decodeFromString<StoreDatabase>(trimmed))
            }
            else -> throw IllegalArgumentException("تنسيق الملف غير معروف")
        }
    }
}
