package com.muss.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface MussDao {

    /* ---- Meta ---- */
    @Query("SELECT * FROM app_meta")
    suspend fun getAllMeta(): List<AppMetaEntity>

    @Query("SELECT value FROM app_meta WHERE `key` = :key LIMIT 1")
    suspend fun getMeta(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMeta(item: AppMetaEntity)

    /* ---- MUSS PRO ---- */
    @Query("SELECT * FROM pro_config WHERE id = 1 LIMIT 1")
    suspend fun getProConfig(): ProConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putProConfig(cfg: ProConfigEntity)

    @Query("SELECT * FROM pro_currencies")
    suspend fun getProCurrencies(): List<ProCurrencyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProCurrencies(items: List<ProCurrencyEntity>)

    @Query("DELETE FROM pro_currencies")
    suspend fun clearProCurrencies()

    @Query("SELECT * FROM pro_accounts")
    suspend fun getProAccounts(): List<ProAccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProAccounts(items: List<ProAccountEntity>)

    @Query("DELETE FROM pro_accounts")
    suspend fun clearProAccounts()

    @Query("SELECT * FROM pro_products")
    suspend fun getProProducts(): List<ProProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProProducts(items: List<ProProductEntity>)

    @Query("DELETE FROM pro_products")
    suspend fun clearProProducts()

    @Query("SELECT * FROM pro_contacts")
    suspend fun getProContacts(): List<ProContactEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProContacts(items: List<ProContactEntity>)

    @Query("DELETE FROM pro_contacts")
    suspend fun clearProContacts()

    @Query("SELECT * FROM pro_invoices")
    suspend fun getProInvoices(): List<ProInvoiceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProInvoices(items: List<ProInvoiceEntity>)

    @Query("DELETE FROM pro_invoices")
    suspend fun clearProInvoices()

    @Query("SELECT * FROM pro_expenses")
    suspend fun getProExpenses(): List<ProExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProExpenses(items: List<ProExpenseEntity>)

    @Query("DELETE FROM pro_expenses")
    suspend fun clearProExpenses()

    @Query("SELECT * FROM pro_adjustments")
    suspend fun getProAdjustments(): List<ProAdjustmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProAdjustments(items: List<ProAdjustmentEntity>)

    @Query("DELETE FROM pro_adjustments")
    suspend fun clearProAdjustments()

    @Query("SELECT * FROM pro_transfers")
    suspend fun getProTransfers(): List<ProTransferEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProTransfers(items: List<ProTransferEntity>)

    @Query("DELETE FROM pro_transfers")
    suspend fun clearProTransfers()

    @Transaction
    suspend fun replaceProSnapshot(
        config: ProConfigEntity,
        currencies: List<ProCurrencyEntity>,
        accounts: List<ProAccountEntity>,
        products: List<ProProductEntity>,
        contacts: List<ProContactEntity>,
        invoices: List<ProInvoiceEntity>,
        expenses: List<ProExpenseEntity>,
        adjustments: List<ProAdjustmentEntity>,
        transfers: List<ProTransferEntity>
    ) {
        putProConfig(config)
        clearProCurrencies(); if (currencies.isNotEmpty()) insertProCurrencies(currencies)
        clearProAccounts(); if (accounts.isNotEmpty()) insertProAccounts(accounts)
        clearProProducts(); if (products.isNotEmpty()) insertProProducts(products)
        clearProContacts(); if (contacts.isNotEmpty()) insertProContacts(contacts)
        clearProInvoices(); if (invoices.isNotEmpty()) insertProInvoices(invoices)
        clearProExpenses(); if (expenses.isNotEmpty()) insertProExpenses(expenses)
        clearProAdjustments(); if (adjustments.isNotEmpty()) insertProAdjustments(adjustments)
        clearProTransfers(); if (transfers.isNotEmpty()) insertProTransfers(transfers)
    }

    /* ---- DEBT LEDGER ---- */
    @Query("SELECT * FROM debt_config WHERE id = 1 LIMIT 1")
    suspend fun getDebtConfig(): DebtConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDebtConfig(cfg: DebtConfigEntity)

    @Query("SELECT * FROM debt_people")
    suspend fun getDebtPeople(): List<DebtPersonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebtPeople(items: List<DebtPersonEntity>)

    @Query("DELETE FROM debt_people")
    suspend fun clearDebtPeople()

    @Query("SELECT * FROM debt_tx")
    suspend fun getDebtTx(): List<DebtTxEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebtTx(items: List<DebtTxEntity>)

    @Query("DELETE FROM debt_tx")
    suspend fun clearDebtTx()

    @Query("SELECT * FROM debt_cash")
    suspend fun getDebtCash(): List<DebtCashEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebtCash(items: List<DebtCashEntity>)

    @Query("DELETE FROM debt_cash")
    suspend fun clearDebtCash()

    @Transaction
    suspend fun replaceDebtSnapshot(
        config: DebtConfigEntity,
        people: List<DebtPersonEntity>,
        tx: List<DebtTxEntity>,
        cash: List<DebtCashEntity>
    ) {
        putDebtConfig(config)
        clearDebtPeople(); if (people.isNotEmpty()) insertDebtPeople(people)
        clearDebtTx(); if (tx.isNotEmpty()) insertDebtTx(tx)
        clearDebtCash(); if (cash.isNotEmpty()) insertDebtCash(cash)
    }

    /* ---- MUSS STORE ---- */
    @Query("SELECT * FROM store_config WHERE id = 1 LIMIT 1")
    suspend fun getStoreConfig(): StoreConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putStoreConfig(cfg: StoreConfigEntity)

    @Query("SELECT * FROM store_products")
    suspend fun getStoreProducts(): List<StoreProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStoreProducts(items: List<StoreProductEntity>)

    @Query("DELETE FROM store_products")
    suspend fun clearStoreProducts()

    @Query("SELECT * FROM store_orders ORDER BY at DESC")
    suspend fun getStoreOrders(): List<StoreOrderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStoreOrders(items: List<StoreOrderEntity>)

    @Query("DELETE FROM store_orders")
    suspend fun clearStoreOrders()

    @Transaction
    suspend fun replaceStoreSnapshot(
        config: StoreConfigEntity,
        products: List<StoreProductEntity>,
        orders: List<StoreOrderEntity>
    ) {
        putStoreConfig(config)
        clearStoreProducts(); if (products.isNotEmpty()) insertStoreProducts(products)
        clearStoreOrders(); if (orders.isNotEmpty()) insertStoreOrders(orders)
    }

    /* ---- SYNC LOGS ---- */
    @Query("SELECT * FROM sync_logs ORDER BY timestamp DESC LIMIT 50")
    suspend fun getSyncLogs(): List<SyncLogEntity>

    @Insert
    suspend fun insertSyncLog(log: SyncLogEntity)

    @Query("DELETE FROM sync_logs")
    suspend fun clearSyncLogs()
}
