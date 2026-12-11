package com.nikhil914.cashback.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CardDao {
    @Query("SELECT * FROM user_card ORDER BY isActive DESC, bank, nickname")
    fun observeAll(): Flow<List<UserCardEntity>>

    @Query("SELECT * FROM user_card")
    suspend fun all(): List<UserCardEntity>

    @Query("SELECT * FROM user_card WHERE id = :id")
    suspend fun byId(id: Long): UserCardEntity?

    @Query("SELECT * FROM user_card WHERE id = :id")
    fun observe(id: Long): Flow<UserCardEntity?>

    @Query("SELECT * FROM user_card WHERE bank = :bank COLLATE NOCASE AND last4 = :last4 LIMIT 1")
    suspend fun byBankLast4(bank: String, last4: String): UserCardEntity?

    @Query("SELECT * FROM user_card WHERE bank = :bank COLLATE NOCASE AND isActive = 1")
    suspend fun byBank(bank: String): List<UserCardEntity>

    /**
     * Sets aside cards found in messages when nothing about them (spend, payment or statement) is newer
     * than [before]. Cards the user added or set active themselves are left alone.
     */
    @Query(
        "UPDATE user_card SET isActive = 0, autoStatus = 'STALE' WHERE detectedFromSms = 1 AND isActive = 1 AND autoStatus IS NULL AND " +
            "MAX(COALESCE((SELECT MAX(timestamp) FROM txn WHERE txn.userCardId = user_card.id), 0), " +
            "COALESCE((SELECT MAX(date) FROM payment WHERE payment.userCardId = user_card.id), 0), " +
            "COALESCE((SELECT MAX(createdAt) FROM statement WHERE statement.userCardId = user_card.id), 0)) BETWEEN 1 AND :before",
    )
    suspend fun setAsideStale(before: Long): Int

    @Insert
    suspend fun insert(card: UserCardEntity): Long

    @Update
    suspend fun update(card: UserCardEntity)

    @Delete
    suspend fun delete(card: UserCardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<UserCardEntity>)

    @Query("DELETE FROM user_card")
    suspend fun clear()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM txn ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM txn WHERE timestamp >= :from AND timestamp < :to ORDER BY timestamp")
    suspend fun between(from: Long, to: Long): List<TransactionEntity>

    @Query("SELECT * FROM txn WHERE timestamp >= :from AND timestamp < :to ORDER BY timestamp")
    fun observeBetween(from: Long, to: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM txn WHERE userCardId = :cardId AND timestamp >= :from ORDER BY timestamp")
    suspend fun forCardSince(cardId: Long, from: Long): List<TransactionEntity>

    @Query("SELECT * FROM txn WHERE id = :id")
    suspend fun byId(id: Long): TransactionEntity?

    @Query("SELECT COUNT(*) FROM txn WHERE needsReview = 1")
    fun observeReviewCount(): Flow<Int>

    @Query("SELECT * FROM txn WHERE merchantName = :name")
    suspend fun byMerchant(name: String): List<TransactionEntity>

    @Query("UPDATE txn SET category = :category WHERE merchantName = :name")
    suspend fun recategorise(name: String, category: String)

    @Query("SELECT COUNT(*) FROM txn WHERE rawTextHash = :hash")
    suspend fun countByHash(hash: String): Int

    /** Spends in a time window that came from a different sender or app than [sender], for cross-channel duplicates. */
    @Query(
        "SELECT t.* FROM txn t JOIN raw_message r ON r.hash = t.rawTextHash " +
            "WHERE t.timestamp >= :from AND t.timestamp <= :to AND r.sender != :sender AND t.type != 'PAYMENT'",
    )
    suspend fun fromOtherSenders(from: Long, to: Long, sender: String): List<TransactionEntity>

    @Insert
    suspend fun insert(t: TransactionEntity): Long

    @Update
    suspend fun update(t: TransactionEntity)

    @Delete
    suspend fun delete(t: TransactionEntity)

    @Query("SELECT * FROM txn")
    suspend fun all(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<TransactionEntity>)

    @Query("DELETE FROM txn")
    suspend fun clear()
}

@Dao
interface BillDao {
    @Query("SELECT * FROM statement WHERE userCardId = :cardId ORDER BY COALESCE(statementDate, createdAt / 86400000) DESC, createdAt DESC LIMIT 1")
    suspend fun latestStatement(cardId: Long): StatementEntity?

    @Query("SELECT * FROM statement ORDER BY createdAt DESC")
    fun observeStatements(): Flow<List<StatementEntity>>

    @Insert
    suspend fun insertStatement(s: StatementEntity): Long

    @Query("SELECT * FROM payment WHERE userCardId = :cardId AND date >= :from ORDER BY date")
    suspend fun paymentsSince(cardId: Long, from: Long): List<PaymentEntity>

    @Query("SELECT * FROM payment ORDER BY date DESC")
    fun observePayments(): Flow<List<PaymentEntity>>

    @Query("SELECT COUNT(*) FROM payment WHERE userCardId = :cardId AND amountFils = :amountFils AND date BETWEEN :from AND :to")
    suspend fun countSimilarPayments(cardId: Long, amountFils: Long, from: Long, to: Long): Int

    @Insert
    suspend fun insertPayment(p: PaymentEntity): Long

    @Update
    suspend fun updatePayment(p: PaymentEntity)

    @Delete
    suspend fun deletePayment(p: PaymentEntity)

    @Query("SELECT * FROM cashback_posted WHERE userCardId = :cardId AND periodStart = :periodStart")
    suspend fun posted(cardId: Long, periodStart: Long): CashbackPostedEntity?

    @Query("SELECT * FROM cashback_posted")
    fun observePosted(): Flow<List<CashbackPostedEntity>>

    @Upsert
    suspend fun upsertPosted(p: CashbackPostedEntity)

    @Query("SELECT * FROM statement") suspend fun allStatements(): List<StatementEntity>
    @Query("SELECT * FROM payment") suspend fun allPayments(): List<PaymentEntity>
    @Query("SELECT * FROM cashback_posted") suspend fun allPosted(): List<CashbackPostedEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertStatements(items: List<StatementEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPayments(items: List<PaymentEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPosted(items: List<CashbackPostedEntity>)
    @Query("DELETE FROM statement") suspend fun clearStatements()
    @Query("DELETE FROM payment") suspend fun clearPayments()
    @Query("DELETE FROM cashback_posted") suspend fun clearPosted()
}

@Dao
interface OfferDao {
    @Query("SELECT * FROM offer WHERE dismissed = 0 AND (endDate IS NULL OR endDate >= :today) ORDER BY CASE WHEN endDate IS NULL THEN 1 ELSE 0 END, endDate")
    fun observeActive(today: Long): Flow<List<OfferEntity>>

    @Query("SELECT * FROM offer WHERE dismissed = 0 AND (endDate IS NULL OR endDate >= :today)")
    suspend fun active(today: Long): List<OfferEntity>

    @Query("SELECT * FROM offer WHERE dedupKey = :key")
    suspend fun byKey(key: String): OfferEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(o: OfferEntity): Long

    @Update
    suspend fun update(o: OfferEntity)

    @Query("UPDATE offer SET dismissed = 1 WHERE endDate IS NOT NULL AND endDate < :today")
    suspend fun expire(today: Long): Int

    @Query("SELECT * FROM offer") suspend fun all(): List<OfferEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(items: List<OfferEntity>)
    @Query("DELETE FROM offer") suspend fun clear()
}

@Dao
interface MiscDao {
    @Query("SELECT * FROM merchant_override")
    suspend fun overrides(): List<MerchantOverrideEntity>

    @Upsert
    suspend fun upsertOverride(o: MerchantOverrideEntity)

    @Query("SELECT * FROM user_template")
    suspend fun templates(): List<UserTemplateEntity>

    @Insert
    suspend fun insertTemplate(t: UserTemplateEntity): Long

    @Query("SELECT COUNT(*) FROM raw_message WHERE hash = :hash")
    suspend fun rawExists(hash: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRaw(m: RawMessageEntity): Long

    @Query("UPDATE raw_message SET body = NULL WHERE receivedAt < :before AND body IS NOT NULL")
    suspend fun clearOldBodies(before: Long): Int

    @Query("SELECT * FROM raw_message WHERE parsedStatus = 'REVIEW' AND body IS NOT NULL ORDER BY receivedAt DESC")
    fun observeReview(): Flow<List<RawMessageEntity>>

    @Query("SELECT MAX(receivedAt) FROM raw_message WHERE source = 'SMS'")
    suspend fun lastSmsReceivedAt(): Long?

    @Insert
    suspend fun insertWake(e: WakeEventEntity)

    @Query("DELETE FROM wake_event WHERE id NOT IN (SELECT id FROM wake_event ORDER BY at DESC LIMIT 50)")
    suspend fun pruneWakes()

    @Query("SELECT * FROM wake_event ORDER BY at DESC LIMIT 50")
    fun observeWakes(): Flow<List<WakeEventEntity>>

    @Query("SELECT * FROM rule_override")
    suspend fun ruleOverrides(): List<RuleOverrideEntity>

    @Query("SELECT * FROM rule_override")
    fun observeRuleOverrides(): Flow<List<RuleOverrideEntity>>

    @Upsert
    suspend fun upsertRuleOverride(o: RuleOverrideEntity)

    @Query("DELETE FROM rule_override WHERE catalogCardId = :id")
    suspend fun deleteRuleOverride(id: String)

    @Query("SELECT * FROM ai_label")
    suspend fun aiLabels(): List<AiLabelEntity>

    @Upsert
    suspend fun upsertAiLabels(items: List<AiLabelEntity>)

    @Query("SELECT merchantName AS name, category, COUNT(*) AS n FROM txn WHERE merchantName IS NOT NULL AND category != 'OTHER' AND needsReview = 0 AND excluded = 0 GROUP BY merchantName, category")
    suspend fun merchantCategoryCounts(): List<MerchantCategoryCount>

    @Query("SELECT merchantName FROM txn WHERE merchantName IS NOT NULL AND category = 'OTHER' AND type = 'PURCHASE' AND merchantName NOT IN (SELECT normalisedName FROM merchant_override) AND merchantName NOT IN (SELECT normalisedName FROM ai_label) GROUP BY merchantName ORDER BY MAX(timestamp) DESC LIMIT :limit")
    suspend fun uncategorisedMerchants(limit: Int): List<String>

    @Query("UPDATE txn SET category = :category WHERE merchantName = :name AND category = 'OTHER'")
    suspend fun fillCategory(name: String, category: String)

    @Query("SELECT * FROM raw_message WHERE parsedStatus IN ('IGNORED', 'REVIEW') AND body IS NOT NULL AND receivedAt > :since ORDER BY receivedAt DESC LIMIT :limit")
    suspend fun unparsedSince(since: Long, limit: Int): List<RawMessageEntity>

    @Query("UPDATE raw_message SET parsedStatus = :status WHERE id = :id")
    suspend fun setRawStatus(id: Long, status: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertOverrides(items: List<MerchantOverrideEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTemplates(items: List<UserTemplateEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertRuleOverrides(items: List<RuleOverrideEntity>)
    @Query("DELETE FROM merchant_override") suspend fun clearOverrides()
    @Query("DELETE FROM user_template") suspend fun clearTemplates()
    @Query("DELETE FROM rule_override") suspend fun clearRuleOverrides()
}

data class MerchantCategoryCount(val name: String, val category: String, val n: Int)
