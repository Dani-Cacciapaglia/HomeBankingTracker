package app.homebanking.tracker.core

/**
 * Riconosce i testi che contengono un codice di sicurezza, da non salvare mai.
 *
 * Nel dubbio risponde di sì: perdere il testo di un pagamento costa un inserimento a mano,
 * conservare un codice è un rischio. Nessun elenco di frasi può però garantire di prenderli tutti.
 */
internal object SecurityCode {
    private val keyword = Regex(
        """(?<!\p{L})(?:codic[ei]|codes?|o\.?t\.?p|o-?key|pin|cvv|cvc|password|passcode|passkey|token|credenzial\w*""" +
            """|chiave di accesso|numero di conferma)(?!\p{L})""" +
            """|(?<!\p{L})(?:usa|inserisci|digita|use|enter)[\s:]+[\d*]""",
        RegexOption.IGNORE_CASE,
    )

    // Numeri che non sono codici: date, orari e ultime cifre della carta.
    private val harmless = listOf(
        Regex("""(?<!\d)\d{1,2}[/.]\d{1,2}[/.](?:\d{4}|\d{2})(?!\d)"""),
        Regex("""(?<!\d)\d{1,2}:\d{2}(?!\d)"""),
        Regex("""(?:[•*]{2,}\s?|\bcarta\s(?:n\.?\s|termina\w*\s\p{L}+\s)?)\d{4}(?!\d)""", RegexOption.IGNORE_CASE),
    )

    // "739 201", "739.201", "739-201": si cerca prima di togliere gli importi, altrimenti in
    // "codice 739 201 EUR 50" la seconda metà sembrerebbe un importo.
    private val twoGroups = Regex("""(?<![\d.,])\d{3}[ .-]\d{3}(?!\d|,\d)""")

    // Da 4 a 10 cifre anche separate, oppure lettere e cifre mescolate ("A7K9P2", "A7K-9P2").
    private val value = Regex(
        """(?<!\d)\d(?:[ .-]?\d){3,9}(?!\d)""" +
            """|(?<![\p{L}\d-])(?=[A-Za-z-]*\d)(?=[\d-]*[A-Za-z])[A-Za-z0-9-]{4,11}(?![\p{L}\d-])""",
    )
    private val capitalLetters = Regex("""(?:è|:|is)\s*[A-Z]{5,8}(?!\p{L})""")

    // Sei cifre isolate sono quasi sempre un codice, anche senza parole che lo dicano.
    private val sixDigits = Regex("""(?<![\p{L}\d.,/•*-])\d{6}(?![\d-]|[.,/]\d)""")
    private val onlyValue = Regex("""\W*\d(?:[ -]?\d){3,7}\W*""")

    // Alcuni negozi hanno un numero nel nome ("presso ESSELUNGA 012345").
    private val merchant = Regex("""\bpresso\s(?:(?!\scon\s)[^.;\n])*""", RegexOption.IGNORE_CASE)

    fun isPresent(message: String): Boolean {
        val text = normalizeSpaces(message)
        if (text.lines().any(onlyValue::matches)) return true
        if (hasSixDigits(text.replace(merchant, " # "))) return true
        if (!keyword.containsMatchIn(text)) return false
        if (twoGroups.containsMatchIn(text) || capitalLetters.containsMatchIn(text)) return true
        return value.containsMatchIn(withoutHarmlessNumbers(text))
    }

    /** Controllo adatto anche al nome di un negozio, dove una parola come "code" è normale. */
    fun hasSixDigits(text: String): Boolean = sixDigits.containsMatchIn(withoutHarmlessNumbers(normalizeSpaces(text)))

    private fun withoutHarmlessNumbers(text: String): String =
        harmless.fold(MoneyParser.removeAmounts(text)) { rest, regex -> rest.replace(regex, " # ") }
}

/** Gli spazi speciali o ripetuti non devono far sfuggire una parola chiave. */
internal fun normalizeSpaces(text: String): String = text.replace(anySpaces, " ")

private val anySpaces = Regex("""[ \t\u00A0\u202F\u2007\u2009]+""")
