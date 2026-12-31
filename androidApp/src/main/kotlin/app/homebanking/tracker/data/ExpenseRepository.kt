package app.homebanking.tracker.data

import androidx.room.withTransaction
import app.homebanking.tracker.core.Categorizer
import app.homebanking.tracker.core.DefaultCategories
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

/**
 * Spesa compilata a mano.
 *
 * @property expenseId spesa da correggere, null se è nuova.
 * @property rawNotificationId notifica non riconosciuta da cui nasce, se c'è.
 * @property categoryId null per lasciarla scegliere alle regole.
 * @property extraordinary se resta fuori dalle medie. Riguarda solo questa spesa, non il negozio.
 * @property applyToMerchant se la categoria scelta vale per tutte le spese dello stesso negozio.
 */
data class ExpenseDraft(
    val expenseId: String? = null,
    val rawNotificationId: Long? = null,
    val amountCents: Long,
    val merchant: String?,
    val categoryId: String?,
    val occurredAtMillis: Long,
    val currency: String = "EUR",
    val applyToMerchant: Boolean = true,
    val extraordinary: Boolean = false,
)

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
        val result = NotificationParser.parse(notification)
        val hasSecurityCode = result == ParseResult.Skipped(SkipReason.SECURITY_CODE)

        database.withTransaction {
            // Se si riconosce un codice si conserva solo l'orario: un eventuale pagamento si vede
            // nell'elenco e si aggiunge a mano, ma il testo non viene scritto.
            val raw = notification.toEntity()
            val rawId = dao.insertRaw(if (hasSecurityCode) raw.copy(title = "", text = "") else raw)
            if (rawId == ALREADY_SAVED) return@withTransaction

            when (result) {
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
        val (deleted, kept) = nearbyExpenses(incoming)
            .map { it to DuplicateDetector.compare(it.toCandidate(), incoming) }
            .partition { (expense, _) -> expense.status == ExpenseStatus.DISCARDED }

        kept.firstOrNull { (_, match) -> match == Match.DUPLICATE }?.let { (existing, _) ->
            // Wallet riporta di solito un nome più leggibile di quello bancario.
            if (existing.source == Source.BANK && !existing.edited && payment.merchant != null) {
                dao.updateExpense(
                    existing.copy(
                        merchant = payment.merchant,
                        merchantKey = payment.merchant?.let(MerchantName::key),
                        categoryId = categorize(payment.merchant),
                    ),
                )
            }
            return existing.id
        }

        // Se la spesa corrispondente era stata eliminata non si ricrea in silenzio: si chiede.
        val doubtful = kept.any { (_, match) -> match == Match.DOUBTFUL } ||
            deleted.any { (_, match) -> match != Match.DISTINCT }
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
            categoryId = categorize(payment.merchant),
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

    private suspend fun categorize(merchant: String?): String = Categorizer(
        learned = dao.rules().associate { it.merchantKey to it.categoryId },
        available = dao.categories().mapTo(mutableSetOf()) { it.id },
    ).categorize(merchant)

    fun observeCategories(): Flow<List<CategoryEntity>> = dao.observeCategories()

    /**
     * Crea una categoria, o la modifica se [id] esiste già.
     *
     * @param parentId macroarea, null per crearne una nuova.
     * @return l'id, per poterla selezionare subito.
     */
    suspend fun saveCategory(id: String?, name: String, parentId: String?, color: Int): String =
        database.withTransaction {
            val existing = dao.categories()
            val previous = existing.find { it.id == id }
            // Una macroarea con dentro altre categorie non può finire dentro un'altra: i livelli sono due.
            val parent = existing.find { it.id == parentId && it.parentId == null && it.id != previous?.id }
                ?.takeUnless { existing.any { child -> child.parentId == previous?.id && previous != null } }
            val category = CategoryEntity(
                id = previous?.id ?: UUID.randomUUID().toString(),
                name = name.trim(),
                parentId = parent?.id,
                color = parent?.color ?: color,
                position = previous?.position ?: ((existing.maxOfOrNull { it.position } ?: 0) + 1),
            )
            dao.saveCategory(category)
            category.id
        }

    /**
     * Elimina una categoria senza perdere spese: quelle di una sottocategoria passano alla sua
     * macroarea, quelle di una macroarea tornano da classificare.
     */
    suspend fun deleteCategory(id: String) = database.withTransaction {
        val existing = dao.categories()
        val category = existing.find { it.id == id }
        if (category == null || id == DefaultCategories.OTHER) return@withTransaction

        val removed = existing.filter { it.id == id || it.parentId == id }.map { it.id }
        dao.moveExpenses(removed, category.parentId ?: DefaultCategories.OTHER)
        // La scelta fatta per un negozio vale ancora se resta la macroarea, altrimenti si dimentica.
        if (category.parentId != null) dao.moveRules(removed, category.parentId) else dao.deleteRules(removed)
        dao.deleteCategories(removed)
    }

    fun observeExpenses(fromMillis: Long, toMillis: Long): Flow<List<ExpenseEntity>> =
        dao.observeExpenses(fromMillis, toMillis)

    /** Spese straordinarie di sempre, dalla più recente. */
    fun observeExtraordinary(): Flow<List<ExpenseEntity>> = dao.observeExtraordinary()

    /** Spese in euro confermate, per calcolare le medie. */
    fun observeSpending(fromMillis: Long, toMillis: Long): Flow<List<Spending>> =
        dao.observeSpending(fromMillis, toMillis)

    /** Notifiche delle app di pagamento che non sono diventate spese. */
    fun observeSkipped(): Flow<List<RawNotificationEntity>> = dao.observeSkipped()

    fun observeDoubts(): Flow<Doubts> = dao.observeDoubts()

    /** Orario dell'ultima notifica ricevuta: se è troppo vecchio, qualcosa non sta funzionando. */
    fun observeLastReceived(): Flow<Long?> = dao.observeLastReceived()

    /** Cancella i testi più vecchi di 90 giorni, anche se mai esaminati. Le spese restano. */
    suspend fun deleteOldTexts(nowMillis: Long) = database.withTransaction {
        val limit = nowMillis - TEXT_RETENTION_MILLIS
        dao.deleteSkippedBefore(limit)
        dao.eraseTextsBefore(limit)
        dao.deleteRemainingTextsBefore(limit)
        dao.deleteDiscardedBefore(limit)
    }

    suspend fun dismissNotification(rawId: Long) = dao.dismissRaw(rawId)

    suspend fun notificationsOf(expenseId: String): List<RawNotificationEntity> = dao.rawsOf(expenseId)

    /** Risposta della persona su un possibile doppione. */
    suspend fun resolveDoubt(expenseId: String, isDuplicate: Boolean) =
        dao.setStatus(expenseId, if (isDuplicate) ExpenseStatus.DISCARDED else ExpenseStatus.CONFIRMED)

    suspend fun delete(expenseId: String) = dao.setStatus(expenseId, ExpenseStatus.DISCARDED)

    suspend fun restore(expenseId: String, status: ExpenseStatus) = dao.setStatus(expenseId, status)

    /** Salva una spesa scritta o corretta a mano. */
    suspend fun save(draft: ExpenseDraft) = database.withTransaction {
        val merchant = draft.merchant?.trim()?.ifEmpty { null }
        val merchantKey = merchant?.let(MerchantName::key)
        val previous = draft.expenseId?.let { dao.expense(it) }
        val categoryId = draft.categoryId ?: categorize(merchant)

        if (previous != null) {
            dao.updateExpense(
                previous.copy(
                    amountCents = draft.amountCents,
                    occurredAtMillis = draft.occurredAtMillis,
                    merchant = merchant,
                    merchantKey = merchantKey,
                    categoryId = categoryId,
                    edited = true,
                    extraordinary = draft.extraordinary,
                ),
            )
        } else {
            val raw = draft.rawNotificationId?.let { dao.raw(it) }
            val expense = ExpenseEntity(
                id = UUID.randomUUID().toString(),
                source = raw?.source ?: Source.MANUAL,
                notificationKey = raw?.notificationKey.orEmpty(),
                occurredAtMillis = draft.occurredAtMillis,
                amountCents = draft.amountCents,
                currency = draft.currency,
                merchant = merchant,
                merchantKey = merchantKey,
                cardLast4 = null,
                categoryId = categoryId,
                status = ExpenseStatus.CONFIRMED,
                edited = true,
                extraordinary = draft.extraordinary,
            )
            dao.insertExpense(expense)
            raw?.let { dao.setRawOutcome(it.id, expenseId = expense.id, skipReason = null) }
        }

        // Si ricorda solo una scelta esplicita. Per un acquisto insolito resta sulla singola spesa.
        val chosen = draft.categoryId
        if (draft.applyToMerchant && chosen != null && chosen != previous?.categoryId && !merchantKey.isNullOrEmpty()) {
            dao.saveRule(CategoryRuleEntity(merchantKey, chosen))
            dao.setCategoryForMerchant(merchantKey, chosen)
        }
    }

    private companion object {
        const val ALREADY_SAVED = -1L
        const val TEXT_RETENTION_MILLIS = 90L * 24 * 60 * 60 * 1000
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
