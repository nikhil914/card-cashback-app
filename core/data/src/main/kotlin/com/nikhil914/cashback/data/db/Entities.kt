package com.nikhil914.cashback.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/** Amounts are stored in fils (1/100 AED). Dates without time are epoch days; instants are epoch millis. */
@Serializable
@Entity(tableName = "user_card", indices = [Index("bank", "last4")])
data class UserCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val catalogCardId: String? = null,
    val bank: String,
    val nickname: String,
    val last4: String? = null,
    val creditLimitFils: Long? = null,
    val statementDay: Int? = null,
    val dueDay: Int? = null,
    /** Comma-separated Category names, for chosen-category cards. */
    val chosenCategories: String = "",
    val isActive: Boolean = true,
    val colour: Int = 0,
    val availableFils: Long? = null,
    val availableAt: Long? = null,
    /** Manual override of the current balance; cleared by the next statement message. */
    val manualBalanceFils: Long? = null,
    val manualAmountToPayFils: Long? = null,
    val manualMinDueFils: Long? = null,
    val manualDueDate: Long? = null,
    val manualSetAt: Long? = null,
    val detectedFromSms: Boolean = false,
    val notificationPackage: String? = null,
    /**
     * Why the app changed [isActive] on its own: CLOSED (bank said so) or STALE (no message for a year).
     * MANUAL once the user sets it, so the app leaves it alone. Null while the app has not touched it.
     */
    val autoStatus: String? = null,
    /** When the bank message about closing the card arrived. */
    val closedAt: Long? = null,
)

@Serializable
@Entity(
    tableName = "txn",
    indices = [Index("userCardId", "timestamp"), Index("merchantName"), Index("rawTextHash")],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userCardId: Long? = null,
    val amountFils: Long,
    val currency: String = "AED",
    /** Original amount in [currency], as text to keep exact decimals. */
    val originalAmount: String? = null,
    /** SMS, LIMIT_DELTA, ESTIMATE, STATEMENT or MANUAL. */
    val amountAedSource: String = "SMS",
    val merchantRaw: String? = null,
    val merchantName: String? = null,
    val category: String = "OTHER",
    val region: String = "LOCAL",
    val timestamp: Long,
    /** SMS, NOTIFICATION, MANUAL or STATEMENT. */
    val source: String,
    val rawTextHash: String? = null,
    /** PURCHASE, REFUND, AUTH_HOLD, PAYMENT or FEE. */
    val type: String = "PURCHASE",
    val confirmed: Boolean = true,
    val excluded: Boolean = false,
    val needsReview: Boolean = false,
    val note: String? = null,
)

@Serializable
@Entity(tableName = "merchant_override")
data class MerchantOverrideEntity(
    @PrimaryKey val normalisedName: String,
    val category: String,
    val mcc: Int? = null,
)

@Serializable
@Entity(tableName = "statement", indices = [Index("userCardId", "statementDate")])
data class StatementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userCardId: Long,
    val statementDate: Long?,
    val dueDate: Long?,
    val totalDueFils: Long,
    val minDueFils: Long?,
    val source: String,
    val createdAt: Long,
)

@Serializable
@Entity(tableName = "payment", indices = [Index("userCardId", "date")])
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userCardId: Long,
    val amountFils: Long,
    val date: Long,
    val channel: String? = null,
    /** SMS, LIMIT_DELTA or MANUAL. */
    val source: String,
    val confirmed: Boolean = true,
)

@Serializable
@Entity(tableName = "cashback_posted", indices = [Index(value = ["userCardId", "periodStart"], unique = true)])
data class CashbackPostedEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userCardId: Long,
    val periodStart: Long,
    val amountFils: Long,
)

@Serializable
@Entity(tableName = "offer", indices = [Index(value = ["dedupKey"], unique = true), Index("endDate")])
data class OfferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String,
    val merchant: String?,
    val offerType: String,
    val value: String?,
    val cardOrBank: String?,
    val promoCode: String?,
    val minSpendFils: Long?,
    val startDate: Long,
    val endDate: Long?,
    val rawText: String,
    val linkedUserCardId: Long? = null,
    val dismissed: Boolean = false,
    val dedupKey: String,
)

@Serializable
@Entity(tableName = "user_template")
data class UserTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String,
    val json: String,
)

@Serializable
@Entity(tableName = "raw_message", indices = [Index(value = ["hash"], unique = true), Index("receivedAt")])
data class RawMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hash: String,
    val sender: String,
    val body: String?,
    val receivedAt: Long,
    /** PARSED, OFFER, REVIEW, IGNORED, CLOSURE or DUPLICATE (the same spend came from another sender). */
    val parsedStatus: String,
    val source: String,
)

@Serializable
@Entity(tableName = "wake_event", indices = [Index("at")])
data class WakeEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val at: Long,
    val detail: String,
    val durationMs: Long = 0,
)

/** User-confirmed or edited rules for a catalog card. */
@Serializable
@Entity(tableName = "rule_override")
data class RuleOverrideEntity(
    @PrimaryKey val catalogCardId: String,
    val ruleJson: String,
    val status: String,
    val updatedAt: Long,
)

/** A category a model gave a merchant. User corrections in merchant_override always win over it. */
@Serializable
@Entity(tableName = "ai_label")
data class AiLabelEntity(
    @PrimaryKey val normalisedName: String,
    val category: String,
    /** NANO or CLOUD. */
    val source: String,
    val createdAt: Long,
)
