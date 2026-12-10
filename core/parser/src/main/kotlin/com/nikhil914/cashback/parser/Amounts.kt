package com.nikhil914.cashback.parser

import java.math.BigDecimal

object Amounts {
    /** Parses `1,234.50`, `5000` and `4.920.00` (dots as thousands separators, the last dot is decimal). */
    fun parse(raw: String?): BigDecimal? {
        if (raw.isNullOrBlank()) return null
        var s = raw.trim().replace(",", "").replace(" ", "")
        if (s.count { it == '.' } > 1) {
            val last = s.lastIndexOf('.')
            s = s.substring(0, last).replace(".", "") + "." + s.substring(last + 1)
        }
        s = s.trimEnd('.')
        return s.toBigDecimalOrNull()?.setScale(2, java.math.RoundingMode.HALF_UP)
    }
}
