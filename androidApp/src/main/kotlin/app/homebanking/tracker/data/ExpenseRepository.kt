package app.homebanking.tracker.data

import androidx.room.withTransaction
import app.homebanking.tracker.core.Category
import app.homebanking.tracker.core.Categorizer
import app.homebanking.tracker.core.DuplicateDetector
import app.homebanking.tracker.core.ExpenseCandidate
import app.homebanking.tracker.core.Match
import app.homebanking.tracker.core.MerchantName
import app.homebanking.tracker.core.Money
import app.homebanking.tracker.core.NotificationParser
import app.homebanking.tracker.core.ParseResult
import app.homebanking.tracker.core.Payment
import app.homebanking.tracker.core.RawNotification
import app.homebanking.tracker.core.SkipReason
import app.homebanking.tracker.core.Source
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow

/** Collega la logica condivisa al database. */
class ExpenseRepository(private val database: TrackerDatabase) {
    private val dao = database.dao()

    /**
     * Percorso completo di una notifica: archivio grezzo, lettura, doppioni, categoria.
     *
     * Tutto avviene in un'unica transazione: se Wallet e banca arrivano insieme, la seconda
     * vede già la spesa creata dalla prima e non ne crea un'altra.
     */
    suspend fun record(notification: RawNotification) {
        // I codici di sicurezza non devono restare scritti da nessuna parte.
        if (NotificationParser.isAuthorizationRequest(notification.title, notification.text)) return

        database.withTransaction {
            val rawId = dao.insertRaw(notification.toEntity())
            if (rawId == ALREADY_SAVED) return@withTransaction

            when (val result = NotificationParser.parse(notification)) {
                is ParseResult.Skipped -> dao.setRawOutcome(rawId, expenseId = null, skipReason = result.reason)
                is ParseResult.Success -> {
                    val expenseId = mergeOrCreate(notification, result.payment)
                    dao.setRawOutcome(rawId, expenseId = expenseId, skipReason = null)
                }
            }
        }
    }

    private suspend fun mergeOrCreate(notification: RawNotification, payment: Payment): String {
        val incoming = ExpenseCandidate(
            notification.source,
            notification.key,
            notification.postedAtMillis,
            payment,
        )
        val matches = nearbyExpenses(incoming).map { it to DuplicateDetector.compare(it.toCandidate(), incoming) }

        matches.firstOrNull { (_, match) -> match == Match.DUPLICATE }?.let { (existing, _) ->
            // Wallet riporta di solito un nome più leggibile di quello bancario.
            if (existing.source == Source.BANK && payment.merchant != null) {
                dao.updateExpense(
                    existing.copy(
                        merchant = payment.merchant,
                        merchantKey = payment.merchant?.let(MerchantName::key),
                        category = categorize(payment.merchant),
                    ),
                )
            }
            return existing.id
        }

        val doubtful = matches.any { (_, match) -> match == Match.DOUBTFUL }
        val expense = ExpenseEntity(
            id = UUID.randomUUID().toString(),
            source = notification.source,
            notificationKey = notification.key,
            occurredAtMillis = notification.postedAtMillis,
            amountCents = payment.amount.cents,
            currency = payment.amount.currency,
            merchant = payment.merchant,
            merchantKey = payment.merchant?.let(MerchantName::key),
            cardLast4 = payment.cardLast4,
            category = categorize(payment.merchant),
            status = if (doubtful) ExpenseStatus.DOUBTFUL else ExpenseStatus.CONFIRMED,
        )
        dao.insertExpense(expense)
        return expense.id
    }

    /** Spese con lo stesso importo in orari vicini, dalla più vicina. */
    private suspend fun nearbyExpenses(incoming: ExpenseCandidate): List<ExpenseEntity> =
        dao.sameAmountBetween(
            fromMillis = incoming.occurredAtMillis - DuplicateDetector.WINDOW_MILLIS,
            toMillis = incoming.occurredAtMillis + DuplicateDetector.WINDOW_MILLIS,
            amountCents = incoming.payment.amount.cents,
            currency = incoming.payment.amount.currency,
        )
            // Una spesa già confermata dalla banca non può assorbire una seconda notifica della
            // banca: con due caffè uguali, ogni addebito deve trovare il proprio pagamento.
            .filterNot { it.source != incoming.source && incoming.source in dao.sourcesOf(it.id) }
            .sortedBy { abs(it.occurredAtMillis - incoming.occurredAtMillis) }

    private suspend fun categorize(merchant: String?): Category =
        Categorizer(dao.rules().associate { it.merchantKey to it.category }).categorize(merchant)

    fun observeExpenses(fromMillis: Long): Flow<List<ExpenseEntity>> = dao.observeExpenses(fromMillis)

    fun observeHiddenCount(fromMillis: Long): Flow<Int> =
        dao.observeSkipped(SkipReason.HIDDEN_BY_ANDROID, fromMillis)

    /** Risposta della persona su un possibile doppione. */
    suspend fun resolveDoubt(expenseId: String, isDuplicate: Boolean) =
        dao.setStatus(expenseId, if (isDuplicate) ExpenseStatus.DISCARDED else ExpenseStatus.CONFIRMED)

    /** Cambia categoria e la ricorda per tutte le spese, passate e future, dello stesso negozio. */
    suspend fun changeCategory(expenseId: String, category: Category) = database.withTransaction {
        val expense = dao.expense(expenseId) ?: return@withTransaction
        val merchantKey = expense.merchantKey
        if (merchantKey.isNullOrEmpty()) {
            dao.updateExpense(expense.copy(category = category))
        } else {
            dao.saveRule(CategoryRuleEntity(merchantKey, category))
            dao.setCategoryForMerchant(merchantKey, category)
        }
    }

    private companion object {
        const val ALREADY_SAVED = -1L
    }
}

private fun RawNotification.toEntity() = RawNotificationEntity(
    source = source,
    notificationKey = key,
    postedAtMillis = postedAtMillis,
    title = title,
    text = text,
)

private fun ExpenseEntity.toCandidate() = ExpenseCandidate(
    source,
    notificationKey,
    occurredAtMillis,
    Payment(Money(amountCents, currency), merchant, cardLast4),
)
