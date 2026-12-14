package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LedgerSettingsEntity::class,
        WalletEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        DebtEntity::class,
        RecurringEntity::class,
        SavingsGoalEntity::class,
        CampaignEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        @Volatile
        private var INSTANCE: LedgerDatabase? = null

        fun getInstance(context: Context): LedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LedgerDatabase::class.java,
                    "sothuchi_ledger.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
