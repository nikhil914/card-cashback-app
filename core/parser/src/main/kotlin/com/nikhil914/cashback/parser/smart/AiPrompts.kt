package com.nikhil914.cashback.parser.smart

import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.parser.Amounts
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigDecimal
import java.time.LocalDate

/** What a model read from one SMS. */
data class SmsRead(
    val kind: Kind,
    val amount: BigDecimal? = null,
    val currency: String = "AED",
    val merchant: String? = null,
    val last4: String? = null,
    val offerType: String? = null,
    val offerValue: String? = null,
    val bank: String? = null,
    val promoCode: String? = null,
    val minSpend: BigDecimal? = null,
    val endDate: LocalDate? = null,
) {
    enum class Kind { PURCHASE, REFUND, OFFER, OTHER }
}

/** A "which card for ..." question, split into what the advisor needs. */
data class Question(val merchant: String?, val amount: BigDecimal?, val category: Category?)

/**
 * Prompts for a small on-device model and strict parsers for its answers. The model only ever
 * labels or extracts: cashback numbers always come from the rules engine, never from the model.
 */
object AiPrompts {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val categoryHelp = listOf(
        Category.GROCERY to "supermarkets, hypermarkets, groceries, butchers, quick grocery delivery",
        Category.DINING to "restaurants, cafes, cafeterias, fast food, food delivery apps",
        Category.FUEL to "petrol stations",
        Category.SALIK_TRANSPORT to "Salik tolls, RTA, Nol, taxis, Careem/Uber rides, parking",
        Category.TELECOM to "mobile and internet bills (Etisalat/e&, du)",
        Category.UTILITIES to "electricity, water, gas, district cooling (DEWA, ADDC, SEWA, Empower)",
        Category.STREAMING_AI to "streaming and digital subscriptions, AI tools",
        Category.ONLINE to "online marketplaces (noon, Amazon)",
        Category.EWALLET to "wallet top-ups",
        Category.FASHION to "clothing, shoes, sportswear",
        Category.ELECTRONICS to "electronics and phone stores",
        Category.ENTERTAINMENT to "cinemas, theme parks, games, event tickets",
        Category.TRAVEL_AIR to "airlines",
        Category.TRAVEL_HOTEL to "hotels and stays",
        Category.EDUCATION to "schools, universities, courses",
        Category.INSURANCE to "insurance and takaful",
        Category.GOVERNMENT to "government services and fines",
        Category.RENT to "rent and property",
        Category.CHARITY to "charities",
        Category.AUTO to "car dealers, garages, tyres, car wash",
        Category.OTHER to "anything else (pharmacy, salon, clinic, laundry)",
    )

    fun categoryPrompt(merchants: List<String>): String = buildString {
        appendLine("You sort card transactions from the United Arab Emirates into spending categories.")
        appendLine("Categories:")
        categoryHelp.forEach { (c, help) -> appendLine("${c.name}: $help") }
        appendLine()
        appendLine("Merchant names as they appear on bank SMS:")
        merchants.forEachIndexed { i, m -> appendLine("${i + 1}. $m") }
        appendLine()
        appendLine("Answer with one line per merchant, in the form number|CATEGORY, and nothing else.")
        append("If you do not recognise a merchant, use OTHER.")
    }

    private val lineRx = Regex("""^\s*(\d+)\s*[|.:)\-]\s*([A-Z_]+)""")

    fun parseCategories(answer: String?, merchants: List<String>): Map<String, Category> {
        if (answer == null) return emptyMap()
        val out = HashMap<String, Category>()
        answer.lines().forEach { line ->
            val m = lineRx.find(line.uppercase()) ?: return@forEach
            val idx = m.groupValues[1].toIntOrNull()?.minus(1) ?: return@forEach
            val cat = runCatching { Category.valueOf(m.groupValues[2]) }.getOrNull() ?: return@forEach
            if (idx in merchants.indices && cat != Category.INTERNATIONAL) out[merchants[idx]] = cat
        }
        return out
    }

    fun smsPrompt(sender: String, body: String): String = """
        Read this SMS from "$sender", sent to a credit card holder in the UAE.
        Reply with only one JSON object, no other text, with these keys:
        "kind": "PURCHASE" for a card purchase, "REFUND" for a refund or reversal, "OFFER" for a promotion, or "OTHER".
        "amount": the purchase amount as a number, or null.
        "currency": three-letter currency code, default "AED".
        "merchant": where the card was used, or the merchant of an offer, or null.
        "last4": last 4 digits of the card, or null.
        "offerType": for offers, "CASHBACK", "PERCENT_OFF" or "FIXED", else null.
        "offerValue": for offers, the percent or AED value as a number, else null.
        "bank": the bank or card the offer needs, or null.
        "promoCode": a promo code, or null.
        "minSpend": minimum spend in AED for the offer, or null.
        "endDate": last day of the offer as YYYY-MM-DD, or null.

        SMS:
        $body
    """.trimIndent()

    fun parseSms(answer: String?): SmsRead? {
        val obj = jsonObject(answer) ?: return null
        val kind = runCatching { SmsRead.Kind.valueOf(obj.str("kind")?.uppercase() ?: "OTHER") }.getOrDefault(SmsRead.Kind.OTHER)
        val amount = obj.str("amount")?.let(Amounts::parse)
        val read = SmsRead(
            kind = kind,
            amount = amount,
            currency = obj.str("currency")?.uppercase()?.takeIf { it.matches(Regex("[A-Z]{3}")) } ?: "AED",
            merchant = obj.str("merchant")?.trim()?.takeIf { it.length in 2..60 },
            last4 = obj.str("last4")?.filter(Char::isDigit)?.takeLast(4)?.takeIf { it.length == 4 },
            offerType = obj.str("offerType")?.uppercase()?.takeIf { it in setOf("CASHBACK", "PERCENT_OFF", "FIXED") },
            offerValue = obj.str("offerValue")?.let(Amounts::parse)?.toPlainString(),
            bank = obj.str("bank"),
            promoCode = obj.str("promoCode")?.takeIf { it.length in 3..20 },
            minSpend = obj.str("minSpend")?.let(Amounts::parse),
            endDate = obj.str("endDate")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        )
        // A spend without an amount is useless; an offer without a merchant or value is noise.
        return when (read.kind) {
            SmsRead.Kind.PURCHASE, SmsRead.Kind.REFUND -> read.takeIf { it.amount != null && it.amount.signum() > 0 }
            SmsRead.Kind.OFFER -> read.takeIf { it.merchant != null && it.offerValue != null && it.offerType != null }
            SmsRead.Kind.OTHER -> read
        }
    }

    fun questionPrompt(question: String): String = """
        A UAE credit card holder asks: "$question"
        Reply with only one JSON object with keys "merchant" (shop or brand named, or null),
        "amount" (number in AED, or null) and "category" (one of ${Category.entries.filter { it != Category.INTERNATIONAL }.joinToString(", ") { it.name }}, or null).
    """.trimIndent()

    fun parseQuestionAnswer(answer: String?): Question? {
        val obj = jsonObject(answer) ?: return null
        return Question(
            merchant = obj.str("merchant")?.trim()?.takeIf { it.length >= 2 },
            amount = obj.str("amount")?.let(Amounts::parse),
            category = obj.str("category")?.uppercase()?.let { runCatching { Category.valueOf(it) }.getOrNull() },
        )
    }

    private val amountRx = Regex("""(?i)(?:AED|DHS?|DH)?\s*(\d[\d,]*(?:\.\d+)?)\s*(?:AED|DHS?|DIRHAMS?)?""")
    private val fillers = Regex(
        """(?i)\b(which|what|best|card|cards|should|shall|can|could|do|does|i|me|my|to|use|pay|paying|spend|spending|for|at|on|in|from|with|the|a|an|today|now|tonight|buy|buying|order|ordering|aed|dhs?|dirhams?|of|is|it|this|that|please)\b""",
    )

    /** Reads "which card for noon 250?" without any model. */
    fun parseQuestion(question: String): Question {
        val amount = amountRx.findAll(question).mapNotNull { Amounts.parse(it.groupValues[1]) }.firstOrNull()
        val merchant = fillers.replace(question.replace(Regex("""[?!.,]"""), " "), " ")
            .replace(Regex("""\d[\d,]*(\.\d+)?"""), " ")
            .replace(Regex("""\s+"""), " ").trim()
            .takeIf { it.length >= 2 }
        val category = merchant?.let { m -> Category.entries.firstOrNull { c -> c.name.replace('_', ' ').equals(m, ignoreCase = true) } }
        return Question(merchant.takeIf { category == null }, amount, category)
    }

    private fun jsonObject(answer: String?): JsonObject? {
        if (answer == null) return null
        val start = answer.indexOf('{')
        val end = answer.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { json.parseToJsonElement(answer.substring(start, end + 1)) as? JsonObject }.getOrNull()
    }

    private fun JsonObject.str(key: String): String? =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }?.takeIf { it.isNotBlank() && it != "null" }
}
