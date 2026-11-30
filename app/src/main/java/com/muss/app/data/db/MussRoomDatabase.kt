package com.muss.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AppMetaEntity::class,
        ProConfigEntity::class,
        ProCurrencyEntity::class,
        ProAccountEntity::class,
        ProProductEntity::class,
        ProContactEntity::class,
        ProInvoiceEntity::class,
        ProExpenseEntity::class,
        ProAdjustmentEntity::class,
        ProTransferEntity::class,
        DebtConfigEntity::class,
        DebtPersonEntity::class,
        DebtTxEntity::class,
        DebtCashEntity::class,
        StoreConfigEntity::class,
        StoreProductEntity::class,
        StoreOrderEntity::class,
        SyncLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MussRoomDatabase : RoomDatabase() {
    abstract fun dao(): MussDao

    companion object {
        const val DB_NAME = "muss_app.db"

        @Volatile
        private var INSTANCE: MussRoomDatabase? = null

        fun getInstance(context: Context): MussRoomDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MussRoomDatabase::class.java,
                    DB_NAME
                ).build().also { INSTANCE = it }
            }
        }
    }
}
