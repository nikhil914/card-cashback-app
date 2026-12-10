package com.nikhil914.cashback.parser

import com.nikhil914.cashback.engine.DUBAI
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/** Synthetic messages in each bank's format. Real alerts are not stored in this repository. */
class SmsParserTest {
    private val parser = SmsParser.bundled()
    private val received = Instant.parse("2026-12-09T08:00:00Z")

    private fun aed(v: String) = BigDecimal(v).setScale(2)
    private fun local(i: Instant) = LocalDateTime.ofInstant(i, DUBAI)

    @Test fun `fab purchase multi-line with footer`() {
        val sms = """
            Credit Card Purchase
            Card No XXXX4321
            AED 12.00
            SAMPLE CAFE ABU DHABI ARE
            07/12/26 19:42
            Avl Bal AED 23,456.70
            Get 5% cashback on groceries with your FAB card. T&Cs apply.
        """.trimIndent()
        val p = parser.parse(sms, received)!!
        assertEquals("FAB", p.bank)
        assertEquals(MessageType.PURCHASE, p.type)
        assertEquals("4321", p.last4)
        assertEquals(aed("12.00"), p.amount)
        assertEquals("SAMPLE CAFE ABU DHABI ARE", p.merchant)
        assertEquals(LocalDateTime.of(2026, 12, 7, 19, 42), local(p.timestamp))
        assertEquals(aed("23456.70"), p.available)
        assertTrue(p.countsAsSpend)
    }

    @Test fun `fab statement`() {
        val sms = "Dear Customer, the statement of the card ending with 4321 dated 01Dec26 is ready. The total amount due is AED 6,120.45. Minimum due is AED 306.02. Due date is 26Dec26."
        val p = parser.parse(sms, received)!!
        assertEquals(MessageType.STATEMENT, p.type)
        assertEquals(LocalDate.of(2026, 12, 1), p.statementDate)
        assertEquals(LocalDate.of(2026, 12, 26), p.dueDate)
        assertEquals(aed("6120.45"), p.totalDue)
        assertEquals(aed("306.02"), p.minDue)
    }

    @Test fun `adcb purchase in foreign currency`() {
        val sms = "Your Credit Card XX9876 was used for GEL18.90 on 05/12/2026 14:03:22 at SAMPLE MARKET, TBILISI-GE. Available limit  AED14,210.55. Call 600502030 if not you."
        val p = parser.parse(sms, received)!!
        assertEquals("ADCB", p.bank)
        assertEquals("GEL", p.currency)
        assertEquals(aed("18.90"), p.amount)
        assertEquals("9876", p.last4)
        assertEquals("SAMPLE MARKET, TBILISI-GE", p.merchant)
        assertEquals(LocalDateTime.of(2026, 12, 5, 14, 3, 22), local(p.timestamp))
        assertEquals(aed("14210.55"), p.available)
    }

    @Test fun `adcb payment`() {
        val sms = "Your payment of AED5000 on ADCB Mobile App on Dec 8 2026 10:15 against Credit Card  no. XXX9876 has been processed."
        val p = parser.parse(sms, received)!!
        assertEquals(MessageType.PAYMENT, p.type)
        assertEquals(aed("5000"), p.amount)
        assertEquals("ADCB Mobile App", p.channel)
        assertEquals(LocalDateTime.of(2026, 12, 8, 10, 15), local(p.timestamp))
    }

    @Test fun `adcb billing alert`() {
        val sms = "Cr.Card XXX9876 Billing alert: Total due to avoid fin. charges: AED4,300.10. Due date Dec 30 2026; Pay min. AED215.00 to avoid late fee."
        val p = parser.parse(sms, received)!!
        assertEquals(MessageType.STATEMENT, p.type)
        assertEquals(aed("4300.10"), p.totalDue)
        assertEquals(aed("215.00"), p.minDue)
        assertEquals(LocalDate.of(2026, 12, 30), p.dueDate)
    }

    @Test fun `enbd purchase has no date and uses receive time`() {
        val sms = "Purchase of AED 245.50 with Credit Card ending 1122 at SAMPLE SUPERMARKET. Avl Cr. Limit is AED 18,000.00"
        val p = parser.parse(sms, received)!!
        assertEquals("ENBD", p.bank)
        assertEquals(MessageType.PURCHASE, p.type)
        assertEquals("SAMPLE SUPERMARKET", p.merchant)
        assertEquals(received, p.timestamp)
        assertFalse(p.dateFromMessage)
    }

    @Test fun `enbd payment to merchant is a purchase`() {
        val sms = "Payment of AED 99.00 to SAMPLE TELECOM with Credit Card ending 1122. Avl Cr. Limit is AED 17,901.00"
        val p = parser.parse(sms, received)!!
        assertEquals(MessageType.PURCHASE, p.type)
        assertEquals("SAMPLE TELECOM", p.merchant)
        assertEquals(aed("99.00"), p.amount)
    }

    @Test fun `enbd repayment`() {
        val sms = "Payment of AED 3,000.00 towards your Credit Card ending 1122 on 04/12/2026 was received through Mobile Banking. Your available limit is AED 21,000.00"
        val p = parser.parse(sms, received)!!
        assertEquals(MessageType.PAYMENT, p.type)
        assertEquals(aed("3000.00"), p.amount)
        assertEquals("Mobile Banking", p.channel)
    }

    @Test fun `enbd mini statement`() {
        val sms = "Mini Stmt for Card ending 1122: Statement date 28/11/26. Total Amt Due AED 2,450.00, Due Date 23/12/26. Min Amt Due AED 122.50"
        val p = parser.parse(sms, received)!!
        assertEquals(MessageType.STATEMENT, p.type)
        assertEquals(LocalDate.of(2026, 11, 28), p.statementDate)
        assertEquals(LocalDate.of(2026, 12, 23), p.dueDate)
    }

    @Test fun `rakbank purchase takes year from receive time`() {
        val sms = "You spent AED 75.25 at SAMPLE FUEL STATION on your Credit Card 512345******5566 on 06/12. Combined Available Balance: AED 9,800.00"
        val p = parser.parse(sms, received)!!
        assertEquals("RAKBANK", p.bank)
        assertEquals("5566", p.last4)
        assertEquals(LocalDate.of(2026, 12, 6), local(p.timestamp).toLocalDate())
    }

    @Test fun `rakbank date in late december read in january is last year`() {
        val sms = "You spent AED 10.00 at SAMPLE SHOP on your Credit Card 512345******5566 on 31/12. Combined Available Balance: AED 9,800.00"
        val p = parser.parse(sms, Instant.parse("2027-01-02T08:00:00Z"))!!
        assertEquals(LocalDate.of(2026, 12, 31), local(p.timestamp).toLocalDate())
    }

    @Test fun `rakbank payment and statement`() {
        val pay = parser.parse("We have received your payment of AED 1,500.00 towards your RAKBANK Card number 512345xxxxxx5566 on 03/12/2026.", received)!!
        assertEquals(MessageType.PAYMENT, pay.type)
        assertEquals(aed("1500.00"), pay.amount)
        val st = parser.parse(
            "Your statement for card ending 512345XXXXXX5566 is ready. Total amount due is AED 4,000.00. Minimum amount due is AED 200.00 (by 25/12/2026). Amount to avoid interest is AED 4,000.00",
            received,
        )!!
        assertEquals(MessageType.STATEMENT, st.type)
        assertEquals(LocalDate.of(2026, 12, 25), st.dueDate)
        assertEquals(aed("200.00"), st.minDue)
    }

    @Test fun `al hilal notification with dot thousands`() {
        val text = "Purchase of 4.920.00 AED at SAMPLE ELECTRONICS on 03-12-2026, 18:22:10"
        val p = parser.parse(text, received, fromNotification = true)!!
        assertEquals("Al Hilal", p.bank)
        assertEquals(aed("4920.00"), p.amount)
        assertEquals("SAMPLE ELECTRONICS", p.merchant)
        assertEquals(LocalDateTime.of(2026, 12, 3, 18, 22, 10), local(p.timestamp))
        assertNull(p.last4)
        assertTrue(p.fromNotification)
    }

    @Test fun `al hilal truncated notification uses post time`() {
        val p = parser.parse("Purchase of 150.00 AED at SAMPLE BAKERY…", received, fromNotification = true)!!
        assertEquals("SAMPLE BAKERY", p.merchant)
        assertEquals(received, p.timestamp)
    }

    @Test fun `notification template is not used for sms`() {
        assertNull(parser.parse("Purchase of 150.00 AED at SAMPLE BAKERY on 03-12-2026, 18:22:10", received))
    }

    @Test fun `temporary hold becomes auth hold`() {
        val sms = "Purchase of AED 500.00 with Credit Card ending 1122 at TEMPORARY HOLD HOTEL. Avl Cr. Limit is AED 17,500.00"
        val p = parser.parse(sms, received)!!
        assertEquals(MessageType.AUTH_HOLD, p.type)
        assertFalse(p.countsAsSpend)
    }

    @Test fun `unknown text`() {
        assertNull(parser.parse("Your OTP is 123456", received))
    }

    @Test fun `amount parsing`() {
        assertEquals(aed("1234.50"), Amounts.parse("1,234.50"))
        assertEquals(aed("4920.00"), Amounts.parse("4.920.00"))
        assertEquals(aed("5000"), Amounts.parse("5000"))
        assertEquals(aed("12"), Amounts.parse("12."))
        assertNull(Amounts.parse(""))
        assertNull(Amounts.parse("abc"))
    }

    @Test fun `templates compile and map group names`() {
        val t = Templates.compile(Template("X", "purchase", pattern = "(?P<last4>\\d{4}) (?P<merchant2>\\w+) (?P<total_due>\\d+)"))
        val m = t.regex.find("1234 SHOP 99")!!
        assertEquals("1234", t.group(m, "last4"))
        assertEquals("SHOP", t.group(m, "merchant2"))
        assertEquals("99", t.group(m, "total_due"))
        assertNull(t.group(m, "missing"))
        assertEquals(12, parser.templateCount)
        val round = Templates.decode(Templates.encode(Templates.bundled()))
        assertEquals(Templates.bundled(), round)
    }

    @Test fun `date helpers`() {
        assertEquals(LocalDate.of(2026, 12, 1), SmsParser.parseDate("01DEC26", "ddMMMyy", received))
        assertEquals(LocalDate.of(2026, 12, 2), SmsParser.parseDate("02/12/2026", null, received))
        assertNull(SmsParser.parseDate("xx", "dd/MM", received))
        assertNull(SmsParser.parseTime("25:99"))
    }
}
