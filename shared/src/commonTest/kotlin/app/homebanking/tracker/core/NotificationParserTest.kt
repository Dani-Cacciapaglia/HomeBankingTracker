package app.homebanking.tracker.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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

    @Test
    fun whatIsNotAnExpenseIsSkipped() {
        val cases = mapOf(
            ("Google Wallet" to "Sensitive notification content hidden") to SkipReason.HIDDEN_BY_ANDROID,
            ("isybank" to "Autorizza il pagamento di 50 € presso Amazon") to SkipReason.AUTHORIZATION_REQUEST,
            ("isybank" to "Pagamento di 50 € rifiutato") to SkipReason.DECLINED,
            ("isybank" to "Operazione non autorizzata: 50 €") to SkipReason.DECLINED,
            ("Rimborso" to "20 € da Zalando") to SkipReason.REFUND,
            ("isybank" to "Hai ricevuto 100 € da Mario") to SkipReason.INCOMING,
            ("isybank" to "Scopri le novità") to SkipReason.NO_AMOUNT,
        )
        cases.forEach { (input, reason) ->
            assertEquals<ParseResult>(ParseResult.Skipped(reason), parse(input.first, input.second), input.second)
        }
    }

    @Test
    fun codesAreRecognised() {
        assertTrue(NotificationParser.isAuthorizationRequest("isybank", "Il tuo codice di sicurezza è 123456"))
        assertFalse(NotificationParser.isAuthorizationRequest("Esselunga", "18,42 € con Visa •••• 1234"))
    }
}
