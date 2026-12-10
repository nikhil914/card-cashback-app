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

    fun plan(expected: Map<Category, BigDecimal>, cards: List<HeldCard>): MonthlyPlan {
        val held = cards.take(MAX_CARDS)
        val wanted = expected.filterValues { it.signum() > 0 }
        if (held.isEmpty() || wanted.isEmpty()) {
            return MonthlyPlan(held.sumOf { baseValue(it) }, emptyList(), emptyList())
        }
        val chunks = chunk(wanted)
        var best: Pair<BigDecimal, Map<Int, List<Spend>>>? = null
        var bestSize = Int.MAX_VALUE
        for (mask in 1 until (1 shl held.size)) {
            val subset = held.indices.filter { mask and (1 shl it) != 0 }
            val alloc = allocate(subset, held, chunks) ?: continue
            val total = held.indices.sumOf { i -> value(held[i], alloc[i].orEmpty()) }
            val better = best == null || total > best.first || (total.compareTo(best.first) == 0 && subset.size < bestSize)
            if (better) {
                best = total to alloc
                bestSize = subset.size
            }
        }
        val (total, alloc) = best ?: (held.sumOf { baseValue(it) } to emptyMap())
        val plans = held.indices.mapNotNull { i ->
            val extra = alloc[i].orEmpty()
            if (extra.isEmpty()) return@mapNotNull null
            val card = held[i]
            val r = CashbackEngine.earn(card.context, card.spends + extra)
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

    private fun baseValue(card: HeldCard): BigDecimal = value(card, emptyList())

    private fun value(card: HeldCard, extra: List<Spend>): BigDecimal {
        val r = CashbackEngine.earn(card.context, card.spends + extra)
        return CashbackEngine.toAed(card.context, r.earnedUnits)
    }

    private fun chunk(expected: Map<Category, BigDecimal>): List<Spend> {
        val total = expected.values.sumMoney()
        val size = total.divide(BigDecimal(120), 0, RoundingMode.UP).max(MIN_CHUNK)
        val stamp = Instant.parse("2100-01-01T00:00:00Z")
        val out = ArrayList<Spend>()
        for ((cat, amount) in expected) {
            var left = amount
            while (left.signum() > 0) {
                val piece = Money.min(left, size)
                out += Spend(piece.setScale(2), cat, timestamp = stamp, id = "plan")
                left -= piece
            }
        }
        return out
    }

    /** Greedy allocation within [subset]; null when a card in the subset cannot reach its minimum. */
    private fun allocate(subset: List<Int>, cards: List<HeldCard>, chunks: List<Spend>): Map<Int, List<Spend>>? {
        val noMin = subset.associateWith { i ->
            val c = cards[i]
            c.copy(context = c.context.copy(rule = c.context.rule.copy(minSpend = null)))
        }
        val alloc = subset.associateWith { mutableListOf<Spend>() }.toMutableMap()

        val ordered = chunks.sortedByDescending { chunk ->
            subset.maxOf { i -> marginal(noMin.getValue(i), emptyList(), chunk) }
        }
        for (chunk in ordered) {
            val target = subset.maxWith(
                compareBy<Int> { marginal(noMin.getValue(it), alloc.getValue(it), chunk) }
                    .thenBy { -it },
            )
            alloc.getValue(target) += chunk
        }

        for (i in subset) {
            val card = cards[i]
            var r = CashbackEngine.earn(card.context, card.spends + alloc.getValue(i))
            if (r.minMet) continue
            if (r.minSpendMeasuredLastPeriod) return null
            while (!r.minMet) {
                var bestMove: Pair<Int, Spend>? = null
                var bestLoss: BigDecimal? = null
                for (j in subset) {
                    if (j == i) continue
                    val donor = cards[j]
                    val donorNow = value(donor, alloc.getValue(j))
                    val gainNow = value(card, alloc.getValue(i))
                    for (s in alloc.getValue(j).distinctBy { it.category to it.amountAed }) {
                        if (!donorStillMeetsMin(donor, alloc.getValue(j), s)) continue
                        val donorAfter = value(donor, alloc.getValue(j) - s)
                        val gainAfter = value(card, alloc.getValue(i) + s)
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
                r = CashbackEngine.earn(card.context, card.spends + alloc.getValue(i))
            }
        }
        return alloc
    }

    private fun donorStillMeetsMin(donor: HeldCard, current: List<Spend>, removed: Spend): Boolean {
        val before = CashbackEngine.earn(donor.context, donor.spends + current)
        if (!before.minMet) return true
        return CashbackEngine.earn(donor.context, donor.spends + (current - removed)).minMet
    }

    private fun marginal(card: HeldCard, current: List<Spend>, chunk: Spend): BigDecimal =
        value(card, current + chunk) - value(card, current)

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
