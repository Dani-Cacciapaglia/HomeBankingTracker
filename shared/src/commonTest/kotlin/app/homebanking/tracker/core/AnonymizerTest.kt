package app.homebanking.tracker.core

import kotlin.test.Test
import kotlin.test.assertEquals

class AnonymizerTest {
    @Test
    fun hidesNumbersButKeepsTheFormat() {
        assertEquals(
            "Hai speso 12,50 € con carta **0000 il 29/12/0000",
            Anonymizer.mask("Hai speso 12,50 € con carta **9876 il 29/12/2026"),
        )
        assertEquals("Chiama 000 000 0000", Anonymizer.mask("Chiama 333 123 4567"))
        assertEquals("Verso IBAN di 50 €", Anonymizer.mask("Verso IT60X0542811101000000123456 di 50 €"))
        assertEquals("Verso IBAN, 50 €", Anonymizer.mask("Verso IT60 X054 2811 1010 0000 0123 456, 50 €"))
    }
}
