package com.nikhil914.cashback.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserCardEntity::class, TransactionEntity::class, MerchantOverrideEntity::class, StatementEntity::class,
        PaymentEntity::class, CashbackPostedEntity::class, OfferEntity::class, UserTemplateEntity::class,
        RawMessageEntity::class, WakeEventEntity::class, RuleOverrideEntity::class, AiLabelEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun cards(): CardDao
    abstract fun transactions(): TransactionDao
    abstract fun bills(): BillDao
    abstract fun offers(): OfferDao
    abstract fun misc(): MiscDao
}

/** Adds the model label table without touching existing data. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `ai_label` (`normalisedName` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                "`source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`normalisedName`))",
        )
    }
}

/** Adds why and when a card was closed or set aside. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `user_card` ADD COLUMN `autoStatus` TEXT")
        db.execSQL("ALTER TABLE `user_card` ADD COLUMN `closedAt` INTEGER")
    }
}
