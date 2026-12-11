package com.nikhil914.cashback.data.repo

import androidx.room.withTransaction
import com.nikhil914.cashback.data.db.AppDatabase
import com.nikhil914.cashback.data.db.OfferEntity
import com.nikhil914.cashback.data.db.PaymentEntity
import com.nikhil914.cashback.data.db.RawMessageEntity
import com.nikhil914.cashback.data.db.StatementEntity
import com.nikhil914.cashback.data.db.TransactionEntity
import com.nikhil914.cashback.data.db.UserCardEntity
import com.nikhil914.cashback.engine.Fx
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.Periods
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.parser.Banks
import com.nikhil914.cashback.parser.CardClosure
import com.nikhil914.cashback.parser.ClosureNotice
import com.nikhil914.cashback.parser.GenericCandidate
import com.nikhil914.cashback.parser.GenericExtractor
import com.nikhil914.cashback.parser.Merchants
import com.nikhil914.cashback.parser.MessageType
import com.nikhil914.cashback.parser.OfferParser
import com.nikhil914.cashback.parser.ParsedMessage
import com.nikhil914.cashback.parser.SmsParser
import com.nikhil914.cashback.parser.Templates
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.math.BigDecimal
import java.security.MessageDigest
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** What a model read from one message. */
sealed interface AiRead {
    data class Spend(
        val amount: BigDecimal,
        val currency: String,
        val merchant: String?,
        val last4: String?,
        val refund: Boolean,
    ) : AiRead

    data class Offer(
        val merchant: String?,
        /** CASHBACK, PERCENT_OFF or FIXED, as the offer parser uses. */
        val type: String,
        val value: String?,
        val bank: String?,
        val promoCode: String?,
        val minSpendAed: BigDecimal?,
        val endDate: java.time.LocalDate?,
    ) : AiRead

    data object Nothing : AiRead
}

enum class IngestResult { DUPLICATE, TRANSACTION, PAYMENT, STATEMENT, OFFER, REVIEW, CLOSED, IGNORED }

/** Emits whenever captured data changes, so the widget and alerts can refresh without polling. */
@Singleton
class ChangeBus @Inject constructor() {
    private val _changes = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val changes: SharedFlow<String> = _changes.asSharedFlow()
    fun notify(what: String) {
        _changes.tryEmit(what)
    }
}

/**
 * Turns one bank SMS or notification into transactions, payments, statements or offers.
 * Safe to call more than once for the same message: duplicates are dropped by hash.
 */
@Singleton
class Ingest @Inject constructor(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val bus: ChangeBus,
    private val brain: CategoryBrain,
) {
    private val lock = Mutex()
    @Volatile private var parser: SmsParser? = null

    suspend fun reloadTemplates() {
        val extra = db.misc().templates().mapNotNull { runCatching { Templates.decode("[${it.json}]").first() }.getOrNull() }
        parser = SmsParser.bundled(extra)
    }

    fun reloadOverrides() {
        brain.invalidate()
    }

    private suspend fun parser(): SmsParser = parser ?: run { reloadTemplates(); parser!! }

    fun hash(sender: String, body: String, receivedAt: Long): String {
        val minute = receivedAt / 60_000
        val bytes = MessageDigest.getInstance("SHA-256").digest("$sender\u0000$body\u0000$minute".toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    suspend fun ingest(
        sender: String,
        body: String,
        receivedAt: Long,
        fromNotification: Boolean,
        notify: Boolean = true,
    ): IngestResult = lock.withLock {
        val h = hash(sender, body, receivedAt)
        if (db.misc().rawExists(h) > 0) return IngestResult.DUPLICATE
        val source = if (fromNotification) "NOTIFICATION" else "SMS"
        val at = Instant.ofEpochMilli(receivedAt)
        // AD- senders only send promotions. Bank senders send alerts too, so closures and spends are checked first.
        val adSender = sender.uppercase().startsWith("AD-")
        val closure = if (adSender) null else CardClosure.detect(body, sender)
        val parsed = if (closure != null) null else parser().parse(body, at, fromNotification)
        val generic = if (closure != null || parsed != null || adSender) null else GenericExtractor.extract(body)?.takeIf { !it.looksLikePayment }
        val result = db.withTransaction {
            val r = when {
                closure != null -> closeCard(closure, sender, receivedAt)
                parsed != null -> store(parsed, h, source, sender, receivedAt)
                generic != null -> storeGeneric(generic, sender, receivedAt, h, source)
                isPromo(sender) -> storeOffer(sender, body, at)
                else -> IngestResult.IGNORED
            }
            val status = when (r) {
                IngestResult.OFFER -> "OFFER"
                IngestResult.REVIEW -> "REVIEW"
                IngestResult.IGNORED -> "IGNORED"
                IngestResult.CLOSED -> "CLOSURE"
                IngestResult.DUPLICATE -> "DUPLICATE"
                else -> "PARSED"
            }
            db.misc().insertRaw(RawMessageEntity(0, h, sender, body, receivedAt, status, source))
            r
        }
        if (notify && result != IngestResult.IGNORED) bus.notify(result.name)
        result
    }

    /**
     * Stores what a model read from a message the templates could not parse. The spend is left for the
     * user to confirm, so a misread never changes cashback totals on its own.
     */
    suspend fun storeAiRead(raw: RawMessageEntity, read: AiRead): IngestResult = lock.withLock {
        db.withTransaction {
            val r = when (read) {
                is AiRead.Spend -> {
                    if (db.transactions().countByHash(raw.hash) > 0) return@withTransaction IngestResult.DUPLICATE
                    val card = read.last4?.let { l4 -> db.cards().all().firstOrNull { it.last4 == l4 } }
                    val n = read.merchant?.let(Merchants::normalise)
                    val cur = read.currency.uppercase()
                    val aed = if (cur == "AED") read.amount else Fx.toAedEstimate(read.amount, cur) ?: read.amount
                    db.transactions().insert(
                        TransactionEntity(
                            userCardId = card?.id, amountFils = Money.toFils(if (read.refund) aed.negate() else aed), currency = cur,
                            originalAmount = read.amount.toPlainString(), amountAedSource = if (cur == "AED") "SMS" else "ESTIMATE",
                            merchantRaw = read.merchant, merchantName = n?.name,
                            category = n?.let { brain.categoryFor(it.name).name } ?: Category.OTHER.name,
                            region = Merchants.region(cur, n?.countryCode).name, timestamp = raw.receivedAt, source = raw.source,
                            rawTextHash = raw.hash, type = if (read.refund) "REFUND" else "PURCHASE", confirmed = false,
                            needsReview = true, note = "Read by on-device AI from ${raw.sender}",
                        ),
                    )
                    IngestResult.REVIEW
                }
                is AiRead.Offer -> {
                    val at = Instant.ofEpochMilli(raw.receivedAt)
                    val key = "ai:" + raw.hash
                    if (db.offers().byKey(key) == null) {
                        val bank = read.bank?.let(::normaliseBank)
                        db.offers().insert(
                            OfferEntity(
                                sender = raw.sender, merchant = read.merchant, offerType = read.type, value = read.value,
                                cardOrBank = bank, promoCode = read.promoCode, minSpendFils = read.minSpendAed?.let(Money::toFils),
                                startDate = Periods.localDate(at).toEpochDay(), endDate = read.endDate?.toEpochDay(),
                                rawText = raw.body.orEmpty(), linkedUserCardId = bank?.let { db.cards().byBank(it).firstOrNull()?.id },
                                dedupKey = key,
                            ),
                        )
                    }
                    IngestResult.OFFER
                }
                AiRead.Nothing -> IngestResult.IGNORED
            }
            db.misc().setRawStatus(raw.id, if (r == IngestResult.IGNORED) "AI_IGNORED" else "AI_" + r.name)
            r
        }.also { if (it != IngestResult.IGNORED) bus.notify(it.name) }
    }

    suspend fun senderAllowlist(): Set<String> = settings.current().senderAllowlist

    private suspend fun isPromo(sender: String): Boolean =
        Banks.isKnownSender(sender) || OfferParser.isPromoSender(sender, senderAllowlist())

    private suspend fun storeOffer(sender: String, body: String, at: Instant): IngestResult {
        val o = OfferParser.parse(sender, body, at) ?: return IngestResult.IGNORED
        if (db.offers().byKey(o.dedupKey) != null) return IngestResult.OFFER
        val linked = o.cardOrBank?.let { bank -> db.cards().byBank(normaliseBank(bank)).firstOrNull()?.id }
        db.offers().insert(
            OfferEntity(
                sender = sender, merchant = o.merchant, offerType = o.type.name, value = o.value?.toPlainString(),
                cardOrBank = o.cardOrBank?.let(::normaliseBank), promoCode = o.promoCode,
                minSpendFils = o.minSpendAed?.let(Money::toFils), startDate = Periods.localDate(at).toEpochDay(),
                endDate = o.endDate?.toEpochDay(), rawText = body, linkedUserCardId = linked, dedupKey = o.dedupKey,
            ),
        )
        return IngestResult.OFFER
    }

    private suspend fun storeGeneric(c: GenericCandidate, sender: String, receivedAt: Long, h: String, source: String): IngestResult {
        if (receivedAt < System.currentTimeMillis() - YEAR_MS) return IngestResult.IGNORED
        val card = c.last4?.let { l4 -> db.cards().all().firstOrNull { it.last4 == l4 } }
        if (seenElsewhere(sender, c.currency, c.amount, card?.id, receivedAt, receivedAt) != null) return IngestResult.DUPLICATE
        val n = c.merchant?.let(Merchants::normalise)
        val amountAed = if (c.currency == "AED") c.amount else Fx.toAedEstimate(c.amount, c.currency) ?: c.amount
        db.transactions().insert(
            TransactionEntity(
                userCardId = card?.id, amountFils = Money.toFils(amountAed), currency = c.currency,
                originalAmount = c.amount.toPlainString(), amountAedSource = if (c.currency == "AED") "SMS" else "ESTIMATE",
                merchantRaw = c.merchant, merchantName = n?.name,
                category = n?.let { brain.categoryFor(it.name).name } ?: Category.OTHER.name,
                region = Merchants.region(c.currency, n?.countryCode).name, timestamp = receivedAt, source = source,
                rawTextHash = h, type = if (c.looksLikeRefund) "REFUND" else "PURCHASE", confirmed = false, needsReview = true,
                note = "From $sender",
            ),
        )
        return IngestResult.REVIEW
    }

    private suspend fun store(p: ParsedMessage, h: String, source: String, sender: String, receivedAt: Long): IngestResult {
        val card = findOrCreateCard(p, sender)
        if (card == null && p.timestamp.toEpochMilli() < System.currentTimeMillis() - YEAR_MS) return IngestResult.IGNORED
        return when (p.type) {
            MessageType.PURCHASE, MessageType.AUTH_HOLD, MessageType.REFUND -> {
                val amount = p.amount ?: return IngestResult.IGNORED
                val twin = seenElsewhere(sender, p.currency, amount, card?.id, p.timestamp.toEpochMilli(), receivedAt)
                // A bank template reading beats an unconfirmed guess from a wallet or unknown app: replace it.
                if (twin != null && !(twin.needsReview && !twin.confirmed)) return IngestResult.DUPLICATE
                twin?.let { db.transactions().delete(it) }
                storeTransaction(p, card, h, source)
            }
            MessageType.PAYMENT -> {
                if (card == null) return IngestResult.REVIEW
                val amount = p.amount ?: return IngestResult.IGNORED
                db.bills().insertPayment(
                    PaymentEntity(userCardId = card.id, amountFils = Money.toFils(amount), date = p.timestamp.toEpochMilli(), channel = p.channel, source = "SMS"),
                )
                p.available?.let { updateAvailable(card, it, p.timestamp.toEpochMilli()) }
                IngestResult.PAYMENT
            }
            MessageType.STATEMENT -> {
                if (card == null) return IngestResult.REVIEW
                val total = p.totalDue ?: return IngestResult.IGNORED
                db.bills().insertStatement(
                    StatementEntity(
                        userCardId = card.id, statementDate = p.statementDate?.toEpochDay(), dueDate = p.dueDate?.toEpochDay(),
                        totalDueFils = Money.toFils(total), minDueFils = p.minDue?.let(Money::toFils), source = source,
                        createdAt = p.timestamp.toEpochMilli(),
                    ),
                )
                // A statement message replaces manual bill values and fills in missing days.
                db.cards().update(
                    card.copy(
                        statementDay = card.statementDay ?: p.statementDate?.dayOfMonth,
                        dueDay = card.dueDay ?: p.dueDate?.dayOfMonth,
                        manualAmountToPayFils = null, manualMinDueFils = null, manualDueDate = null, manualBalanceFils = null,
                    ),
                )
                IngestResult.STATEMENT
            }
        }
    }

    private suspend fun storeTransaction(p: ParsedMessage, card: UserCardEntity?, h: String, source: String): IngestResult {
        val amount = p.amount ?: return IngestResult.IGNORED
        val at = p.timestamp.toEpochMilli()
        var amountAed = amount
        var amountSource = "SMS"
        if (p.currency != "AED") {
            val prev = card?.availableFils?.let(Money::fromFils)
            val delta = if (prev != null && p.available != null) prev - p.available!! else null
            val estimate = Fx.toAedEstimate(amount, p.currency)
            val plausible = delta != null && delta.signum() > 0 &&
                (estimate == null || (delta >= estimate.multiply(BigDecimal("0.7")) && delta <= estimate.multiply(BigDecimal("1.3"))))
            when {
                plausible -> { amountAed = delta!!; amountSource = "LIMIT_DELTA" }
                estimate != null -> { amountAed = estimate; amountSource = "ESTIMATE" }
                else -> { amountSource = "ESTIMATE" }
            }
        } else if (card != null && p.available != null && card.availableFils != null && p.type == MessageType.PURCHASE) {
            detectPayment(card, amountAed, p.available!!, at)
        }
        val n = p.merchant?.let(Merchants::normalise)
        val category = n?.let { brain.categoryFor(it.name) } ?: Category.OTHER
        db.transactions().insert(
            TransactionEntity(
                userCardId = card?.id, amountFils = Money.toFils(if (p.type == MessageType.REFUND) amountAed.negate() else amountAed),
                currency = p.currency, originalAmount = amount.toPlainString(), amountAedSource = amountSource,
                merchantRaw = p.merchant, merchantName = n?.name, category = category.name,
                region = Merchants.region(p.currency, n?.countryCode).name, timestamp = at, source = source, rawTextHash = h,
                type = p.type.name, confirmed = card != null, needsReview = card == null,
            ),
        )
        p.available?.let { if (card != null) updateAvailable(card, it, at) }
        return if (card == null) IngestResult.REVIEW else IngestResult.TRANSACTION
    }

    /**
     * The same spend if it already came in from another sender or app, such as the bank's SMS and its app
     * alert, or a wallet app's alert. Same currency and amount, a matching or unknown card, and within
     * [DUPLICATE_WINDOW_MS] of the message's time or its receive time.
     */
    private suspend fun seenElsewhere(sender: String, currency: String, amount: BigDecimal, cardId: Long?, at: Long, receivedAt: Long): TransactionEntity? {
        val from = minOf(at, receivedAt) - DUPLICATE_WINDOW_MS
        val to = maxOf(at, receivedAt) + DUPLICATE_WINDOW_MS
        return db.transactions().fromOtherSenders(from, to, sender).firstOrNull { t ->
            t.currency.equals(currency, ignoreCase = true) &&
                t.originalAmount?.toBigDecimalOrNull()?.abs()?.compareTo(amount.abs()) == 0 &&
                (cardId == null || t.userCardId == null || t.userCardId == cardId)
        }
    }

    /** A higher available limit than the purchase explains means a payment we were not told about. */
    private suspend fun detectPayment(card: UserCardEntity, purchase: BigDecimal, available: BigDecimal, at: Long) {
        val prev = Money.fromFils(card.availableFils ?: return)
        val gap = available - (prev - purchase)
        if (gap >= BigDecimal(10)) {
            db.bills().insertPayment(
                PaymentEntity(userCardId = card.id, amountFils = Money.toFils(gap), date = at, channel = "limit rise", source = "LIMIT_DELTA", confirmed = false),
            )
        }
    }

    private suspend fun updateAvailable(card: UserCardEntity, available: BigDecimal, at: Long) {
        val fresh = db.cards().byId(card.id) ?: return
        if (fresh.availableAt != null && fresh.availableAt > at) return
        db.cards().update(fresh.copy(availableFils = Money.toFils(available), availableAt = at))
    }

    /**
     * Marks the card a closure message is about as inactive. With no last four digits, only a bank's
     * single active card is closed. Returns IGNORED when no card fits.
     */
    private suspend fun closeCard(n: ClosureNotice, sender: String, receivedAt: Long): IngestResult {
        val bank = (n.bank ?: Banks.fromSender(sender))?.let(::normaliseBank)
        val card = when {
            n.last4 != null && bank != null -> db.cards().byBankLast4(bank, n.last4!!)
            n.last4 != null -> db.cards().all().filter { it.last4 == n.last4 }.singleOrNull()
            bank != null -> db.cards().byBank(bank).singleOrNull()
            else -> null
        } ?: return IngestResult.IGNORED
        if (card.closedAt != null && card.closedAt >= receivedAt) return IngestResult.CLOSED
        db.cards().update(card.copy(isActive = false, autoStatus = "CLOSED", closedAt = receivedAt))
        return IngestResult.CLOSED
    }

    private suspend fun findOrCreateCard(p: ParsedMessage, sender: String): UserCardEntity? {
        val bank = normaliseBank(p.bank)
        val last4 = p.last4
        val at = p.timestamp.toEpochMilli()
        val recent = at > System.currentTimeMillis() - YEAR_MS
        if (last4 != null) {
            db.cards().byBankLast4(bank, last4)?.let { return revive(it, at) }
            // Messages older than a year fill in history for known cards but add no new ones.
            if (!recent) return null
            val id = db.cards().insert(
                UserCardEntity(bank = bank, nickname = "$bank ••$last4", last4 = last4, detectedFromSms = true, isActive = true),
            )
            return db.cards().byId(id)
        }
        val atBank = db.cards().byBank(bank)
        atBank.firstOrNull { it.notificationPackage == sender }?.let { return it }
        if (atBank.isEmpty()) {
            if (!recent) return null
            val id = db.cards().insert(
                UserCardEntity(
                    bank = bank, nickname = bank, detectedFromSms = true,
                    notificationPackage = sender.takeIf { p.fromNotification },
                ),
            )
            return db.cards().byId(id)
        }
        return atBank.singleOrNull()
    }

    /** A card set aside for being quiet comes back when a new message about it arrives. */
    private suspend fun revive(card: UserCardEntity, at: Long): UserCardEntity {
        if (card.isActive || card.autoStatus != "STALE" || at < System.currentTimeMillis() - YEAR_MS) return card
        val back = card.copy(isActive = true, autoStatus = null)
        db.cards().update(back)
        return back
    }

    /** Sets aside cards found in messages that have had no message for a year. */
    suspend fun setAsideStaleCards(): Int {
        val n = db.cards().setAsideStale(System.currentTimeMillis() - YEAR_MS)
        if (n > 0) bus.notify("CARD")
        return n
    }

    companion object {
        const val YEAR_MS = 365L * 86_400_000
        const val DUPLICATE_WINDOW_MS = 30L * 60_000

        fun normaliseBank(raw: String): String = when (raw.uppercase().replace(" ", "")) {
            "ENBD", "EMIRATESNBD" -> "Emirates NBD"
            "RAKBANK", "RAK" -> "RAKBANK"
            "ALHILAL", "ALHILALBANK", "AHB" -> "Al Hilal"
            "FAB" -> "FAB"
            "ADCB" -> "ADCB"
            else -> raw
        }
    }
}
