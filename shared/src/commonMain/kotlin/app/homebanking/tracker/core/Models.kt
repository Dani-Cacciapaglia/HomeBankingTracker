package app.homebanking.tracker.core

/** Da dove arriva una spesa. */
enum class Source { WALLET, BANK, MANUAL }

/**
 * Notifica così come è arrivata. Non va mai modificata: se una banca cambia formato,
 * si corregge la regola di lettura e si rilegge questo testo, senza perdere lo storico.
 */
data class RawNotification(
    val source: Source,
    /** Identificativo che Android assegna alla notifica: resta uguale quando viene aggiornata. */
    val key: String,
    val postedAtMillis: Long,
    val title: String,
    val text: String,
)

/**
 * Importo in centesimi interi. I numeri con la virgola (Double) accumulano errori di
 * arrotondamento, inaccettabili quando si sommano soldi.
 */
data class Money(val cents: Long, val currency: String)

/** Pagamento ricavato da una notifica. I campi null non erano presenti nel testo. */
data class Payment(
    val amount: Money,
    val merchant: String?,
    val cardLast4: String?,
)

/** Perché una notifica non è diventata una spesa. */
enum class SkipReason {
    /** Android ha nascosto il testo: può succedere da Android 15, serve un'autorizzazione. */
    HIDDEN_BY_ANDROID,

    /** Conteneva un codice: si conserva solo l'orario, mai il testo. */
    SECURITY_CODE,

    /** Il pagamento non è ancora avvenuto. */
    AUTHORIZATION_REQUEST,
    DECLINED,
    REFUND,
    INCOMING,

    /** C'è un importo, ma non è chiaro che sia una spesa: decide la persona. */
    TO_CHECK,
    NO_AMOUNT,
}

sealed interface ParseResult {
    data class Success(val payment: Payment) : ParseResult
    data class Skipped(val reason: SkipReason) : ParseResult
}
