package com.nikhil914.cashback.parser

import com.nikhil914.cashback.engine.DUBAI
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

enum class OfferType { PERCENT_OFF, CASHBACK, BOGO, FIXED, OTHER }

data class ParsedOffer(
    val sender: String,
    val merchant: String?,
    val type: OfferType,
    val value: BigDecimal?,
    val cardOrBank: String?,
    val promoCode: String?,
    val minSpendAed: BigDecimal?,
    val endDate: LocalDate?,
    val rawText: String,
) {
    /** Duplicate offers share merchant, value and end date. */
    val dedupKey: String get() = listOf(merchant?.uppercase(), type, value?.stripTrailingZeros()?.toPlainString(), endDate).joinToString("|")
}

/** Finds offers in promotional SMS from AD- senders and bank senders. */
object OfferParser {
    private val trigger = Regex("""(?i)(\d+\s?%\s?off|cash ?back|buy 1 get 1|buy one get one|\bBOGO\b|promo ?code|\bcode\s*:|valid (?:till|until)|\btill \d)""")
    private val percent = Regex("""(?i)(?:up to\s+)?(\d{1,3}(?:\.\d+)?)\s?%\s?(off|cash ?back|discount)?""")
    private val fixed = Regex("""(?i)(?:AED|Dhs?\.?)\s?([\d,]+(?:\.\d+)?)\s?(off|cash ?back|discount)""")
    private val code = Regex("""(?i)(?:promo ?code|use code|code)\s*[:\-]?\s*([A-Z0-9]{3,20})\b""")
    private val minSpend = Regex("""(?i)(?:min(?:imum)?\.? (?:spend|purchase|order)(?: of)?|on (?:spends?|orders?|purchases?) (?:of |above |over )?)\s*(?:AED|Dhs?\.?)\s?([\d,]+)""")
    private val validTill = Regex("""(?i)(?:valid (?:till|until|thru|through)|till|until|ends?|expires?(?: on)?)\s+(\d{1,2})(?:st|nd|rd|th)?[\s\-/]?([A-Za-z]{3,9}|\d{1,2})(?:[\s\-/,]+(\d{2,4}))?""")
    private val merchantAt = Regex("""\b(?:[Aa]t|[Oo]n|[Ff]rom|[Ww]ith)\s+([A-Z][A-Za-z0-9&'.\-]*(?:\s+[A-Z][A-Za-z0-9&'.\-]*){0,3})""")
    private val cardMention = Regex("""(?i)\b(FAB|ADCB|Emirates NBD|ENBD|RAKBANK|RAK ?BANK|Al Hilal|Mashreq|HSBC|Citi|DIB|ADIB|Emirates Islamic|Wio|Liv|CBD)\b[^.]{0,30}?\b(?:card|credit card|cards)\b""")
    private val stopWords = setOf("THE", "YOUR", "ALL", "ANY", "ORDERS", "ORDER", "PURCHASES", "SPENDS", "CARD", "CARDS", "AED", "DHS", "MIN", "TILL", "UNTIL", "VALID")

    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    fun isPromoSender(sender: String, bankSenders: Collection<String>): Boolean {
        val s = sender.uppercase()
        return s.startsWith("AD-") || bankSenders.any { s.contains(it.uppercase()) }
    }

    fun parse(sender: String, body: String, receivedAt: Instant): ParsedOffer? {
        val text = body.replace('\n', ' ')
        if (!trigger.containsMatchIn(text)) return null
        val lower = text.lowercase()

        val fixedMatch = fixed.find(text)
        val pctMatch = percent.find(text)
        val (type, value) = when {
            lower.contains("buy 1 get 1") || lower.contains("buy one get one") || Regex("""(?i)\bbogo\b""").containsMatchIn(text) ->
                OfferType.BOGO to null
            pctMatch != null && (pctMatch.groupValues[2].lowercase().replace(" ", "") == "cashback" || lower.contains("cashback") || lower.contains("cash back")) ->
                OfferType.CASHBACK to pctMatch.groupValues[1].toBigDecimal()
            pctMatch != null -> OfferType.PERCENT_OFF to pctMatch.groupValues[1].toBigDecimal()
            fixedMatch != null -> OfferType.FIXED to Amounts.parse(fixedMatch.groupValues[1])
            else -> OfferType.OTHER to null
        }
        val received = receivedAt.atZone(DUBAI).toLocalDate()
        return ParsedOffer(
            sender = sender,
            merchant = merchant(text, sender),
            type = type,
            value = value,
            cardOrBank = cardMention.find(text)?.groupValues?.get(1),
            promoCode = code.findAll(text).map { it.groupValues[1] }.firstOrNull { it.any(Char::isDigit) || it.all(Char::isUpperCase) }
                ?.takeIf { it.uppercase() !in stopWords },
            minSpendAed = minSpend.find(text)?.let { Amounts.parse(it.groupValues[1]) },
            endDate = validTill.find(text)?.let { endDate(it, received) },
            rawText = body,
        )
    }

    private fun merchant(text: String, sender: String): String? {
        val m = merchantAt.findAll(text).map { it.groupValues[1].trim() }
            .firstOrNull { cand -> cand.split(" ").first().uppercase() !in stopWords && !cand.first().isDigit() }
        if (m != null) return m.trimEnd('.', ',')
        return sender.uppercase().removePrefix("AD-").takeIf { it.isNotBlank() && it.none(Char::isDigit) }
    }

    private fun endDate(m: MatchResult, received: LocalDate): LocalDate? {
        val day = m.groupValues[1].toIntOrNull() ?: return null
        val monthRaw = m.groupValues[2]
        val month = monthRaw.toIntOrNull() ?: (months.indexOf(monthRaw.take(3).lowercase()) + 1).takeIf { it > 0 } ?: return null
        val yearRaw = m.groupValues[3]
        val year = when {
            yearRaw.length == 4 -> yearRaw.toInt()
            yearRaw.length == 2 -> 2000 + yearRaw.toInt()
            else -> received.year
        }
        val date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
        return if (yearRaw.isEmpty() && date.isBefore(received.minusDays(31))) date.plusYears(1) else date
    }
}
