package app.homebanking.tracker.core

import kotlin.math.abs

/** Dati minimi di una spesa per il confronto. */
data class ExpenseCandidate(
    val source: Source,
    val notificationKey: String,
    val occurredAtMillis: Long,
    val payment: Payment,
)

enum class Match {
    /** Stessa spesa vista due volte: si tiene una sola registrazione. */
    DUPLICATE,

    /** Potrebbe esserlo: decide la persona, l'app non cancella nulla da sola. */
    DOUBTFUL,
    DISTINCT,
}

/** Riconosce quando Wallet e banca segnalano lo stesso pagamento. */
object DuplicateDetector {

    /** Le due notifiche possono arrivare a qualche minuto di distanza. */
    const val WINDOW_MILLIS: Long = 10 * 60 * 1000

    fun compare(a: ExpenseCandidate, b: ExpenseCandidate): Match {
        if (a.payment.amount != b.payment.amount) return Match.DISTINCT
        if (abs(a.occurredAtMillis - b.occurredAtMillis) > WINDOW_MILLIS) return Match.DISTINCT

        val cardA = a.payment.cardLast4
        val cardB = b.payment.cardLast4

        if (a.source == b.source) {
            // Due caffè uguali di fila sono due acquisti veri. Se però Android riusa lo stesso
            // identificativo può essere un aggiornamento della notifica: meglio chiedere.
            return if (a.notificationKey == b.notificationKey) Match.DOUBTFUL else Match.DISTINCT
        }

        // Il telefono usa un numero di carta virtuale, quindi le ultime cifre di Wallet possono
        // differire da quelle della banca: cifre diverse non dimostrano che le spese siano due.
        val sameCard = cardA != null && cardA == cardB
        val sameMerchant = MerchantName.areSimilar(a.payment.merchant, b.payment.merchant)
        return if (sameCard || sameMerchant) Match.DUPLICATE else Match.DOUBTFUL
    }
}
