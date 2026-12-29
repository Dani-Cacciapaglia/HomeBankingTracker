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

    // "Conferma" conta solo a inizio frase, dov'è una richiesta: "isybank conferma il pagamento" no.
    // "Autorizzato" non rientra: indica un pagamento riuscito.
    private val authorization = words(
        """\b(?:autorizza(?:re|zione|zioni|ti)?|approva(?:re|zione)?|approve|confermare|richiest[ae]|request|in attesa|in elaborazione|pending)\b""" +
            """|(?:^|[\n.!:]\s*)conferma\b""",
    )

    // C'è un importo, ma si parla di limiti, promozioni, riepiloghi o addebiti futuri.
    private val notYetSpent = words(
        """\bprossim[oaie]\b|programmat|scaden|\bscade|\blimit[ei]?\b|\binvita\b|ottieni|\bvinci|\bpromo|cashback""" +
            """|\bsconto|\bverrà|\bsarà|addebiteremo|upcoming|scheduled""" +
            """|previst|\bdomani\b|quest[oa] (?:mese|settimana|anno)|riepilog|\bricevi\b|regal[oi]\b|\balmeno\b|\?""" +
            """|\ba (?:gennaio|febbraio|marzo|aprile|maggio|giugno|luglio|agosto|settembre|ottobre|novembre|dicembre)\b""",
    )

    // Formule che indicano una spesa avvenuta.
    private val spent = words(
        """\bhai (?:speso|pagato|prelevato|acquistato)\b""" +
            """|\b(?:pagament[oi]|acquist[oi]|addebit[oi]|addebitat[oi]|preliev[oi]|transazione)\b""" +
            """|\bbonifico\b.*\b(?:inviato|eseguito|disposto|in uscita)\b""" +
            """|\byou (?:spent|paid)\b|\bpayment\b|\bpurchase\b""",
    )

    private val declined = words(
        """rifiutat|negat[oa]|non autorizzat|non riuscit|annullat|buon fine|sospes[oa]|bloccat|declined|failed|cancelled|fallit[oa]""" +
            """|\bnon (?:\S+ ){0,2}(?:eseguit|effettuat|addebitat|inviat|completat)[oa]""",
    )
    private val refund = words("""rimbors|storn[oia]|\brefund""")
    private val incoming = words(
        """hai ricevuto|ricevuto un bonifico|(?:bonifico|pagamento) ricevuto|accredit|in entrata""" +
            """|stipendio|ti ha inviato|you received|sent you""",
    )

    // Senza il nome del negozio serve una formula conclusa: "attiva i pagamenti fino a 50 €" non lo è.
    // I prelievi un negozio non ce l'hanno mai.
    private val concluded = words(
        """\bhai (?:speso|pagato|prelevato|acquistato)\b|\bpreliev[oi]\b|\byou (?:spent|paid)\b""" +
            """|\b(?:eseguit|effettuat|addebitat|inviat|dispost)[oa]\b""",
    )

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

        // In una ricevuta di Wallet il titolo è il nome del negozio: cercarci parole come "storno"
        // darebbe falsi allarmi. Se invece il testo non è una ricevuta, si controlla anche il titolo.
        val isWalletReceipt = notification.source == Source.WALLET && MoneyParser.startsWithAmount(text)
        val titleIsMerchant = isWalletReceipt && !titleIsGeneric
        val message = if (titleIsMerchant) text else "$title\n$text"

        if (titleIsMerchant && SecurityCode.hasSixDigits(title)) return ParseResult.Skipped(SkipReason.SECURITY_CODE)
        skipReason(normalizeSpaces(message))?.let { return ParseResult.Skipped(it) }

        val amount = MoneyParser.findFirst(message)
            ?: MoneyParser.findFirst(title)
            ?: return ParseResult.Skipped(SkipReason.NO_AMOUNT)

        // Un importo da solo non basta: anche una promozione o un limite di spesa ne contengono uno.
        val merchant = merchantInText.find(text)?.groupValues?.get(1)?.trim()
        val isBankExpense = spent.containsMatchIn(message) && (merchant != null || concluded.containsMatchIn(message))
        val isExpense = isWalletReceipt || isBankExpense
        if (!isExpense || notYetSpent.containsMatchIn(message)) return ParseResult.Skipped(SkipReason.TO_CHECK)

        return ParseResult.Success(
            Payment(
                amount = amount,
                merchant = merchant
                    ?: title.takeUnless { titleIsGeneric || MoneyParser.findFirst(it) != null },
                cardLast4 = card.find(text)?.groupValues?.get(1),
            ),
        )
    }

    private fun skipReason(message: String): SkipReason? = when {
        SecurityCode.isPresent(message) -> SkipReason.SECURITY_CODE
        hidden.containsMatchIn(message) -> SkipReason.HIDDEN_BY_ANDROID
        // Un rifiuto può citare l'autorizzazione, quindi si controlla prima.
        declined.containsMatchIn(message) -> SkipReason.DECLINED
        authorization.containsMatchIn(message) -> SkipReason.AUTHORIZATION_REQUEST
        refund.containsMatchIn(message) -> SkipReason.REFUND
        incoming.containsMatchIn(message) -> SkipReason.INCOMING
        else -> null
    }
}
