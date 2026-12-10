package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant

data class Nudge(val key: String, val title: String, val text: String)

/** One step of the month plan: the next [amountAed] of [category] goes on [cardName]. */
data class RouteStep(val userCardId: Long, val cardName: String, val amountAed: BigDecimal, val ratePct: Double)

data class CategoryRoute(val category: Category, val steps: List<RouteStep>) {
    fun sentence(): String {
        val label = CashbackEngine.label(category).replaceFirstChar { it.uppercase() }
        val parts = steps.mapIndexed { i, s ->
            val amt = Money.formatShort(s.amountAed.setScale(0, RoundingMode.HALF_UP))
            if (i == 0) "next $amt on ${s.cardName}" else "then $amt on ${s.cardName}"
        }
        return "$label: ${parts.joinToString(", ")}"
    }
}

object Nudges {

    /**
     * After a purchase on [usedCardId], the card that would have earned noticeably more, if any.
     * [cards] may already include the purchase; it is taken out by id before comparing.
     */
    fun missedCashback(spend: Spend, usedCardId: Long, cards: List<HeldCard>, offers: List<OfferBonus> = emptyList()): Nudge? {
        if (spend.amountAed.signum() <= 0) return null
        val before = cards.map { c -> c.copy(spends = c.spends.filterNot { spend.id.isNotEmpty() && it.id == spend.id }) }
        val purchase = Purchase(spend.amountAed, spend.category, spend.region, spend.merchant, spend.mcc, spend.timestamp)
        val used = before.firstOrNull { it.userCardId == usedCardId } ?: return null
        val got = Advisor.advise(purchase, used, offers).deltaAed
        val best = Advisor.top(purchase, before, offers, 1).firstOrNull() ?: return null
        if (best.userCardId == usedCardId) return null
        val gap = best.deltaAed - got
        val threshold = Money.of(1.0).max(spend.amountAed.multiply(BigDecimal("0.005")))
        if (gap < threshold) return null
        return Nudge(
            // Once per merchant per month, so a habit is pointed out without nagging on every coffee.
            key = "missed-${(spend.merchant ?: spend.category.name).uppercase()}-${Periods.localDate(spend.timestamp).withDayOfMonth(1)}",
            title = "${best.cardName} would have earned ${Money.formatShort(gap)} more",
            text = "${best.reason.replaceFirstChar { it.uppercase() }}. Next time at ${spend.merchant ?: CashbackEngine.label(spend.category)}, use ${best.cardName}.",
        )
    }

    /** Close to unlocking the minimum, or close to the cap. Keys are per card and period so each shows once. */
    fun thresholds(userCardId: Long, cardName: String, periodKey: String, t: MonthTracker): List<Nudge> {
        val out = ArrayList<Nudge>()
        val required = t.minimumRequired
        if (required != null && t.moreToUnlock.signum() > 0 && !t.minimumMeasuredLastPeriod) {
            val near = t.moreToUnlock <= required.multiply(BigDecimal("0.2")).max(Money.of(300.0))
            if (near) {
                out += Nudge(
                    "near-min-$userCardId-$periodKey",
                    "$cardName: ${Money.formatShort(t.moreToUnlock.setScale(0, RoundingMode.UP))} to unlock cashback",
                    "Put your next purchases on $cardName to reach the ${Money.formatShort(required)} minimum with ${t.daysLeft} days left.",
                )
            }
        }
        val capLeft = t.capLeftAed
        val spendLeft = t.spendLeftAtBestRate
        if (capLeft != null && capLeft.signum() > 0 && spendLeft != null && spendLeft <= Money.of(1000.0)) {
            out += Nudge(
                "near-cap-$userCardId-$periodKey",
                "$cardName: nearly at its cap",
                "${Money.formatShort(capLeft)} cashback left, about ${Money.formatShort(spendLeft.setScale(0, RoundingMode.HALF_UP))} of spend. Then switch cards.",
            )
        }
        return out
    }

    /**
     * Turns a plan into per-category order: which card takes the next AED of each category, and which next.
     * Cards are ordered by what they pay on that category right now.
     */
    fun routes(plan: MonthlyPlan, cards: List<HeldCard>): List<CategoryRoute> {
        val byId = cards.associateBy { it.userCardId }
        val cats = plan.cards.flatMap { it.allocation.keys }.distinct()
        return cats.mapNotNull { cat ->
            val steps = plan.cards.mapNotNull { p ->
                val amt = p.allocation[cat] ?: return@mapNotNull null
                if (amt.signum() <= 0) return@mapNotNull null
                val card = byId[p.userCardId] ?: return@mapNotNull null
                val probe = Purchase(Money.of(100.0), cat, timestamp = Instant.now())
                val rate = Advisor.advise(probe, card).deltaAed.toDouble()
                RouteStep(p.userCardId, p.cardName, amt, rate)
            }.sortedByDescending { it.ratePct }
            if (steps.isEmpty()) null else CategoryRoute(cat, steps)
        }.sortedByDescending { r -> r.steps.sumOf { it.amountAed.toDouble() } }
    }
}
