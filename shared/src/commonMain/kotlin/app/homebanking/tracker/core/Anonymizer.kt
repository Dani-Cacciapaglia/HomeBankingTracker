package app.homebanking.tracker.core

/**
 * Prepara il testo di una notifica per essere condiviso, per esempio in una segnalazione.
 * Le cifre vengono sostituite una per una: il formato, che serve a correggere la lettura, non cambia.
 * I nomi di persona non sono riconoscibili in modo affidabile, quindi vanno controllati a mano.
 */
object Anonymizer {
    private val iban = Regex("""\b[A-Z]{2}\d{2}(?: ?[A-Z0-9]{4}){2,7}(?: ?[A-Z0-9]{1,3})?\b""")
    private val longNumber = Regex("""\d(?:[ -]?\d){3,}""")

    fun mask(text: String): String = text
        .replace(iban, "IBAN")
        .replace(longNumber) { it.value.map { c -> if (c.isDigit()) '0' else c }.joinToString("") }
}
