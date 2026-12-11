package com.nikhil914.cashback.capture

import com.nikhil914.cashback.data.repo.Ingest
import com.nikhil914.cashback.parser.Banks
import com.nikhil914.cashback.parser.GenericExtractor

internal object SenderFilter {
    /** Bank senders from settings and the built-in UAE list, plus promotional AD- senders (for offers). */
    fun isBankSender(sender: String, bankSenders: Collection<String>): Boolean {
        val s = sender.uppercase()
        if (s.startsWith("AD-") || Banks.isKnownSender(s)) return true
        return bankSenders.any { it.isNotBlank() && s.contains(it.uppercase()) }
    }

    /**
     * A message is read when it comes from a bank sender, or when any other sender's text looks like a
     * card spend (amount, currency and a card number or spend word). The second case covers banks and
     * sender IDs that are not on any list yet.
     */
    fun shouldRead(sender: String, body: String, bankSenders: Collection<String>): Boolean =
        isBankSender(sender, bankSenders) || GenericExtractor.looksLikeCardSpend(body)

    suspend fun shouldRead(sender: String, body: String, ingest: Ingest): Boolean =
        shouldRead(sender, body, ingest.senderAllowlist())
}
