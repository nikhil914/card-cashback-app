package com.nikhil914.cashback.capture

import com.nikhil914.cashback.capture.NotificationGate.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationGateTest {
    private val spend = "Your card ending 1234 was used for AED 45.50 at CARREFOUR DUBAI."
    private val chat = "See you at 7?"
    private val skipped = setOf("com.whatsapp")
    private val banks = setOf("com.fab.bank")

    @Test fun listedAppIsReadWithoutLookingAtText() {
        var read = false
        assertEquals(Verdict.READ, NotificationGate.verdict("com.fab.bank", banks, skipped) { read = true; chat })
        assertFalse(read)
    }

    @Test fun chatAppIsSkippedWithoutLookingAtText() {
        var read = false
        assertEquals(Verdict.SKIP, NotificationGate.verdict("com.whatsapp", banks, skipped) { read = true; spend })
        assertFalse(read)
    }

    @Test fun unlistedAppIsReadOnlyWhenTextLooksLikeSpend() {
        assertEquals(Verdict.READ, NotificationGate.verdict("com.wallet", banks, skipped) { spend })
        assertEquals(Verdict.SKIP, NotificationGate.verdict("com.wallet", banks, skipped) { chat })
        assertEquals(Verdict.SKIP, NotificationGate.verdict("com.wallet", banks, skipped) { null })
    }

    @Test fun beforeSettingsLoadNothingThatMightBeListedIsDropped() {
        assertEquals(Verdict.CHECK_SETTINGS, NotificationGate.verdict("com.fab.bank", null, skipped) { chat })
        assertEquals(Verdict.CHECK_SETTINGS, NotificationGate.verdict("com.whatsapp", null, skipped) { chat })
        assertEquals(Verdict.READ, NotificationGate.verdict("com.wallet", null, skipped) { spend })
        assertEquals(Verdict.SKIP, NotificationGate.verdict("com.wallet", null, skipped) { null })
    }

    @Test fun sameKeyAndTextIsARepost() {
        val c = RepostCache()
        assertFalse(c.isRepost("0|com.fab.bank|7|null|10123", spend))
        assertTrue(c.isRepost("0|com.fab.bank|7|null|10123", spend))
    }

    @Test fun newTextOrKeyIsNotARepost() {
        val c = RepostCache()
        assertFalse(c.isRepost("k1", spend))
        assertFalse(c.isRepost("k1", "$spend Available limit AED 900"))
        assertFalse(c.isRepost("k2", "$spend Available limit AED 900"))
    }

    @Test fun samePurchaseAfterDismissIsRead() {
        val c = RepostCache()
        assertFalse(c.isRepost("k1", spend))
        c.forget("k1")
        assertFalse(c.isRepost("k1", spend))
    }

    @Test fun oldestKeyIsEvicted() {
        val c = RepostCache(capacity = 2)
        c.isRepost("a", spend)
        c.isRepost("b", spend)
        c.isRepost("c", spend)
        assertFalse(c.isRepost("a", spend))
        assertTrue(c.isRepost("c", spend))
    }
}
