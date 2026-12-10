package com.nikhil914.cashback.engine

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object Money {
    val ZERO: BigDecimal = BigDecimal.ZERO.setScale(2)
    private val HUNDRED = BigDecimal(100)

    fun of(value: Double): BigDecimal = BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP)
    fun of(value: String): BigDecimal = BigDecimal(value).setScale(2, RoundingMode.HALF_UP)
    fun of(value: Long): BigDecimal = BigDecimal(value).setScale(2)

    fun fromFils(fils: Long): BigDecimal = BigDecimal.valueOf(fils, 2)
    fun toFils(aed: BigDecimal): Long = aed.setScale(2, RoundingMode.HALF_UP).unscaledValue().toLong()

    fun pct(amount: BigDecimal, ratePct: Double): BigDecimal =
        amount.multiply(BigDecimal(ratePct.toString())).divide(HUNDRED, 2, RoundingMode.HALF_UP)

    fun min(a: BigDecimal, b: BigDecimal?): BigDecimal = if (b == null || a <= b) a else b

    private val symbols = DecimalFormatSymbols(Locale.US)

    fun format(amount: BigDecimal): String {
        val fmt = DecimalFormat("#,##0.00", symbols)
        return "AED " + fmt.format(amount.setScale(2, RoundingMode.HALF_UP))
    }

    fun formatShort(amount: BigDecimal): String {
        val scaled = amount.setScale(2, RoundingMode.HALF_UP)
        val pattern = if (scaled.stripTrailingZeros().scale() <= 0) "#,##0" else "#,##0.00"
        return "AED " + DecimalFormat(pattern, symbols).format(scaled)
    }
}


fun Iterable<BigDecimal>.sumMoney(): BigDecimal = fold(Money.ZERO) { acc, v -> acc + v }

fun BigDecimal.atLeastZero(): BigDecimal = if (signum() < 0) Money.ZERO else this
