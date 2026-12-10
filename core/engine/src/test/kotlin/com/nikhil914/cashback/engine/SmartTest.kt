package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class SmartTest {
    private fun held(id: Long, c: CardContext, spends: List<Spend> = emptyList()) = HeldCard(id, c.card.id, c, spends)

    @Test fun `forecast finds recurring bills and blends pace`() {
        val history = listOf(
            spend(400, UTILITIES, merchant = "DEWA", at = "2026-09-12T08:00:00Z"),
            spend(420, UTILITIES, merchant = "DEWA", at = "2026-10-12T08:00:00Z"),
            spend(410, UTILITIES, merchant = "DEWA", at = "2026-11-12T08:00:00Z"),
            spend(1500, GROCERY, merchant = "LULU", at = "2026-09-05T08:00:00Z"),
            spend(1500, GROCERY, merchant = "CARREFOUR", at = "2026-10-05T08:00:00Z"),
            spend(1500, GROCERY, merchant = "SPINNEYS", at = "2026-11-05T08:00:00Z"),
            spend(300, GROCERY, merchant = "UNION COOP", at = "2026-12-03T08:00:00Z"),
        )
        val f = Forecaster.forecast(history, LocalDate.parse("2026-12-10"))
        assertEquals(3, f.historyMonths)
        val bill = f.recurring.single()
        assertEquals("DEWA", bill.merchant)
        val util = f.categories.single { it.category == UTILITIES }
        assertEquals(aed(410), util.recurringDue)
        val groc = f.categories.single { it.category == GROCERY }
        assertTrue(groc.expectedTotal > aed(1000) && groc.expectedTotal < aed(1500), "${groc.expectedTotal}")
        assertEquals(groc.expectedTotal - aed(300), groc.remaining)
    }

    @Test fun `forecast with no history uses pace`() {
        val f = Forecaster.forecast(listOf(spend(100, DINING, at = "2026-12-05T08:00:00Z")), LocalDate.parse("2026-12-10"))
        assertEquals(0, f.historyMonths)
        assertEquals(aed(310), f.categories.single().expectedTotal)
    }

    @Test fun `missed cashback names the better card`() {
        val dinner = spend(200, DINING, merchant = "OPERA CAFE").copy(id = "9")
        val cards = listOf(
            held(1, ctx(adcb365, 10000), listOf(spend(6000, OTHER))),
            held(2, ctx(perCategoryCap), listOf(dinner)),
        )
        val n = Nudges.missedCashback(dinner, 2, cards)
        assertNotNull(n)
        assertTrue(n!!.title.startsWith(adcb365.id), n.title)
        assertNull(Nudges.missedCashback(dinner, 1, cards))
    }

    @Test fun `threshold nudge near minimum`() {
        val c = held(1, ctx(adcb365, 10000), listOf(spend(4800, OTHER)))
        val t = Trackers.build(c, Periods.calendarMonth(LocalDate.parse("2026-12-10")), LocalDate.parse("2026-12-10"))
        val n = Nudges.thresholds(1, "ADCB 365", "2026-12", t)
        assertTrue(n.any { it.key == "near-min-1-2026-12" }, n.toString())
    }

    @Test fun `routes order cards by rate`() {
        val cards = listOf(held(1, ctx(adcb365, 20000), listOf(spend(6000, OTHER))), held(2, ctx(perCategoryCap)))
        val plan = Optimizer.plan(mapOf(DINING to aed(5000)), cards)
        val r = Nudges.routes(plan, cards)
        assertEquals(DINING, r.single().category)
        assertTrue(r.single().sentence().startsWith("Dining: next AED"), r.single().sentence())
    }
}
