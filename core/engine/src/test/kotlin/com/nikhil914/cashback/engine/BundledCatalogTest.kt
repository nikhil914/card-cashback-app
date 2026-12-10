package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category.DINING
import com.nikhil914.cashback.engine.model.Category.FUEL
import com.nikhil914.cashback.engine.model.Category.GROCERY
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.io.File

/** Runs against the private catalog when it has been copied into the app assets (it is not in git). */
class BundledCatalogTest {
    private val file = File("../../app/src/main/assets/catalog.json")

    @Test fun `bundled adcb 365 matches the worked example`() {
        assumeTrue(file.exists(), "catalog.json not present")
        val catalog = CatalogJson.decode(file.readText())
        val card = catalog.cards.first { it.id == "adcb-365-cashback-credit-card" }
        val c = CardContext(card, card.ruleFor("2026-12-01")!!)
        fun mix(total: Int) = listOf(spend(total * 0.6, DINING), spend(total * 0.2, FUEL), spend(total * 0.2, GROCERY))
        assertEquals(aed(0), CashbackEngine.earn(c, listOf(spend(4999, DINING))).earnedUnits)
        assertEquals(aed(260), CashbackEngine.earn(c, mix(5000)).earnedUnits)
        assertEquals(aed(780), CashbackEngine.earn(c, mix(15000)).earnedUnits)
        assertEquals(aed(1000), CashbackEngine.earn(c, mix(25000)).earnedUnits)
        catalog.cards.forEach { assertEquals(true, it.ruleVersions.isNotEmpty()) }
    }
}
