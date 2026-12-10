package com.nikhil914.cashback.parser

import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.parser.smart.CategorySuggester
import com.nikhil914.cashback.parser.smart.GuessSource
import com.nikhil914.cashback.parser.smart.MerchantKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SuggesterTest {
    @Test fun `merchant key joins branches`() {
        assertEquals(MerchantKey.of("BESTO GROCERY LLC 0231"), MerchantKey.of("Besto Grocery L.L.C - BR 2"))
    }

    @Test fun `user correction wins and spreads to other branches`() {
        val s = CategorySuggester(mapOf("BESTO GROCERY 0231" to Category.GROCERY))
        assertEquals(GuessSource.USER, s.guess("BESTO GROCERY 0231").source)
        val other = s.guess("BESTO GROCERY LLC")
        assertEquals(Category.GROCERY, other.category)
        assertEquals(GuessSource.USER_SIMILAR, other.source)
    }

    @Test fun `learner places unseen merchants by their words`() {
        val s = CategorySuggester(emptyMap())
        val g = s.guess("AL QUOZ CAFETERIA")
        assertEquals(Category.DINING, g.alternatives.first(), g.toString())
        val h = s.guess("NEW AL SAFA HYPERMARKET")
        assertEquals(Category.GROCERY, h.category, h.toString())
    }

    @Test fun `nonsense stays uncategorised with suggestions`() {
        val g = CategorySuggester(emptyMap()).guess("XQZT 88")
        assertEquals(Category.OTHER, g.category)
        assertTrue(!g.confident)
    }

    @Test fun `ai labels are used before keyword rules`() {
        val s = CategorySuggester(emptyMap(), aiLabels = mapOf("KIBSONS" to Category.ONLINE))
        assertEquals(GuessSource.AI, s.guess("KIBSONS").source)
    }
}

class AiPromptsTest {
    @Test fun `category answers are matched by number and junk is dropped`() {
        val names = listOf("BESTO GROCERY", "AL QUOZ CAFETERIA", "XYZ")
        val got = com.nikhil914.cashback.parser.smart.AiPrompts.parseCategories("1|GROCERY\n2. DINING\n3|NOT_A_CATEGORY\n9|FUEL", names)
        assertEquals(mapOf("BESTO GROCERY" to Category.GROCERY, "AL QUOZ CAFETERIA" to Category.DINING), got)
    }

    @Test fun `sms json is read strictly`() {
        val r = com.nikhil914.cashback.parser.smart.AiPrompts.parseSms(
            "Sure! {\"kind\":\"PURCHASE\",\"amount\":\"1,250.50\",\"currency\":\"aed\",\"merchant\":\"BESTO GROCERY\",\"last4\":\"xx1234\"}",
        )!!
        assertEquals(java.math.BigDecimal("1250.50"), r.amount)
        assertEquals("1234", r.last4)
        assertEquals("AED", r.currency)
        assertEquals(null, com.nikhil914.cashback.parser.smart.AiPrompts.parseSms("{\"kind\":\"PURCHASE\",\"amount\":null}"))
    }

    @Test fun `questions are read without a model`() {
        val q = com.nikhil914.cashback.parser.smart.AiPrompts.parseQuestion("Which card should I use at Carrefour for 400 AED?")
        assertEquals("Carrefour", q.merchant)
        assertEquals(java.math.BigDecimal("400.00"), q.amount)
    }
}
