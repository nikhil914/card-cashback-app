package com.nikhil914.cashback.data.repo

import com.nikhil914.cashback.data.db.AppDatabase
import com.nikhil914.cashback.data.db.OfferEntity
import com.nikhil914.cashback.data.db.StatementEntity
import com.nikhil914.cashback.data.db.TransactionEntity
import com.nikhil914.cashback.data.db.UserCardEntity
import com.nikhil914.cashback.engine.BillInput
import com.nikhil914.cashback.engine.BillStatus
import com.nikhil914.cashback.engine.Bills
import com.nikhil914.cashback.engine.CardContext
import com.nikhil914.cashback.engine.CashbackEngine
import com.nikhil914.cashback.engine.DUBAI
import com.nikhil914.cashback.engine.HeldCard
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.MonthTracker
import com.nikhil914.cashback.engine.OfferBonus
import com.nikhil914.cashback.engine.PeriodRange
import com.nikhil914.cashback.engine.PeriodTotals
import com.nikhil914.cashback.engine.Periods
import com.nikhil914.cashback.engine.Spend
import com.nikhil914.cashback.engine.Trackers
import com.nikhil914.cashback.engine.model.CatalogCard
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.MeasuredIn
import com.nikhil914.cashback.engine.model.Period
import com.nikhil914.cashback.engine.model.Region
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

data class CardView(
    val entity: UserCardEntity,
    val catalogCard: CatalogCard?,
    /** Rules verified (by the catalog or the user) and card active: used for advice. */
    val usable: Boolean,
    val held: HeldCard?,
    val tracker: MonthTracker?,
    val period: PeriodRange,
    val spendThisPeriod: BigDecimal,
    val bill: BillStatus,
    val latestStatement: StatementEntity?,
    val balance: BigDecimal?,
    val nextStatementDate: LocalDate?,
) {
    val name: String get() = entity.nickname
}

data class PortfolioSnapshot(
    val today: LocalDate,
    val period: PeriodRange,
    val cards: List<CardView>,
    val offers: List<OfferBonus>,
) {
    val usableHeld: List<HeldCard> get() = cards.mapNotNull { it.held.takeIf { _ -> it.usable } }
    val totalEarned: BigDecimal get() = cards.mapNotNull { it.tracker?.earnedAed }.fold(Money.ZERO, BigDecimal::add)
    val totalCapLeft: BigDecimal get() = cards.filter { it.usable }.mapNotNull { it.tracker?.capLeftAed }.fold(Money.ZERO, BigDecimal::add)
}

@Singleton
class Portfolio @Inject constructor(
    private val db: AppDatabase,
    private val catalog: CatalogRepository,
) {
    fun today(): LocalDate = LocalDate.now(DUBAI)

    /**
     * Today's Dubai date, emitted again just after each Dubai midnight. Waits are capped at an
     * hour because the monotonic clock behind delay() stops while the device sleeps.
     */
    fun days(): Flow<LocalDate> = flow {
        while (true) {
            val now = ZonedDateTime.now(DUBAI)
            emit(now.toLocalDate())
            val untilMidnight = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(DUBAI)).toMillis()
            delay((untilMidnight + 1_000).coerceAtMost(3_600_000))
        }
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    fun observe(): Flow<PortfolioSnapshot> =
        days().flatMapLatest { day ->
            merge(
                db.cards().observeAll().map { },
                db.transactions().observeRecent(1).map { },
                db.bills().observeStatements().map { },
                db.bills().observePayments().map { },
                db.offers().observeActive(day.toEpochDay()).map { },
                catalog.catalog.map { },
            ).onStart { emit(Unit) }
                .debounce(150)
                .mapLatest { snapshot(day) }
        }.flowOn(Dispatchers.Default)

    suspend fun snapshot(today: LocalDate = today()): PortfolioSnapshot {
        val cards = db.cards().all()
        val windowStart = today.withDayOfMonth(1).minusMonths(3)
        val txns = db.transactions().between(millis(windowStart), millis(today.plusDays(2)))
        val offers = db.offers().active(today.toEpochDay())
        val bonuses = offers.mapNotNull(::bonus)
        val views = cards.map { view(it, txns.filter { t -> t.userCardId == it.id }, today) }
        return PortfolioSnapshot(today, Periods.calendarMonth(today), views, bonuses)
    }

    private suspend fun view(card: UserCardEntity, txns: List<TransactionEntity>, today: LocalDate): CardView {
        val cat = catalog.card(card.catalogCardId)
        val rule = cat?.ruleFor(today.toString())
        val periodType = rule?.period ?: Period.CALENDAR_MONTH
        val period = Periods.periodFor(today, periodType, card.statementDay)
        val spends = txns.filter { Instant.ofEpochMilli(it.timestamp) in period }.mapNotNull(::toSpend)
        val periodSpend = spends.map { it.amountAed }.fold(Money.ZERO, BigDecimal::add)
        val limit = card.creditLimitFils?.let(Money::fromFils)
        val available = card.availableFils?.let(Money::fromFils)

        var held: HeldCard? = null
        var tracker: MonthTracker? = null
        if (cat != null && rule != null) {
            val previous = if (rule.minSpend?.measuredIn == MeasuredIn.PREVIOUS_PERIOD) {
                val prevRange = Periods.previous(period, periodType, card.statementDay)
                val prevSpends = txns.filter { Instant.ofEpochMilli(it.timestamp) in prevRange }.mapNotNull(::toSpend)
                val r = CashbackEngine.earn(CardContext(cat, rule.copy(minSpend = null), limit), prevSpends)
                PeriodTotals(r.totalSpend, r.eligibleSpend)
            } else {
                null
            }
            val chosen = card.chosenCategories.split(',').mapNotNull { s -> runCatching { Category.valueOf(s.trim()) }.getOrNull() }.toSet()
            val ctx = CardContext(cat, rule, limit, chosen, previous)
            held = HeldCard(card.id, card.nickname, ctx, spends, available)
            val posted = db.bills().posted(card.id, period.start.toEpochDay())?.amountFils?.let(Money::fromFils)
            tracker = Trackers.build(held, period, today, posted)
        }

        val statement = db.bills().latestStatement(card.id)
        val stmtDate = statement?.statementDate?.let(LocalDate::ofEpochDay)
        val sinceMillis = stmtDate?.let { millis(it) } ?: statement?.createdAt ?: 0L
        val payments = db.bills().paymentsSince(card.id, sinceMillis).filter { it.confirmed }
        val purchasesSince = txns.filter { it.timestamp >= sinceMillis && (it.type == "PURCHASE" || it.type == "REFUND") && !it.needsReview }
            .fold(Money.ZERO) { acc, t -> acc + Money.fromFils(t.amountFils) }
        val dueDate = card.manualDueDate?.let(LocalDate::ofEpochDay)
            ?: statement?.dueDate?.let(LocalDate::ofEpochDay)
            ?: card.dueDay?.let { Periods.nextDayOfMonth(today, it) }
        val bill = Bills.status(
            BillInput(
                statementDate = stmtDate,
                dueDate = dueDate,
                amountToAvoidInterest = card.manualAmountToPayFils?.let(Money::fromFils) ?: statement?.totalDueFils?.let(Money::fromFils),
                minimumDue = card.manualMinDueFils?.let(Money::fromFils) ?: statement?.minDueFils?.let(Money::fromFils),
                paymentsSinceStatement = payments.fold(Money.ZERO) { acc, p -> acc + Money.fromFils(p.amountFils) },
                purchasesSinceStatement = purchasesSince,
                monthlyInterestPct = cat?.monthlyInterestPct,
                lateFeeAed = cat?.lateFeeAed?.let { Money.of(it) },
            ),
        )
        val balance = card.manualBalanceFils?.let(Money::fromFils)
            ?: if (limit != null && available != null) (limit - available).max(Money.ZERO) else null
        return CardView(
            entity = card,
            catalogCard = cat,
            usable = card.isActive && cat?.usableForAdvice == true,
            held = held,
            tracker = tracker,
            period = period,
            spendThisPeriod = periodSpend,
            bill = bill,
            latestStatement = statement,
            balance = balance,
            nextStatementDate = card.statementDay?.let { Periods.nextDayOfMonth(today, it) },
        )
    }

    /** Average spend per category over the last [months] full calendar months. */
    suspend fun averageSpend(months: Int = 3, today: LocalDate = today()): Map<Category, BigDecimal> {
        val end = today.withDayOfMonth(1)
        val start = end.minusMonths(months.toLong())
        val txns = db.transactions().between(millis(start), millis(end)).mapNotNull(::toSpend)
        return txns.groupBy { it.category }
            .mapValues { (_, v) -> v.fold(Money.ZERO) { a, s -> a + s.amountAed }.divide(BigDecimal(months), 2, java.math.RoundingMode.HALF_UP) }
            .filterValues { it.signum() > 0 }
    }

    /** All spend in the last [months] months, any card, for "compare with my spend". */
    suspend fun recentSpends(months: Int = 3, today: LocalDate = today()): List<Spend> {
        val start = today.minusMonths(months.toLong())
        return db.transactions().between(millis(start), millis(today.plusDays(1))).mapNotNull(::toSpend)
    }

    companion object {
        fun millis(d: LocalDate): Long = d.atStartOfDay(DUBAI).toInstant().toEpochMilli()

        fun toSpend(t: TransactionEntity): Spend? {
            if (t.excluded || t.needsReview) return null
            if (t.type != "PURCHASE" && t.type != "REFUND") return null
            return Spend(
                amountAed = Money.fromFils(t.amountFils),
                category = runCatching { Category.valueOf(t.category) }.getOrDefault(Category.OTHER),
                region = runCatching { Region.valueOf(t.region) }.getOrDefault(Region.LOCAL),
                merchant = t.merchantName ?: t.merchantRaw,
                mcc = null,
                timestamp = Instant.ofEpochMilli(t.timestamp),
                id = t.id.toString(),
            )
        }

        fun bonus(o: OfferEntity): OfferBonus? {
            val v = o.value?.toDoubleOrNull()
            if (o.linkedUserCardId == null && o.cardOrBank == null) return null
            val pct = if (o.offerType == "CASHBACK" || o.offerType == "PERCENT_OFF") v else null
            val fixed = if (o.offerType == "FIXED") o.value?.toBigDecimalOrNull() else null
            if (pct == null && fixed == null) return null
            return OfferBonus(
                userCardId = o.linkedUserCardId,
                bank = o.cardOrBank,
                merchantRegex = o.merchant?.let { Regex.escape(it) },
                percent = pct,
                fixedAed = fixed,
                minSpendAed = o.minSpendFils?.let(Money::fromFils),
                title = listOfNotNull(o.merchant, o.value?.let { if (pct != null) "$it%" else "AED $it" }).joinToString(" "),
            )
        }
    }
}
