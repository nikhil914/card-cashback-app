package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.Category.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OptimizerTest {
    private fun held(id: Long, c: CardContext, spends: List<Spend> = emptyList()) = HeldCard(id, c.card.id, c, spends)

    @Test fun `plan respects minimums and never adds spend`() {
        val expected = mapOf(DINING to aed(3000), GROCERY to aed(1000), FUEL to aed(1000), OTHER to aed(2000))
        val cards = listOf(held(1, ctx(adcb365)), held(2, ctx(perCategoryCap)), held(3, ctx(wio, limit = 20000)))
        val plan = Optimizer.plan(expected, cards)
        val allocated = plan.cards.flatMap { it.allocation.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sumMoney() }
        expected.forEach { (k, v) -> assertTrue(allocated[k]!! <= v) }
        assertEquals(expected.values.sumMoney(), allocated.values.sumMoney())
        // ADCB needs 5000 to pay anything; without it Wio (5% up to AED 200) + cat-cap dining wins
        assertTrue(plan.totalAed >= aed(200))
        assertTrue(plan.sentences.isNotEmpty())
    }

    @Test fun `big spend uses adcb after minimum`() {
        val expected = mapOf(DINING to aed(6000), OTHER to aed(4000))
        val cards = listOf(held(1, ctx(adcb365)), held(2, ctx(wio, limit = 10000)))
        val plan = Optimizer.plan(expected, cards)
        // Wio caps at AED 100; ADCB takes rest: best total = 100 + dining 6% on 6000 (360) + other on remaining
        assertTrue(plan.totalAed >= aed(400), "total ${plan.totalAed}")
        val adcb = plan.cards.first { it.userCardId == 1L }
        assertTrue(adcb.allocation.values.sumMoney() >= aed(5000))
        assertTrue(plan.sentences.any { it.contains("adcb-365") })
    }

    @Test fun `empty input`() {
        val plan = Optimizer.plan(emptyMap<Category, java.math.BigDecimal>(), listOf(held(1, ctx(adcb365))))
        assertEquals(0, plan.cards.size)
    }

    @Test fun `subset dropped when minimum cannot be reached`() {
        val plan = Optimizer.plan(mapOf(DINING to aed(1000)), listOf(held(1, ctx(adcb365)), held(2, ctx(perCategoryCap))))
        assertEquals(listOf(2L), plan.cards.map { it.userCardId })
        assertEquals(aed(50), plan.totalAed)
    }

    @Test fun `eight cards with a month of spend plan quickly`() {
        val cats = listOf(DINING, GROCERY, FUEL, OTHER, ONLINE, UTILITIES)
        val contexts = listOf(
            ctx(adcb365), ctx(eiCashbackPlus), ctx(wio, limit = 20000), ctx(fabLike), ctx(alHilal),
            ctx(perCategoryCap), ctx(pointsCard), ctx(adcb365),
        )
        val cards = contexts.mapIndexed { i, c ->
            held(i + 1L, c, (1..60).map { j -> spend(20 + (j * 37) % 400, cats[j % cats.size], at = "2026-12-%02dT10:00:00Z".format(1 + j % 11)) })
        }
        val expected = mapOf(DINING to aed(3000), GROCERY to aed(2500), FUEL to aed(800), OTHER to aed(4000), UTILITIES to aed(1200))
        val started = System.nanoTime()
        val plan = Optimizer.plan(expected, cards)
        val ms = (System.nanoTime() - started) / 1_000_000
        assertTrue(ms < 3000, "plan took $ms ms")
        assertEquals(expected.values.sumMoney(), plan.cards.flatMap { it.allocation.values }.sumMoney())
    }

    @Test fun `no category is left with a tiny remainder`() {
        val plan = Optimizer.plan(mapOf(GROCERY to aed(2500), OTHER to aed(9000)), listOf(held(1, ctx(perCategoryCap)), held(2, ctx(wio, limit = 20000))))
        plan.cards.flatMap { it.allocation.values }.forEach { assertTrue(it >= aed(50), "allocation $it") }
    }
}
