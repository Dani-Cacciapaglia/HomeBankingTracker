package app.homebanking.tracker.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MoneyParserTest {
    private fun eur(cents: Long) = Money(cents, "EUR")

    @Test
    fun readsItalianAndEnglishFormats() {
        assertEquals(eur(1250), MoneyParser.findFirst("12,50 €"))
        assertEquals(eur(1250), MoneyParser.findFirst("€12.50 with Visa"))
        assertEquals(eur(1250), MoneyParser.findFirst("EUR 12,5"))
        assertEquals(eur(123456), MoneyParser.findFirst("1.234,56 €"))
        assertEquals(eur(123456), MoneyParser.findFirst("€1,234.56"))
        assertEquals(eur(123400), MoneyParser.findFirst("1.234 €"))
        assertEquals(eur(123456), MoneyParser.findFirst("1\u00A0234,56\u00A0€"))
        assertEquals(Money(1842, "USD"), MoneyParser.findFirst("$18.42"))
    }

    @Test
    fun readsOtherWritings() {
        assertEquals(eur(2000), MoneyParser.findFirst("20 euro"))
        assertEquals(Money(123450, "CHF"), MoneyParser.findFirst("1'234.50 CHF"))
        assertEquals(Money(2000, "USD"), MoneyParser.findFirst("US$20.00"))
    }

    @Test
    fun prefersEuroWhenTwoCurrenciesAppear() {
        assertEquals(eur(1842), MoneyParser.findFirst("$20.00 (18,42 €)"))
    }

    @Test
    fun doesNotGuessAmbiguousAmounts() {
        listOf("1 234,56 €", "BAR 24 100,00 €", "CA$20.00", "HK$ 20").forEach { assertNull(MoneyParser.findFirst(it), it) }
    }

    @Test
    fun skipsBalance() {
        assertEquals(eur(1250), MoneyParser.findFirst("Saldo disponibile: 1.000,00 €. Spesi 12,50 €"))
        assertNull(MoneyParser.findFirst("Il tuo saldo è di 300 €"))
    }

    @Test
    fun ignoresNumbersThatAreNotAmounts() {
        assertNull(MoneyParser.findFirst("Carta 1234, ordine 55"))
        assertNull(MoneyParser.findFirst("0,00 €"))
        assertNull(MoneyParser.findFirst("12/05/2026 EUR"))
        assertEquals(eur(10000), MoneyParser.findFirst("carta 1234 100 €"))
    }

    @Test
    fun readsTypedAmounts() {
        assertEquals(1250, MoneyParser.parseInput(" 12,50 "))
        assertEquals(1250, MoneyParser.parseInput("12.5"))
        assertEquals(1200, MoneyParser.parseInput("12"))
        assertEquals(123456, MoneyParser.parseInput("1.234,56"))
        listOf("", "0", "abc", "-5", "12,", "12,345,6", "1 2").forEach { assertNull(MoneyParser.parseInput(it), it) }
    }
}
