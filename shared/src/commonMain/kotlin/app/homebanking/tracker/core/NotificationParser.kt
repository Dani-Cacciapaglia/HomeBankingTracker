package app.homebanking.tracker.core

/**
 * Trasforma una notifica in un pagamento.
 *
 * Il formato reale di isybank non è ancora verificato: le espressioni qui sotto coprono le frasi
 * più probabili e vanno confrontate con notifiche vere, aggiungendo un test per ognuna.
 */
object NotificationParser {

    private fun words(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    private val hidden = words("""(?:sensitive|sensibil\w*).*(?:hidden|nascost)""")
    private val authorization = words(
        """\botp\b|codice (?:di )?(?:sicurezza|conferma|verifica|autorizzazione)""" +
            """|\b(?:autorizza|conferma|approva) (?:il|la|un|l['’])""",
    )
    private val declined = words("""rifiutat|negat[oa]|non autorizzat|non riuscit|declined|failed""")
    private val refund = words("""rimbors|storn[oia]|\brefund""")
    private val incoming = words("""hai ricevuto|ricevuto un bonifico|bonifico ricevuto|accredit|you received""")

    // Titoli che descrivono l'operazione o l'app: non sono nomi di negozi.
    private val genericTitle = words(
        """^\s*(?:$|google (?:wallet|pay)|wallet\b|isybank|pagament|acquist|spesa\b|addebit|notific""" +
            """|operazione|movimento|carta (?:di (?:debito|credito)|isy)|rimbors|storn|refund|accredit|bonific)""",
    )

    // Il negozio finisce dove iniziano carta, data o una nuova frase.
    // Un punto dopo una lettera isolata fa parte di una sigla (S.P.A.), non chiude la frase.
    private val merchantInText = words(
        """(?:\bpresso|\bc/o|\ba favore di|\bat)\s+(.+?)""" +
            """(?=\s+(?:con (?:la )?(?:tua )?carta|con (?:visa|mastercard|bancomat)|with|il \d|in data|alle(?: ore)? \d|del \d)""" +
            """|\s*[;\n]|(?<!\b\p{L})\.(?:\s|$)|,\s|\s*$)""",
    )

    // Ultime quattro cifre: "•••• 1234", "**1234", "carta che termina con 1234".
    private val card = words(
        """(?:[•*·xX.]{2,}\s?|termina(?:nte)? (?:con|in|per) |ending (?:in|with) )(\d{4})(?!\d)""",
    )

    fun parse(notification: RawNotification): ParseResult {
        val title = notification.title.trim()
        val text = notification.text.trim()
        val titleIsGeneric = genericTitle.containsMatchIn(title)

        // Il titolo di Wallet è il nome del negozio: cercarci parole come "storno" darebbe falsi allarmi.
        val message = if (titleIsGeneric) "$title\n$text" else text

        skipReason(message)?.let { return ParseResult.Skipped(it) }

        val amount = MoneyParser.findFirst(message)
            ?: MoneyParser.findFirst(title)
            ?: return ParseResult.Skipped(SkipReason.NO_AMOUNT)

        return ParseResult.Success(
            Payment(
                amount = amount,
                merchant = merchantInText.find(text)?.groupValues?.get(1)?.trim()
                    ?: title.takeUnless { titleIsGeneric || MoneyParser.findFirst(it) != null },
                cardLast4 = card.find(text)?.groupValues?.get(1),
            ),
        )
    }

    /** True se il testo contiene o chiede un codice: non va nemmeno salvato sul telefono. */
    fun isAuthorizationRequest(title: String, text: String): Boolean =
        authorization.containsMatchIn("$title\n$text")

    private fun skipReason(message: String): SkipReason? = when {
        hidden.containsMatchIn(message) -> SkipReason.HIDDEN_BY_ANDROID
        // "Non autorizzato" è un rifiuto, quindi si controlla prima delle richieste di autorizzazione.
        declined.containsMatchIn(message) -> SkipReason.DECLINED
        authorization.containsMatchIn(message) -> SkipReason.AUTHORIZATION_REQUEST
        refund.containsMatchIn(message) -> SkipReason.REFUND
        incoming.containsMatchIn(message) -> SkipReason.INCOMING
        else -> null
    }
}
