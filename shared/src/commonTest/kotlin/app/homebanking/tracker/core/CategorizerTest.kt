package app.homebanking.tracker.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CategorizerTest {
    @Test
    fun usesDefaultRules() {
        val categorizer = Categorizer()
        assertEquals(Category.GROCERIES, categorizer.categorize("ESSELUNGA S.P.A. 0123 MILANO"))
        assertEquals(Category.SUBSCRIPTIONS, categorizer.categorize("Amazon Prime"))
        assertEquals(Category.SHOPPING, categorizer.categorize("AMAZON EU"))
        assertEquals(Category.OTHER, categorizer.categorize(null))
    }

    @Test
    fun matchesWholeWordsOnly() {
        assertEquals(Category.OTHER, Categorizer().categorize("Arsenico Barbershop"))
    }

    @Test
    fun personalChoiceWins() {
        val learned = mapOf(MerchantName.key("Amazon") to Category.HOME)
        assertEquals(Category.HOME, Categorizer(learned).categorize("AMAZON"))
    }

    @Test
    fun similarNames() {
        assertTrue(MerchantName.areSimilar("Esselunga", "ESSELUNGA S.p.A. MILANO"))
        assertFalse(MerchantName.areSimilar("Bar Roma", "Bar Milano"))
        assertFalse(MerchantName.areSimilar(null, "Bar"))
        assertFalse(MerchantName.areSimilar("***", "Bar"))
    }
}
