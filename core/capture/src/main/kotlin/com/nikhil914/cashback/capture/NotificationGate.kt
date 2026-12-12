package com.nikhil914.cashback.capture

import com.nikhil914.cashback.parser.GenericExtractor

/** Decides on the posting thread whether a notification is worth reading, so most are dropped without starting any work. */
internal object NotificationGate {
    enum class Verdict { READ, SKIP, CHECK_SETTINGS }

    /**
     * [allowlist] is null until settings have loaded once. Until then a notification that is not plainly
     * skippable is left for the caller to check against stored settings, so nothing is dropped at service start.
     */
    fun verdict(pkg: String, allowlist: Set<String>?, skipped: Set<String>, text: () -> String?): Verdict {
        if (allowlist != null && pkg in allowlist) return Verdict.READ
        if (pkg in skipped) return if (allowlist == null) Verdict.CHECK_SETTINGS else Verdict.SKIP
        val t = text() ?: return Verdict.SKIP
        if (GenericExtractor.looksLikeCardSpend(t)) return Verdict.READ
        return if (allowlist == null) Verdict.CHECK_SETTINGS else Verdict.SKIP
    }
}

/**
 * Remembers the last notifications read, by key and text. Bank apps post the same alert again with a new post
 * time when they sync or restart, which the minute-based message hash does not catch. A key is forgotten once
 * the user dismisses or opens the notification, so a second identical purchase posted after that is still read.
 */
internal class RepostCache(private val capacity: Int = 64) {
    private val seen = object : LinkedHashMap<String, String>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > capacity
    }

    /** True when [key] was already read with exactly this [text]. Otherwise records it and returns false. */
    @Synchronized
    fun isRepost(key: String, text: String): Boolean {
        if (seen[key] == text) return true
        seen[key] = text
        return false
    }

    @Synchronized
    fun forget(key: String) {
        seen.remove(key)
    }
}
