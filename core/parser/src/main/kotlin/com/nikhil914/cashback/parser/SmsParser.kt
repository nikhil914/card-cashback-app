package com.nikhil914.cashback.parser

import com.nikhil914.cashback.engine.DUBAI
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

enum class MessageType { PURCHASE, AUTH_HOLD, REFUND, PAYMENT, STATEMENT }

data class ParsedMessage(
    val bank: String,
    val type: MessageType,
    val last4: String? = null,
    val currency: String = "AED",
    val amount: BigDecimal? = null,
    val merchant: String? = null,
    /** Transaction time; the receive time when the message carries no date. */
    val timestamp: Instant,
    val dateFromMessage: Boolean = false,
    val available: BigDecimal? = null,
    val channel: String? = null,
    val statementDate: LocalDate? = null,
    val totalDue: BigDecimal? = null,
    val minDue: BigDecimal? = null,
    val dueDate: LocalDate? = null,
    val fromNotification: Boolean = false,
    val templateIndex: Int = -1,
) {
    val countsAsSpend: Boolean get() = type == MessageType.PURCHASE
}

class SmsParser(templates: List<Template>) {
    private val compiled = templates.map(Templates::compile)

    val templateCount: Int get() = compiled.size

    /** First matching template wins. Returns null when nothing matches. */
    fun parse(body: String, receivedAt: Instant, fromNotification: Boolean = false): ParsedMessage? {
        // Banks wrap lines and double spaces differently between SMS and app alerts; templates use single spaces.
        val text = body.replace('\u00A0', ' ').replace(WHITESPACE, " ").trim()
        for ((index, t) in compiled.withIndex()) {
            val isNotificationTemplate = t.template.channel == "notification"
            if (isNotificationTemplate != fromNotification && !(fromNotification && t.template.channel == null)) continue
            val m = t.regex.find(text) ?: continue
            return build(t, index, m, receivedAt, fromNotification)
        }
        return null
    }

    private fun build(t: CompiledTemplate, index: Int, m: MatchResult, receivedAt: Instant, fromNotification: Boolean): ParsedMessage {
        val g = { name: String -> t.group(m, name) }
        var type = when (t.template.type.lowercase()) {
            "payment" -> MessageType.PAYMENT
            "statement" -> MessageType.STATEMENT
            "refund" -> MessageType.REFUND
            else -> MessageType.PURCHASE
        }
        val merchant = (g("merchant") ?: g("merchant2"))?.trim()?.trimEnd('.', ',')?.trim()
        if (type == MessageType.PURCHASE && merchant != null && HOLD.containsMatchIn(merchant)) type = MessageType.AUTH_HOLD

        val fmt = t.dateFormatPattern
        val date = g("date")?.let { parseDate(it, fmt, receivedAt) }
        val time = g("time")?.let(::parseTime)
        val timestamp = date?.let { d -> d.atTime(time ?: LocalTime.NOON).atZone(DUBAI).toInstant() } ?: receivedAt

        val dateOnlyFormat = fmt?.takeIf { type == MessageType.STATEMENT }
        return ParsedMessage(
            bank = t.template.bank,
            type = type,
            last4 = g("last4"),
            currency = g("currency")?.uppercase() ?: "AED",
            amount = Amounts.parse(g("amount")),
            merchant = merchant,
            timestamp = timestamp,
            dateFromMessage = date != null,
            available = Amounts.parse(g("available")),
            channel = g("channel"),
            statementDate = g("statement_date")?.let { parseDate(it, dateOnlyFormat, receivedAt) },
            totalDue = Amounts.parse(g("total_due")),
            minDue = Amounts.parse(g("min_due")),
            dueDate = g("due_date")?.let { parseDate(it, dateOnlyFormat, receivedAt) },
            fromNotification = fromNotification,
            templateIndex = index,
        )
    }

    companion object {
        private val WHITESPACE = Regex("""\s+""")
        val HOLD = Regex("TEMPORARY HOLD|PRE-?AUTH", RegexOption.IGNORE_CASE)

        fun bundled(extra: List<Template> = emptyList()): SmsParser = SmsParser(Templates.bundled() + extra)

        private val fallbackFormats = listOf("dd/MM/yyyy", "dd/MM/yy", "dd-MM-yyyy", "ddMMMyy", "MMM d yyyy", "dd MMM yyyy", "dd/MM")

        private fun formatter(pattern: String): DateTimeFormatter =
            DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.ENGLISH)

        /** Parses a date; formats without a year take it from [receivedAt], moving back a year if needed. */
        fun parseDate(raw: String, pattern: String?, receivedAt: Instant): LocalDate? {
            val text = raw.trim()
            val patterns = listOfNotNull(pattern) + fallbackFormats
            val received = receivedAt.atZone(DUBAI).toLocalDate()
            for (p in patterns) {
                val hasYear = p.contains('y')
                val parsed = runCatching {
                    if (hasYear) {
                        LocalDate.parse(text, formatter(p))
                    } else {
                        val f = DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(p)
                            .parseDefaulting(java.time.temporal.ChronoField.YEAR, received.year.toLong())
                            .toFormatter(Locale.ENGLISH)
                        LocalDate.parse(text, f).let { if (it.isAfter(received.plusDays(1))) it.minusYears(1) else it }
                    }
                }.getOrNull()
                if (parsed != null) return parsed
            }
            return null
        }

        fun parseTime(raw: String): LocalTime? =
            runCatching { LocalTime.parse(raw.trim(), DateTimeFormatter.ofPattern(if (raw.trim().length > 5) "HH:mm:ss" else "HH:mm")) }.getOrNull()
    }
}
