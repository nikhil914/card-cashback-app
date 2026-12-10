package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.CatalogCard
import com.nikhil914.cashback.engine.model.CategoryRate
import com.nikhil914.cashback.engine.model.MeasuredIn
import com.nikhil914.cashback.engine.model.Matcher
import com.nikhil914.cashback.engine.model.RateUnit
import com.nikhil914.cashback.engine.model.Region
import com.nikhil914.cashback.engine.model.RuleVersion
import com.nikhil914.cashback.engine.model.SpendBasis
import com.nikhil914.cashback.engine.model.Tier
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant

/** One purchase (positive) or refund (negative), already converted to AED. */
data class Spend(
    val amountAed: BigDecimal,
    val category: Category,
    val region: Region = Region.LOCAL,
    val merchant: String? = null,
    val mcc: Int? = null,
    val timestamp: Instant = Instant.EPOCH,
    val id: String = "",
) {
    /** INTERNATIONAL as a category means foreign spend; rate lookup uses OTHER for it. */
    internal fun normalised(): Spend = when {
        category == Category.INTERNATIONAL && region == Region.LOCAL -> copy(region = Region.INTERNATIONAL)
        else -> this
    }
}

data class PeriodTotals(val total: BigDecimal, val eligible: BigDecimal)

/** Everything the engine needs to know about one held card for one period. */
data class CardContext(
    val card: CatalogCard,
    val rule: RuleVersion,
    val creditLimitAed: BigDecimal? = null,
    val chosenCategories: Set<Category> = emptySet(),
    val previousPeriod: PeriodTotals? = null,
)

data class BucketResult(
    val key: String,
    val label: String,
    val ratePct: Double,
    val spend: BigDecimal,
    val earned: BigDecimal,
    val capAed: BigDecimal?,
) {
    val capReached: Boolean get() = capAed != null && earned >= capAed
    val capLeft: BigDecimal? get() = capAed?.let { (it - earned).atLeastZero() }
}

data class EarnResult(
    val totalSpend: BigDecimal,
    val eligibleSpend: BigDecimal,
    val minSpendRequired: BigDecimal?,
    val minSpendProgress: BigDecimal,
    val minSpendMeasuredLastPeriod: Boolean,
    val minMet: Boolean,
    val tierIndex: Int?,
    val buckets: List<BucketResult>,
    val rawEarned: BigDecimal,
    val overallCap: BigDecimal?,
    /** Reward in the card's own unit: AED for cashback, points or miles otherwise. */
    val earnedUnits: BigDecimal,
    val valueAed: BigDecimal,
    val excludedSpend: BigDecimal,
    val clippedByLimit: BigDecimal,
) {
    val overallCapReached: Boolean get() = overallCap != null && rawEarned >= overallCap
    val capLeft: BigDecimal? get() = overallCap?.let { (it - earnedUnits).atLeastZero() }
    val minSpendGap: BigDecimal
        get() = minSpendRequired?.let { (it - minSpendProgress).atLeastZero() } ?: Money.ZERO

    fun bucket(key: String): BucketResult? = buckets.firstOrNull { it.key == key }
}

/** Where one spend lands under a card's rules. */
data class RateMatch(val key: String, val label: String, val ratePct: Double, val capAed: Double?)

object CashbackEngine {

    fun earn(ctx: CardContext, spends: List<Spend>): EarnResult {
        val rule = ctx.rule
        val sorted = spends.map { it.normalised() }.sortedBy { it.timestamp }
        val (counted, clipped) = clipToLimit(sorted, if (rule.onlyWithinCreditLimit) ctx.creditLimitAed else null)

        val excludedFlags = counted.map { isExcluded(rule, it) }
        val total = counted.map { it.amountAed }.sumMoney()
        val eligibleSpends = counted.filterIndexed { i, _ -> !excludedFlags[i] }
        val eligible = eligibleSpends.map { it.amountAed }.sumMoney()
        val excluded = total - eligible

        val minSpend = rule.minSpend
        val measuredLast = minSpend?.measuredIn == MeasuredIn.PREVIOUS_PERIOD
        val progress = when {
            minSpend == null -> total
            measuredLast -> ctx.previousPeriod?.let { if (minSpend.basis == SpendBasis.TOTAL) it.total else it.eligible } ?: Money.ZERO
            minSpend.basis == SpendBasis.TOTAL -> total
            else -> eligible
        }
        val minRequired = minSpend?.let { Money.of(it.amountAed) }
        val minMet = minRequired == null || progress >= minRequired

        val tierIndex = selectTier(rule.tiers, total)
        val tier = tierIndex?.let { rule.tiers[it] }

        val buckets: List<BucketResult> = if (!minMet) {
            val rate = minSpend!!.belowRatePct
            listOf(BucketResult("below-min", "below minimum", rate, eligible, Money.pct(eligible, rate).atLeastZero(), null))
        } else {
            val grouped = LinkedHashMap<String, Pair<RateMatch, BigDecimal>>()
            for (s in eligibleSpends) {
                val m = match(ctx, tier, s)
                val prev = grouped[m.key]
                grouped[m.key] = m to ((prev?.second ?: Money.ZERO) + s.amountAed)
            }
            grouped.values.map { (m, sum) ->
                val cap = m.capAed?.let { Money.of(it) }
                val earned = Money.min(Money.pct(sum, m.ratePct), cap).atLeastZero()
                BucketResult(m.key, m.label, m.ratePct, sum, earned, cap)
            }
        }

        val raw = buckets.map { it.earned }.sumMoney()
        val caps = listOfNotNull(
            (tier?.overallCapAed ?: rule.overallCapAed)?.let { Money.of(it) },
            rule.capPctOfCreditLimit?.let { pct -> ctx.creditLimitAed?.let { Money.pct(it, pct) } },
        )
        val overallCap = caps.minOrNull()
        val units = Money.min(raw, overallCap)
        return EarnResult(
            totalSpend = total,
            eligibleSpend = eligible,
            minSpendRequired = minRequired,
            minSpendProgress = progress,
            minSpendMeasuredLastPeriod = measuredLast,
            minMet = minMet,
            tierIndex = tierIndex,
            buckets = buckets,
            rawEarned = raw,
            overallCap = overallCap,
            earnedUnits = units,
            valueAed = toAed(ctx, units),
            excludedSpend = excluded,
            clippedByLimit = clipped,
        )
    }

    fun toAed(ctx: CardContext, units: BigDecimal): BigDecimal = when (ctx.rule.rateUnit) {
        RateUnit.PERCENT_VALUE -> units
        RateUnit.POINTS_PER_100_AED -> ctx.card.pointValueAed
            ?.let { units.multiply(BigDecimal(it.toString())).setScale(2, RoundingMode.HALF_UP) }
            ?: Money.ZERO
    }

    fun isExcluded(rule: RuleVersion, spend: Spend): Boolean =
        rule.exclusions.any { matches(it, spend, mccOnlyUnknownMatches = false) }

    internal fun selectTier(tiers: List<Tier>, total: BigDecimal): Int? {
        if (tiers.isEmpty()) return null
        var best: Int? = null
        tiers.forEachIndexed { i, t ->
            if (total >= Money.of(t.minTotalSpendAed) &&
                (best == null || t.minTotalSpendAed >= tiers[best!!].minTotalSpendAed)
            ) best = i
        }
        return best ?: tiers.indices.minBy { tiers[it].minTotalSpendAed }
    }

    /** Resolves the rate bucket for a spend, ignoring caps and minimum spend. */
    fun match(ctx: CardContext, tier: Tier?, spend: Spend): RateMatch {
        val rule = ctx.rule
        val s = spend.normalised()

        if (rule.chosenCategories != null && tier?.chosenRatePct != null) {
            val chosen = ctx.chosenCategories.filter { it in rule.chosenCategories.options }
            for (c in chosen) {
                if (chosenApplies(rule, c, s)) {
                    return RateMatch("chosen:$c", label(c), tier.chosenRatePct, rule.chosenCategoryCapAed)
                }
            }
        }

        val rates = if (tier != null && tier.rates.isNotEmpty()) tier.rates else rule.rates
        val regionOrder = regionOrder(s.region)

        // A rate tied to a merchant pattern wins whatever category the spend was given.
        rates.forEachIndexed { i, r ->
            if (r.matchers.any { it.merchantRegex != null } && r.region in regionOrder &&
                r.matchers.any { m -> m.merchantRegex != null && merchantMatches(m.merchantRegex, s.merchant) }
            ) return rateMatch(i, r)
        }

        val category = if (s.category == Category.INTERNATIONAL) Category.OTHER else s.category
        for (cat in listOf(category, Category.OTHER).distinct()) {
            for (region in regionOrder) {
                rates.forEachIndexed { i, r ->
                    if (r.category == cat && r.region == region && categoryMatcherOk(r, s, cat == category)) {
                        return rateMatch(i, r)
                    }
                }
            }
        }
        return RateMatch("none", "no reward", 0.0, null)
    }

    private fun rateMatch(index: Int, r: CategoryRate): RateMatch {
        val regionLabel = when (r.region) {
            Region.LOCAL, Region.ANY -> ""
            Region.INTERNATIONAL -> " (international)"
            Region.EU -> " (EU)"
        }
        return RateMatch("rate:$index", label(r.category) + regionLabel, r.ratePct, r.capAed)
    }

    private fun chosenApplies(rule: RuleVersion, chosen: Category, s: Spend): Boolean {
        if (chosen == Category.INTERNATIONAL) return s.region == Region.INTERNATIONAL
        if (s.category != chosen || s.region != Region.LOCAL) return false
        val m = rule.chosenMatchers[chosen] ?: return true
        return matches(m, s, mccOnlyUnknownMatches = true)
    }

    private fun categoryMatcherOk(r: CategoryRate, s: Spend, sameCategory: Boolean): Boolean {
        if (r.matchers.isEmpty()) return true
        if (!sameCategory) return false
        return r.matchers.any { matches(it, s, mccOnlyUnknownMatches = true) }
    }

    /**
     * A matcher with only an MCC list cannot be checked when the MCC is unknown (SMS alerts carry none).
     * For rate lookup the spend's category stands in for the MCC; for exclusions it never matches.
     */
    private fun matches(m: Matcher, s: Spend, mccOnlyUnknownMatches: Boolean): Boolean {
        if (m.merchantRegex != null && merchantMatches(m.merchantRegex, s.merchant)) return true
        if (m.mcc.isNotEmpty()) {
            if (s.mcc != null) return s.mcc in m.mcc
            return mccOnlyUnknownMatches && m.merchantRegex == null
        }
        return false
    }

    private val regexCache = java.util.concurrent.ConcurrentHashMap<String, Regex>()

    private fun merchantMatches(pattern: String, merchant: String?): Boolean {
        if (merchant.isNullOrBlank()) return false
        val rx = regexCache.getOrPut(pattern) { Regex(pattern, RegexOption.IGNORE_CASE) }
        return rx.containsMatchIn(merchant)
    }

    private fun regionOrder(region: Region): List<Region> = when (region) {
        Region.LOCAL -> listOf(Region.LOCAL, Region.ANY)
        Region.EU -> listOf(Region.EU, Region.INTERNATIONAL, Region.ANY)
        Region.INTERNATIONAL -> listOf(Region.INTERNATIONAL, Region.ANY)
        Region.ANY -> listOf(Region.ANY, Region.LOCAL)
    }

    private fun clipToLimit(spends: List<Spend>, limit: BigDecimal?): Pair<List<Spend>, BigDecimal> {
        if (limit == null) return spends to Money.ZERO
        var used = Money.ZERO
        var clipped = Money.ZERO
        val out = ArrayList<Spend>(spends.size)
        for (s in spends) {
            if (s.amountAed.signum() <= 0) {
                out += s
                continue
            }
            val room = (limit - used).atLeastZero()
            val take = Money.min(s.amountAed, room)
            used += take
            clipped += s.amountAed - take
            if (take.signum() > 0) out += s.copy(amountAed = take)
        }
        return out to clipped
    }

    fun label(c: Category): String = when (c) {
        Category.SALIK_TRANSPORT -> "Salik and transport"
        Category.STREAMING_AI -> "streaming and AI apps"
        Category.EWALLET -> "e-wallets"
        Category.TRAVEL_AIR -> "flights"
        Category.TRAVEL_HOTEL -> "hotels"
        Category.OTHER -> "other spend"
        else -> c.name.lowercase().replace('_', ' ')
    }
}
