package com.nikhil914.cashback.engine.model

import kotlinx.serialization.Serializable

@Serializable
enum class RewardType { CASHBACK, POINTS, MILES, OTHER }

@Serializable
enum class Period { CALENDAR_MONTH, STATEMENT_CYCLE }

@Serializable
enum class SpendBasis { TOTAL, ELIGIBLE }

@Serializable
enum class MeasuredIn { SAME_PERIOD, PREVIOUS_PERIOD }

@Serializable
enum class RateUnit { PERCENT_VALUE, POINTS_PER_100_AED }

@Serializable
enum class Region { LOCAL, INTERNATIONAL, EU, ANY }

@Serializable
enum class Category {
    INTERNATIONAL, DINING, GROCERY, FUEL, SALIK_TRANSPORT, STREAMING_AI, ONLINE, EWALLET, FASHION,
    ELECTRONICS, ENTERTAINMENT, TRAVEL_AIR, TRAVEL_HOTEL, EDUCATION, UTILITIES, TELECOM, GOVERNMENT,
    INSURANCE, RENT, CHARITY, AUTO, OTHER,
}

object CardStatus {
    const val VERIFIED = "verified"
    const val USER_VERIFIED = "user_verified"
    const val PARTIAL = "partial"
    const val UNVERIFIED = "unverified"
    const val CONFLICT = "conflict"

    fun usableForAdvice(status: String): Boolean = status == VERIFIED || status == USER_VERIFIED
}

@Serializable
data class Catalog(
    val version: Int,
    val generatedAt: String,
    val notes: String? = null,
    val cards: List<CatalogCard>,
)

@Serializable
data class CatalogCard(
    val id: String,
    val bank: String,
    val name: String,
    val network: String? = null,
    val islamic: Boolean = false,
    val rewardType: RewardType,
    val pointValueAed: Double? = null,
    val minSalaryAed: Double? = null,
    val annualFeeAed: Double? = null,
    val annualFeeWaiver: String? = null,
    val fxFeePct: Double? = null,
    val monthlyInterestPct: Double? = null,
    val lateFeeAed: Double? = null,
    val sourceUrl: String,
    val bankUrl: String? = null,
    val verifiedOn: String? = null,
    val status: String,
    val gotchas: List<String> = emptyList(),
    val ruleVersions: List<RuleVersion>,
) {
    val usableForAdvice: Boolean get() = CardStatus.usableForAdvice(status)

    /** Rule version in force on [isoDate] (yyyy-MM-dd), or the earliest one if none has started. */
    fun ruleFor(isoDate: String): RuleVersion? =
        ruleVersions
            .filter { it.effectiveFrom <= isoDate && (it.effectiveTo == null || isoDate <= it.effectiveTo) }
            .maxByOrNull { it.effectiveFrom }
            ?: ruleVersions.minByOrNull { it.effectiveFrom }
}

@Serializable
data class RuleVersion(
    val effectiveFrom: String,
    val effectiveTo: String? = null,
    val period: Period = Period.CALENDAR_MONTH,
    val minSpend: MinSpend? = null,
    val tiers: List<Tier> = emptyList(),
    val rates: List<CategoryRate> = emptyList(),
    val overallCapAed: Double? = null,
    val capPctOfCreditLimit: Double? = null,
    val onlyWithinCreditLimit: Boolean = false,
    val chosenCategories: ChooseRule? = null,
    val chosenCategoryCapAed: Double? = null,
    val chosenMatchers: Map<Category, Matcher> = emptyMap(),
    val rateUnit: RateUnit = RateUnit.PERCENT_VALUE,
    val exclusions: List<Matcher> = emptyList(),
)

@Serializable
data class MinSpend(
    val amountAed: Double,
    val basis: SpendBasis = SpendBasis.TOTAL,
    val belowRatePct: Double = 0.0,
    val measuredIn: MeasuredIn = MeasuredIn.SAME_PERIOD,
)

@Serializable
data class Tier(
    val minTotalSpendAed: Double,
    val rates: List<CategoryRate> = emptyList(),
    val chosenRatePct: Double? = null,
    val overallCapAed: Double? = null,
)

@Serializable
data class CategoryRate(
    val category: Category,
    val ratePct: Double,
    val capAed: Double? = null,
    val region: Region = Region.LOCAL,
    val matchers: List<Matcher> = emptyList(),
)

@Serializable
data class Matcher(
    val mcc: List<Int> = emptyList(),
    val merchantRegex: String? = null,
    val note: String? = null,
)

@Serializable
data class ChooseRule(val count: Int, val options: List<Category>)
