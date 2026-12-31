package app.homebanking.tracker.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CategorizerTest {
    private val all = DefaultCategories.all.map { it.id }.toSet()
    private fun categorize(merchant: String?, learned: Map<String, String> = emptyMap(), available: Set<String> = all) =
        Categorizer(learned, available).categorize(merchant)

    @Test
    fun usesDefaultRules() {
        assertEquals("GROCERIES_FOOD", categorize("ESSELUNGA S.P.A. 0123 MILANO"))
        assertEquals("SUBSCRIPTIONS", categorize("Amazon Prime"))
        assertEquals("SHOPPING_ONLINE", categorize("AMAZON EU"))
        assertEquals("OTHER", categorize(null))
    }

    @Test
    fun matchesWholeWordsOnly() {
        assertEquals("OTHER", categorize("Arsenico Barbershop"))
    }

    @Test
    fun personalChoiceWins() {
        assertEquals("mia", categorize("AMAZON", mapOf("amazon" to "mia"), all + "mia"))
    }

    @Test
    fun deletedCategoriesFallBackToTheirArea() {
        assertEquals("GROCERIES", categorize("Esselunga", available = all - "GROCERIES_FOOD"))
        assertEquals("OTHER", categorize("Esselunga", available = setOf("OTHER")))
        assertEquals("SHOPPING_ONLINE", categorize("Amazon", mapOf("amazon" to "eliminata")))
    }

    @Test
    fun defaultTreeIsConsistent() {
        val byId = DefaultCategories.all.associateBy { it.id }
        assertEquals(DefaultCategories.all.size, byId.size)
        assertTrue(DefaultCategories.all.all { it.parentId == null || byId.getValue(it.parentId).parentId == null })
    }

    @Test
    fun similarNames() {
        assertTrue(MerchantName.areSimilar("Esselunga", "ESSELUNGA S.p.A. MILANO"))
        assertFalse(MerchantName.areSimilar("Bar Roma", "Bar Milano"))
        assertFalse(MerchantName.areSimilar(null, "Bar"))
        assertFalse(MerchantName.areSimilar("***", "Bar"))
    }
}
