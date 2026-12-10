package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category.*
import com.nikhil914.cashback.engine.model.Region
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CashbackEngineTest {

    private fun mix(total: Int) = listOf(
        spend(total * 0.6, DINING),
        spend(total * 0.2, FUEL),
        spend(total * 0.2, GROCERY),
    )

    @Test fun `adcb 365 below minimum earns nothing`() {
        val r = CashbackEngine.earn(ctx(adcb365), listOf(spend(4999, DINING)))
        assertFalse(r.minMet)
        assertEquals(aed(0), r.earnedUnits)
        assertEquals(aed(1), r.minSpendGap)
    }

    @Test fun `adcb 365 mix at 5000 gives 260`() {
        assertEquals(aed(260), CashbackEngine.earn(ctx(adcb365), mix(5000)).earnedUnits)
    }

    @Test fun `adcb 365 mix at 15000 gives 780`() {
        assertEquals(aed(780), CashbackEngine.earn(ctx(adcb365), mix(15000)).earnedUnits)
    }

    @Test fun `adcb 365 mix at 25000 is capped at 1000`() {
        val r = CashbackEngine.earn(ctx(adcb365), mix(25000))
        assertEquals(aed(1000), r.earnedUnits)
        assertEquals(aed(1300), r.rawEarned)
        assertTrue(r.overallCapReached)
    }

    @Test fun `adcb 365 rates by region and exclusions`() {
        val c = ctx(adcb365)
        val r = CashbackEngine.earn(
            c,
            listOf(
                spend(5000, OTHER),
                spend(1000, DINING, Region.INTERNATIONAL),
                spend(1000, FASHION, Region.EU),
                spend(1000, OTHER, merchant = "ADCB BILL PAYMENT"),
                spend(1000, UTILITIES),
            ),
        )
        // 5000*1% + 1000*1% intl + 1000*0.5% EU + utilities 0.5%; excluded counts to minimum only
        assertEquals(aed(50 + 10 + 5 + 5), r.earnedUnits)
        assertEquals(aed(9000), r.totalSpend)
        assertEquals(aed(1000), r.excludedSpend)
    }

    @Test fun `international category means foreign spend`() {
        val r = CashbackEngine.earn(ctx(adcb365), listOf(spend(5000, OTHER), spend(1000, INTERNATIONAL)))
        assertEquals(aed(60), r.earnedUnits)
    }

    @Test fun `per category cap stops at 4000`() {
        val c = ctx(perCategoryCap)
        assertEquals(aed(200), CashbackEngine.earn(c, listOf(spend(4000, DINING))).earnedUnits)
        assertEquals(aed(200), CashbackEngine.earn(c, listOf(spend(6000, DINING))).earnedUnits)
        assertEquals(aed(150), CashbackEngine.earn(c, listOf(spend(3000, DINING))).earnedUnits)
        assertTrue(CashbackEngine.earn(c, listOf(spend(4000, DINING))).buckets.first().capReached)
    }

    @Test fun `tiered card at 17500 pays 10 percent with 200 cap each`() {
        val c = ctx(eiCashbackPlus, limit = 50000)
        val r = CashbackEngine.earn(
            c,
            listOf(spend(1500, DINING), spend(3000, GROCERY), spend(13000, OTHER)),
        )
        assertEquals(2, r.tierIndex)
        assertEquals(aed(150), r.bucket("rate:0")!!.earned)
        assertEquals(aed(200), r.bucket("rate:1")!!.earned)
        assertEquals(aed(150 + 200 + 65), r.earnedUnits)
    }

    @Test fun `tier below threshold`() {
        val r = CashbackEngine.earn(ctx(eiCashbackPlus, limit = 50000), listOf(spend(2000, DINING)))
        assertEquals(0, r.tierIndex)
        assertEquals(aed(20), r.earnedUnits)
    }

    @Test fun `wio cap is a percent of the credit limit`() {
        val r = CashbackEngine.earn(ctx(wio, limit = 50000), listOf(spend(50000, OTHER)))
        assertEquals(aed(500), r.earnedUnits)
        assertEquals(aed(2500), r.rawEarned)
    }

    @Test fun `only spend within credit limit counts`() {
        val r = CashbackEngine.earn(
            ctx(fabLike, limit = 10000, prev = PeriodTotals(aed(5000), aed(5000))),
            listOf(spend(8000, OTHER, at = "2026-12-01T10:00:00Z"), spend(4000, OTHER, at = "2026-12-02T10:00:00Z")),
        )
        assertEquals(aed(100), r.earnedUnits)
        assertEquals(aed(2000), r.clippedByLimit)
    }

    @Test fun `previous period minimum gates current earning`() {
        val notMet = CashbackEngine.earn(ctx(fabLike, prev = PeriodTotals(aed(2000), aed(2000))), listOf(spend(5000, OTHER)))
        assertFalse(notMet.minMet)
        assertTrue(notMet.minSpendMeasuredLastPeriod)
        assertEquals(aed(0), notMet.earnedUnits)
        val met = CashbackEngine.earn(ctx(fabLike, prev = PeriodTotals(aed(4000), aed(3000))), listOf(spend(5000, OTHER)))
        assertEquals(aed(50), met.earnedUnits)
    }

    @Test fun `mcc matcher with unknown mcc falls back to category, exclusion needs merchant`() {
        val c = ctx(fabLike, prev = PeriodTotals(aed(4000), aed(4000)))
        val r = CashbackEngine.earn(c, listOf(spend(1000, GROCERY), spend(1000, OTHER, merchant = "AL ANSARI EXCHANGE")))
        assertEquals(aed(50), r.earnedUnits)
        val known = CashbackEngine.earn(c, listOf(Spend(aed(1000), GROCERY, mcc = 5499)))
        assertEquals(aed(10), known.earnedUnits)
    }

    @Test fun `refund after period close reduces next period spend`() {
        val c = ctx(adcb365)
        val december = listOf(spend(5000, DINING, at = "2026-12-10T10:00:00Z"))
        val januaryWithRefund = listOf(
            spend(5200, DINING, at = "2027-01-05T10:00:00Z"),
            spend(-500, DINING, at = "2027-01-06T10:00:00Z"),
        )
        assertEquals(aed(300), CashbackEngine.earn(c, december).earnedUnits)
        val jan = CashbackEngine.earn(c, januaryWithRefund)
        assertEquals(aed(4700), jan.totalSpend)
        assertFalse(jan.minMet)
        assertEquals(aed(0), jan.earnedUnits)
    }

    @Test fun `al hilal chosen categories follow tiers and caps`() {
        val c = ctx(alHilal, chosen = setOf(DINING, INTERNATIONAL))
        val low = CashbackEngine.earn(c, listOf(spend(1000, DINING), spend(1000, OTHER)))
        assertEquals(aed(20), low.earnedUnits)
        val mid = CashbackEngine.earn(c, listOf(spend(2000, DINING), spend(2000, OTHER, Region.INTERNATIONAL)))
        assertEquals(1, mid.tierIndex)
        assertEquals(aed(120), mid.earnedUnits)
        val high = CashbackEngine.earn(c, listOf(spend(6000, DINING), spend(4000, GROCERY), spend(1000, OTHER, Region.EU)))
        // dining 5% capped 250, grocery not chosen 1%, EU 1%
        assertEquals(aed(250 + 40 + 10), high.earnedUnits)
        val salik = CashbackEngine.earn(c, listOf(spend(100, SALIK_TRANSPORT, merchant = "SALIK")))
        assertEquals(aed(0), salik.earnedUnits)
    }

    @Test fun `points card converts with point value`() {
        val c = ctx(pointsCard)
        val r = CashbackEngine.earn(c, listOf(spend(1000, OTHER), spend(1000, TRAVEL_AIR, merchant = "AIRARABIA.COM")))
        assertEquals(aed(600), r.earnedUnits)
        assertEquals(aed(24), r.valueAed)
    }

    @Test fun `merchant pattern rate wins over category`() {
        val r = CashbackEngine.earn(ctx(pointsCard), listOf(spend(100, OTHER, merchant = "AIR ARABIA PJSC")))
        assertEquals(aed(35), r.earnedUnits)
    }

    @Test fun `no matching rate gives zero`() {
        val c = ctx(card("x", "X", com.nikhil914.cashback.engine.model.RuleVersion("2026-01-01", rates = listOf(com.nikhil914.cashback.engine.model.CategoryRate(DINING, 5.0)))))
        val r = CashbackEngine.earn(c, listOf(spend(100, FUEL)))
        assertEquals(aed(0), r.earnedUnits)
        assertEquals("none", r.buckets.single().key)
    }

    @Test fun `rule version by date`() {
        val old = adcb365.ruleVersions.first().copy(effectiveFrom = "2025-01-01", effectiveTo = "2026-06-30", overallCapAed = 500.0)
        val c = adcb365.copy(ruleVersions = listOf(old, adcb365.ruleVersions.first()))
        assertEquals(500.0, c.ruleFor("2026-03-01")!!.overallCapAed)
        assertEquals(1000.0, c.ruleFor("2026-12-01")!!.overallCapAed)
        assertEquals(500.0, c.ruleFor("2020-01-01")!!.overallCapAed)
    }
}
