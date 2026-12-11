package com.nikhil914.cashback.parser

/** A catalog card the scan can match against. */
data class ScanCandidate(val id: String, val bank: String, val name: String)

data class ScanMatch(val card: ScanCandidate, val score: Int)

/**
 * What a photo of a card says. Only the last four digits of the card number are kept;
 * the full number never leaves [CardScan.read].
 */
data class CardScanResult(
    val bank: String?,
    val last4: String?,
    val matches: List<ScanMatch>,
) {
    /** The match to preselect: clearly ahead of the next one. */
    val best: ScanCandidate?
        get() {
            val top = matches.firstOrNull() ?: return null
            val second = matches.getOrNull(1)?.score ?: 0
            return top.card.takeIf { top.score >= MIN_SCORE && top.score > second }
        }

    companion object {
        const val MIN_SCORE = 3
    }
}

/** Reads text recognised on a card photo: bank, card product and last four digits. */
object CardScan {
    private val generic = setOf(
        "credit", "card", "cards", "bank", "the", "of", "and", "visa", "mastercard", "master", "amex",
        "american", "express", "signature", "infinite", "world", "elite", "titanium", "gold", "classic",
        "islamic", "covered", "debit", "pjsc", "valid", "thru", "from", "member", "since",
    )

    private val fullNumber = Regex("""(?<!\d)(\d{4})[ -]?(\d{4})[ -]?(\d{4})[ -]?(\d{4})(?!\d)""")
    private val amex = Regex("""(?<!\d)(\d{4})[ -]?(\d{6})[ -]?(\d{5})(?!\d)""")
    private val masked = Regex("""(?:[xX*•·.]{4}[ -]?){2,3}(\d{4})(?!\d)""")
    private val digitsLike = Regex("""(?<![A-Za-z0-9])[0-9OoIlSB|]{3,}(?![A-Za-z0-9])""")

    fun read(lines: List<String>, catalog: List<ScanCandidate>): CardScanResult {
        val text = lines.joinToString("\n")
        val last4 = last4(lines)
        val words = words(text)
        val textBank = Banks.inText(text)
        val tokenCounts = HashMap<String, Int>()
        val tokens = catalog.associateWith { c -> productTokens(c).also { t -> t.forEach { tokenCounts.merge(it, 1, Int::plus) } } }
        val matches = catalog.map { c ->
            var score = 0
            if (textBank != null && c.bank.equals(textBank, ignoreCase = true)) score += 4
            for (t in tokens.getValue(c)) {
                if (t in words) score += if (tokenCounts[t] == 1) 3 else 1
            }
            ScanMatch(c, score)
        }.filter { it.score > 0 }
            .sortedWith(compareByDescending<ScanMatch> { it.score }.thenBy { it.card.name.length })
        val bank = textBank ?: matches.firstOrNull()?.takeIf { it.score >= CardScanResult.MIN_SCORE }?.card?.bank
        return CardScanResult(bank, last4, matches.take(5))
    }

    /** Last four digits of the card number, from a full or masked number on one line. */
    fun last4(lines: List<String>): String? {
        val candidates = ArrayList<String>()
        for (raw in lines + lines.joinToString(" ")) {
            val line = fixDigits(raw)
            fullNumber.findAll(line).forEach { m ->
                val all = m.groupValues.drop(1).joinToString("")
                if (luhn(all)) return m.groupValues[4]
                candidates += m.groupValues[4]
            }
            amex.findAll(line).forEach { m ->
                val all = m.groupValues.drop(1).joinToString("")
                if (luhn(all)) return m.groupValues[3].takeLast(4)
            }
            masked.find(line)?.let { candidates += it.groupValues[1] }
        }
        return candidates.firstOrNull()
    }

    /** Swaps letters that OCR often reads in place of digits, in lines that already hold several digits. */
    fun fixDigits(line: String): String {
        if (line.count(Char::isDigit) < 4) return line
        return digitsLike.replace(line) { m -> m.value.map {
            when (it) {
                'O', 'o' -> '0'
                'I', 'l', '|' -> '1'
                'S' -> '5'
                'B' -> '8'
                else -> it
            }
        }.joinToString("") }
    }

    fun luhn(number: String): Boolean {
        if (number.length < 12 || number.any { !it.isDigit() }) return false
        var sum = 0
        number.reversed().forEachIndexed { i, ch ->
            var d = ch - '0'
            if (i % 2 == 1) { d *= 2; if (d > 9) d -= 9 }
            sum += d
        }
        return sum % 10 == 0
    }

    private fun words(text: String): Set<String> =
        text.lowercase().split(Regex("""[^a-z0-9+]+""")).filter { it.isNotBlank() }.toSet()

    /** Words of the card name that say which product it is, without the bank and generic words. */
    private fun productTokens(c: ScanCandidate): Set<String> {
        val bankWords = words(c.bank)
        return words(c.name).filter { it !in generic && it !in bankWords && (it.length >= 3 || it.any(Char::isDigit)) }.toSet()
    }
}
