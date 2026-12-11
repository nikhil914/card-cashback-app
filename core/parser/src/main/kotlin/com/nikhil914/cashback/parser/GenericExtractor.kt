package com.nikhil914.cashback.parser

import java.math.BigDecimal

data class GenericCandidate(
    val currency: String,
    val amount: BigDecimal,
    val last4: String?,
    val merchant: String?,
    val looksLikePayment: Boolean,
    val looksLikeRefund: Boolean,
)

/** Fallback for messages no template matches but that look like card transactions. */
object GenericExtractor {
    private val money = Regex("""\b([A-Z]{3})\.?\s?([\d][\d,]*(?:\.\d{1,2})?)\b""")
    private val moneyAfter = Regex("""\b([\d][\d,.]*\d)\s?([A-Z]{3})\b""")
    /** "Dhs 25", "DH25.00" and lower-case "aed 25" all mean dirhams. */
    private val dirhams = Regex("""(?i)\b(?:AED|Dhs?)\.?\s?([\d][\d,]*(?:\.\d{1,2})?)\b""")
    private val card = Regex("""(?i)(?:card|ending|no\.?)\D{0,20}?[Xx*•]*(\d{4})\b""")
    /** Masked numbers with no "card" word, as wallet apps show them: "Visa •••• 1234", "XXXX1234". */
    private val masked = Regex("""(?:[•*Xx·]{2,}|\.{3,})\s?(\d{4})\b""")
    private val merchant = Regex("""(?i)\b(?:at|to)\s+([A-Z0-9][A-Z0-9 &'.*\-/]{2,40}?)(?:[.,]|\s+on\s|\s+with\s|$)""")
    private val spendWord = Regex(
        """(?i)\b(purchase[ds]?|spent|spend|used|debited|charged|paid|payment of|transaction|txn|withdrawn|withdrawal|""" +
            """authori[sz]ed|refund(?:ed)?|reversal|credited back|tap(?:ped)?|contactless)\b""",
    )

    /** Messages that mention a card and an amount but are not a completed spend. */
    private val notSpend = Regex(
        """(?i)\bOTP\b|one.?time.?pass|verification code|\bdeclined\b|\bfailed\b|not (?:been )?(?:successful|approved|processed)|""" +
            """unsuccessful|insufficient|could not be|was not completed|\bminimum (?:amount )?due\b|\btotal (?:amount )?due\b|""" +
            """statement (?:is ready|generated|date)|\bdue date\b""",
    )

    /** Promotion words. A message with these and no spend word is an offer, not a transaction. */
    private val promo = Regex(
        """(?i)\d+\s?%\s?(?:off|cash ?back|discount)|\bcash ?back\b|\bpromo ?code\b|\buse code\b|\boffer\b|\bvalid (?:till|until)\b|""" +
            """\bwin\b|\bapply now\b|\bT&Cs? apply\b|\benjoy\b|\bpre-?approved\b""",
    )

    private val currencies = setOf(
        "AED", "USD", "EUR", "GBP", "INR", "SAR", "QAR", "OMR", "BHD", "KWD", "PKR", "PHP", "EGP", "GEL", "TRY", "THB",
        "SGD", "JPY", "CNY", "CHF", "AUD", "CAD", "LKR", "NPR", "MYR", "IDR", "HKD", "KRW", "ZAR", "NZD", "SEK", "NOK",
        "DKK", "PLN", "CZK", "HUF", "RUB", "MAD", "JOD", "BDT", "VND", "MXN", "BRL",
    )

    fun extract(body: String): GenericCandidate? {
        val text = body.replace('\u00A0', ' ').replace(Regex("""\s+"""), " ").trim()
        if (notSpend.containsMatchIn(text)) return null
        if (promo.containsMatchIn(text) && !spendWord.containsMatchIn(text)) return null
        val (cur, amt) = money.findAll(text).firstOrNull { it.groupValues[1] in currencies }
            ?.let { it.groupValues[1] to it.groupValues[2] }
            ?: moneyAfter.findAll(text).firstOrNull { it.groupValues[2] in currencies }
                ?.let { it.groupValues[2] to it.groupValues[1] }
            ?: dirhams.find(text)?.let { "AED" to it.groupValues[1] }
            ?: return null
        val amount = Amounts.parse(amt) ?: return null
        if (amount.signum() <= 0) return null
        val last4 = card.find(text)?.groupValues?.get(1) ?: masked.find(text)?.groupValues?.get(1)
        if (last4 == null && !text.contains("card", ignoreCase = true)) return null
        val lower = text.lowercase()
        return GenericCandidate(
            currency = cur,
            amount = amount,
            last4 = last4,
            merchant = merchant.find(text)?.groupValues?.get(1)?.trim(),
            looksLikePayment = lower.contains("payment") && (lower.contains("towards") || lower.contains("received") || lower.contains("against")),
            looksLikeRefund = lower.contains("refund") || lower.contains("reversal") || lower.contains("credited back"),
        )
    }

    /**
     * Cheap check run on messages from senders and apps that are not on the bank lists: does this look like a
     * card spend at all? Only messages that pass are parsed and stored, for the user to confirm.
     */
    fun looksLikeCardSpend(body: String): Boolean {
        val c = extract(body) ?: return false
        return !c.looksLikePayment && (c.last4 != null || spendWord.containsMatchIn(body))
    }

    /**
     * Builds a template pattern from a sample message and the substrings the user marked.
     * Marked values become named groups; everything else is matched literally, with digits generalised.
     */
    fun buildPattern(sample: String, marked: Map<String, String>): String? {
        val spans = marked.mapNotNull { (name, value) ->
            val at = sample.indexOf(value)
            if (value.isBlank() || at < 0) null else Triple(at, at + value.length, name)
        }.sortedBy { it.first }
        if (spans.isEmpty()) return null
        for (i in 1 until spans.size) if (spans[i].first < spans[i - 1].second) return null
        val sb = StringBuilder()
        var pos = 0
        for ((start, end, name) in spans) {
            sb.append(literal(sample.substring(pos, start)))
            sb.append("(?P<").append(name).append(">").append(groupBody(name)).append(")")
            pos = end
        }
        val tail = sample.substring(pos).takeWhile { it != '\n' }.take(20)
        sb.append(literal(tail))
        return sb.toString()
    }

    private fun groupBody(name: String) = when (name) {
        "amount", "available", "total_due", "min_due" -> """[\d.,]+"""
        "last4" -> """\d{4}"""
        "currency" -> "[A-Z]{3}"
        else -> ".+?"
    }

    private fun literal(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isDigit() -> {
                    while (i < s.length && s[i].isDigit()) i++
                    sb.append("""\d+""")
                    continue
                }
                c.isWhitespace() -> {
                    while (i < s.length && s[i].isWhitespace()) i++
                    sb.append("""\s+""")
                    continue
                }
                c.isLetter() -> sb.append(c)
                else -> sb.append('\\').append(c)
            }
            i++
        }
        return sb.toString()
    }
}
