package com.nikhil914.cashback.parser

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CardScanAndClosureTest {
    private val catalog = listOf(
        ScanCandidate("adcb-365-cashback-credit-card", "ADCB", "ADCB 365 Cashback Credit Card"),
        ScanCandidate("adcb-traveller-credit-card", "ADCB", "ADCB Traveller Credit Card"),
        ScanCandidate("fab-cashback-credit-card", "FAB", "FAB Cashback Credit Card"),
        ScanCandidate("al-hilal-cashback-credit-card", "Al Hilal", "Al Hilal Cashback Credit Card"),
        ScanCandidate("enbd-duo-credit-card", "Emirates NBD", "Emirates NBD Duo Credit Card"),
        ScanCandidate("enbd-noon-one-credit-card", "Emirates NBD", "Emirates NBD noon One Visa Credit Card"),
        ScanCandidate("rakbank-air-arabia-platinum-credit-card", "RAKBANK", "RAKBANK Air Arabia Platinum Credit Card"),
    )

    @Test fun `scan finds card, bank and last four only`() {
        val r = CardScan.read(listOf("adcb", "365 cashback", "4111 1111 1111 1111", "VALID THRU 08/29", "SAMPLE NAME", "VISA"), catalog)
        assertEquals("ADCB", r.bank)
        assertEquals("1111", r.last4)
        assertEquals("adcb-365-cashback-credit-card", r.best?.id)
    }

    @Test fun `scan works without bank logo text`() {
        val r = CardScan.read(listOf("noon", "ONE", "5500 0000 0000 0004"), catalog)
        assertEquals("enbd-noon-one-credit-card", r.best?.id)
        assertEquals("Emirates NBD", r.bank)
        assertEquals("0004", r.last4)
    }

    @Test fun `scan reads air arabia and fab`() {
        assertEquals("rakbank-air-arabia-platinum-credit-card", CardScan.read(listOf("RAKBANK", "Air Arabia", "PLATINUM"), catalog).best?.id)
        assertEquals("fab-cashback-credit-card", CardScan.read(listOf("FAB", "Cashback"), catalog).best?.id)
    }

    @Test fun `bank alone gives no preselected card when it has several`() {
        val r = CardScan.read(listOf("ADCB", "MASTERCARD"), catalog)
        assertEquals("ADCB", r.bank)
        assertNull(r.best)
        assertEquals(2, r.matches.size)
    }

    @Test fun `ocr digit fixes and masked numbers`() {
        assertEquals("4111 1111 1111 1111", CardScan.fixDigits("4lll 1111 IIII 1111"))
        assertEquals("1111", CardScan.last4(listOf("4lll 1111 IIII 1111")))
        assertEquals("4321", CardScan.last4(listOf("XXXX XXXX XXXX 4321")))
        assertEquals("0005", CardScan.last4(listOf("3782 822463 10005")))
        assertNull(CardScan.last4(listOf("VALID THRU 08/29", "MEMBER SINCE 2019")))
        assertEquals("CASHBACK", CardScan.fixDigits("CASHBACK"))
    }

    @Test fun luhn() {
        assertTrue(CardScan.luhn("4111111111111111"))
        assertFalse(CardScan.luhn("4111111111111112"))
    }

    @Test fun `closure messages`() {
        val cases = mapOf(
            "Your FAB Credit Card ending 1234 has been cancelled as per your request." to "1234",
            "Dear Customer, your ADCB credit card XXXX5678 has been closed. Thank you for banking with us." to "5678",
            "Your Emirates NBD Credit Card ending with 9012 is now closed." to "9012",
            "Closure of your Credit Card no. 4xxx xxxx xxxx 3456 has been completed successfully." to "3456",
            "Your card 4***7788 has been permanently blocked and a replacement will be sent." to "7788",
        )
        for ((msg, last4) in cases) {
            val n = CardClosure.detect(msg, "ADCBAlert")
            assertNotNull(n, msg)
            assertEquals(last4, n!!.last4, msg)
        }
        assertEquals("FAB", CardClosure.detect(cases.keys.first(), "")!!.bank)
        assertEquals("ADCB", CardClosure.detect(cases.keys.first(), "ADCBAlert")!!.bank)
    }

    @Test fun `not closures`() {
        listOf(
            "Your card ending 1234 has been temporarily blocked. To unblock call 600 50 2030.",
            "Your request to cancel credit card ending 1234 has been received and will be processed in 7 days.",
            "Your credit card ending 1234 will be closed on 01/01/2027 unless you call us.",
            "Transaction of AED 50.00 on your card ending 1234 has been cancelled.",
            "Purchase of AED 120.00 with Credit Card ending 1234 at CARREFOUR. Avl Cr. Limit is AED 9,000.00",
            "Your OTP to cancel card ending 1234 is 556677.",
            "Your card ending 1234 has been reactivated.",
        ).forEach { assertNull(CardClosure.detect(it, "FAB"), it) }
    }

    @Test fun `banks from senders and text`() {
        assertEquals("Emirates NBD", Banks.fromSender("EmiratesNBD"))
        assertEquals("Al Hilal", Banks.fromSender("AHB"))
        assertNull(Banks.fromSender("AD-NOON"))
        assertEquals("Al Hilal", Banks.inText("Al Hilal Bank Cashback"))
        assertNull(Banks.inText("FABULOUS DEALS"))
    }
}
