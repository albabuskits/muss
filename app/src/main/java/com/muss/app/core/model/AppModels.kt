package com.muss.app.core.model

import kotlinx.serialization.Serializable

enum class AppModule {
    HUB, PRO, DEBT, STORE, ADMIN, SYNC
}

/* ==================== MUSS PRO (index.html) ==================== */

@Serializable
data class ProCurrency(
    val code: String,
    val sym: String,
    val name: String,
    val rate: Double
)

@Serializable
data class ProBiz(
    val name: String = "نشاطي التجاري",
    val vatNo: String = "",
    val vatRate: Double = 0.0,
    val logo: String = "",
    val address: String = "",
    val phone: String = "",
    val wa: String = "",
    val email: String = "",
    val web: String = "",
    val foot: String = ""
)

@Serializable
data class ProSeq(
    val s: Int = 0,
    val p: Int = 0
)

@Serializable
data class ProAccount(
    val id: String,
    val name: String,
    val cur: String = "YER",
    val open: Double = 0.0
)

@Serializable
data class ProProduct(
    val id: String,
    val name: String,
    val sku: String = "",
    val unit: String = "قطعة",
    val cost: Double = 0.0,
    val price: Double = 0.0,
    val open: Double = 0.0,
    val min: Double = 5.0
)

@Serializable
data class ProContact(
    val id: String,
    val type: String, // "c" = customer, "s" = supplier
    val name: String,
    val phone: String = ""
)

@Serializable
data class ProInvoiceLine(
    val pid: String,
    val qty: Double,
    val price: Double? = null,
    val cost: Double? = null
)

@Serializable
data class ProPayment(
    val id: String,
    val date: String,
    val amt: Double,
    val acc: String,
    val accAmt: Double = amt,
    val method: String = "cash", // "cash" | "transfer"
    val ref: String = ""
)

@Serializable
data class ProInvoice(
    val id: String,
    val no: String,
    val date: String,
    val cid: String = "",
    val cur: String = "YER",
    val rate: Double = 1.0,
    val lines: List<ProInvoiceLine> = emptyList(),
    val sub: Double = 0.0,
    val disc: Double = 0.0,
    val base: Double = 0.0,
    val vat: Double = 0.0,
    val total: Double = 0.0,
    val vatOn: Boolean = false,
    val note: String = "",
    val pays: List<ProPayment> = emptyList()
)

@Serializable
data class ProExpense(
    val id: String,
    val date: String,
    val cat: String,
    val amt: Double,
    val cur: String = "YER",
    val rate: Double = 1.0,
    val acc: String,
    val accAmt: Double = amt,
    val method: String = "cash",
    val ref: String = "",
    val note: String = ""
)

@Serializable
data class ProAdjustment(
    val id: String,
    val pid: String,
    val date: String,
    val delta: Double,
    val note: String = ""
)

@Serializable
data class ProTransfer(
    val id: String,
    val date: String,
    val from: String,
    val to: String,
    val amt: Double,
    val toAmt: Double = amt
)

@Serializable
data class ProDatabase(
    val v: Int = 2,
    val demo: Boolean = false,
    val base: String = "YER",
    val cur: List<ProCurrency> = defaultProCurrencies(),
    val biz: ProBiz = ProBiz(),
    val seq: ProSeq = ProSeq(),
    val products: List<ProProduct> = emptyList(),
    val contacts: List<ProContact> = emptyList(),
    val sales: List<ProInvoice> = emptyList(),
    val purchases: List<ProInvoice> = emptyList(),
    val expenses: List<ProExpense> = emptyList(),
    val adjust: List<ProAdjustment> = emptyList(),
    val transfers: List<ProTransfer> = emptyList(),
    val accounts: List<ProAccount> = defaultProAccounts()
)

fun defaultProCurrencies(): List<ProCurrency> = listOf(
    ProCurrency("YER", "ر.ي", "ريال يمني", 1.0),
    ProCurrency("SAR", "ر.س", "ريال سعودي", 420.0),
    ProCurrency("USD", "$", "دولار أمريكي", 1600.0)
)

fun defaultProAccounts(): List<ProAccount> = listOf(
    ProAccount("acc_cash_default", "الخزينة (نقدي)", "YER", 0.0),
    ProAccount("acc_bank_default", "الحساب البنكي", "YER", 0.0)
)

/* ==================== DEBT LEDGER (app.html) ==================== */

@Serializable
data class DebtConfig(
    val shop: String = "",
    val cur: String = "YER",
    val pin: String = "",
    val hello: Boolean = true,
    val msgs: List<String> = defaultDebtMsgs()
)

fun defaultDebtMsgs(): List<String> = listOf(
    "السلام عليكم {الاسم}، تذكير ودّي بأن المتبقي عليك {المبلغ} لدى {المحل}. شاكر لك تعاونك.",
    "السلام عليكم {الاسم}، نفيدكم بأن المبلغ المتبقي عليكم لدى {المحل} هو {المبلغ}{الموعد}. نأمل التسديد في أقرب وقت.",
    "{الاسم}، هذا تذكير أخير بالمبلغ المستحق {المبلغ} لدى {المحل}{الموعد}. نرجو السداد اليوم لتفادي أي إجراء."
)

@Serializable
data class DebtPerson(
    val id: String,
    val name: String,
    val phone: String = "",
    val note: String = "",
    val kind: String = "cust", // "cust" | "supp"
    val created: Long = System.currentTimeMillis(),
    val lastRem: String = ""
)

@Serializable
data class DebtTx(
    val id: String,
    val pid: String,
    val dir: Int, // 1 = أعطيته, -1 = أخذت منه
    val amt: Double,
    val cur: String = "YER",
    val date: String,
    val due: String = "",
    val note: String = "",
    val method: String = "cash", // "cash" | "bank"
    val t: Long = System.currentTimeMillis()
)

@Serializable
data class DebtCash(
    val id: String,
    val type: String, // "in" | "out"
    val amt: Double,
    val cur: String = "YER",
    val cat: String = "أخرى",
    val note: String = "",
    val date: String,
    val t: Long = System.currentTimeMillis()
)

@Serializable
data class DebtDatabase(
    val cfg: DebtConfig = DebtConfig(),
    val people: List<DebtPerson> = emptyList(),
    val tx: List<DebtTx> = emptyList(),
    val cash: List<DebtCash> = emptyList()
)

/* ==================== MUSS STORE (store.html) ==================== */

@Serializable
data class StoreConfig(
    val name: String = "MUSS STORE",
    val tag: String = "ملابس وأدوات لكل بيت، بأسعار واضحة بالريال اليمني.",
    val wa: String = "967779177745",
    val addr: String = "اليمن",
    val ship: Double = 2000.0,
    val free: Double = 60000.0,
    val sar: Double = 140.0,
    val usd: Double = 530.0,
    val pin: String = "112000",
    val bank: String = "",
    val policy: String = "التوصيل خلال ٢–٥ أيام حسب المحافظة."
)

@Serializable
data class StoreProduct(
    val id: String,
    val name: String,
    val cat: Int = 0,
    val price: Double = 0.0,
    val old: Double = 0.0,
    val desc: String = "",
    val sizes: List<String> = emptyList(),
    val colors: List<String> = emptyList(),
    val stock: Int = 0,
    val tone: Int = 0,
    val img: String = "",
    val isNew: Boolean = false,
    val t: Long = System.currentTimeMillis()
)

@Serializable
data class StoreCartItem(
    val id: String,
    val size: String = "",
    val color: String = "",
    val q: Int = 1
)

@Serializable
data class StoreCustomer(
    val name: String = "",
    val phone: String = "",
    val addr: String = "",
    val notes: String = "",
    val pay: String = "bank"
)

@Serializable
data class StoreOrder(
    val id: String,
    val at: Long = System.currentTimeMillis(),
    val cust: StoreCustomer = StoreCustomer(),
    val text: String = "",
    val total: Double = 0.0,
    val st: String = "جديد"
)

@Serializable
data class StoreDatabase(
    val cfg: StoreConfig = StoreConfig(),
    val products: List<StoreProduct> = emptyList(),
    val cart: List<StoreCartItem> = emptyList(),
    val orders: List<StoreOrder> = emptyList(),
    val cust: StoreCustomer = StoreCustomer()
)

/* ==================== OWNER ADMIN (admin.html) ==================== */

@Serializable
data class Subscriber(
    val id: String,
    val name: String,
    val phone: String = "",
    val note: String = "",
    val code: String = "",
    val exp: String = "",
    val active: Boolean = true,
    val created: Long = System.currentTimeMillis()
)

@Serializable
data class LicenseState(
    val accessHash: String = "",
    val lastOkMillis: Long = 0L,
    val exp: String = "",
    val status: String = "UNCHECKED", // UNCHECKED, CHECKING, OK, EXPIRED, STOPPED, NET_ERROR, NEED_CODE
    val errorMessage: String = ""
)

@Serializable
data class OwnerAuthState(
    val email: String = "",
    val refreshToken: String = "",
    val idToken: String = "",
    val expMillis: Long = 0L
)

/* ==================== SYNC & UPDATE ==================== */

@Serializable
enum class SyncScheduleMode {
    INTERVAL,
    DAILY_TIMES,
    BOTH
}

@Serializable
data class SyncSettings(
    val enabled: Boolean = false,
    val targetUri: String = "",
    val targetLabel: String = "",
    val scheduleMode: SyncScheduleMode = SyncScheduleMode.BOTH,
    val intervalMinutes: Int = 360, // 6 hours default
    val dailyTimes: List<String> = listOf("22:00"), // HH:mm 24h
    val syncOnChange: Boolean = true,
    val lastSyncAt: Long = 0L,
    val lastSyncStatus: String = "لم تتم المزامنة بعد"
)

@Serializable
data class SyncLogEntry(
    val id: Long = 0L,
    val timestamp: Long,
    val kind: String, // "AUTO" | "MANUAL" | "EXPORT" | "IMPORT"
    val targetPath: String,
    val success: Boolean,
    val message: String
)

@Serializable
data class UnifiedBackup(
    val format: String = "muss-android-v1",
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val pro: ProDatabase = ProDatabase(),
    val debt: DebtDatabase = DebtDatabase(),
    val store: StoreDatabase = StoreDatabase(),
    val syncSettings: SyncSettings? = null
)

@Serializable
data class GithubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val publishedAt: String
)
