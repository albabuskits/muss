package com.muss.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_meta")
data class AppMetaEntity(
    @PrimaryKey val key: String,
    val value: String
)

/* ==================== MUSS PRO TABLES ==================== */

@Entity(tableName = "pro_config")
data class ProConfigEntity(
    @PrimaryKey val id: Int = 1,
    val baseCur: String,
    val bizJson: String,
    val seqSales: Int,
    val seqPurchases: Int,
    val isDemo: Boolean
)

@Entity(tableName = "pro_currencies")
data class ProCurrencyEntity(
    @PrimaryKey val code: String,
    val sym: String,
    val name: String,
    val rate: Double
)

@Entity(tableName = "pro_accounts")
data class ProAccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val cur: String,
    val openBal: Double
)

@Entity(tableName = "pro_products")
data class ProProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sku: String,
    val unit: String,
    val cost: Double,
    val price: Double,
    val openQty: Double,
    val minQty: Double
)

@Entity(tableName = "pro_contacts")
data class ProContactEntity(
    @PrimaryKey val id: String,
    val type: String,
    val name: String,
    val phone: String
)

@Entity(tableName = "pro_invoices")
data class ProInvoiceEntity(
    @PrimaryKey val id: String,
    val kind: String, // "sales" | "purchases"
    val no: String,
    val date: String,
    val cid: String,
    val cur: String,
    val rate: Double,
    val sub: Double,
    val disc: Double,
    val baseAmt: Double,
    val vat: Double,
    val total: Double,
    val vatOn: Boolean,
    val note: String,
    val linesJson: String,
    val paysJson: String
)

@Entity(tableName = "pro_expenses")
data class ProExpenseEntity(
    @PrimaryKey val id: String,
    val date: String,
    val cat: String,
    val amt: Double,
    val cur: String,
    val rate: Double,
    val accId: String,
    val accAmt: Double,
    val method: String,
    val ref: String,
    val note: String
)

@Entity(tableName = "pro_adjustments")
data class ProAdjustmentEntity(
    @PrimaryKey val id: String,
    val pid: String,
    val date: String,
    val delta: Double,
    val note: String
)

@Entity(tableName = "pro_transfers")
data class ProTransferEntity(
    @PrimaryKey val id: String,
    val date: String,
    val fromId: String,
    val toId: String,
    val amt: Double,
    val toAmt: Double
)

/* ==================== DEBT LEDGER TABLES ==================== */

@Entity(tableName = "debt_config")
data class DebtConfigEntity(
    @PrimaryKey val id: Int = 1,
    val shop: String,
    val cur: String,
    val pin: String,
    val hello: Boolean,
    val msgsJson: String
)

@Entity(tableName = "debt_people")
data class DebtPersonEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val note: String,
    val kind: String,
    val created: Long,
    val lastRem: String
)

@Entity(tableName = "debt_tx")
data class DebtTxEntity(
    @PrimaryKey val id: String,
    val pid: String,
    val dir: Int,
    val amt: Double,
    val cur: String,
    val date: String,
    val due: String,
    val note: String,
    val method: String,
    val t: Long
)

@Entity(tableName = "debt_cash")
data class DebtCashEntity(
    @PrimaryKey val id: String,
    val type: String,
    val amt: Double,
    val cur: String,
    val cat: String,
    val note: String,
    val date: String,
    val t: Long
)

/* ==================== MUSS STORE TABLES ==================== */

@Entity(tableName = "store_config")
data class StoreConfigEntity(
    @PrimaryKey val id: Int = 1,
    val cfgJson: String,
    val custJson: String,
    val cartJson: String
)

@Entity(tableName = "store_products")
data class StoreProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val cat: Int,
    val price: Double,
    val oldPrice: Double,
    val descText: String,
    val sizesJson: String,
    val colorsJson: String,
    val stock: Int,
    val tone: Int,
    val img: String,
    val isNew: Boolean,
    val t: Long
)

@Entity(tableName = "store_orders")
data class StoreOrderEntity(
    @PrimaryKey val id: String,
    val at: Long,
    val custJson: String,
    val text: String,
    val total: Double,
    val st: String
)

/* ==================== SYNC LOG TABLE ==================== */

@Entity(tableName = "sync_logs")
data class SyncLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val kind: String,
    val targetPath: String,
    val success: Boolean,
    val message: String
)
