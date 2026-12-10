package com.nikhil914.cashback.parser.smart

/**
 * A stable key for one merchant across its branches and SMS spellings, so a correction made once
 * applies to "CARREFOUR MOE 1234", "CARREFOUR-MOE" and "Carrefour MOE LLC".
 */
object MerchantKey {
    private val legal = setOf(
        "LLC", "L.L.C", "L L C", "FZE", "FZCO", "FZ", "FZC", "FZLLC", "DMCC", "PJSC", "PSC", "CO", "COMPANY", "CORP",
        "INC", "LTD", "LIMITED", "EST", "ESTABLISHMENT", "TRADING", "TRD", "GENERAL", "GEN", "BR", "BRANCH", "OF",
        "THE", "SOLE", "PROPRIETORSHIP", "SPC", "WLL", "GROUP", "INTL", "INTERNATIONAL", "SHOP", "STORE", "OUTLET",
        "MALL", "CENTER", "CENTRE", "UAE", "AE", "ARE", "DXB", "AUH", "SHJ", "DUBAI", "ABU", "DHABI", "SHARJAH",
    )
    private val noise = Regex("""[^A-Z& ]""")

    /** Words of the merchant without numbers, legal suffixes or city names. */
    fun words(name: String): List<String> {
        val cleaned = noise.replace(name.uppercase().replace("L.L.C", " LLC ").replace("F.Z.E", " FZE "), " ")
        val all = cleaned.split(' ').filter { it.isNotBlank() }
        val kept = all.filter { it !in legal && it.length > 1 }
        return kept.ifEmpty { all }
    }

    /** First two meaningful words: enough to tell merchants apart, loose enough to join branches. */
    fun of(name: String): String = words(name).take(2).joinToString(" ")
}
