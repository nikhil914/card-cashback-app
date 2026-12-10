package com.nikhil914.cashback.engine

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

data class CategoryCapLeft(val label: String, val ratePct: Double, val capLeft: BigDecimal)

data class MonthTracker(
    val spendTowardMinimum: BigDecimal,
    val minimumRequired: BigDecimal?,
    val moreToUnlock: BigDecimal,
    val minimumMeasuredLastPeriod: Boolean,
    val earnedAed: BigDecimal,
    val capLeftAed: BigDecimal?,
    val categoryCaps: List<CategoryCapLeft>,
    /** Spend that would use up the remaining overall cap at the card's best open rate. */
    val spendLeftAtBestRate: BigDecimal?,
    val bestOpenRatePct: Double?,
    val availableLimitAed: BigDecimal?,
    val daysLeft: Long,
    val postedAed: BigDecimal?,
) {
    val postedDifference: BigDecimal? get() = postedAed?.let { it - earnedAed }
}

object Trackers {
    fun build(
        card: HeldCard,
        period: PeriodRange,
        today: LocalDate,
        postedAed: BigDecimal? = null,
    ): MonthTracker {
        val ctx = card.context
        val r = CashbackEngine.earn(ctx, card.spends)
        val tier = r.tierIndex?.let { ctx.rule.tiers[it] }
        val rates = (if (tier != null && tier.rates.isNotEmpty()) tier.rates else ctx.rule.rates)
            .filter { it.matchers.isEmpty() }
            .map { it.ratePct } +
            listOfNotNull(tier?.chosenRatePct?.takeIf { ctx.chosenCategories.isNotEmpty() })
        val openRates = rates.filter { it > 0 }
        val best = openRates.maxOrNull()
        val capLeft = r.capLeft
        val spendLeft = if (capLeft != null && best != null) {
            capLeft.multiply(BigDecimal(100)).divide(BigDecimal(best.toString()), 2, RoundingMode.HALF_UP)
        } else {
            null
        }
        return MonthTracker(
            spendTowardMinimum = r.minSpendProgress,
            minimumRequired = r.minSpendRequired,
            moreToUnlock = r.minSpendGap,
            minimumMeasuredLastPeriod = r.minSpendMeasuredLastPeriod,
            earnedAed = CashbackEngine.toAed(ctx, r.earnedUnits),
            capLeftAed = capLeft?.let { CashbackEngine.toAed(ctx, it) },
            categoryCaps = r.buckets.mapNotNull { b -> b.capLeft?.let { CategoryCapLeft(b.label, b.ratePct, it) } },
            spendLeftAtBestRate = spendLeft,
            bestOpenRatePct = best,
            availableLimitAed = card.availableLimitAed,
            daysLeft = period.daysLeft(today),
            postedAed = postedAed,
        )
    }
}
