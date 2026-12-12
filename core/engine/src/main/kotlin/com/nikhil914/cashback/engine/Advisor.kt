package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.Region
import java.math.BigDecimal
import java.time.Instant

data class Purchase(
    val amountAed: BigDecimal,
    val category: Category,
    val region: Region = Region.LOCAL,
    val merchant: String? = null,
    val mcc: Int? = null,
    val timestamp: Instant = Instant.now(),
) {
    fun asSpend() = Spend(amountAed, category, region, merchant, mcc, timestamp, "new")
}

/** A held card with its rules and what has been spent on it this period. */
data class HeldCard(
    val userCardId: Long,
    val name: String,
    val context: CardContext,
    val spends: List<Spend>,
    val availableLimitAed: BigDecimal? = null,
)

/** A card-linked offer that adds value until its end date. */
data class OfferBonus(
    val userCardId: Long?,
    val bank: String?,
    val merchantRegex: String?,
    val percent: Double? = null,
    val fixedAed: BigDecimal? = null,
    val minSpendAed: BigDecimal? = null,
    val title: String = "offer",
) {
    fun appliesTo(card: HeldCard, purchase: Purchase): Boolean {
        val cardOk = (userCardId != null && userCardId == card.userCardId) ||
            (userCardId == null && bank != null && card.context.card.bank.equals(bank, ignoreCase = true))
        if (!cardOk) return false
        if (minSpendAed != null && purchase.amountAed < minSpendAed) return false
        if (merchantRegex == null) return true
        val m = purchase.merchant ?: return false
        return regex.getOrPut(merchantRegex) { Regex(merchantRegex, RegexOption.IGNORE_CASE) }.containsMatchIn(m)
    }

    private companion object {
        val regex = java.util.concurrent.ConcurrentHashMap<String, Regex>()
    }

    fun value(purchase: Purchase): BigDecimal =
        (percent?.let { Money.pct(purchase.amountAed, it) } ?: Money.ZERO) + (fixedAed ?: Money.ZERO)
}

data class Advice(
    val userCardId: Long,
    val cardName: String,
    val deltaAed: BigDecimal,
    val reason: String,
    val usable: Boolean,
    val stillNeedsMinimum: Boolean,
)

object Advisor {

    /** All held cards ranked for [purchase]; unusable ones (not enough limit) come last. */
    fun rank(purchase: Purchase, cards: List<HeldCard>, offers: List<OfferBonus> = emptyList()): List<Advice> {
        val all = cards.map { advise(purchase, it, offers) }
        val usable = all.filter { it.usable }.sortedWith(
            compareByDescending<Advice> { it.deltaAed }
                .thenByDescending { it.stillNeedsMinimum }
                .thenBy { it.cardName },
        )
        return usable + all.filterNot { it.usable }
    }

    fun top(purchase: Purchase, cards: List<HeldCard>, offers: List<OfferBonus> = emptyList(), n: Int = 3): List<Advice> =
        rank(purchase, cards, offers).filter { it.usable }.take(n)

    fun advise(purchase: Purchase, card: HeldCard, offers: List<OfferBonus> = emptyList()): Advice {
        val ctx = card.context
        val before = CashbackEngine.earn(ctx, card.spends)
        val after = CashbackEngine.earn(ctx, card.spends + purchase.asSpend())
        val offerValue = offers.filter { it.appliesTo(card, purchase) }.map { it.value(purchase) }.sumMoney()
        val delta = (CashbackEngine.toAed(ctx, after.earnedUnits) - CashbackEngine.toAed(ctx, before.earnedUnits)) + offerValue
        val needsMin = !before.minMet && !before.minSpendMeasuredLastPeriod

        val limit = card.availableLimitAed
        if (limit != null && limit < purchase.amountAed) {
            return Advice(card.userCardId, card.name, Money.ZERO, "not enough available limit", false, needsMin)
        }

        val reason = reason(ctx, purchase, before, after, delta, offerValue)
        return Advice(card.userCardId, card.name, delta, reason, true, needsMin)
    }

    private fun reason(
        ctx: CardContext,
        purchase: Purchase,
        before: EarnResult,
        after: EarnResult,
        delta: BigDecimal,
        offerValue: BigDecimal,
    ): String {
        val offerNote = if (offerValue.signum() > 0) " incl. offer ${Money.formatShort(offerValue)}" else ""
        if (CashbackEngine.isExcluded(ctx.rule, purchase.asSpend().normalised())) return "excluded merchant$offerNote"
        if (!before.minMet && after.minMet) {
            return "unlocks ${Money.formatShort(after.minSpendRequired!!)} minimum: +${Money.formatShort(delta)}"
        }
        if (!after.minMet) {
            return if (after.minSpendMeasuredLastPeriod) {
                "minimum not met last month$offerNote"
            } else {
                "${Money.formatShort(after.minSpendGap)} more to unlock$offerNote"
            }
        }
        if (before.overallCapReached) return "monthly cap reached$offerNote"
        val tier = before.tierIndex?.let { ctx.rule.tiers[it] }
        val m = CashbackEngine.match(ctx, tier, purchase.asSpend())
        val b = before.bucket(m.key)
        if (b != null && b.capReached) return "${m.label} cap reached$offerNote"
        if (m.ratePct == 0.0) return "no reward on ${m.label}$offerNote"
        if (after.overallCapReached) return "${pct(m.ratePct)} on ${m.label}, hits monthly cap$offerNote"
        if (after.tierIndex != before.tierIndex) return "reaches a higher tier: +${Money.formatShort(delta)}"
        return "${pct(m.ratePct)} on ${m.label}$offerNote"
    }

    fun pct(rate: Double): String =
        if (rate == Math.floor(rate)) "${rate.toLong()}%" else "${BigDecimal(rate.toString()).stripTrailingZeros().toPlainString()}%"
}
