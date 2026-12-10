package com.nikhil914.cashback.engine

import java.math.BigDecimal
import java.math.RoundingMode

/** Rough AED rates used only when the limit drop cannot give the real amount. Marked as estimates. */
object Fx {
    private val perUnit: Map<String, String> = mapOf(
        "AED" to "1", "USD" to "3.6725", "EUR" to "4.25", "GBP" to "4.90", "INR" to "0.042",
        "PKR" to "0.013", "PHP" to "0.063", "SAR" to "0.979", "QAR" to "1.009", "OMR" to "9.54",
        "BHD" to "9.74", "KWD" to "11.95", "EGP" to "0.075", "JPY" to "0.024", "CNY" to "0.51",
        "THB" to "0.11", "SGD" to "2.85", "TRY" to "0.086", "GEL" to "1.36", "CHF" to "4.60",
        "AUD" to "2.40", "CAD" to "2.65", "LKR" to "0.012", "NPR" to "0.026", "MYR" to "0.85",
        "IDR" to "0.00022", "AZN" to "2.16", "AMD" to "0.0095",
    )

    val euCurrencies = setOf("EUR", "SEK", "DKK", "PLN", "CZK", "HUF", "RON", "BGN")

    fun hasRate(currency: String): Boolean = currency.uppercase() in perUnit

    fun toAedEstimate(amount: BigDecimal, currency: String): BigDecimal? =
        perUnit[currency.uppercase()]?.let { amount.multiply(BigDecimal(it)).setScale(2, RoundingMode.HALF_UP) }
}
