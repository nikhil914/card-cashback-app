package com.nikhil914.cashback.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserCardEntity::class, TransactionEntity::class, MerchantOverrideEntity::class, StatementEntity::class,
        PaymentEntity::class, CashbackPostedEntity::class, OfferEntity::class, UserTemplateEntity::class,
        RawMessageEntity::class, WakeEventEntity::class, RuleOverrideEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun cards(): CardDao
    abstract fun transactions(): TransactionDao
    abstract fun bills(): BillDao
    abstract fun offers(): OfferDao
    abstract fun misc(): MiscDao
}
