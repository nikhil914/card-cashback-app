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
}
