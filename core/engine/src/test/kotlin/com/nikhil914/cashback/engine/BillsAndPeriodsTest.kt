package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category.DINING
import com.nikhil914.cashback.engine.model.Category.OTHER
import com.nikhil914.cashback.engine.model.Period
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate

class BillsAndPeriodsTest {
    private fun input(owed: Number?, min: Number?, paid: Number) = BillInput(
        LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 26), owed?.let { aed(it) }, min?.let { aed(it) },
        aed(paid), aed(300), 3.69, aed(241.5),
    )

    @Test fun `bill states`() {
        assertEquals(BillState.DUE, Bills.status(input(5000, 250, 0)).state)
        val partly = Bills.status(input(5000, 250, 1000))
        assertEquals(BillState.PARTLY_PAID, partly.state)
        assertEquals(aed(4000), partly.remaining)
        assertEquals(aed(0), partly.minimumRemaining)
        assertEquals(BillState.PAID_IN_FULL, Bills.status(input(5000, 250, 5000)).state)
        val credit = Bills.status(input(5000, 250, 5200))
        assertEquals(BillState.CREDIT, credit.state)
        assertEquals(aed(200), credit.credit)
        assertEquals(BillState.NO_STATEMENT, Bills.status(input(null, null, 0)).state)
        assertEquals(aed(175.28), Bills.status(input(5000, 250, 0)).interestIfMinimumOnly)
        assertEquals(25L, Bills.status(input(5000, 250, 0)).daysToDue(LocalDate.of(2026, 12, 1)))
    }

    @Test fun `statement date payment for utilisation`() {
        assertEquals(aed(3000), Bills.payBeforeStatement(aed(9000), aed(20000), 30))
        assertEquals(aed(0), Bills.payBeforeStatement(aed(1000), aed(20000), 30))
        assertEquals(45, Bills.utilisationPct(aed(9000), aed(20000)))
        assertEquals(0, Bills.utilisationPct(aed(9000), aed(0)))
    }

    @Test fun `calendar month in dubai time`() {
        val p = Periods.calendarMonth(LocalDate.of(2026, 2, 14))
        assertEquals(LocalDate.of(2026, 2, 1), p.start)
        assertEquals(LocalDate.of(2026, 2, 28), p.lastDay)
        // 31 Jan 21:00 UTC is 1 Feb 01:00 in Dubai
        assertTrue(Instant.parse("2026-01-31T21:00:00Z") in p)
        assertFalse(Instant.parse("2026-01-31T19:59:00Z") in p)
        assertEquals(14L, p.daysLeft(LocalDate.of(2026, 2, 15)))
        assertEquals(28L, p.daysTotal())
    }

    @Test fun `statement cycle puts statement date in next cycle`() {
        val c = Periods.statementCycle(LocalDate.of(2026, 12, 1), 1)
        assertEquals(LocalDate.of(2026, 12, 1), c.start)
        val before = Periods.statementCycle(LocalDate.of(2026, 11, 30), 1)
        assertEquals(LocalDate.of(2026, 11, 1), before.start)
        val short = Periods.statementCycle(LocalDate.of(2026, 2, 28), 31)
        assertEquals(LocalDate.of(2026, 2, 28), short.start)
        assertEquals(LocalDate.of(2026, 3, 31), short.endExclusive)
        assertEquals(LocalDate.of(2026, 11, 1), Periods.previous(c, Period.STATEMENT_CYCLE, 1).start)
        assertEquals(LocalDate.of(2026, 11, 1), Periods.periodFor(LocalDate.of(2026, 11, 9), Period.CALENDAR_MONTH, 5).start)
        assertEquals(LocalDate.of(2027, 1, 5), Periods.nextDayOfMonth(LocalDate.of(2026, 12, 9), 5))
    }

    @Test fun `money formatting and fils`() {
        assertEquals("AED 1,234.50", Money.format(aed(1234.5)))
        assertEquals("AED 1,000", Money.formatShort(aed(1000)))
        assertEquals("AED 12.34", Money.formatShort(aed(12.34)))
        assertEquals(123450L, Money.toFils(aed(1234.5)))
        assertEquals(aed(1234.5), Money.fromFils(123450))
        assertEquals(aed(36.73), Fx.toAedEstimate(aed(10), "usd"))
        assertNull(Fx.toAedEstimate(aed(10), "XYZ"))
    }

    @Test fun `tracker`() {
        val card = HeldCard(1, "ADCB", ctx(adcb365), listOf(spend(3000, DINING), spend(3000, OTHER)), aed(10000))
        val t = Trackers.build(card, Periods.calendarMonth(LocalDate.of(2026, 12, 10)), LocalDate.of(2026, 12, 10), aed(200))
        assertEquals(aed(210), t.earnedAed)
        assertEquals(aed(790), t.capLeftAed)
        assertEquals(aed(0), t.moreToUnlock)
        assertEquals(6.0, t.bestOpenRatePct)
        assertEquals(aed(13166.67), t.spendLeftAtBestRate)
        assertEquals(22L, t.daysLeft)
        assertEquals(aed(-10), t.postedDifference)
    }

    @Test fun `catalog json round trip ignores unknown keys`() {
        val text = """{"version":1,"generatedAt":"x","cards":[{"id":"a","bank":"B","name":"N","rewardType":"CASHBACK","sourceUrl":"",
            "status":"verified","extra":1,"ruleVersions":[{"effectiveFrom":"2026-01-01","chosenMatchers":{"INTERNATIONAL":{"note":"n"}},
            "rates":[{"category":"DINING","ratePct":5}]}]}]}"""
        val c = CatalogJson.decode(text)
        assertTrue(c.cards.single().usableForAdvice)
        val again = CatalogJson.decode(CatalogJson.encode(c))
        assertEquals(c, again)
        val rule = CatalogJson.decodeRule(CatalogJson.encodeRule(c.cards[0].ruleVersions[0]))
        assertEquals(c.cards[0].ruleVersions[0], rule)
    }
}
