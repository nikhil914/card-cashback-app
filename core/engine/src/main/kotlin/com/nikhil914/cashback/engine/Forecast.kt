package com.nikhil914.cashback.engine

import com.nikhil914.cashback.engine.model.Category
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

data class CategoryForecast(
    val category: Category,
    val spentSoFar: BigDecimal,
    /** Expected spend for the whole month. */
    val expectedTotal: BigDecimal,
    /** Bills seen every month (DEWA, Netflix) that have not come in yet. */
    val recurringDue: BigDecimal,
) {
    val remaining: BigDecimal get() = (expectedTotal - spentSoFar).max(Money.ZERO)
}

data class RecurringBill(val merchant: String, val category: Category, val typicalAed: BigDecimal, val dayOfMonth: Int)

data class MonthForecast(
    val month: YearMonth,
    val categories: List<CategoryForecast>,
    val recurring: List<RecurringBill>,
    /** Recurring bills that have not come in this month yet. */
    val dueBills: List<RecurringBill>,
    /** Months of history behind the forecast; 0 means it is based on this month's pace only. */
    val historyMonths: Int,
) {
    val expectedTotal: BigDecimal get() = categories.map { it.expectedTotal }.sumMoney()
    val spentSoFar: BigDecimal get() = categories.map { it.spentSoFar }.sumMoney()
    val remaining: Map<Category, BigDecimal> get() = categories.associate { it.category to it.remaining }.filterValues { it.signum() > 0 }
}

/**
 * Predicts this calendar month's spend per category from up to six past months.
 * Recurring bills are found by merchant and added when they have not posted yet; the rest blends the
 * past monthly average with this month's pace, trusting the pace more as the month goes on.
 */
object Forecaster {
    private val WEIGHTS = listOf(0.4, 0.25, 0.15, 0.1, 0.05, 0.05)

    fun forecast(history: List<Spend>, today: LocalDate): MonthForecast {
        val month = YearMonth.from(today)
        val byMonth = history.groupBy { YearMonth.from(Periods.localDate(it.timestamp)) }
        val thisMonth = byMonth[month].orEmpty()
        val past = (1..WEIGHTS.size).map { month.minusMonths(it.toLong()) }.filter { byMonth[it].orEmpty().isNotEmpty() }

        val recurring = recurringBills(byMonth, month)
        val recurringKeys = recurring.map { key(it.merchant) }.toSet()
        fun isRecurring(s: Spend) = s.merchant?.let { key(it) in recurringKeys } == true

        val elapsed = today.dayOfMonth.toDouble()
        val length = month.lengthOfMonth().toDouble()
        val trustPace = (elapsed / length).coerceIn(0.0, 1.0)

        val cats = (past.flatMap { byMonth.getValue(it) } + thisMonth).map { it.category }.toSet()
        val out = cats.map { cat ->
            val spent = thisMonth.filter { it.category == cat }.map { it.amountAed }.sumMoney()
            val spentVariable = thisMonth.filter { it.category == cat && !isRecurring(it) }.map { it.amountAed }.sumMoney()

            var wSum = 0.0
            var avg = 0.0
            past.forEach { m ->
                val w = WEIGHTS[(month.monthsSince(m) - 1).coerceIn(0, WEIGHTS.lastIndex)]
                val total = byMonth.getValue(m).filter { it.category == cat && !isRecurring(it) }.sumOf { it.amountAed.toDouble() }
                avg += w * total
                wSum += w
            }
            val historyAvg = if (wSum > 0) avg / wSum else null
            val pace = spentVariable.toDouble() / elapsed * length
            val variable = when {
                historyAvg == null -> pace
                else -> historyAvg * (1 - trustPace) + pace * trustPace
            }.coerceAtLeast(spentVariable.toDouble())

            val billsThisCat = recurring.filter { it.category == cat }
            val billsPaid = billsThisCat.filter { b -> thisMonth.any { it.merchant != null && key(it.merchant) == key(b.merchant) } }
            val due = (billsThisCat - billsPaid.toSet()).map { it.typicalAed }.sumMoney()
            val paidRecurring = spent - spentVariable

            CategoryForecast(
                category = cat,
                spentSoFar = spent,
                expectedTotal = (Money.of(variable) + paidRecurring + due).setScale(2, RoundingMode.HALF_UP),
                recurringDue = due,
            )
        }.filter { it.expectedTotal.signum() > 0 }.sortedByDescending { it.expectedTotal }

        val due = recurring.filter { b -> thisMonth.none { it.merchant != null && key(it.merchant) == key(b.merchant) } }
        return MonthForecast(month, out, recurring, due, past.size)
    }

    /** Merchants charged in at least two of the last three months at a similar amount. */
    fun recurringBills(byMonth: Map<YearMonth, List<Spend>>, month: YearMonth): List<RecurringBill> {
        val last3 = (1..3).map { month.minusMonths(it.toLong()) }
        val perMerchant = HashMap<String, MutableList<Spend>>()
        for (m in last3) {
            byMonth[m].orEmpty().filter { it.merchant != null && it.amountAed.signum() > 0 }
                .groupBy { key(it.merchant!!) }
                .forEach { (k, v) -> perMerchant.getOrPut(k) { mutableListOf() } += v.maxBy { it.amountAed } }
        }
        return perMerchant.mapNotNull { (_, list) ->
            if (list.size < 2) return@mapNotNull null
            val amounts = list.map { it.amountAed.toDouble() }.sorted()
            val median = amounts[amounts.size / 2]
            if (amounts.any { it < median * 0.6 || it > median * 1.4 }) return@mapNotNull null
            val first = list.first()
            RecurringBill(
                merchant = first.merchant!!,
                category = first.category,
                typicalAed = Money.of(median),
                dayOfMonth = list.map { Periods.localDate(it.timestamp).dayOfMonth }.sorted()[list.size / 2],
            )
        }.sortedBy { it.dayOfMonth }
    }

    private fun key(merchant: String) = merchant.uppercase().filter { it.isLetter() || it == ' ' }.trim().split(' ').take(2).joinToString(" ")

    private fun YearMonth.monthsSince(other: YearMonth): Int = (year - other.year) * 12 + (monthValue - other.monthValue)
}
