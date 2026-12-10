package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.Category.*
import com.nikhil914.cashback.engine.model.CatalogCard
import com.nikhil914.cashback.engine.model.CategoryRate
import com.nikhil914.cashback.engine.model.ChooseRule
import com.nikhil914.cashback.engine.model.Matcher
import com.nikhil914.cashback.engine.model.MeasuredIn
import com.nikhil914.cashback.engine.model.MinSpend
import com.nikhil914.cashback.engine.model.Region
import com.nikhil914.cashback.engine.model.RewardType
import com.nikhil914.cashback.engine.model.RuleVersion
import com.nikhil914.cashback.engine.model.SpendBasis
import com.nikhil914.cashback.engine.model.Tier
import java.math.BigDecimal
import java.time.Instant

fun aed(v: Number): BigDecimal = Money.of(v.toString())

fun spend(amount: Number, cat: Category, region: Region = Region.LOCAL, merchant: String? = null, at: String = "2026-12-05T10:00:00Z") =
    Spend(aed(amount), cat, region, merchant, null, Instant.parse(at))

fun card(id: String, bank: String, rule: RuleVersion, status: String = "verified", type: RewardType = RewardType.CASHBACK, pointValue: Double? = null) =
    CatalogCard(
        id = id, bank = bank, name = id, rewardType = type, sourceUrl = "", status = status,
        pointValueAed = pointValue, ruleVersions = listOf(rule),
    )

fun ctx(c: CatalogCard, limit: Number? = null, chosen: Set<Category> = emptySet(), prev: PeriodTotals? = null) =
    CardContext(c, c.ruleVersions.first(), limit?.let { aed(it) }, chosen, prev)

/** ADCB 365 Cashback from 2026-07-01, as in the build spec worked example. */
val adcb365 = card(
    "adcb-365-cashback-credit-card", "ADCB",
    RuleVersion(
        effectiveFrom = "2026-07-01",
        minSpend = MinSpend(5000.0, SpendBasis.TOTAL, 0.0),
        overallCapAed = 1000.0,
        rates = listOf(
            CategoryRate(DINING, 6.0),
            CategoryRate(FUEL, 5.0),
            CategoryRate(SALIK_TRANSPORT, 5.0),
            CategoryRate(STREAMING_AI, 5.0),
            CategoryRate(GROCERY, 3.0),
            CategoryRate(UTILITIES, 0.5), CategoryRate(TELECOM, 0.5), CategoryRate(GOVERNMENT, 0.5),
            CategoryRate(EDUCATION, 0.5), CategoryRate(INSURANCE, 0.5), CategoryRate(AUTO, 0.5),
            CategoryRate(CHARITY, 0.5), CategoryRate(RENT, 0.5),
            CategoryRate(OTHER, 1.0),
            CategoryRate(OTHER, 1.0, region = Region.INTERNATIONAL),
            CategoryRate(OTHER, 0.5, region = Region.EU),
        ),
        exclusions = listOf(Matcher(merchantRegex = "ADCB|SCHOOL FEE|BILL PAYMENT")),
    ),
)

/** Emirates Islamic Cashback Plus style tiered card: 10% on chosen spend categories above AED 17,500. */
val eiCashbackPlus = card(
    "ei-cashback-plus", "Emirates Islamic",
    RuleVersion(
        effectiveFrom = "2026-01-01",
        tiers = listOf(
            Tier(0.0, rates = listOf(CategoryRate(DINING, 1.0), CategoryRate(GROCERY, 1.0), CategoryRate(OTHER, 0.5))),
            Tier(5000.0, rates = listOf(CategoryRate(DINING, 5.0, 200.0), CategoryRate(GROCERY, 5.0, 200.0), CategoryRate(OTHER, 0.5))),
            Tier(17500.0, rates = listOf(CategoryRate(DINING, 10.0, 200.0), CategoryRate(GROCERY, 10.0, 200.0), CategoryRate(OTHER, 0.5))),
        ),
        onlyWithinCreditLimit = true,
    ),
)

val wio = card(
    "wio", "Wio",
    RuleVersion(effectiveFrom = "2026-01-01", capPctOfCreditLimit = 1.0, rates = listOf(CategoryRate(OTHER, 5.0))),
)

val fabLike = card(
    "fab", "FAB",
    RuleVersion(
        effectiveFrom = "2026-01-01",
        minSpend = MinSpend(3000.0, SpendBasis.ELIGIBLE, 0.0, MeasuredIn.PREVIOUS_PERIOD),
        overallCapAed = 1000.0,
        onlyWithinCreditLimit = true,
        rates = listOf(
            CategoryRate(GROCERY, 5.0, 150.0, matchers = listOf(Matcher(mcc = listOf(5411)))),
            CategoryRate(DINING, 5.0, 150.0),
            CategoryRate(OTHER, 3.0, region = Region.INTERNATIONAL),
            CategoryRate(OTHER, 1.0),
        ),
        exclusions = listOf(Matcher(merchantRegex = "EXCHANGE|INSURANCE")),
    ),
)

val alHilal = card(
    "al-hilal", "Al Hilal",
    RuleVersion(
        effectiveFrom = "2026-01-01",
        overallCapAed = 500.0,
        chosenCategories = ChooseRule(2, listOf(DINING, GROCERY, FUEL, INTERNATIONAL, EDUCATION)),
        tiers = listOf(Tier(0.0, chosenRatePct = 1.0), Tier(3000.01, chosenRatePct = 3.0), Tier(8000.01, chosenRatePct = 5.0)),
        chosenCategoryCapAed = 250.0,
        rates = listOf(CategoryRate(OTHER, 1.0), CategoryRate(OTHER, 1.0, region = Region.EU)),
        exclusions = listOf(Matcher(merchantRegex = "SALIK|DARB")),
    ),
)

val perCategoryCap = card(
    "cat-cap", "Test",
    RuleVersion(effectiveFrom = "2026-01-01", rates = listOf(CategoryRate(DINING, 5.0, 200.0), CategoryRate(OTHER, 0.0))),
)

val pointsCard = card(
    "air", "RAKBANK",
    RuleVersion(
        effectiveFrom = "2026-01-01",
        rateUnit = com.nikhil914.cashback.engine.model.RateUnit.POINTS_PER_100_AED,
        rates = listOf(CategoryRate(OTHER, 25.0), CategoryRate(TRAVEL_AIR, 35.0, region = Region.ANY, matchers = listOf(Matcher(merchantRegex = "AIR ?ARABIA")))),
    ),
    type = RewardType.MILES, pointValue = 0.04,
)
