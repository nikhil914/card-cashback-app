package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant

data class CardPlan(
    val userCardId: Long,
    val cardName: String,
    val allocation: Map<Category, BigDecimal>,
    val earnedAed: BigDecimal,
    val capReached: Boolean,
    val minimumAed: BigDecimal?,
)

data class MonthlyPlan(
    val totalAed: BigDecimal,
    val cards: List<CardPlan>,
    val sentences: List<String>,
)

/**
 * Splits the expected spend for the rest of the period across held cards to maximise total cashback.
 * It only moves spend between cards; the amount per category never grows.
 */
object Optimizer {
    private const val MAX_CARDS = 10
    private val MIN_CHUNK = BigDecimal(50)
    private val STAMP: Instant = Instant.parse("2100-01-01T00:00:00Z")

    fun plan(expected: Map<Category, BigDecimal>, cards: List<HeldCard>): MonthlyPlan {
        val held = cards.take(MAX_CARDS)
        val wanted = expected.filterValues { it.signum() > 0 }
        val eval = Evaluator(held)
        if (held.isEmpty() || wanted.isEmpty()) {
            return MonthlyPlan(held.indices.sumOf { eval.value(it, emptyList()) }, emptyList(), emptyList())
        }
        val chunks = chunk(wanted)

        // Only cards with a minimum still to reach this period are worth leaving out: a card without one,
        // or with its minimum already met, can only add value. A card whose minimum was missed last period
        // stays out, as before.
        val optional = ArrayList<Int>()
        val always = ArrayList<Int>()
        for (i in held.indices) {
            val r = eval.earn(i, emptyList())
            when {
                r.minMet -> always += i
                r.minSpendMeasuredLastPeriod -> Unit
                else -> optional += i
            }
        }

        var best: Pair<BigDecimal, Map<Int, List<Spend>>>? = null
        var bestSize = Int.MAX_VALUE
        for (mask in 0 until (1 shl optional.size)) {
            val subset = (always + optional.filterIndexed { b, _ -> mask and (1 shl b) != 0 }).sorted()
            if (subset.isEmpty()) continue
            val alloc = allocate(subset, eval, chunks) ?: continue
            val total = held.indices.sumOf { i -> eval.value(i, alloc[i].orEmpty()) }
            val better = best == null || total > best.first || (total.compareTo(best.first) == 0 && subset.size < bestSize)
            if (better) {
                best = total to alloc
                bestSize = subset.size
            }
        }
        val (total, alloc) = best ?: (held.indices.sumOf { eval.value(it, emptyList()) } to emptyMap())
        val plans = held.indices.mapNotNull { i ->
            val extra = alloc[i].orEmpty()
            if (extra.isEmpty()) return@mapNotNull null
            val card = held[i]
            val r = eval.earn(i, extra)
            CardPlan(
                userCardId = card.userCardId,
                cardName = card.name,
                allocation = extra.groupBy { it.category }.mapValues { (_, v) -> v.map { it.amountAed }.sumMoney() },
                earnedAed = CashbackEngine.toAed(card.context, r.earnedUnits),
                capReached = r.overallCapReached,
                minimumAed = r.minSpendRequired,
            )
        }.sortedByDescending { it.allocation.values.sumMoney() }
        return MonthlyPlan(total, plans, plans.map(::sentence))
    }

    /**
     * Earn results for planned spend, memoised for one plan. Planned chunks carry no merchant and share one
     * time, so only the amount per category matters: chunks are merged per category before the engine runs,
     * which makes the result independent of the order they were handed out in.
     */
    private class Evaluator(private val cards: List<HeldCard>) {
        private val noMin = cards.map { c -> c.context.copy(rule = c.context.rule.copy(minSpend = null)) }
        private val memo = HashMap<Triple<Int, Boolean, List<Pair<Category, BigDecimal>>>, EarnResult>()

        fun earn(i: Int, extra: List<Spend>, ignoreMinimum: Boolean = false): EarnResult {
            val sums = extra.groupBy { it.category }
                .map { (c, v) -> c to v.map { it.amountAed }.sumMoney() }
                .sortedBy { it.first.ordinal }
            return memo.getOrPut(Triple(i, ignoreMinimum, sums)) {
                val ctx = if (ignoreMinimum) noMin[i] else cards[i].context
                CashbackEngine.earn(ctx, cards[i].spends + sums.map { (c, a) -> Spend(a, c, timestamp = STAMP, id = "plan") })
            }
        }

        fun value(i: Int, extra: List<Spend>, ignoreMinimum: Boolean = false): BigDecimal {
            val ctx = if (ignoreMinimum) noMin[i] else cards[i].context
            return CashbackEngine.toAed(ctx, earn(i, extra, ignoreMinimum).earnedUnits)
        }

        fun marginal(i: Int, current: List<Spend>, chunk: Spend): BigDecimal =
            value(i, current + chunk, ignoreMinimum = true) - value(i, current, ignoreMinimum = true)
    }

    private fun chunk(expected: Map<Category, BigDecimal>): List<Spend> {
        val total = expected.values.sumMoney()
        val size = total.divide(BigDecimal(120), 0, RoundingMode.UP).max(MIN_CHUNK)
        val out = ArrayList<Spend>()
        for ((cat, amount) in expected) {
            // Equal pieces, so no category ends in a tiny remainder that the plan then reports on its own.
            val n = amount.divide(size, 0, RoundingMode.UP).toInt().coerceAtLeast(1)
            val piece = amount.divide(BigDecimal(n), 2, RoundingMode.DOWN)
            repeat(n - 1) { out += Spend(piece, cat, timestamp = STAMP, id = "plan") }
            out += Spend((amount - piece.multiply(BigDecimal(n - 1))).setScale(2), cat, timestamp = STAMP, id = "plan")
        }
        return out
    }

    /** Greedy allocation within [subset]; null when a card in the subset cannot reach its minimum. */
    private fun allocate(subset: List<Int>, eval: Evaluator, chunks: List<Spend>): Map<Int, List<Spend>>? {
        val alloc = subset.associateWith { mutableListOf<Spend>() }.toMutableMap()

        val ordered = chunks.sortedByDescending { chunk ->
            subset.maxOf { i -> eval.marginal(i, emptyList(), chunk) }
        }
        for (chunk in ordered) {
            val target = subset.maxWith(
                compareBy<Int> { eval.marginal(it, alloc.getValue(it), chunk) }
                    .thenBy { -it },
            )
            alloc.getValue(target) += chunk
        }

        for (i in subset) {
            var r = eval.earn(i, alloc.getValue(i))
            if (r.minMet) continue
            if (r.minSpendMeasuredLastPeriod) return null
            while (!r.minMet) {
                var bestMove: Pair<Int, Spend>? = null
                var bestLoss: BigDecimal? = null
                val gainNow = eval.value(i, alloc.getValue(i))
                for (j in subset) {
                    if (j == i) continue
                    val donorNow = eval.value(j, alloc.getValue(j))
                    for (s in alloc.getValue(j).distinctBy { it.category to it.amountAed }) {
                        if (!donorStillMeetsMin(eval, j, alloc.getValue(j), s)) continue
                        val donorAfter = eval.value(j, alloc.getValue(j) - s)
                        val gainAfter = eval.value(i, alloc.getValue(i) + s)
                        val loss = (donorNow - donorAfter) - (gainAfter - gainNow)
                        if (bestLoss == null || loss < bestLoss) {
                            bestLoss = loss
                            bestMove = j to s
                        }
                    }
                }
                val move = bestMove ?: return null
                alloc.getValue(move.first).remove(move.second)
                alloc.getValue(i) += move.second
                r = eval.earn(i, alloc.getValue(i))
            }
        }
        return alloc
    }

    private fun donorStillMeetsMin(eval: Evaluator, donor: Int, current: List<Spend>, removed: Spend): Boolean {
        if (!eval.earn(donor, current).minMet) return true
        return eval.earn(donor, current - removed).minMet
    }

    private fun sentence(p: CardPlan): String {
        val parts = p.allocation.entries.sortedByDescending { it.value }.map { (cat, amt) ->
            "${CashbackEngine.label(cat)} (${Money.formatShort(amt.setScale(0, RoundingMode.HALF_UP))})"
        }
        val what = when (parts.size) {
            1 -> parts[0]
            else -> parts.dropLast(1).joinToString(", ") + " and " + parts.last()
        }.replaceFirstChar { it.uppercase() }
        val tail = when {
            p.capReached -> " until the cap is reached"
            p.minimumAed != null -> " to reach its ${Money.formatShort(p.minimumAed)} minimum"
            else -> ""
        }
        return "$what on ${p.cardName}$tail: earns ${Money.formatShort(p.earnedAed)}"
    }
}
