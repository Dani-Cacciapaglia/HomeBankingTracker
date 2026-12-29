package app.homebanking.tracker.core

/** Trova importi nel testo, sia in formato italiano (1.234,56 €) sia inglese (€1,234.56). */
object MoneyParser {

    private const val CURRENCY = """€|\$|£|(?<!\p{L})(?:EUR|USD|GBP|CHF)(?!\p{L})"""

    // Prima alternativa: migliaia separate da punto, virgola o spazio non divisibile.
    // Lo spazio normale è escluso, altrimenti "carta 1234 100 €" diventerebbe un solo numero.
    // I controlli ai bordi evitano di leggere come importo un pezzo di data o di telefono.
    private const val NUMBER =
        """(?<![\d.,/+])(?:\d{1,3}(?:[.,\u00A0\u202F]\d{3})+|\d+)(?:[.,]\d{1,2})?(?![\d/]|[.,]\d)"""

    private const val SPACE = """[\s\u00A0\u202F]*"""

    private val amount = Regex(
        "($CURRENCY)$SPACE($NUMBER)|($NUMBER)$SPACE($CURRENCY)",
        RegexOption.IGNORE_CASE,
    )

    // Migliaia e decimali devono usare separatori diversi: "12,345,6" è un errore di battitura.
    private val typedNumber =
        Regex("""\d+(?:[.,]\d{1,2})?|\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?|\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?""")

    // "Saldo disponibile 1.000 €" è un importo, ma non è la spesa.
    private val balanceBefore = Regex(
        """(?:saldo|disponibil\w*|plafond|residu\w*|balance|available)[^\d.;\n]*$""",
        RegexOption.IGNORE_CASE,
    )

    /** Primo importo maggiore di zero che non sia un saldo, oppure null. */
    fun findFirst(text: String): Money? = amount.findAll(text)
        .filterNot { balanceBefore.containsMatchIn(text.substring(0, it.range.first)) }
        .mapNotNull(::toMoney)
        .firstOrNull { it.cents > 0 }

    /** Importo scritto a mano, senza valuta: "12,50", "12.5" o "1.234,56". Null se non è valido. */
    fun parseInput(text: String): Long? = text.trim()
        .takeIf(typedNumber::matches)
        ?.let(::toCents)
        ?.takeIf { it > 0 }

    private fun toMoney(match: MatchResult): Money? {
        val (symbolBefore, numberAfter, numberBefore, symbolAfter) = match.destructured
        val cents = toCents(numberAfter.ifEmpty { numberBefore }) ?: return null
        return Money(cents, currencyCode(symbolBefore.ifEmpty { symbolAfter }))
    }

    /**
     * L'ultimo separatore indica i decimali solo se lo seguono una o due cifre:
     * "1.234" sono milleduecentotrentaquattro, "1.23" sono uno e ventitré.
     */
    private fun toCents(number: String): Long? {
        val separator = number.indexOfLast { it == '.' || it == ',' }
        val hasDecimals = separator >= 0 && number.length - separator - 1 in 1..2
        val units = if (hasDecimals) number.substring(0, separator) else number
        val decimals = if (hasDecimals) number.substring(separator + 1).padEnd(2, '0') else "00"
        val digits = units.filter(Char::isDigit) + decimals
        // Oltre 15 cifre non è un importo credibile, e così il numero sta sempre in un Long.
        return if (digits.length <= 15) digits.toLongOrNull() else null
    }

    private fun currencyCode(symbol: String): String = when (symbol) {
        "€" -> "EUR"
        "$" -> "USD"
        "£" -> "GBP"
        else -> symbol.uppercase()
    }
}
