package app.homebanking.tracker.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** Testi inventati: quando arriveranno notifiche vere, aggiungerle qui senza dati personali. */
class NotificationParserTest {
    private fun parse(title: String, text: String, source: Source = Source.BANK) =
        NotificationParser.parse(RawNotification(source, "k", 0, title, text))

    private fun payment(cents: Long, merchant: String?, card: String? = null) =
        ParseResult.Success(Payment(Money(cents, "EUR"), merchant, card))

    @Test
    fun walletUsesTitleAsMerchant() {
        assertEquals(payment(1842, "Esselunga", "1234"), parse("Esselunga", "18,42 € con Visa •••• 1234", Source.WALLET))
        assertEquals(payment(1842, "Trader Joe's", "1234"), parse("Trader Joe's", "€18.42 with Visa •••• 1234", Source.WALLET))
    }

    @Test
    fun bankFindsMerchantInText() {
        assertEquals(payment(1250, "BAR ROMA"), parse("isybank", "Pagamento di 12,50 € presso BAR ROMA"))
        assertEquals(
            payment(1250, "ESSELUNGA S.P.A. MILANO", "9876"),
            parse("Pagamento carta", "Hai speso 12,50 EUR presso ESSELUNGA S.P.A. MILANO con la tua carta **9876 il 29/12/2026"),
        )
    }

    @Test
    fun merchantCanBeMissing() {
        assertEquals(payment(700, null), parse("Google Wallet", "7,00 €", Source.WALLET))
    }

    private fun assertSkipped(reason: SkipReason, vararg texts: String) = texts.forEach {
        assertEquals<ParseResult>(ParseResult.Skipped(reason), parse("isybank", it), it)
    }

    @Test
    fun securityCodesAreRecognised() = assertSkipped(
        SkipReason.SECURITY_CODE,
        "Il tuo codice di sicurezza è 123456",
        "codice di  sicurezza\u00A0123456",
        "123456 è il tuo codice",
        "Codice: 123 456",
        "Il codice temporaneo è 12-34-56",
        "Codice monouso A7K9P2",
        "Codice O-Key 12345678",
        "Password temporanea: 98765432",
        "PIN: 12345",
        "O.T.P. 123456",
        "Your verification code is 123456",
        "123456 is your one-time password",
        "Usa 123456 per confermare il pagamento di 50,00 € presso AMAZON",
        "Codice 123456 EUR 50 presso AMAZON",
        "123456",
        "Codice 739 201 EUR 50,00",
        "Codice 739-201 € 50,00",
        "Codice 739.201",
        "Codice: A7K-9P2",
        "Il codice è KXPQRT",
        "Numero di conferma: 73920",
        "Per confermare il pagamento digita: 4829",
        "Conferma l'operazione con 739201",
        "739201 per accedere",
    )

    @Test
    fun codeInAWalletTitleIsNotSaved() {
        val result = parse("Codice 739201", "50,00 € presso AMAZON", Source.WALLET)
        assertEquals<ParseResult>(ParseResult.Skipped(SkipReason.SECURITY_CODE), result)
    }

    @Test
    fun paymentsThatMentionCodesAreNotLost() {
        listOf(
            "Pagamento di 12,50 € presso BAR ROMA. Non comunicare mai il codice di sicurezza",
            "isybank conferma il pagamento di 12,50 € presso BAR ROMA",
            "Pagamento di 12,50 € autorizzato presso BAR ROMA",
            "Pagamento di 12,50 € presso BAR ROMA il 29/12/2026 alle 10:30 carta 1234. Proteggi il tuo PIN",
        ).forEach { assertEquals<ParseResult>(payment(1250, "BAR ROMA"), parse("isybank", it), it) }
        assertEquals(payment(1250, "ESSELUNGA 012345"), parse("isybank", "Hai speso 12,50 € presso ESSELUNGA 012345"))
        assertEquals(payment(1250, "OTP SRL"), parse("isybank", "Hai speso 12,50 € presso OTP SRL"))
        assertEquals(payment(1250, "Code Bar 1234"), parse("Code Bar 1234", "12,50 €", Source.WALLET))
    }

    @Test
    fun requestsAreNotExpenses() = assertSkipped(
        SkipReason.AUTHORIZATION_REQUEST,
        "Autorizza il pagamento di 50 € presso Amazon",
        "Autorizza pagamento di 50 €",
        "Conferma il pagamento di 50 €",
        "Richiesta di autorizzazione per 50 €",
        "Pagamento di 50 € in attesa di conferma",
        "Pagamento di 50 € in elaborazione",
        "Approve your €50.00 payment",
    )

    @Test
    fun moneyThatWasNotSpentIsNotAnExpense() {
        assertSkipped(
            SkipReason.DECLINED,
            "Pagamento di 50 € rifiutato",
            "Operazione non autorizzata: 50 €",
            "Pagamento di 50 € annullato",
            "Il pagamento di 50 € non è andato a buon fine",
            "Transazione di 50 € bloccata",
            "Pagamento di 80 € non completato",
            "Bonifico di 80 € non è stato eseguito",
            "Pagamento di 80 € presso BAR ROMA fallito",
        )
        assertSkipped(
            SkipReason.INCOMING,
            "Hai ricevuto 100 € da Mario",
            "Bonifico in entrata di 100 €",
            "Stipendio di 1.500,00 € arrivato",
            "Mario ti ha inviato 100 €",
            "Pagamento ricevuto di 100 € da Luca",
        )
        assertSkipped(SkipReason.REFUND, "Rimborso di 20 € da Zalando")
        assertSkipped(
            SkipReason.TO_CHECK,
            "Invita un amico e ottieni 20 €",
            "Il limite della tua carta è ora 1.500 €",
            "Saldo della carta 1234: 300 €",
            "Prossimo addebito: 9,99 €",
            "Addebito di 9,99 € previsto il 2 gennaio",
            "Hai speso 300 € questo mese",
            "Hai pagato 812 € a dicembre",
            "Fai 3 acquisti e ricevi 15 €",
            "Non riconosci il pagamento di 30 €?",
            "Completa il pagamento di 80 €",
            "Preavviso di addebito di 80 €",
            "Attiva i pagamenti fino a 50 € senza PIN",
            "12,50 € BAR ROMA",
        )
        val promotion = parse("Google Wallet", "5 € in regalo se inviti un amico", Source.WALLET)
        assertEquals<ParseResult>(ParseResult.Skipped(SkipReason.TO_CHECK), promotion)
        assertSkipped(SkipReason.NO_AMOUNT, "Scopri le novità")
        assertSkipped(SkipReason.HIDDEN_BY_ANDROID, "Sensitive notification content hidden")
    }

    @Test
    fun usualWordingsOfRealPayments() {
        assertEquals(payment(5000, null), parse("isybank", "Prelievo di 50 €"))
        assertEquals(payment(80000, null), parse("isybank", "Bonifico inviato di 800 €"))
        assertEquals(
            payment(125000, "IKEA"),
            parse("isybank", "Hai speso 1250,00 € presso IKEA. Non comunicare mai il tuo codice"),
        )
        listOf(
            "Hai pagato 12,50 € presso BAR ROMA",
            "Acquisto di 12,50 € presso BAR ROMA",
            "Addebitato 12,50 € presso BAR ROMA",
            "Transazione di 12,50 euro presso BAR ROMA eseguita",
        ).forEach {
            val result = parse("isybank", it) as ParseResult.Success
            assertEquals(1250, result.payment.amount.cents, it)
        }
    }
}
