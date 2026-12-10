package com.nikhil914.cashback.capture

import com.nikhil914.cashback.data.repo.Ingest

internal object SenderFilter {
    /** Bank senders from settings plus promotional AD- senders (for offers). */
    suspend fun isBankSender(sender: String, ingest: Ingest): Boolean {
        val s = sender.uppercase()
        if (s.startsWith("AD-")) return true
        return ingest.senderAllowlist().any { s.contains(it.uppercase()) }
    }
}
