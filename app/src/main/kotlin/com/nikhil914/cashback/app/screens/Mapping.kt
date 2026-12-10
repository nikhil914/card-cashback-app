package com.nikhil914.cashback.app.screens

import com.nikhil914.cashback.app.ui.design.BillUi
import com.nikhil914.cashback.app.ui.design.ChipCard
import com.nikhil914.cashback.app.ui.design.PillStatus
import com.nikhil914.cashback.app.ui.design.chip
import com.nikhil914.cashback.data.db.TransactionEntity
import com.nikhil914.cashback.data.repo.CardView
import com.nikhil914.cashback.data.repo.Portfolio
import com.nikhil914.cashback.data.repo.PortfolioSnapshot
import com.nikhil914.cashback.engine.Advice
import com.nikhil914.cashback.engine.Advisor
import com.nikhil914.cashback.engine.CashbackEngine
import com.nikhil914.cashback.engine.DUBAI
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.Purchase
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.Region
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

fun CardView.chip(): ChipCard = entity.chip()

fun CardView.pill(): PillStatus {
    val t = tracker
    return when {
        !usable || t == null -> PillStatus.CONFIRM_RULES
        t.moreToUnlock.signum() > 0 && !t.minimumMeasuredLastPeriod -> PillStatus.UNLOCK
        t.capLeftAed?.signum() == 0 -> PillStatus.CAPPED
        else -> PillStatus.EARNING
    }
}

fun CardView.owed(): BigDecimal? =
    entity.manualAmountToPayFils?.let(Money::fromFils) ?: latestStatement?.totalDueFils?.let(Money::fromFils)

fun CardView.billUi(today: LocalDate): BillUi = BillUi(
    card = chip(),
    state = bill.state,
    owed = owed(),
    remaining = bill.remaining,
    credit = bill.credit,
    dueDate = bill.dueDate,
    daysToDue = bill.dueDate?.let { ChronoUnit.DAYS.between(today, it) },
    minimumRemaining = bill.minimumRemaining,
    lateFee = bill.lateFeeAed,
    nextBillSoFar = bill.nextBillSoFar,
)

val HUNDRED: BigDecimal = Money.of(100L)

fun purchaseFor(category: Category, amount: BigDecimal = HUNDRED, region: Region = Region.LOCAL, merchant: String? = null) =
    Purchase(amount, category, if (category == Category.INTERNATIONAL && region == Region.LOCAL) Region.INTERNATIONAL else region, merchant)

/** Best usable card for AED 100 in [category], with its marginal rate. */
fun bestAdvice(s: PortfolioSnapshot, category: Category): Advice? =
    Advisor.top(purchaseFor(category), s.usableHeld, s.offers, 1).firstOrNull()

/** "6%" from the cashback on AED 100. */
fun rateText(deltaOn100: BigDecimal): String = deltaOn100.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "%"

fun bestFor(s: PortfolioSnapshot, category: Category): String? = bestAdvice(s, category)?.cardName

enum class RowKind { EARNED, CAPPED, EXCLUDED, BELOW_MIN, NONE }

data class RowCashback(val amount: BigDecimal, val kind: RowKind, val estimated: Boolean)

/**
 * Cashback per transaction this period: what each purchase added, in date order, on its own card.
 * Spend that unlocks a minimum carries the cashback released by the unlock.
 */
fun rowCashback(s: PortfolioSnapshot, txns: List<TransactionEntity>): Map<Long, RowCashback> {
    val out = HashMap<Long, RowCashback>()
    val estimates = txns.filter { it.amountAedSource == "ESTIMATE" }.map { it.id }.toSet()
    for (c in s.cards) {
        val held = c.held ?: continue
        val ctx = held.context
        val spends = held.spends.sortedBy { it.timestamp }
        var before = CashbackEngine.earn(ctx, emptyList())
        for (i in spends.indices) {
            val after = CashbackEngine.earn(ctx, spends.subList(0, i + 1))
            val sp = spends[i]
            val id = sp.id.toLongOrNull() ?: continue
            val delta = CashbackEngine.toAed(ctx, after.earnedUnits) - CashbackEngine.toAed(ctx, before.earnedUnits)
            val kind = when {
                CashbackEngine.isExcluded(ctx.rule, sp) -> RowKind.EXCLUDED
                delta.signum() > 0 -> RowKind.EARNED
                !after.minMet -> RowKind.BELOW_MIN
                after.overallCapReached || after.buckets.any { it.capReached } -> RowKind.CAPPED
                else -> RowKind.NONE
            }
            out[id] = RowCashback(delta.max(Money.ZERO), kind, id in estimates)
            before = after
        }
    }
    txns.filter { it.excluded }.forEach { out[it.id] = RowCashback(Money.ZERO, RowKind.EXCLUDED, false) }
    return out
}

fun TransactionEntity.localDate(): LocalDate = Instant.ofEpochMilli(timestamp).atZone(DUBAI).toLocalDate()

fun TransactionEntity.categoryOrOther(): Category = runCatching { Category.valueOf(category) }.getOrDefault(Category.OTHER)

fun TransactionEntity.needsAttention(): Boolean = needsReview || !confirmed

/** Median purchase in [category] over the last 3 months, else AED 100, rounded to whole dirhams. */
fun defaultAmount(txns: List<TransactionEntity>, category: Category?, today: LocalDate): BigDecimal {
    if (category == null) return HUNDRED
    val from = Portfolio.millis(today.minusMonths(3))
    val amounts = txns.filter { it.timestamp >= from && it.type == "PURCHASE" && it.categoryOrOther() == category && it.amountFils > 0 }
        .map { it.amountFils }.sorted()
    if (amounts.isEmpty()) return HUNDRED
    val mid = amounts[amounts.size / 2]
    return Money.fromFils(mid).setScale(0, RoundingMode.HALF_UP).setScale(2).max(Money.of(1L))
}

fun monthName(d: LocalDate): String = d.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)

fun sumMoney(values: Iterable<BigDecimal>): BigDecimal = values.fold(Money.ZERO, BigDecimal::add)
