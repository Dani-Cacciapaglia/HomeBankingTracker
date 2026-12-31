package app.homebanking.tracker.core

/** Trova importi nel testo, sia in formato italiano (1.234,56 €) sia inglese (€1,234.56). */
object MoneyParser {

    // Un "$" preceduto da lettere è un'altra valuta (CA$, HK$): meglio non leggerlo che sbagliarlo.
    private const val CURRENCY = """€|(?<!\p{L})US\$|(?<!\p{L})\$|£|(?<!\p{L})(?:EURO?|USD|GBP|CHF)(?!\p{L})"""

    // Prima alternativa: migliaia separate da punto, virgola, apostrofo o spazio non divisibile.
    // I controlli ai bordi evitano di leggere come importo un pezzo di data o di telefono.
    private const val NUMBER =
        """(?<![\d.,/+'’])(?:\d{1,3}(?:[.,'’\u00A0\u202F]\d{3})+|\d+)(?:[.,]\d{1,2})?(?![\d/]|[.,]\d)"""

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

    // Con lo spazio normale "1 234,56 €" può essere un importo solo oppure un numero seguito da
    // un importo ("BAR 24 100,00 €"): non si può sapere, quindi non si indovina.
    private val shortNumberBefore = Regex("""(?<!\d)\d{1,3} $""")
    private val plainNumber = Regex("""\d{4,}""")
    private val threeDigitsFirst = Regex("""^\d{3}(?!\d)""")

    /**
     * Importo del pagamento, oppure null se manca o è ambiguo. Esclude i saldi; se ci sono due
     * valute sceglie gli euro, cioè quanto viene davvero addebitato.
     */
    fun findFirst(text: String): Money? {
        val matches = amount.findAll(text)
            .filterNot { balanceBefore.containsMatchIn(text.substring(0, it.range.first)) }
            .toList()
        if (matches.any { isAmbiguous(text, it) }) return null
        val amounts = matches.mapNotNull(::toMoney).filter { it.cents > 0 }
        return amounts.firstOrNull { it.currency == "EUR" } ?: amounts.firstOrNull()
    }

    /** True se il testo comincia con un importo, come nelle ricevute di Google Wallet. */
    internal fun startsWithAmount(text: String): Boolean = amount.matchesAt(text.trimStart(), 0)

    /**
     * Toglie gli importi riconoscibili con certezza. Un numero lungo senza separatori resta,
     * perché in "codice 123456 EUR 50" il primo numero non è un importo.
     */
    internal fun removeAmounts(text: String): String = amount.replace(text) { match ->
        val number = match.groupValues[2].ifEmpty { match.groupValues[3] }
        if (plainNumber.matches(number)) match.value else " # "
    }

    private fun isAmbiguous(text: String, match: MatchResult): Boolean =
        threeDigitsFirst.containsMatchIn(match.value) &&
            shortNumberBefore.containsMatchIn(text.substring(0, match.range.first))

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

    private fun currencyCode(symbol: String): String = when (symbol.uppercase()) {
        "€", "EURO" -> "EUR"
        "$", "US$" -> "USD"
        "£" -> "GBP"
        else -> symbol.uppercase()
    }
}
