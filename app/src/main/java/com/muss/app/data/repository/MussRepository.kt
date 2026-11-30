package com.muss.app.data.repository

import android.content.Context
import com.muss.app.BuildConfig
import com.muss.app.core.crypto.MussHash
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.*
import com.muss.app.core.network.FirebaseApi
import com.muss.app.core.network.GithubUpdateChecker
import com.muss.app.core.network.LicenseCheckResult
import com.muss.app.data.db.*
import com.muss.app.data.sync.BackupSerializer
import com.muss.app.data.sync.ImportBackupResult
import com.muss.app.data.sync.SyncManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.Calendar
import kotlin.math.abs

data class ProDocTotals(
    val sub: Double,
    val disc: Double,
    val base: Double,
    val vat: Double,
    val total: Double
)

data class ProAccountMove(
    val date: String,
    val label: String,
    val amt: Double
)

data class ProProductMove(
    val date: String,
    val label: String,
    val q: Double
)

data class ProTopProductStats(
    val qty: Double,
    val rev: Double,
    val profit: Double
)

data class ProReportData(
    val rev: Double,
    val vatOut: Double,
    val cogs: Double,
    val gross: Double,
    val exp: Double,
    val net: Double,
    val byCat: Map<String, Double>,
    val buy: Double,
    val vatIn: Double,
    val top: Map<String, ProTopProductStats>,
    val nS: Int,
    val pmCash: Double,
    val pmTransfer: Double
)

data class ProMonthPoint(
    val label: String,
    val rev: Double,
    val exp: Double
)

data class DebtDueInfo(
    val daysDiff: Int,
    val cur: String,
    val date: String
)

data class StoreTotals(
    val sub: Double,
    val ship: Double,
    val tot: Double
)

class MussRepository private constructor(private val context: Context) {
    private val db = MussRoomDatabase.getInstance(context)
    private val dao = db.dao()
    private val json = BackupSerializer.compactJson
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var loaded = false
    private var debounceSyncJob: Job? = null

    private val _pro = MutableStateFlow(ProDatabase())
    val pro: StateFlow<ProDatabase> = _pro.asStateFlow()

    private val _debt = MutableStateFlow(DebtDatabase())
    val debt: StateFlow<DebtDatabase> = _debt.asStateFlow()

    private val _store = MutableStateFlow(StoreDatabase(products = defaultStoreDemoProducts()))
    val store: StateFlow<StoreDatabase> = _store.asStateFlow()

    private val _syncSettings = MutableStateFlow(SyncSettings())
    val syncSettings: StateFlow<SyncSettings> = _syncSettings.asStateFlow()

    private val _syncLogs = MutableStateFlow<List<SyncLogEntry>>(emptyList())
    val syncLogs: StateFlow<List<SyncLogEntry>> = _syncLogs.asStateFlow()

    private val _licenseState = MutableStateFlow(LicenseState())
    val licenseState: StateFlow<LicenseState> = _licenseState.asStateFlow()

    private val _ownerAuth = MutableStateFlow(OwnerAuthState())
    val ownerAuth: StateFlow<OwnerAuthState> = _ownerAuth.asStateFlow()

    private val _availableUpdate = MutableStateFlow<GithubReleaseInfo?>(null)
    val availableUpdate: StateFlow<GithubReleaseInfo?> = _availableUpdate.asStateFlow()

    private val _dismissedReleaseTag = MutableStateFlow("")

    suspend fun ensureLoaded() {
        if (loaded) return
        withContext(Dispatchers.IO) {
            if (loaded) return@withContext
            loadProFromDb()
            loadDebtFromDb()
            loadStoreFromDb()
            loadMetaFromDb()
            loadSyncLogsFromDb()
            loaded = true
        }
    }

    /* ==================== LOAD / SAVE SQLITE ==================== */

    private suspend fun loadProFromDb() {
        val cfg = dao.getProConfig()
        if (cfg == null) {
            val seeded = buildSeedProDatabase()
            _pro.value = seeded
            persistProToDb(seeded)
            return
        }
        val biz = runCatching { json.decodeFromString<ProBiz>(cfg.bizJson) }.getOrDefault(ProBiz())
        val curs = dao.getProCurrencies().map { ProCurrency(it.code, it.sym, it.name, it.rate) }
            .ifEmpty { defaultProCurrencies() }
        val accs = dao.getProAccounts().map { ProAccount(it.id, it.name, it.cur, it.openBal) }
            .ifEmpty { defaultProAccounts() }
        val prods = dao.getProProducts().map {
            ProProduct(it.id, it.name, it.sku, it.unit, it.cost, it.price, it.openQty, it.minQty)
        }
        val contacts = dao.getProContacts().map { ProContact(it.id, it.type, it.name, it.phone) }
        val allInv = dao.getProInvoices()
        val sales = allInv.filter { it.kind == "sales" }.map { decodeInv(it) }
        val purchases = allInv.filter { it.kind == "purchases" }.map { decodeInv(it) }
        val expenses = dao.getProExpenses().map {
            ProExpense(it.id, it.date, it.cat, it.amt, it.cur, it.rate, it.accId, it.accAmt, it.method, it.ref, it.note)
        }
        val adjusts = dao.getProAdjustments().map { ProAdjustment(it.id, it.pid, it.date, it.delta, it.note) }
        val transfers = dao.getProTransfers().map { ProTransfer(it.id, it.date, it.fromId, it.toId, it.amt, it.toAmt) }

        _pro.value = ProDatabase(
            v = 2,
            demo = cfg.isDemo,
            base = cfg.baseCur,
            cur = curs,
            biz = biz,
            seq = ProSeq(cfg.seqSales, cfg.seqPurchases),
            products = prods,
            contacts = contacts,
            sales = sales,
            purchases = purchases,
            expenses = expenses,
            adjust = adjusts,
            transfers = transfers,
            accounts = accs
        )
    }

    private fun decodeInv(e: ProInvoiceEntity): ProInvoice {
        val lines = runCatching { json.decodeFromString<List<ProInvoiceLine>>(e.linesJson) }.getOrDefault(emptyList())
        val pays = runCatching { json.decodeFromString<List<ProPayment>>(e.paysJson) }.getOrDefault(emptyList())
        return ProInvoice(
            id = e.id, no = e.no, date = e.date, cid = e.cid, cur = e.cur, rate = e.rate,
            lines = lines, sub = e.sub, disc = e.disc, base = e.baseAmt, vat = e.vat,
            total = e.total, vatOn = e.vatOn, note = e.note, pays = pays
        )
    }

    private suspend fun persistProToDb(data: ProDatabase) {
        val cfg = ProConfigEntity(
            id = 1,
            baseCur = data.base,
            bizJson = json.encodeToString(data.biz),
            seqSales = data.seq.s,
            seqPurchases = data.seq.p,
            isDemo = data.demo
        )
        val curs = data.cur.map { ProCurrencyEntity(it.code, it.sym, it.name, it.rate) }
        val accs = data.accounts.map { ProAccountEntity(it.id, it.name, it.cur, it.open) }
        val prods = data.products.map { ProProductEntity(it.id, it.name, it.sku, it.unit, it.cost, it.price, it.open, it.min) }
        val contacts = data.contacts.map { ProContactEntity(it.id, it.type, it.name, it.phone) }
        val invs = data.sales.map { encodeInv("sales", it) } + data.purchases.map { encodeInv("purchases", it) }
        val exps = data.expenses.map { ProExpenseEntity(it.id, it.date, it.cat, it.amt, it.cur, it.rate, it.acc, it.accAmt, it.method, it.ref, it.note) }
        val adjs = data.adjust.map { ProAdjustmentEntity(it.id, it.pid, it.date, it.delta, it.note) }
        val trs = data.transfers.map { ProTransferEntity(it.id, it.date, it.from, it.to, it.amt, it.toAmt) }
        dao.replaceProSnapshot(cfg, curs, accs, prods, contacts, invs, exps, adjs, trs)
    }

    private fun encodeInv(kind: String, i: ProInvoice) = ProInvoiceEntity(
        id = i.id, kind = kind, no = i.no, date = i.date, cid = i.cid, cur = i.cur, rate = i.rate,
        sub = i.sub, disc = i.disc, baseAmt = i.base, vat = i.vat, total = i.total,
        vatOn = i.vatOn, note = i.note,
        linesJson = json.encodeToString(i.lines),
        paysJson = json.encodeToString(i.pays)
    )

    private suspend fun loadDebtFromDb() {
        val cfg = dao.getDebtConfig()
        if (cfg == null) {
            val fresh = DebtDatabase()
            _debt.value = fresh
            persistDebtToDb(fresh)
            return
        }
        val msgs = runCatching { json.decodeFromString<List<String>>(cfg.msgsJson) }.getOrDefault(defaultDebtMsgs())
        val people = dao.getDebtPeople().map { DebtPerson(it.id, it.name, it.phone, it.note, it.kind, it.created, it.lastRem) }
        val tx = dao.getDebtTx().map { DebtTx(it.id, it.pid, it.dir, it.amt, it.cur, it.date, it.due, it.note, it.method, it.t) }
        val cash = dao.getDebtCash().map { DebtCash(it.id, it.type, it.amt, it.cur, it.cat, it.note, it.date, it.t) }
        _debt.value = DebtDatabase(
            cfg = DebtConfig(cfg.shop, cfg.cur, cfg.pin, cfg.hello, msgs),
            people = people,
            tx = tx,
            cash = cash
        )
    }

    private suspend fun persistDebtToDb(data: DebtDatabase) {
        val cfg = DebtConfigEntity(
            id = 1,
            shop = data.cfg.shop,
            cur = data.cfg.cur,
            pin = data.cfg.pin,
            hello = data.cfg.hello,
            msgsJson = json.encodeToString(data.cfg.msgs)
        )
        val people = data.people.map { DebtPersonEntity(it.id, it.name, it.phone, it.note, it.kind, it.created, it.lastRem) }
        val tx = data.tx.map { DebtTxEntity(it.id, it.pid, it.dir, it.amt, it.cur, it.date, it.due, it.note, it.method, it.t) }
        val cash = data.cash.map { DebtCashEntity(it.id, it.type, it.amt, it.cur, it.cat, it.note, it.date, it.t) }
        dao.replaceDebtSnapshot(cfg, people, tx, cash)
    }

    private suspend fun loadStoreFromDb() {
        val cfgEntity = dao.getStoreConfig()
        if (cfgEntity == null) {
            val fresh = StoreDatabase(products = defaultStoreDemoProducts())
            _store.value = fresh
            persistStoreToDb(fresh)
            return
        }
        val cfg = runCatching { json.decodeFromString<StoreConfig>(cfgEntity.cfgJson) }.getOrDefault(StoreConfig())
        val cust = runCatching { json.decodeFromString<StoreCustomer>(cfgEntity.custJson) }.getOrDefault(StoreCustomer())
        val cart = runCatching { json.decodeFromString<List<StoreCartItem>>(cfgEntity.cartJson) }.getOrDefault(emptyList())
        val products = dao.getStoreProducts().map {
            StoreProduct(
                id = it.id, name = it.name, cat = it.cat, price = it.price, old = it.oldPrice,
                desc = it.descText,
                sizes = runCatching { json.decodeFromString<List<String>>(it.sizesJson) }.getOrDefault(emptyList()),
                colors = runCatching { json.decodeFromString<List<String>>(it.colorsJson) }.getOrDefault(emptyList()),
                stock = it.stock, tone = it.tone, img = it.img, isNew = it.isNew, t = it.t
            )
        }
        val orders = dao.getStoreOrders().map {
            StoreOrder(
                id = it.id,
                at = it.at,
                cust = runCatching { json.decodeFromString<StoreCustomer>(it.custJson) }.getOrDefault(StoreCustomer()),
                text = it.text,
                total = it.total,
                st = it.st
            )
        }
        _store.value = StoreDatabase(cfg = cfg, products = products, cart = cart, orders = orders, cust = cust)
    }

    private suspend fun persistStoreToDb(data: StoreDatabase) {
        val cfgEntity = StoreConfigEntity(
            id = 1,
            cfgJson = json.encodeToString(data.cfg),
            custJson = json.encodeToString(data.cust),
            cartJson = json.encodeToString(data.cart)
        )
        val products = data.products.map {
            StoreProductEntity(
                id = it.id, name = it.name, cat = it.cat, price = it.price, oldPrice = it.old,
                descText = it.desc,
                sizesJson = json.encodeToString(it.sizes),
                colorsJson = json.encodeToString(it.colors),
                stock = it.stock, tone = it.tone, img = it.img, isNew = it.isNew, t = it.t
            )
        }
        val orders = data.orders.map {
            StoreOrderEntity(
                id = it.id, at = it.at, custJson = json.encodeToString(it.cust),
                text = it.text, total = it.total, st = it.st
            )
        }
        dao.replaceStoreSnapshot(cfgEntity, products, orders)
    }

    private suspend fun loadMetaFromDb() {
        val map = dao.getAllMeta().associate { it.key to it.value }
        map["sync_settings"]?.let { raw ->
            runCatching { json.decodeFromString<SyncSettings>(raw) }.getOrNull()?.let { _syncSettings.value = it }
        }
        val hash = map["lic_hash"] ?: ""
        val exp = map["lic_exp"] ?: ""
        val lastOk = map["lic_last_ok"]?.toLongOrNull() ?: 0L
        _licenseState.value = LicenseState(
            accessHash = hash,
            lastOkMillis = lastOk,
            exp = exp,
            status = if (hash.isBlank()) "NEED_CODE" else "CHECKING"
        )
        _ownerAuth.value = OwnerAuthState(
            email = map["owner_email"] ?: "",
            refreshToken = map["owner_refresh"] ?: "",
            idToken = "",
            expMillis = 0L
        )
        _dismissedReleaseTag.value = map["dismissed_release"] ?: ""
    }

    private suspend fun loadSyncLogsFromDb() {
        _syncLogs.value = dao.getSyncLogs().map {
            SyncLogEntry(it.id, it.timestamp, it.kind, it.targetPath, it.success, it.message)
        }
    }

    private fun updatePro(transform: (ProDatabase) -> ProDatabase) {
        val next = transform(_pro.value)
        _pro.value = next
        scope.launch {
            persistProToDb(next)
            scheduleDebouncedSync()
        }
    }

    private fun updateDebt(transform: (DebtDatabase) -> DebtDatabase) {
        val next = transform(_debt.value)
        _debt.value = next
        scope.launch {
            persistDebtToDb(next)
            scheduleDebouncedSync()
        }
    }

    private fun updateStore(transform: (StoreDatabase) -> StoreDatabase) {
        val next = transform(_store.value)
        _store.value = next
        scope.launch {
            persistStoreToDb(next)
            scheduleDebouncedSync()
        }
    }

    /* ==================== LICENSE GATE & OWNER AUTH ==================== */

    suspend fun verifySavedLicense() {
        ensureLoaded()
        val cur = _licenseState.value
        if (cur.accessHash.isBlank()) {
            _licenseState.value = cur.copy(status = "NEED_CODE", errorMessage = "")
            return
        }
        _licenseState.value = cur.copy(status = "CHECKING", errorMessage = "")
        when (val res = FirebaseApi.verifyLicense(cur.accessHash)) {
            is LicenseCheckResult.Ok -> {
                val now = System.currentTimeMillis()
                dao.putMeta(AppMetaEntity("lic_last_ok", now.toString()))
                dao.putMeta(AppMetaEntity("lic_exp", res.exp))
                _licenseState.value = cur.copy(status = "OK", exp = res.exp, lastOkMillis = now, errorMessage = "")
            }
            is LicenseCheckResult.Expired -> {
                _licenseState.value = cur.copy(status = "EXPIRED", exp = res.exp, errorMessage = "انتهى اشتراكك في هذا التطبيق. تواصل مع صاحب التطبيق للتجديد.")
            }
            LicenseCheckResult.Stopped -> {
                _licenseState.value = cur.copy(status = "STOPPED", errorMessage = "تم إيقاف هذا الاشتراك. تواصل مع صاحب التطبيق.")
            }
            LicenseCheckResult.NetworkError -> {
                val sevenDays = 7L * 86_400_000L
                val withinGrace = System.currentTimeMillis() - cur.lastOkMillis < sevenDays
                if (withinGrace && (cur.exp.isBlank() || cur.exp >= Formatters.todayIso())) {
                    _licenseState.value = cur.copy(status = "OK", errorMessage = "")
                } else {
                    _licenseState.value = cur.copy(status = "NET_ERROR", errorMessage = "تعذّر التحقق من الاشتراك. اتصل بالإنترنت وأعد المحاولة.")
                }
            }
        }
    }

    suspend fun submitAccessCode(rawCode: String): Pair<Boolean, String> {
        ensureLoaded()
        val clean = MussHash.normalizeCode(rawCode)
        if (clean.isBlank()) return false to "اكتب كود الاشتراك."
        val hash = MussHash.hashAccessCode(clean)
        return when (val res = FirebaseApi.verifyLicense(hash)) {
            is LicenseCheckResult.Ok -> {
                val now = System.currentTimeMillis()
                dao.putMeta(AppMetaEntity("lic_hash", hash))
                dao.putMeta(AppMetaEntity("lic_last_ok", now.toString()))
                dao.putMeta(AppMetaEntity("lic_exp", res.exp))
                _licenseState.value = LicenseState(hash, now, res.exp, "OK", "")
                true to ""
            }
            is LicenseCheckResult.Expired -> false to "انتهى هذا الكود. تواصل للتجديد."
            LicenseCheckResult.Stopped -> false to "الكود غير صحيح."
            LicenseCheckResult.NetworkError -> false to "تعذّر الاتصال. تأكد من الإنترنت وأعد المحاولة."
        }
    }

    suspend fun clearLicense() {
        dao.putMeta(AppMetaEntity("lic_hash", ""))
        dao.putMeta(AppMetaEntity("lic_last_ok", "0"))
        dao.putMeta(AppMetaEntity("lic_exp", ""))
        _licenseState.value = LicenseState(status = "NEED_CODE")
    }

    suspend fun saveOwnerAuth(auth: OwnerAuthState) {
        _ownerAuth.value = auth
        dao.putMeta(AppMetaEntity("owner_email", auth.email))
        dao.putMeta(AppMetaEntity("owner_refresh", auth.refreshToken))
    }

    suspend fun clearOwnerAuth() {
        _ownerAuth.value = OwnerAuthState()
        dao.putMeta(AppMetaEntity("owner_email", ""))
        dao.putMeta(AppMetaEntity("owner_refresh", ""))
    }

    /* ==================== GITHUB AUTO-UPDATE ==================== */

    suspend fun checkForUpdates(manual: Boolean = false): Pair<GithubReleaseInfo?, String> {
        ensureLoaded()
        val latest = GithubUpdateChecker.fetchLatestRelease()
            ?: return null to if (manual) "تعذّر جلب التحديثات أو لا توجد إصدارات منشورة بعد على GitHub." else ""
        val isNewer = GithubUpdateChecker.isNewerVersion(latest.versionName, BuildConfig.VERSION_NAME)
        if (!isNewer) {
            return null to if (manual) "أنت تستخدم أحدث إصدار (${BuildConfig.VERSION_NAME})." else ""
        }
        if (!manual && _dismissedReleaseTag.value == latest.tagName) {
            return null to ""
        }
        _availableUpdate.value = latest
        return latest to "يتوفر إصدار جديد: ${latest.tagName}"
    }

    fun dismissUpdatePopup(ignoreThisVersion: Boolean) {
        val current = _availableUpdate.value
        _availableUpdate.value = null
        if (ignoreThisVersion && current != null) {
            _dismissedReleaseTag.value = current.tagName
            scope.launch {
                dao.putMeta(AppMetaEntity("dismissed_release", current.tagName))
            }
        }
    }

    /* ==================== SYNC & BACKUP ==================== */

    suspend fun updateSyncSettings(newSettings: SyncSettings) {
        _syncSettings.value = newSettings
        dao.putMeta(AppMetaEntity("sync_settings", json.encodeToString(newSettings)))
        SyncManager.scheduleAutoSync(context, newSettings)
    }

    private fun scheduleDebouncedSync() {
        val cfg = _syncSettings.value
        if (!cfg.enabled || !cfg.syncOnChange) return
        debounceSyncJob?.cancel()
        debounceSyncJob = scope.launch {
            delay(2500L)
            performSyncNow(kind = "AUTO")
        }
    }

    suspend fun performSyncNow(kind: String = "MANUAL"): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        ensureLoaded()
        val cfg = _syncSettings.value
        val payload = exportAllJson()
        val (ok, msg) = SyncManager.writeBackupToTargets(context, payload, cfg.targetUri)
        val now = System.currentTimeMillis()
        val updated = cfg.copy(
            lastSyncAt = now,
            lastSyncStatus = msg
        )
        _syncSettings.value = updated
        dao.putMeta(AppMetaEntity("sync_settings", json.encodeToString(updated)))
        dao.insertSyncLog(
            SyncLogEntry(
                timestamp = now,
                kind = kind,
                targetPath = cfg.targetLabel.ifBlank { SyncManager.localSyncFile(context).name },
                success = ok,
                message = msg
            ).let { SyncLogEntity(timestamp = it.timestamp, kind = it.kind, targetPath = it.targetPath, success = it.success, message = it.message) }
        )
        loadSyncLogsFromDb()
        ok to msg
    }

    fun exportAllJson(): String =
        BackupSerializer.exportUnified(_pro.value, _debt.value, _store.value, _syncSettings.value)

    suspend fun importBackupRaw(raw: String, sourceLabel: String = "يدوي"): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            try {
                val msg = when (val parsed = BackupSerializer.parseBackup(raw)) {
                    is ImportBackupResult.Unified -> {
                        val b = parsed.data
                        _pro.value = b.pro
                        _debt.value = b.debt
                        _store.value = b.store
                        persistProToDb(b.pro)
                        persistDebtToDb(b.debt)
                        persistStoreToDb(b.store)
                        "تم استيراد النسخة الشاملة بنجاح (المحاسبة + الديون + المتجر)"
                    }
                    is ImportBackupResult.ProOnly -> {
                        _pro.value = parsed.data
                        persistProToDb(parsed.data)
                        "تم استيراد بيانات MUSS PRO بنجاح"
                    }
                    is ImportBackupResult.DebtOnly -> {
                        _debt.value = parsed.data
                        persistDebtToDb(parsed.data)
                        "تم استيراد بيانات دفتر الديون بنجاح"
                    }
                    is ImportBackupResult.StoreOnly -> {
                        _store.value = parsed.data
                        persistStoreToDb(parsed.data)
                        "تم استيراد بيانات المتجر بنجاح"
                    }
                }
                dao.insertSyncLog(
                    SyncLogEntity(
                        timestamp = System.currentTimeMillis(),
                        kind = "IMPORT",
                        targetPath = sourceLabel,
                        success = true,
                        message = msg
                    )
                )
                loadSyncLogsFromDb()
                true to msg
            } catch (e: Exception) {
                false to "فشل الاستيراد: ${e.localizedMessage ?: "صيغة غير صالحة"}"
            }
        }

    suspend fun exportSqliteCopy(destFile: File): Boolean = withContext(Dispatchers.IO) {
        try {
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            val dbFile = context.getDatabasePath(MussRoomDatabase.DB_NAME)
            if (!dbFile.exists()) return@withContext false
            dbFile.copyTo(destFile, overwrite = true)
            dao.insertSyncLog(
                SyncLogEntity(
                    timestamp = System.currentTimeMillis(),
                    kind = "EXPORT",
                    targetPath = destFile.name,
                    success = true,
                    message = "تم تصدير قاعدة بيانات SQLite"
                )
            )
            loadSyncLogsFromDb()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun logExportEvent(targetLabel: String, success: Boolean, message: String) {
        dao.insertSyncLog(
            SyncLogEntity(
                timestamp = System.currentTimeMillis(),
                kind = "EXPORT",
                targetPath = targetLabel,
                success = success,
                message = message
            )
        )
        loadSyncLogsFromDb()
    }

    /* ==================== MUSS PRO LOGIC & MUTATIONS ==================== */

    fun proRateOf(dbState: ProDatabase, code: String?): Double {
        if (code.isNullOrBlank() || code == dbState.base) return 1.0
        return dbState.cur.find { it.code == code }?.rate?.takeIf { it > 0 } ?: 1.0
    }

    fun proSym(dbState: ProDatabase, code: String?): String {
        val target = code?.ifBlank { dbState.base } ?: dbState.base
        return dbState.cur.find { it.code == target }?.sym ?: target
    }

    fun proPaid(inv: ProInvoice): Double = inv.pays.sumOf { it.amt }
    fun proRemaining(inv: ProInvoice): Double = Formatters.r2(inv.total - proPaid(inv))

    fun proPartyName(dbState: ProDatabase, doc: ProInvoice, kind: String): String {
        return dbState.contacts.find { it.id == doc.cid }?.name
            ?: if (kind == "sales") "عميل نقدي" else "مورد غير محدد"
    }

    fun proStock(dbState: ProDatabase, pid: String): Double {
        val p = dbState.products.find { it.id == pid } ?: return 0.0
        var q = p.open
        dbState.purchases.forEach { d -> d.lines.forEach { if (it.pid == pid) q += it.qty } }
        dbState.sales.forEach { d -> d.lines.forEach { if (it.pid == pid) q -= it.qty } }
        dbState.adjust.forEach { if (it.pid == pid) q += it.delta }
        return Formatters.r3(q)
    }

    fun proCalcDoc(lines: List<ProInvoiceLine>, disc: Double, vatOn: Boolean, vatRate: Double): ProDocTotals {
        val sub = Formatters.r2(lines.sumOf { it.qty * (it.price ?: it.cost ?: 0.0) })
        val d = disc.coerceAtLeast(0.0).coerceAtMost(sub)
        val base = Formatters.r2(sub - d)
        val vat = if (vatOn) Formatters.r2(base * vatRate / 100.0) else 0.0
        return ProDocTotals(sub = sub, disc = d, base = base, vat = vat, total = Formatters.r2(base + vat))
    }

    fun proAccountMoves(dbState: ProDatabase, accId: String): List<ProAccountMove> {
        val m = mutableListOf<ProAccountMove>()
        dbState.sales.forEach { d ->
            d.pays.forEach { p ->
                if (p.acc == accId) m.add(ProAccountMove(p.date, "تحصيل ${d.no} · ${proPartyName(dbState, d, "sales")}", p.accAmt))
            }
        }
        dbState.purchases.forEach { d ->
            d.pays.forEach { p ->
                if (p.acc == accId) m.add(ProAccountMove(p.date, "دفع ${d.no} · ${proPartyName(dbState, d, "purchases")}", -p.accAmt))
            }
        }
        dbState.expenses.forEach { e ->
            if (e.acc == accId) m.add(ProAccountMove(e.date, "مصروف: ${e.cat}", -e.accAmt))
        }
        dbState.transfers.forEach { t ->
            if (t.from == accId) {
                val toName = dbState.accounts.find { it.id == t.to }?.name ?: ""
                m.add(ProAccountMove(t.date, "تحويل إلى $toName", -t.amt))
            }
            if (t.to == accId) {
                val fromName = dbState.accounts.find { it.id == t.from }?.name ?: ""
                m.add(ProAccountMove(t.date, "تحويل من $fromName", t.toAmt))
            }
        }
        return m.sortedByDescending { it.date }
    }

    fun proAccountBalance(dbState: ProDatabase, accId: String): Double {
        val open = dbState.accounts.find { it.id == accId }?.open ?: 0.0
        return Formatters.r2(open + proAccountMoves(dbState, accId).sumOf { it.amt })
    }

    fun proContactBalance(dbState: ProDatabase, cid: String): Double {
        val c = dbState.contacts.find { it.id == cid } ?: return 0.0
        val list = if (c.type == "c") dbState.sales else dbState.purchases
        return Formatters.r2(list.filter { it.cid == cid }.sumOf { proRemaining(it) * it.rate })
    }

    fun proProductMoves(dbState: ProDatabase, pid: String): List<ProProductMove> {
        val p = dbState.products.find { it.id == pid } ?: return emptyList()
        val m = mutableListOf<ProProductMove>()
        if (p.open != 0.0) m.add(ProProductMove("0000", "رصيد افتتاحي", p.open))
        dbState.purchases.forEach { d ->
            d.lines.forEach { if (it.pid == pid) m.add(ProProductMove(d.date, "شراء ${d.no}", it.qty)) }
        }
        dbState.sales.forEach { d ->
            d.lines.forEach { if (it.pid == pid) m.add(ProProductMove(d.date, "بيع ${d.no}", -it.qty)) }
        }
        dbState.adjust.forEach { a ->
            if (a.pid == pid) m.add(ProProductMove(a.date, "جرد وتسوية${if (a.note.isNotBlank()) " · ${a.note}" else ""}", a.delta))
        }
        return m.sortedByDescending { it.date }
    }

    fun proPeriodRange(key: String): Pair<String, String> {
        val cal = Calendar.getInstance()
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH)
        val today = Formatters.todayIso()
        fun isoOf(c: Calendar) = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        return when (key) {
            "month" -> {
                val c = Calendar.getInstance().apply { set(y, m, 1) }
                isoOf(c) to today
            }
            "last" -> {
                val start = Calendar.getInstance().apply { set(y, m - 1, 1) }
                val end = Calendar.getInstance().apply { set(y, m, 0) }
                isoOf(start) to isoOf(end)
            }
            "q" -> {
                val c = Calendar.getInstance().apply { set(y, m - 2, 1) }
                isoOf(c) to today
            }
            "year" -> {
                val c = Calendar.getInstance().apply { set(y, 0, 1) }
                isoOf(c) to today
            }
            else -> "0000-01-01" to "9999-12-31"
        }
    }

    fun proReport(dbState: ProDatabase, key: String): ProReportData {
        val (from, to) = proPeriodRange(key)
        val sList = dbState.sales.filter { it.date in from..to }
        val pList = dbState.purchases.filter { it.date in from..to }
        val eList = dbState.expenses.filter { it.date in from..to }

        val rev = Formatters.r2(sList.sumOf { it.base * it.rate })
        val vatOut = Formatters.r2(sList.sumOf { it.vat * it.rate })
        val cogs = Formatters.r2(sList.sumOf { inv -> inv.lines.sumOf { it.qty * (it.cost ?: 0.0) } })
        val exp = Formatters.r2(eList.sumOf { it.amt * it.rate })
        val byCat = mutableMapOf<String, Double>()
        eList.forEach { byCat[it.cat] = (byCat[it.cat] ?: 0.0) + it.amt * it.rate }

        val topMap = mutableMapOf<String, ProTopProductStats>()
        sList.forEach { d ->
            d.lines.forEach { l ->
                val curStats = topMap[l.pid] ?: ProTopProductStats(0.0, 0.0, 0.0)
                val linePrice = l.price ?: 0.0
                val lineCost = l.cost ?: 0.0
                topMap[l.pid] = ProTopProductStats(
                    qty = curStats.qty + l.qty,
                    rev = curStats.rev + l.qty * linePrice * d.rate,
                    profit = curStats.profit + l.qty * (linePrice * d.rate - lineCost)
                )
            }
        }

        var pmCash = 0.0
        var pmTransfer = 0.0
        dbState.sales.forEach { d ->
            d.pays.forEach { x ->
                if (x.date in from..to) {
                    if (x.method == "transfer") pmTransfer += x.amt * d.rate else pmCash += x.amt * d.rate
                }
            }
        }

        val buy = Formatters.r2(pList.sumOf { it.base * it.rate })
        val vatIn = Formatters.r2(pList.sumOf { it.vat * it.rate })

        return ProReportData(
            rev = rev, vatOut = vatOut, cogs = cogs, gross = Formatters.r2(rev - cogs),
            exp = exp, net = Formatters.r2(rev - cogs - exp), byCat = byCat,
            buy = buy, vatIn = vatIn, top = topMap, nS = sList.size,
            pmCash = Formatters.r2(pmCash), pmTransfer = Formatters.r2(pmTransfer)
        )
    }

    fun proMonthSeries(dbState: ProDatabase, n: Int = 6): List<ProMonthPoint> {
        val now = Calendar.getInstance()
        val out = mutableListOf<ProMonthPoint>()
        for (i in (n - 1) downTo 0) {
            val cal = Calendar.getInstance().apply {
                set(now.get(Calendar.YEAR), now.get(Calendar.MONTH) - i, 1)
            }
            val key = String.format("%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
            val rev = dbState.sales.filter { it.date.startsWith(key) }.sumOf { it.base * it.rate }
            val exp = dbState.expenses.filter { it.date.startsWith(key) }.sumOf { it.amt * it.rate }
            out.add(ProMonthPoint(Formatters.ARABIC_MONTHS[cal.get(Calendar.MONTH)], rev, exp))
        }
        return out
    }

    fun proAddInvoice(
        kind: String,
        date: String,
        existingCid: String,
        newPartyName: String,
        cur: String,
        rate: Double,
        linesInput: List<Triple<String, Double, Double>>, // pid, qty, unitPriceOrCost
        disc: Double,
        vatOn: Boolean,
        payNow: Double,
        accId: String,
        method: String,
        ref: String,
        note: String
    ): ProInvoice {
        var createdInv: ProInvoice? = null
        updatePro { curDb ->
            var contacts = curDb.contacts
            var cid = existingCid
            val trimmedNew = newPartyName.trim()
            if (trimmedNew.isNotEmpty()) {
                val c = ProContact(Formatters.uid(), if (kind == "sales") "c" else "s", trimmedNew, "")
                contacts = contacts + c
                cid = c.id
            }
            val effRate = if (cur == curDb.base) 1.0 else rate.coerceAtLeast(0.0001)
            var products = curDb.products
            val mappedLines = if (kind == "sales") {
                linesInput.map { (pid, qty, price) ->
                    val cost = products.find { it.id == pid }?.cost ?: 0.0
                    ProInvoiceLine(pid = pid, qty = qty, price = price, cost = cost)
                }
            } else {
                // Purchase updates weighted average cost on products
                val stMap = mutableMapOf<String, Double>()
                val mutProds = products.toMutableList()
                val resLines = linesInput.map { (pid, qty, cost) ->
                    val idx = mutProds.indexOfFirst { it.id == pid }
                    if (idx >= 0) {
                        val p = mutProds[idx]
                        val st = stMap[pid] ?: proStock(curDb, pid)
                        val cb = cost * effRate
                        val newCost = if (st > 0) Formatters.r2((st * p.cost + qty * cb) / (st + qty)) else Formatters.r2(cb)
                        mutProds[idx] = p.copy(cost = newCost)
                        stMap[pid] = st + qty
                    }
                    ProInvoiceLine(pid = pid, qty = qty, cost = cost)
                }
                products = mutProds
                resLines
            }

            val totals = proCalcDoc(mappedLines, disc, vatOn, curDb.biz.vatRate)
            val seqS = if (kind == "sales") curDb.seq.s + 1 else curDb.seq.s
            val seqP = if (kind == "purchases") curDb.seq.p + 1 else curDb.seq.p
            val no = if (kind == "sales") "INV-${seqS.toString().padStart(4, '0')}" else "PO-${seqP.toString().padStart(4, '0')}"
            val pays = mutableListOf<ProPayment>()
            if (payNow > 0) {
                val acc = curDb.accounts.find { it.id == accId } ?: curDb.accounts.first()
                val amt = Formatters.r2(minOf(payNow, totals.total))
                val accAmt = if (acc.cur == cur) amt else Formatters.r2(amt * effRate / proRateOf(curDb, acc.cur))
                pays.add(ProPayment(Formatters.uid(), date, amt, acc.id, accAmt, method, ref.trim()))
            }

            val inv = ProInvoice(
                id = Formatters.uid(), no = no, date = date, cid = cid, cur = cur, rate = effRate,
                lines = mappedLines, sub = totals.sub, disc = totals.disc, base = totals.base,
                vat = totals.vat, total = totals.total, vatOn = vatOn, note = note.trim(), pays = pays
            )
            createdInv = inv
            curDb.copy(
                seq = ProSeq(seqS, seqP),
                products = products,
                contacts = contacts,
                sales = if (kind == "sales") curDb.sales + inv else curDb.sales,
                purchases = if (kind == "purchases") curDb.purchases + inv else curDb.purchases
            )
        }
        return createdInv!!
    }

    fun proAddPayment(kind: String, docId: String, rawAmt: Double, accId: String, method: String, date: String, ref: String): Boolean {
        var added = false
        updatePro { curDb ->
            val list = if (kind == "sales") curDb.sales else curDb.purchases
            val doc = list.find { it.id == docId } ?: return@updatePro curDb
            val amt = Formatters.r2(minOf(rawAmt, proRemaining(doc)))
            if (amt <= 0) return@updatePro curDb
            val acc = curDb.accounts.find { it.id == accId } ?: curDb.accounts.first()
            val accAmt = if (acc.cur == doc.cur) amt else Formatters.r2(amt * doc.rate / proRateOf(curDb, acc.cur))
            val pay = ProPayment(Formatters.uid(), date, amt, acc.id, accAmt, method, ref.trim())
            val updatedList = list.map { if (it.id == docId) it.copy(pays = it.pays + pay) else it }
            added = true
            if (kind == "sales") curDb.copy(sales = updatedList) else curDb.copy(purchases = updatedList)
        }
        return added
    }

    fun proDeleteInvoice(kind: String, docId: String) {
        updatePro { curDb ->
            if (kind == "sales") curDb.copy(sales = curDb.sales.filterNot { it.id == docId })
            else curDb.copy(purchases = curDb.purchases.filterNot { it.id == docId })
        }
    }

    fun proSaveProduct(editId: String?, name: String, sku: String, unit: String, cost: Double, price: Double, open: Double, min: Double) {
        updatePro { curDb ->
            if (editId.isNullOrBlank()) {
                val p = ProProduct(Formatters.uid(), name.trim(), sku.trim(), unit, cost, price, open, min)
                curDb.copy(products = curDb.products + p)
            } else {
                curDb.copy(products = curDb.products.map {
                    if (it.id == editId) it.copy(name = name.trim(), sku = sku.trim(), unit = unit, cost = cost, price = price, min = min) else it
                })
            }
        }
    }

    fun proAdjustStock(pid: String, actualQty: Double, note: String): Boolean {
        val current = proStock(_pro.value, pid)
        val delta = Formatters.r3(actualQty - current)
        if (delta == 0.0) return false
        updatePro { curDb ->
            curDb.copy(adjust = curDb.adjust + ProAdjustment(Formatters.uid(), pid, Formatters.todayIso(), delta, note.trim()))
        }
        return true
    }

    fun proDeleteProduct(pid: String): Boolean {
        val curDb = _pro.value
        val used = (curDb.sales + curDb.purchases).any { inv -> inv.lines.any { it.pid == pid } }
        if (used) return false
        updatePro { it.copy(products = it.products.filterNot { p -> p.id == pid }, adjust = it.adjust.filterNot { a -> a.pid == pid }) }
        return true
    }

    fun proSaveExpense(editId: String?, date: String, cat: String, amt: Double, cur: String, accId: String, method: String, ref: String, note: String) {
        updatePro { curDb ->
            val old = editId?.let { id -> curDb.expenses.find { it.id == id } }
            val rate = if (old != null && old.cur == cur) old.rate else proRateOf(curDb, cur)
            val acc = curDb.accounts.find { it.id == accId } ?: curDb.accounts.first()
            val accAmt = if (acc.cur == cur) amt else Formatters.r2(amt * rate / proRateOf(curDb, acc.cur))
            val item = ProExpense(
                id = old?.id ?: Formatters.uid(),
                date = date, cat = cat, amt = amt, cur = cur, rate = rate,
                acc = acc.id, accAmt = accAmt, method = method, ref = ref.trim(), note = note.trim()
            )
            val nextList = if (old != null) curDb.expenses.map { if (it.id == old.id) item else it } else curDb.expenses + item
            curDb.copy(expenses = nextList)
        }
    }

    fun proDeleteExpense(id: String) {
        updatePro { it.copy(expenses = it.expenses.filterNot { e -> e.id == id }) }
    }

    fun proAddAccount(name: String, cur: String, open: Double) {
        updatePro { it.copy(accounts = it.accounts + ProAccount(Formatters.uid(), name.trim(), cur, open)) }
    }

    fun proTransfer(fromId: String, toId: String, amt: Double, customToAmt: Double?, date: String) {
        updatePro { curDb ->
            val a = curDb.accounts.find { it.id == fromId } ?: return@updatePro curDb
            val b = curDb.accounts.find { it.id == toId } ?: return@updatePro curDb
            val toAmt = if (customToAmt != null && customToAmt > 0) customToAmt
            else if (a.cur == b.cur) amt
            else Formatters.r2(amt * proRateOf(curDb, a.cur) / proRateOf(curDb, b.cur))
            curDb.copy(transfers = curDb.transfers + ProTransfer(Formatters.uid(), date, fromId, toId, amt, toAmt))
        }
    }

    fun proSaveContact(editId: String?, type: String, name: String, phone: String) {
        updatePro { curDb ->
            if (editId.isNullOrBlank()) {
                curDb.copy(contacts = curDb.contacts + ProContact(Formatters.uid(), type, name.trim(), phone.trim()))
            } else {
                curDb.copy(contacts = curDb.contacts.map { if (it.id == editId) it.copy(type = type, name = name.trim(), phone = phone.trim()) else it })
            }
        }
    }

    fun proDeleteContact(cid: String): Boolean {
        val curDb = _pro.value
        val used = (curDb.sales + curDb.purchases).any { it.cid == cid }
        if (used) return false
        updatePro { it.copy(contacts = it.contacts.filterNot { c -> c.id == cid }) }
        return true
    }

    fun proSaveBiz(biz: ProBiz) {
        updatePro { it.copy(biz = biz) }
    }

    fun proSaveCurrencyRates(ratesMap: Map<String, Double>) {
        updatePro { curDb ->
            curDb.copy(cur = curDb.cur.map { c ->
                if (c.code != curDb.base) {
                    val v = ratesMap[c.code]
                    if (v != null && v > 0) c.copy(rate = v) else c
                } else c
            })
        }
    }

    fun proAddCurrency(code: String, sym: String, name: String, rate: Double): String? {
        val cleanCode = code.trim().uppercase()
        if (cleanCode.isBlank() || rate <= 0) return "أدخل الرمز وسعر الصرف"
        if (_pro.value.cur.any { it.code == cleanCode }) return "هذي العملة موجودة"
        updatePro { curDb ->
            curDb.copy(cur = curDb.cur + ProCurrency(cleanCode, sym.trim().ifBlank { cleanCode }, name.trim().ifBlank { cleanCode }, rate))
        }
        return null
    }

    fun proDeleteCurrency(code: String): Boolean {
        val curDb = _pro.value
        val used = curDb.sales.any { it.cur == code } || curDb.purchases.any { it.cur == code } ||
            curDb.expenses.any { it.cur == code } || curDb.accounts.any { it.cur == code }
        if (used) return false
        updatePro { it.copy(cur = it.cur.filterNot { c -> c.code == code }) }
        return true
    }

    fun proLoadDemo() {
        updatePro { buildSeedProDatabase() }
    }

    fun proWipeEmpty() {
        updatePro { ProDatabase() }
    }

    /* ==================== DEBT LEDGER LOGIC & MUTATIONS ==================== */

    fun debtBalance(dbState: DebtDatabase, pid: String): Map<String, Double> {
        val map = mutableMapOf<String, Double>()
        dbState.tx.filter { it.pid == pid }.forEach { t ->
            map[t.cur] = (map[t.cur] ?: 0.0) + t.dir * t.amt
        }
        val clean = linkedMapOf<String, Double>()
        map.forEach { (k, v) ->
            val r = Formatters.r2(v)
            if (abs(r) > 0.004) clean[k] = r
        }
        return clean
    }

    fun debtUsedCurrencies(dbState: DebtDatabase): List<String> {
        val set = mutableSetOf(dbState.cfg.cur)
        dbState.tx.forEach { set.add(it.cur) }
        dbState.cash.forEach { set.add(it.cur) }
        return listOf("YER", "SAR", "USD").filter { it in set }
    }

    fun debtTotals(dbState: DebtDatabase, cur: String): Pair<Double, Double> {
        var toMe = 0.0
        var byMe = 0.0
        dbState.people.forEach { p ->
            val v = debtBalance(dbState, p.id)[cur] ?: 0.0
            if (v > 0) toMe += v else byMe -= v
        }
        return toMe to byMe
    }

    fun debtLastDate(dbState: DebtDatabase, pid: String): String {
        return dbState.tx.filter { it.pid == pid }
            .maxWithOrNull(compareBy<DebtTx> { it.date }.thenBy { it.t })?.date ?: ""
    }

    fun debtDueInfo(dbState: DebtDatabase, pid: String): DebtDueInfo? {
        val bal = debtBalance(dbState, pid)
        val td = Formatters.dnum(Formatters.todayIso())
        var best: DebtDueInfo? = null
        dbState.tx.filter { it.pid == pid && it.dir == 1 && it.due.isNotBlank() && (bal[it.cur] ?: 0.0) > 0 }
            .forEach { t ->
                val diff = (Formatters.dnum(t.due) - td).toInt()
                if (best == null || diff < best!!.daysDiff) {
                    best = DebtDueInfo(diff, t.cur, t.due)
                }
            }
        return best
    }

    fun debtCurrencySymbol(code: String): String = when (code) {
        "SAR" -> "ر.س"
        "USD" -> "$"
        else -> "ر.ي"
    }

    fun debtMoneyText(amount: Double, cur: String): String {
        val sym = debtCurrencySymbol(cur)
        val dec = if (cur == "YER") 0 else 2
        return Formatters.moneyText(amount, sym, cur == "USD", dec)
    }

    fun debtReminderText(dbState: DebtDatabase, p: DebtPerson, tone: Int): String {
        val bal = debtBalance(dbState, p.id)
        val posKeys = bal.keys.filter { (bal[it] ?: 0.0) > 0 }
        val d = debtDueInfo(dbState, p.id)
        val amtText = if (posKeys.isNotEmpty()) posKeys.joinToString(" و ") { debtMoneyText(bal[it] ?: 0.0, it) } else "المبلغ"
        val dtText = if (d != null) {
            if (d.daysDiff < 0) " (تأخر منذ ${Formatters.dshow(d.date)})"
            else " (موعد السداد ${Formatters.dshow(d.date)})"
        } else ""
        val tpl = dbState.cfg.msgs.getOrElse(tone) { dbState.cfg.msgs.first() }
        return tpl
            .replace("{الاسم}", p.name)
            .replace("{المبلغ}", amtText)
            .replace("{المحل}", dbState.cfg.shop.ifBlank { "المحل" })
            .replace("{الموعد}", dtText)
    }

    fun debtStatementText(dbState: DebtDatabase, p: DebtPerson): String {
        val txs = dbState.tx.filter { it.pid == p.id }.sortedWith(compareBy<DebtTx> { it.date }.thenBy { it.t })
        val header = "كشف حساب: ${p.name}" + if (dbState.cfg.shop.isNotBlank()) "\n${dbState.cfg.shop}" else ""
        val lines = txs.joinToString("\n") { x ->
            "${Formatters.dshow(x.date)}  ${if (x.dir == 1) "عليك" else "لك"}  ${debtMoneyText(x.amt, x.cur)}" +
                if (x.note.isNotBlank()) "  (${x.note})" else ""
        }
        val b = debtBalance(dbState, p.id)
        val footer = if (b.isEmpty()) "الحساب مسدّد، لا يوجد متبقٍ."
        else b.entries.joinToString("\n") { (k, v) ->
            (if (v > 0) "المتبقي عليك: " else "المتبقي لك: ") + debtMoneyText(v, k)
        }
        return "$header\n————————\n$lines\n————————\n$footer"
    }

    fun debtCashRange(key: String): Pair<String, String> {
        val t = Formatters.todayIso()
        val parts = t.split("-")
        return when (key) {
            "day" -> t to t
            "week" -> Formatters.daysAgoIso(6) to t
            "month" -> "${parts[0]}-${parts[1]}-01" to t
            else -> "0000-00-00" to t
        }
    }

    fun debtCashSum(dbState: DebtDatabase, cur: String, range: Pair<String, String>): Pair<Double, Double> {
        var inAmt = 0.0
        var outAmt = 0.0
        dbState.cash.forEach { e ->
            if (e.cur == cur && e.date >= range.first && e.date <= range.second) {
                if (e.type == "in") inAmt += e.amt else outAmt += e.amt
            }
        }
        return inAmt to outAmt
    }

    fun debtSavePerson(
        editId: String?,
        name: String,
        phone: String,
        note: String,
        kind: String,
        initialAmt: Double = 0.0,
        initialDir: Int = 1,
        initialCur: String = "YER"
    ): DebtPerson {
        lateinit var result: DebtPerson
        updateDebt { curDb ->
            if (editId == null) {
                val p = DebtPerson(Formatters.uid(), name.trim(), phone.trim(), note.trim(), kind, System.currentTimeMillis())
                result = p
                val nextTx = if (initialAmt > 0) {
                    curDb.tx + DebtTx(Formatters.uid(), p.id, initialDir, initialAmt, initialCur, Formatters.todayIso(), "", "", "cash", System.currentTimeMillis())
                } else curDb.tx
                curDb.copy(people = curDb.people + p, tx = nextTx)
            } else {
                val nextPeople = curDb.people.map {
                    if (it.id == editId) it.copy(name = name.trim(), phone = phone.trim(), note = note.trim(), kind = kind).also { updated -> result = updated } else it
                }
                curDb.copy(people = nextPeople)
            }
        }
        return result
    }

    fun debtDeletePerson(pid: String) {
        updateDebt { curDb ->
            curDb.copy(
                people = curDb.people.filterNot { it.id == pid },
                tx = curDb.tx.filterNot { it.pid == pid }
            )
        }
    }

    fun debtSaveTx(editId: String?, pid: String, dir: Int, amt: Double, cur: String, note: String, method: String, date: String, due: String) {
        updateDebt { curDb ->
            if (editId == null) {
                val tx = DebtTx(Formatters.uid(), pid, dir, amt, cur, date, if (dir == 1) due else "", note.trim(), method, System.currentTimeMillis())
                curDb.copy(tx = curDb.tx + tx)
            } else {
                curDb.copy(tx = curDb.tx.map {
                    if (it.id == editId) it.copy(amt = amt, cur = cur, note = note.trim(), method = method, date = date, due = if (it.dir == 1) due else "") else it
                })
            }
        }
    }

    fun debtDeleteTx(tid: String) {
        updateDebt { curDb -> curDb.copy(tx = curDb.tx.filterNot { it.id == tid }) }
    }

    fun debtMarkReminderSent(pid: String) {
        val today = Formatters.todayIso()
        updateDebt { curDb ->
            curDb.copy(people = curDb.people.map { if (it.id == pid) it.copy(lastRem = today) else it })
        }
    }

    fun debtSaveCash(editId: String?, type: String, amt: Double, cur: String, cat: String, note: String, date: String) {
        updateDebt { curDb ->
            if (editId == null) {
                val item = DebtCash(Formatters.uid(), type, amt, cur, cat.ifBlank { "أخرى" }, note.trim(), date, System.currentTimeMillis())
                curDb.copy(cash = curDb.cash + item)
            } else {
                curDb.copy(cash = curDb.cash.map {
                    if (it.id == editId) it.copy(amt = amt, cur = cur, cat = cat.ifBlank { "أخرى" }, note = note.trim(), date = date) else it
                })
            }
        }
    }

    fun debtDeleteCash(cid: String) {
        updateDebt { curDb -> curDb.copy(cash = curDb.cash.filterNot { it.id == cid }) }
    }

    fun debtSaveConfig(cfg: DebtConfig) {
        updateDebt { it.copy(cfg = cfg) }
    }

    fun debtLoadDemo() {
        val today = Formatters.todayIso()
        fun ds(offset: Int): String = Formatters.addDays(today, offset)
        val demoPeople = mutableListOf<DebtPerson>()
        val demoTx = mutableListOf<DebtTx>()
        val raw = listOf(
            Triple("أحمد صالح", "777000111", listOf(listOf(1, 45000.0, "YER", -20, -5, "بضاعة"), listOf(-1, 10000.0, "YER", -8, null, "دفعة"))),
            Triple("محمد البكري", "771000222", listOf(listOf(1, 12500.0, "YER", -3, 4, "سلفة"))),
            Triple("بقالة النور", "733000333", listOf(listOf(-1, 80000.0, "YER", -12, null, "مشتريات بالأجل"))),
            Triple("سعيد علي", "700000444", listOf(listOf(1, 300.0, "SAR", -6, 10, "قطع غيار")))
        )
        raw.forEach { (name, phone, txs) ->
            val p = DebtPerson(Formatters.uid(), name, phone, "مثال", if (name == "بقالة النور") "supp" else "cust", System.currentTimeMillis())
            demoPeople.add(p)
            txs.forEach { t ->
                val dueOff = t[4] as Int?
                demoTx.add(
                    DebtTx(
                        id = Formatters.uid(), pid = p.id, dir = t[0] as Int, amt = t[1] as Double,
                        cur = t[2] as String, date = ds(t[3] as Int),
                        due = dueOff?.let { ds(it) } ?: "", note = t[5] as String, method = "cash", t = System.currentTimeMillis()
                    )
                )
            }
        }
        val demoCash = listOf(
            DebtCash(Formatters.uid(), "in", 60000.0, "YER", "مبيعات", "مبيعات اليوم", today, 1),
            DebtCash(Formatters.uid(), "out", 15000.0, "YER", "مشتريات", "بضاعة", today, 2),
            DebtCash(Formatters.uid(), "out", 5000.0, "YER", "نقل", "", today, 3)
        )
        updateDebt { curDb ->
            curDb.copy(people = curDb.people + demoPeople, tx = curDb.tx + demoTx, cash = curDb.cash + demoCash)
        }
    }

    fun debtWipeAll() {
        updateDebt { DebtDatabase(cfg = DebtConfig(hello = false)) }
    }

    /* ==================== MUSS STORE LOGIC & MUTATIONS ==================== */

    fun storeRate(cfg: StoreConfig, cur: String): Double = when (cur) {
        "SAR" -> cfg.sar.takeIf { it > 0 } ?: 1.0
        "USD" -> cfg.usd.takeIf { it > 0 } ?: 1.0
        else -> 1.0
    }

    fun storeMoney(cfg: StoreConfig, amountYer: Double, cur: String): String {
        val v = amountYer / storeRate(cfg, cur)
        val sym = when (cur) {
            "SAR" -> "ر.س"
            "USD" -> "$"
            else -> "ر.ي"
        }
        val dec = if (cur == "YER") 0 else 2
        return Formatters.moneyText(v, sym, cur == "USD", dec)
    }

    fun storeCartTotals(dbState: StoreDatabase): StoreTotals {
        val sub = dbState.cart.sumOf { item ->
            val p = dbState.products.find { it.id == item.id }
            if (p != null) p.price * item.q else 0.0
        }
        val ship = when {
            sub <= 0.0 -> 0.0
            dbState.cfg.free > 0 && sub >= dbState.cfg.free -> 0.0
            else -> dbState.cfg.ship.coerceAtLeast(0.0)
        }
        return StoreTotals(sub, ship, sub + ship)
    }

    fun storeOrderText(dbState: StoreDatabase): String {
        val c = dbState.cust
        val t = storeCartTotals(dbState)
        var i = 0
        val lines = dbState.cart.mapNotNull { item ->
            val p = dbState.products.find { it.id == item.id } ?: return@mapNotNull null
            i++
            val opts = listOf(item.size, item.color).filter { it.isNotBlank() }.joinToString("، ")
            val optPart = if (opts.isNotBlank()) " ($opts)" else ""
            "$i) ${p.name}$optPart × ${item.q} = ${Formatters.fmt(p.price * item.q, 0)} ر.ي"
        }.joinToString("\n")
        val notesLine = if (c.notes.isNotBlank()) "\nملاحظات: ${c.notes}" else ""
        val shipStr = if (t.ship > 0) "${Formatters.fmt(t.ship, 0)} ر.ي" else "مجاني"
        return "طلب جديد من ${dbState.cfg.name}\n\nالاسم: ${c.name}\nالجوال: ${c.phone}\nالعنوان: ${c.addr}\nطريقة الدفع: تحويل بنكي$notesLine\n\n$lines\n\nالمجموع: ${Formatters.fmt(t.sub, 0)} ر.ي\nالتوصيل: $shipStr\nالإجمالي: ${Formatters.fmt(t.tot, 0)} ر.ي"
    }

    fun storeAddToCart(pid: String, size: String, color: String, qty: Int): String? {
        val curDb = _store.value
        val p = curDb.products.find { it.id == pid } ?: return "المنتج غير موجود"
        if (p.stock <= 0) return "المنتج غير متوفر"
        val totInCart = curDb.cart.filter { it.id == pid }.sumOf { it.q }
        if (totInCart + qty > p.stock) return "المتوفر ${p.stock} فقط"
        updateStore { s ->
            val existingIdx = s.cart.indexOfFirst { it.id == pid && it.size == size && it.color == color }
            val nextCart = if (existingIdx >= 0) {
                s.cart.mapIndexed { idx, it -> if (idx == existingIdx) it.copy(q = it.q + qty) else it }
            } else {
                s.cart + StoreCartItem(pid, size, color, qty)
            }
            s.copy(cart = nextCart)
        }
        return null
    }

    fun storeUpdateCartQty(index: Int, delta: Int): String? {
        val curDb = _store.value
        val item = curDb.cart.getOrNull(index) ?: return null
        val p = curDb.products.find { it.id == item.id }
        if (delta > 0 && p != null) {
            val tot = curDb.cart.filter { it.id == item.id }.sumOf { it.q }
            if (tot >= p.stock) return "المتوفر ${p.stock} فقط"
        }
        updateStore { s ->
            val mut = s.cart.toMutableList()
            val nextQ = mut[index].q + delta
            if (nextQ < 1) mut.removeAt(index) else mut[index] = mut[index].copy(q = nextQ)
            s.copy(cart = mut)
        }
        return null
    }

    fun storeRemoveCartItem(index: Int) {
        updateStore { s ->
            val mut = s.cart.toMutableList()
            if (index in mut.indices) mut.removeAt(index)
            s.copy(cart = mut)
        }
    }

    fun storeUpdateCustomer(cust: StoreCustomer) {
        updateStore { it.copy(cust = cust) }
    }

    fun storeFinishOrder(): StoreOrder {
        val curDb = _store.value
        val t = storeCartTotals(curDb)
        val order = StoreOrder(
            id = "o${System.currentTimeMillis()}",
            at = System.currentTimeMillis(),
            cust = curDb.cust.copy(pay = "bank"),
            text = storeOrderText(curDb),
            total = t.tot,
            st = "جديد"
        )
        updateStore { s -> s.copy(orders = listOf(order) + s.orders, cart = emptyList()) }
        return order
    }

    fun storeSaveProduct(product: StoreProduct, isNew: Boolean) {
        updateStore { s ->
            val next = if (isNew) listOf(product) + s.products
            else s.products.map { if (it.id == product.id) product else it }
            s.copy(products = next)
        }
    }

    fun storeDeleteProduct(pid: String) {
        updateStore { s ->
            s.copy(
                products = s.products.filterNot { it.id == pid },
                cart = s.cart.filterNot { it.id == pid }
            )
        }
    }

    fun storeDeleteOrder(orderId: String) {
        updateStore { s -> s.copy(orders = s.orders.filterNot { it.id == orderId }) }
    }

    fun storeSaveConfig(cfg: StoreConfig) {
        updateStore { it.copy(cfg = cfg) }
    }

    fun storeResetDemoProducts() {
        updateStore { it.copy(products = defaultStoreDemoProducts()) }
    }

    /* ==================== SEEDERS ==================== */

    private fun buildSeedProDatabase(): ProDatabase {
        val cashId = "acc_cash_seed"
        val bankId = "acc_bank_seed"
        val usdId = "acc_usd_seed"
        val accounts = listOf(
            ProAccount(cashId, "الخزينة (نقدي)", "YER", 750000.0),
            ProAccount(bankId, "الحساب البنكي", "YER", 4500000.0),
            ProAccount(usdId, "صندوق الدولار", "USD", 800.0)
        )
        val prodSpecs = listOf(
            listOf("أرز بسمتي 10 كجم", "كيس", 6300.0, 8400.0, "RC-10", 10.0),
            listOf("سكر 5 كجم", "كيس", 2100.0, 2900.0, "SG-05", 8.0),
            listOf("زيت دوار الشمس 1.5 لتر", "قطعة", 1350.0, 1900.0, "OL-15", 12.0),
            listOf("شاي 100 كيس", "علبة", 1650.0, 2250.0, "TE-100", 10.0),
            listOf("مياه شرب 40 عبوة", "كرتون", 1200.0, 1650.0, "WT-40", 15.0),
            listOf("حليب طويل الأجل", "كرتون", 5400.0, 7000.0, "MK-12", 6.0),
            listOf("معكرونة 400 جم", "قطعة", 270.0, 400.0, "PS-400", 30.0),
            listOf("تونة 170 جم", "قطعة", 700.0, 1000.0, "TN-170", 20.0)
        )
        val products = prodSpecs.mapIndexed { idx, r ->
            ProProduct(
                id = "sp_${idx + 1}", name = r[0] as String, unit = r[1] as String,
                cost = r[2] as Double, price = r[3] as Double, sku = r[4] as String,
                open = 0.0, min = r[5] as Double
            )
        }
        val cus = listOf("عبدالله الحداد", "شركة الواحة للتموين", "مطعم الشيباني", "سارة المقطري").mapIndexed { i, n ->
            ProContact("sc_${i + 1}", "c", n, "77${2000000 + i * 1370211}")
        }
        val sup = listOf("مؤسسة الراشد للجملة", "شركة اليمن للمواد الغذائية", "مستودع الأمل").mapIndexed { i, n ->
            ProContact("ss_${i + 1}", "s", n, "73${3000000 + i * 2210377}")
        }
        val contacts = cus + sup
        val q1 = listOf(150.0, 120.0, 100.0, 100.0, 90.0, 60.0, 200.0, 70.0)
        val stockTrack = mutableMapOf<String, Double>()
        products.forEach { stockTrack[it.id] = 0.0 }

        val purchases = mutableListOf<ProInvoice>()
        fun mkSeedPurchase(no: String, date: String, cid: String, cur: String, rate: Double, lines: List<ProInvoiceLine>, pay: Double, acc: ProAccount, method: String, ref: String) {
            val t = proCalcDoc(lines, 0.0, true, 5.0)
            lines.forEach { l -> stockTrack[l.pid] = (stockTrack[l.pid] ?: 0.0) + l.qty }
            val pays = if (pay > 0) {
                val a = Formatters.r2(minOf(pay, t.total))
                val accA = if (acc.cur == cur) a else Formatters.r2(a * rate / if (acc.cur == "USD") 1600.0 else 1.0)
                listOf(ProPayment("pp_$no", date, a, acc.id, accA, method, ref))
            } else emptyList()
            purchases.add(ProInvoice("pinv_$no", no, date, cid, cur, rate, lines, t.sub, t.disc, t.base, t.vat, t.total, true, "", pays))
        }

        mkSeedPurchase(
            "PO-0001", Formatters.daysAgoIso(82), sup[0].id, "YER", 1.0,
            products.mapIndexed { idx, p -> ProInvoiceLine(p.id, q1[idx], cost = p.cost) },
            1_000_000_000.0, accounts[1], "transfer", "TR482913"
        )
        mkSeedPurchase(
            "PO-0002", Formatters.daysAgoIso(38), sup[1].id, "YER", 1.0,
            products.take(5).map { ProInvoiceLine(it.id, 60.0, cost = it.cost) },
            450000.0, accounts[1], "transfer", "TR551207"
        )
        mkSeedPurchase(
            "PO-0003", Formatters.daysAgoIso(12), sup[2].id, "USD", 1600.0,
            listOf(products[4], products[2]).map { ProInvoiceLine(it.id, 40.0, cost = Formatters.r2(it.cost / 1600.0)) },
            0.0, accounts[2], "cash", ""
        )

        var seed = 11L
        fun rnd(): Double {
            seed = (seed * 16807L) % 2147483647L
            return seed.toDouble() / 2147483647.0
        }

        val sales = mutableListOf<ProInvoice>()
        for (i in 0 until 85) {
            val day = (rnd() * 78).toInt()
            val n = 1 + (rnd() * 3).toInt()
            val rr = rnd()
            var cur = "YER"
            var rate = 1.0
            if (rr < 0.07) { cur = "SAR"; rate = 420.0 } else if (rr < 0.11) { cur = "USD"; rate = 1600.0 }
            val lines = mutableListOf<ProInvoiceLine>()
            for (k in 0 until n) {
                val p = products[(rnd() * products.size).toInt().coerceAtMost(products.lastIndex)]
                val q = (1 + (rnd() * 8).toInt()).toDouble()
                if (lines.any { it.pid == p.id }) continue
                if ((stockTrack[p.id] ?: 0.0) >= q) {
                    val pr = if (cur == "YER") p.price else Formatters.r2(p.price / rate)
                    lines.add(ProInvoiceLine(p.id, q, price = pr, cost = p.cost))
                }
            }
            if (lines.isEmpty()) continue
            lines.forEach { l -> stockTrack[l.pid] = (stockTrack[l.pid] ?: 0.0) - l.qty }
            val r = rnd()
            val custId = if (rnd() < 0.6) cus[(rnd() * cus.size).toInt().coerceAtMost(cus.lastIndex)].id else ""
            var meth = if (rnd() < 0.7) "cash" else "transfer"
            if (cur == "USD") meth = "cash"
            val part = if (cur == "YER") 6000.0 else Formatters.r2(6000.0 / rate)
            val pay = when {
                custId.isEmpty() -> 1_000_000_000.0
                r < 0.7 -> 1_000_000_000.0
                r < 0.85 -> part
                else -> 0.0
            }
            val t = proCalcDoc(lines, 0.0, true, 5.0)
            val acc = when {
                cur == "USD" -> accounts[2]
                meth == "transfer" -> accounts[1]
                else -> accounts[0]
            }
            val pays = if (pay > 0) {
                val a = Formatters.r2(minOf(pay, t.total))
                val accA = if (acc.cur == cur) a else Formatters.r2(a * rate / if (acc.cur == "USD") 1600.0 else if (acc.cur == "SAR") 420.0 else 1.0)
                listOf(ProPayment("spay_$i", Formatters.daysAgoIso(day), a, acc.id, accA, meth, if (meth == "transfer") "TR${100000 + (rnd() * 899999).toInt()}" else ""))
            } else emptyList()
            sales.add(
                ProInvoice(
                    id = "sinv_$i", no = "", date = Formatters.daysAgoIso(day), cid = custId,
                    cur = cur, rate = rate, lines = lines, sub = t.sub, disc = t.disc,
                    base = t.base, vat = t.vat, total = t.total, vatOn = true, note = "", pays = pays
                )
            )
        }
        val sortedSales = sales.sortedBy { it.date }.mapIndexed { index, inv ->
            inv.copy(no = "INV-${(index + 1).toString().padStart(4, '0')}")
        }

        val expenses = mutableListOf<ProExpense>()
        val now = Calendar.getInstance()
        val cy = now.get(Calendar.YEAR)
        val cm = now.get(Calendar.MONTH)
        val today = Formatters.todayIso()
        for (m in 0 until 4) {
            val items = listOf(
                Triple("إيجار", 40000.0, 25 to bankId),
                Triple("رواتب", 60000.0, 27 to bankId),
                Triple("كهرباء وماء", 12000.0 + ((rnd() * 6).toInt() * 1000.0), 5 to cashId),
                Triple("اتصالات وإنترنت", 9000.0, 7 to cashId),
                Triple("تسويق وإعلان", 5000.0 + ((rnd() * 8).toInt() * 1000.0), 9 to cashId)
            )
            items.forEachIndexed { idx, (cat, amt, dayAcc) ->
                val c = Calendar.getInstance().apply { set(cy, cm - m, dayAcc.first) }
                val dt = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
                if (dt <= today) {
                    expenses.add(
                        ProExpense(
                            id = "sexp_${m}_$idx", date = dt, cat = cat, amt = amt, cur = "YER",
                            rate = 1.0, acc = dayAcc.second, accAmt = amt,
                            method = if (dayAcc.second == bankId) "transfer" else "cash"
                        )
                    )
                }
            }
        }

        return ProDatabase(
            v = 2,
            demo = true,
            base = "YER",
            cur = defaultProCurrencies(),
            biz = ProBiz(name = "متجر النور (بيانات تجريبية)", vatRate = 5.0),
            seq = ProSeq(sortedSales.size, purchases.size),
            products = products,
            contacts = contacts,
            sales = sortedSales,
            purchases = purchases,
            expenses = expenses,
            adjust = emptyList(),
            transfers = emptyList(),
            accounts = accounts
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: MussRepository? = null

        fun getInstance(context: Context): MussRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: MussRepository(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun defaultStoreDemoProducts(): List<StoreProduct> {
            data class RawProd(
                val name: String, val cat: Int, val price: Double, val old: Double,
                val desc: String, val sizes: String, val colors: String, val stock: Int, val tone: Int
            )
            val list = listOf(
                RawProd("قميص قطن رجالي", 0, 9500.0, 12000.0, "قميص قطني ناعم بقصة مريحة للعمل واليوم العادي.", "M,L,XL,XXL", "أبيض,أزرق,رمادي", 20, 3),
                RawProd("ثوب رجالي صيفي", 0, 18000.0, 0.0, "ثوب خفيف بقماش يناسب الحر، خياطة مزدوجة.", "52,54,56,58", "أبيض,كريمي", 12, 2),
                RawProd("بنطلون جينز", 0, 14000.0, 0.0, "جينز بقصة مستقيمة وخامة متينة.", "30,32,34,36", "أزرق غامق,أسود", 15, 4),
                RawProd("فستان سهرة", 1, 32000.0, 40000.0, "فستان بقصة أنيقة للمناسبات.", "S,M,L", "أسود,عنابي", 6, 5),
                RawProd("عباية كريب", 1, 24000.0, 0.0, "عباية كريب منسدلة وخفيفة.", "52,54,56", "أسود", 10, 0),
                RawProd("طقم أطفال قطني", 2, 7500.0, 0.0, "قطعتان من القطن الناعم لبشرة الطفل.", "2-3 سنوات,4-5 سنوات,6-7 سنوات", "وردي,سماوي,أصفر", 25, 1),
                RawProd("فستان بنات", 2, 11000.0, 13500.0, "فستان بتفاصيل خفيفة للعيد والزيارات.", "3,5,7,9", "وردي,أبيض", 9, 1),
                RawProd("حذاء رياضي", 3, 21000.0, 0.0, "نعل مرن وخفيف للمشي والرياضة.", "40,41,42,43,44,45", "أسود,رمادي,أبيض", 14, 3),
                RawProd("صندل نسائي", 3, 9000.0, 0.0, "صندل مريح بنعل طبي.", "37,38,39,40,41", "بيج,أسود", 18, 5),
                RawProd("طقم قدور ستانلس ٥ قطع", 4, 45000.0, 55000.0, "خمس قدور بأغطية زجاجية، تصلح لجميع أنواع المواقد.", "", "", 7, 4),
                RawProd("طقم أكواب زجاج ٦ قطع", 4, 6500.0, 0.0, "أكواب شفافة مقاومة للحرارة.", "", "", 30, 3),
                RawProd("مجموعة سكاكين مطبخ", 4, 8000.0, 0.0, "خمس سكاكين مع حامل.", "", "", 16, 2),
                RawProd("شنطة أدوات ٤٠ قطعة", 5, 28000.0, 0.0, "مفاتيح وكماشات ومفكات في شنطة محكمة.", "", "", 8, 2),
                RawProd("مثقاب كهربائي", 5, 36000.0, 0.0, "مثقاب بسرعتين مع مجموعة رؤوس.", "", "", 3, 0),
                RawProd("مفكات دقيقة ٢٤ قطعة", 5, 5500.0, 0.0, "مناسبة للجوالات والأجهزة الصغيرة.", "", "", 22, 4),
                RawProd("كشاف يدوي قابل للشحن", 5, 6000.0, 0.0, "إضاءة قوية وبطارية تدوم لساعات.", "", "", 0, 2)
            )
            return list.mapIndexed { i, p ->
                StoreProduct(
                    id = "d$i", name = p.name, cat = p.cat, price = p.price, old = p.old, desc = p.desc,
                    sizes = p.sizes.split(",").filter { it.isNotBlank() },
                    colors = p.colors.split(",").filter { it.isNotBlank() },
                    stock = p.stock, tone = p.tone, img = "", isNew = (i % 4 == 0), t = 1000L + i
                )
            }
        }
    }
}
