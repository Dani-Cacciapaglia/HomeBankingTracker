package app.homebanking.tracker.core

/** Rende confrontabili nomi come "ESSELUNGA S.P.A. 0123 MILANO" ed "Esselunga". */
object MerchantName {

    // Le sigle con i punti si tolgono prima, quando i punti ci sono ancora.
    private val companySuffix =
        Regex("""\b(?:s\.?p\.?a|s\.?r\.?l\.?s?|s\.?n\.?c|s\.?a\.?s)\b\.?""", RegexOption.IGNORE_CASE)
    private val notLetterOrDigit = Regex("""[^\p{L}\p{N}]+""")
    private val spaces = Regex(" +")
    private val storeNumber = Regex("""\b\d{3,}\b""")

    /** Chiave stabile da usare per ricordare la categoria di un negozio. */
    fun key(name: String): String = name
        .replace(companySuffix, " ")
        .replace(notLetterOrDigit, " ")
        .replace(storeNumber, " ")
        .lowercase()
        .trim()
        .replace(spaces, " ")

    /** True se un nome è l'inizio dell'altro, parola per parola. */
    fun areSimilar(a: String?, b: String?): Boolean {
        val wordsA = words(a)
        val wordsB = words(b)
        val shared = minOf(wordsA.size, wordsB.size)
        return shared > 0 && wordsA.take(shared) == wordsB.take(shared)
    }

    private fun words(name: String?): List<String> =
        name?.let(::key).orEmpty().split(' ').filter(String::isNotEmpty)
}
