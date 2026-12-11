package com.nikhil914.cashback.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant

/** Synthetic alerts in formats the bank templates do not cover. Real alerts are not stored in this repository. */
class CaptureCoverageTest {
    private val parser = SmsParser.bundled()
    private val received = Instant.parse("2026-12-09T08:00:00Z")

    @Test fun `template still matches when lines wrap and case changes`() {
        val sms = "Purchase of AED 45.00 with Credit Card ending 1234\nat SAMPLE  MART.  avl cr. limit is AED 9,000.00"
        val p = parser.parse(sms, received)!!
        assertEquals("ENBD", p.bank)
        assertEquals(BigDecimal("45.00"), p.amount)
        assertEquals("SAMPLE MART", p.merchant)
    }

    @Test fun `wallet style alert with masked card and no card word`() {
        val text = "Sample Grocery\nAED 25.50 with Visa •••• 4321"
        val c = GenericExtractor.extract(text)!!
        assertEquals("AED", c.currency)
        assertEquals(BigDecimal("25.50"), c.amount)
        assertEquals("4321", c.last4)
        assertTrue(GenericExtractor.looksLikeCardSpend(text))
    }

    @Test fun `dirham spellings are read as AED`() {
        val c = GenericExtractor.extract("Your card XX9876 was charged Dhs. 120 at SAMPLE FUEL.")!!
        assertEquals("AED", c.currency)
        assertEquals(BigDecimal("120.00"), c.amount)
        assertEquals("9876", c.last4)
    }

    @Test fun `unknown bank format is still a spend`() {
        val sms = "Dear Customer, a transaction of AED 310.25 was made on your Credit Card ending 5566 at SAMPLE STORE on 09-Dec-2026."
        assertNull(parser.parse(sms, received))
        val c = GenericExtractor.extract(sms)!!
        assertEquals(BigDecimal("310.25"), c.amount)
        assertEquals("5566", c.last4)
        assertTrue(GenericExtractor.looksLikeCardSpend(sms))
    }

    @Test fun `otp, declines, promotions and statements are not spends`() {
        listOf(
            "Your OTP for AED 99.00 at SAMPLE SHOP on card ending 1234 is 556677. Do not share it.",
            "Transaction of AED 50.00 on your card ending 1234 was declined due to insufficient funds.",
            "Get 10% cashback at SAMPLE MALL with your credit card on spends above AED 200. Valid till 31 Dec.",
            "Statement for card ending 1234 is ready. Total amount due AED 1,200.00. Minimum due AED 60.00.",
            "Meeting at 5 pm",
        ).forEach { assertFalse(GenericExtractor.looksLikeCardSpend(it), it) }
    }

    @Test fun `card payments are not spends`() {
        assertFalse(GenericExtractor.looksLikeCardSpend("Payment of AED 500.00 received towards your card ending 1234. Thank you."))
    }

    @Test fun `known bank senders match at the start only`() {
        assertTrue(Banks.isKnownSender("ADCBAlert"))
        assertTrue(Banks.isKnownSender("MashreqNEO"))
        assertTrue(Banks.isKnownSender("EmiratesNBD"))
        assertFalse(Banks.isKnownSender("Delivery"))
        assertFalse(Banks.isKnownSender("com.example.deliveroo"))
    }

    @Test fun `bank closure is still found for a bank sender`() {
        assertNotNull(CardClosure.detect("Your Credit Card ending 1234 has been closed as requested.", "ADCBAlert"))
    }
}
