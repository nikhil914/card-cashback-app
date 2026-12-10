package com.nikhil914.cashback.parser

import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.Region
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

class MerchantsAndOffersTest {
    private val received = Instant.parse("2026-12-09T08:00:00Z")

    @Test fun `normalise strips suffixes and aggregators`() {
        assertEquals("CARREFOUR MOE", Merchants.normalise("Carrefour MOE DUBAI ARE").name)
        assertEquals("ARE", Merchants.normalise("CARREFOUR DUBAI ARE").countryCode)
        assertEquals("YOUTUBE", Merchants.normalise("GOOGLE*YOUTUBE").name)
        assertEquals("SAMPLE", Merchants.normalise("LTD KEEPZ.ME*SAMPLE").name)
        val ge = Merchants.normalise("SAMPLE MARKET, TBILISI-GE")
        assertEquals("GE", ge.countryCode)
        assertEquals("SAMPLE MARKET, TBILISI", ge.name)
        assertEquals("LULU", Merchants.normalise("LULU ABU DHABI").name)
    }

    @Test fun `region rules`() {
        assertEquals(Region.LOCAL, Merchants.region("AED", "ARE"))
        assertEquals(Region.LOCAL, Merchants.region("AED", null))
        assertEquals(Region.INTERNATIONAL, Merchants.region("GEL", "GE"))
        assertEquals(Region.INTERNATIONAL, Merchants.region("AED", "USA"))
        assertEquals(Region.EU, Merchants.region("EUR", null))
        assertEquals(Region.EU, Merchants.region("AED", "FR"))
    }

    @Test fun `keyword categories`() {
        assertEquals(Category.GROCERY, Merchants.categoryFor("CARREFOUR MOE"))
        assertEquals(Category.DINING, Merchants.categoryFor("TALABAT"))
        assertEquals(Category.DINING, Merchants.categoryFor("NOON FOOD"))
        assertEquals(Category.GROCERY, Merchants.categoryFor("NOON MINUTES"))
        assertEquals(Category.ONLINE, Merchants.categoryFor("NOON.COM"))
        assertEquals(Category.FUEL, Merchants.categoryFor("ENOC 1023"))
        assertEquals(Category.SALIK_TRANSPORT, Merchants.categoryFor("SALIK RECHARGE"))
        assertEquals(Category.TELECOM, Merchants.categoryFor("ETISALAT"))
        assertEquals(Category.UTILITIES, Merchants.categoryFor("DEWA"))
        assertEquals(Category.STREAMING_AI, Merchants.categoryFor("OPENAI CHATGPT SUBSCR"))
        assertEquals(Category.STREAMING_AI, Merchants.categoryFor("GOOGLE*PLAY"))
        assertEquals(Category.OTHER, Merchants.categoryFor("CURRENT ACCOUNT TRANSFER"))
        assertEquals(Category.DINING, Merchants.categoryFor("UNKNOWN", mapOf("UNKNOWN" to Category.DINING)))
    }

    @Test fun `generic extraction`() {
        val c = GenericExtractor.extract("Your card ending 4455 was charged USD 20.00 at SAMPLE STORE. Thank you")!!
        assertEquals("USD", c.currency)
        assertEquals(BigDecimal("20.00"), c.amount)
        assertEquals("4455", c.last4)
        assertEquals("SAMPLE STORE", c.merchant)
        assertNull(GenericExtractor.extract("Meeting at 5 pm"))
        val refund = GenericExtractor.extract("Refund of 50.00 AED credited back to card XX1234")!!
        assertTrue(refund.looksLikeRefund)
        assertFalse(refund.looksLikePayment)
    }

    @Test fun `template from marked fields`() {
        val sample = "Txn of AED 20.50 on card 4455 at SHOP X. Bal 100"
        val pattern = GenericExtractor.buildPattern(sample, mapOf("amount" to "20.50", "last4" to "4455", "merchant" to "SHOP X", "currency" to "AED"))!!
        val parser = SmsParser(listOf(Template("Mybank", "purchase", pattern = pattern)))
        val p = parser.parse("Txn of AED 99.00 on card 4455 at OTHER SHOP. Bal 50", received)!!
        assertEquals(BigDecimal("99.00"), p.amount)
        assertEquals("OTHER SHOP", p.merchant)
        assertNull(GenericExtractor.buildPattern(sample, mapOf("amount" to "nope")))
    }

    @Test fun `offers`() {
        val o = OfferParser.parse("AD-NOON", "Get 15% cashback at Noon with your ADCB credit card on orders above AED 200. Use code ADCB15. Valid till 20 Dec", received)!!
        assertEquals(OfferType.CASHBACK, o.type)
        assertEquals(BigDecimal("15"), o.value)
        assertEquals("ADCB15", o.promoCode)
        assertEquals("ADCB", o.cardOrBank)
        assertEquals(BigDecimal("200.00"), o.minSpendAed)
        assertEquals(LocalDate.of(2026, 12, 20), o.endDate)
        assertEquals("Noon", o.merchant)

        val bogo = OfferParser.parse("AD-VOX", "Buy 1 get 1 free movie tickets at VOX Cinemas. Valid until 31/12/2026", received)!!
        assertEquals(OfferType.BOGO, bogo.type)
        assertEquals(LocalDate.of(2026, 12, 31), bogo.endDate)

        val pct = OfferParser.parse("AD-SHOP", "Flat 30% off at Sample Store this weekend, promo code: SAVE30", received)!!
        assertEquals(OfferType.PERCENT_OFF, pct.type)
        assertEquals("SAVE30", pct.promoCode)

        val fixed = OfferParser.parse("AD-SHOP", "AED 50 off on your first order at Sample Store, use code NEW50. Valid till 5 Jan", received)!!
        assertEquals(OfferType.FIXED, fixed.type)
        assertEquals(LocalDate.of(2027, 1, 5), fixed.endDate)
        assertNotNull(fixed.dedupKey)

        assertNull(OfferParser.parse("AD-X", "Your OTP is 1234", received))
        assertTrue(OfferParser.isPromoSender("AD-NOON", emptyList()))
        assertTrue(OfferParser.isPromoSender("ADCBAlert", listOf("ADCB")))
        assertFalse(OfferParser.isPromoSender("Mom", listOf("ADCB")))
    }
}
