package com.nikhil914.cashback.parser

/** A bank message saying a card is closed or cancelled for good. */
data class ClosureNotice(val last4: String?, val bank: String?)

object CardClosure {
    private val closed = Regex(
        """(?i)\b(has been|have been|is now|is|was|were|got|successfully|been)\s+(permanently\s+)?""" +
            """(closed|cancell?ed|terminated|deactivated|permanently\s+blocked)\b""",
    )
    private val closedNoun = Regex("""(?i)\b(closure|cancell?ation|termination)\b.{0,80}?\b(completed|processed|done|successful|confirmed)\b""")
    private val cardWord = Regex("""(?i)\b(credit\s*card|card|cc)\b""")

    /** Pending requests, temporary blocks and promos are not closures. */
    private val notClosure = Regex(
        """(?i)temporar|unblock|re-?activat|will be (closed|cancell?ed|terminated|blocked)|""" +
            """request (has been |is )?(received|registered|logged)|\bOTP\b|one.time password|""" +
            """\b(transaction|txn|purchase|order|booking|subscription|standing instruction|auto.?pay|direct debit)s?\b|""" +
            """if you (wish|want) to (close|cancel)|apply now|offer""",
    )

    private val last4Pattern = Regex(
        """(?i)(?:ending(?:\s+(?:with|in))?|no\.?|number|[xX*•.]{2,}[\s-]?)\s*[:#]?\s*(?:[xX*•]{0,12}[\s-]?)(\d{4})\b""",
    )

    fun detect(body: String, sender: String = ""): ClosureNotice? {
        val text = body.replace('\n', ' ')
        if (!cardWord.containsMatchIn(text)) return null
        if (!closed.containsMatchIn(text) && !closedNoun.containsMatchIn(text)) return null
        if (notClosure.containsMatchIn(text)) return null
        val last4 = last4Pattern.find(text)?.groupValues?.get(1)
        return ClosureNotice(last4, Banks.fromSender(sender) ?: Banks.inText(text))
    }
}

/** Bank names as the app stores them, found in senders, packages and card text. */
object Banks {
    private val aliases: List<Pair<String, List<String>>> = listOf(
        "FAB" to listOf("FAB", "FIRST ABU DHABI", "FIRSTABUDHABI"),
        "ADCB" to listOf("ADCB", "ABU DHABI COMMERCIAL"),
        "Emirates NBD" to listOf("EMIRATES NBD", "EMIRATESNBD", "ENBD"),
        "Emirates Islamic" to listOf("EMIRATES ISLAMIC"),
        "RAKBANK" to listOf("RAKBANK", "RAK BANK"),
        "Al Hilal" to listOf("AL HILAL", "ALHILAL", "HILAL BANK"),
        "Mashreq" to listOf("MASHREQ"),
        "HSBC" to listOf("HSBC"),
        "Citibank" to listOf("CITIBANK", "CITI"),
        "ADIB" to listOf("ADIB", "ABU DHABI ISLAMIC"),
        "Dubai Islamic Bank" to listOf("DUBAI ISLAMIC", "DIB"),
        "CBD" to listOf("COMMERCIAL BANK OF DUBAI", "CBD"),
        "Standard Chartered" to listOf("STANDARD CHARTERED", "STANCHART"),
        "NBF" to listOf("NATIONAL BANK OF FUJAIRAH", "NBF"),
        "Sharjah Islamic Bank" to listOf("SHARJAH ISLAMIC"),
        "Ajman Bank" to listOf("AJMAN BANK"),
        "Deem" to listOf("DEEM"),
        "Wio" to listOf("WIO"),
    )

    private val patterns = aliases.map { (bank, names) ->
        bank to Regex(names.joinToString("|", prefix = "(?<![A-Z0-9])(?:", postfix = ")(?![A-Z0-9])") { n -> n.split(' ').joinToString("\\s*") { Regex.escape(it) } })
    }

    /**
     * SMS sender IDs UAE banks use for card alerts, on top of the senders the user lists in settings, so a
     * card at another bank is read without a settings change. Matched at the start of the sender only, since
     * several are short.
     */
    val KNOWN_SENDERS: List<String> = listOf(
        "FAB", "ADCB", "EmiratesNBD", "ENBD", "RAKBANK", "RAKBNK", "AlHilal", "AHB", "Mashreq", "HSBC", "ADIB", "DIB",
        "EIB", "EmiratesIslamic", "Citibank", "CITI", "StanChart", "SCB", "CBD", "NBF", "SIB", "AjmanBank",
        "LIV", "Wio", "Deem", "CBI", "UAB",
    )

    fun isKnownSender(sender: String): Boolean {
        val s = sender.trim().uppercase()
        return KNOWN_SENDERS.any { s.startsWith(it.uppercase()) }
    }

    /** First bank named in [text], by word. */
    fun inText(text: String): String? {
        val up = text.uppercase()
        return patterns.mapNotNull { (bank, re) -> re.find(up)?.let { bank to it.range.first } }.minByOrNull { it.second }?.first
    }

    fun fromSender(sender: String): String? {
        val s = sender.uppercase()
        return when {
            s.startsWith("AD-") || s.isBlank() -> null
            "ADCB" in s -> "ADCB"
            "NBD" in s -> "Emirates NBD"
            "RAK" in s -> "RAKBANK"
            "HILAL" in s || s == "AHB" -> "Al Hilal"
            "FAB" in s -> "FAB"
            "MASHREQ" in s -> "Mashreq"
            "HSBC" in s -> "HSBC"
            "ADIB" in s -> "ADIB"
            else -> null
        }
    }
}
