package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AdvisorTest {
    private fun held(id: Long, c: CardContext, spends: List<Spend> = emptyList(), avail: Number? = null) =
        HeldCard(id, c.card.id, c, spends, avail?.let { aed(it) })

    @Test fun `delta for purchase crossing minimum includes unlocked cashback on earlier spend`() {
        val card = held(1, ctx(adcb365), listOf(spend(4800, DINING)))
        val a = Advisor.advise(Purchase(aed(200), DINING), card)
        assertEquals(aed(300), a.deltaAed)
        assertTrue(a.reason.startsWith("unlocks AED 5,000 minimum"))
        assertTrue(a.stillNeedsMinimum)
    }

    @Test fun `ranking and reasons`() {
        val adcb = held(1, ctx(adcb365), listOf(spend(6000, OTHER)))
        val capped = held(2, ctx(perCategoryCap), listOf(spend(4000, DINING)))
        val broke = held(3, ctx(wio, limit = 50000), avail = 50)
        val ranked = Advisor.rank(Purchase(aed(100), DINING), listOf(capped, broke, adcb))
        assertEquals(listOf(1L, 2L, 3L), ranked.map { it.userCardId })
        assertEquals("6% on dining", ranked[0].reason)
        assertEquals("dining cap reached", ranked[1].reason)
        assertEquals("not enough available limit", ranked[2].reason)
        assertFalse(ranked[2].usable)
        assertEquals(2, Advisor.top(Purchase(aed(100), DINING), listOf(capped, broke, adcb)).size)
    }

    @Test fun `tie goes to card that needs minimum`() {
        val a = held(1, ctx(wio, limit = 1000), listOf(spend(20000, OTHER)))
        val b = held(2, ctx(adcb365), listOf(spend(1000, OTHER)))
        val ranked = Advisor.rank(Purchase(aed(100), OTHER), listOf(a, b))
        assertEquals(aed(0), ranked[0].deltaAed)
        assertEquals(2L, ranked[0].userCardId)
        assertTrue(ranked[0].reason.contains("more to unlock"))
        assertEquals("monthly cap reached", ranked[1].reason)
    }

    @Test fun `excluded merchant and offers`() {
        val c = held(1, ctx(adcb365), listOf(spend(6000, OTHER)))
        assertEquals("excluded merchant", Advisor.advise(Purchase(aed(100), OTHER, merchant = "ADCB BILL PAYMENT"), c).reason)
        val offer = OfferBonus(null, "ADCB", "CARREFOUR", percent = 10.0)
        val a = Advisor.advise(Purchase(aed(100), GROCERY, merchant = "CARREFOUR MOE"), c, listOf(offer))
        assertEquals(aed(13), a.deltaAed)
        val none = Advisor.advise(Purchase(aed(100), GROCERY, merchant = "LULU"), c, listOf(offer))
        assertEquals(aed(3), none.deltaAed)
    }

    @Test fun `previous period minimum reason and tier reason`() {
        val f = held(1, ctx(fabLike, prev = PeriodTotals(aed(10), aed(10))))
        assertEquals("minimum not met last month", Advisor.advise(Purchase(aed(100), OTHER), f).reason)
        val ei = held(2, ctx(eiCashbackPlus, limit = 90000), listOf(spend(4950, OTHER)))
        assertTrue(Advisor.advise(Purchase(aed(100), DINING), ei).reason.startsWith("reaches a higher tier"))
        val z = held(3, ctx(perCategoryCap))
        assertEquals("no reward on other spend", Advisor.advise(Purchase(aed(100), FUEL), z).reason)
        val nearCap = held(4, ctx(wio, limit = 1000), listOf(spend(190, OTHER)))
        assertTrue(Advisor.advise(Purchase(aed(100), OTHER), nearCap).reason.contains("hits monthly cap"))
    }

    @Test fun `pct formatting`() {
        assertEquals("5%", Advisor.pct(5.0))
        assertEquals("0.5%", Advisor.pct(0.5))
    }
}
