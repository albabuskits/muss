package com.muss.app

import com.muss.app.core.crypto.MussHash
import com.muss.app.core.format.Formatters
import com.muss.app.core.model.*
import com.muss.app.core.network.GithubUpdateChecker
import com.muss.app.data.sync.BackupSerializer
import com.muss.app.data.sync.ImportBackupResult
import com.muss.app.data.sync.SyncManager
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class MussCoreTest {

    @Test
    fun `hashAccessCode normalizes Arabic digits and matches exact JS hh output`() {
        assertEquals("cue1chcxnr", MussHash.hashAccessCode("123456"))
        assertEquals("1w6u8vqcz8s", MussHash.hashAccessCode("000000"))
        assertEquals("25f9cjyyymm", MussHash.hashAccessCode("987654"))
        assertEquals("235uloz3sme", MussHash.hashAccessCode("muss2026"))

        val asciiHash = MussHash.hashAccessCode("123456")
        val arabicHash = MussHash.hashAccessCode("١٢٣\u200F ٤٥٦")
        val persianHash = MussHash.hashAccessCode("۱۲۳۴۵۶")
        assertEquals(asciiHash, arabicHash)
        assertEquals(asciiHash, persianHash)
    }

    @Test
    fun `github semver update comparison works accurately`() {
        assertTrue(GithubUpdateChecker.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(GithubUpdateChecker.isNewerVersion("v1.10.0", "1.2.0"))
        assertTrue(GithubUpdateChecker.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(GithubUpdateChecker.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(GithubUpdateChecker.isNewerVersion("v0.9.9", "1.0.0"))
    }

    @Test
    fun `backup serializer exports unified format and parses legacy web exports`() {
        val pro = ProDatabase(
            biz = ProBiz(name = "متجر الاختبار", vatRate = 5.0),
            products = listOf(ProProduct("p1", "صنف ١", "SKU1", "قطعة", 100.0, 150.0, 10.0, 2.0))
        )
        val debt = DebtDatabase(
            cfg = DebtConfig(shop = "دفتر الاختبار"),
            people = listOf(DebtPerson("d1", "أحمد", "777111222")),
            tx = listOf(DebtTx("t1", "d1", 1, 5000.0, "YER", "2026-01-01"))
        )
        val store = StoreDatabase(
            cfg = StoreConfig(name = "متجر MUSS"),
            products = listOf(StoreProduct("s1", "قميص", 0, 9500.0))
        )

        val exported = BackupSerializer.exportUnified(pro, debt, store, SyncSettings(enabled = true))
        val parsed = BackupSerializer.parseBackup(exported)
        assertTrue(parsed is ImportBackupResult.Unified)
        val unified = (parsed as ImportBackupResult.Unified).data
        assertEquals("متجر الاختبار", unified.pro.biz.name)
        assertEquals("أحمد", unified.debt.people.first().name)
        assertEquals("قميص", unified.store.products.first().name)

        // Legacy MUSS PRO web export
        val webProJson = """{"v":2,"demo":false,"base":"YER","biz":{"name":"ويب برو","vatRate":0},"products":[{"id":"1","name":"سكر","unit":"كيس","cost":10,"price":15}],"contacts":[],"sales":[],"purchases":[],"expenses":[],"adjust":[],"transfers":[],"accounts":[]}"""
        val pPro = BackupSerializer.parseBackup(webProJson)
        assertTrue(pPro is ImportBackupResult.ProOnly)
        assertEquals("ويب برو", (pPro as ImportBackupResult.ProOnly).data.biz.name)

        // Legacy Debt Ledger web export
        val webDebtJson = """{"cfg":{"shop":"دفتر الويب","cur":"YER","pin":"","msgs":["أهلا"]},"people":[{"id":"p1","name":"خالد","phone":"770000000"}],"tx":[{"id":"tx1","pid":"p1","dir":1,"amt":2000,"cur":"YER","date":"2026-01-02"}],"cash":[]}"""
        val pDebt = BackupSerializer.parseBackup(webDebtJson)
        assertTrue(pDebt is ImportBackupResult.DebtOnly)
        assertEquals("خالد", (pDebt as ImportBackupResult.DebtOnly).data.people.first().name)

        // Legacy Store web export
        val webStoreJson = """{"cfg":{"name":"متجر الويب","ship":2000},"products":[{"id":"d0","name":"ثوب","cat":0,"price":18000}]}"""
        val pStore = BackupSerializer.parseBackup(webStoreJson)
        assertTrue(pStore is ImportBackupResult.StoreOnly)
        assertEquals("متجر الويب", (pStore as ImportBackupResult.StoreOnly).data.cfg.name)
    }

    @Test
    fun `whatsapp formatting and date math match web helpers`() {
        assertEquals("967779177745", Formatters.waNum("779177745"))
        assertEquals("967779177745", Formatters.waNum("0779177745"))
        assertEquals("967779177745", Formatters.waNum("00967779177745"))
        assertEquals("2026-02-28", Formatters.addMonths("2026-01-31", 1))
        assertEquals(7, Formatters.daysBetween("2026-03-08", "2026-03-01"))
    }

    @Test
    fun `daily trigger picks nearest upcoming chosen time`() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 1, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val delay = SyncManager.nextDailyTriggerDelayMillis(listOf("08:00", "14:30", "22:00"), cal.timeInMillis)
        assertNotNull(delay)
        // 10:00 -> 14:30 is 4.5 hours = 16,200,000 ms
        assertEquals(16_200_000L, delay)
    }
}
