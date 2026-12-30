package app.homebanking.tracker.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.homebanking.tracker.core.Category
import app.homebanking.tracker.core.RawNotification
import app.homebanking.tracker.core.SkipReason
import app.homebanking.tracker.core.Source
import app.homebanking.tracker.ui.summarize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Prova il percorso intero, dalla notifica al totale, su un database vero in memoria. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ExpenseRepositoryTest {
    private val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        TrackerDatabase::class.java,
    )
        // Solo nei test, che leggono il database direttamente dal thread principale.
        .allowMainThreadQueries()
        .build()
    private val repository = ExpenseRepository(database)

    @After
    fun close() = database.close()

    private suspend fun wallet(merchant: String, amount: String, minute: Int) = repository.record(
        RawNotification(Source.WALLET, "w$minute", minute * 60_000L, merchant, "$amount € con Visa •••• 1111"),
    )

    private suspend fun bank(merchant: String, amount: String, minute: Int) = repository.record(
        RawNotification(Source.BANK, "b$minute", minute * 60_000L, "isybank", "Pagamento di $amount € presso $merchant"),
    )

    private suspend fun expenses() = repository.observeExpenses(0, Long.MAX_VALUE).first()

    private suspend fun totalCents() = summarize(expenses()).totals.sumOf { it.cents }

    @Test
    fun walletAndBankBecomeOneExpense() = runBlocking {
        bank("ESSELUNGA S.P.A. MILANO", "18,42", 0)
        wallet("Esselunga", "18,42", 1)

        val expense = expenses().single()
        assertEquals("Esselunga", expense.merchant)
        assertEquals(Category.GROCERIES, expense.category)
        assertEquals(1842L, totalCents())
    }

    @Test
    fun twoEqualCoffeesStayTwo() = runBlocking {
        wallet("Bar Roma", "1,20", 0)
        wallet("Bar Roma", "1,20", 2)
        bank("BAR ROMA", "1,20", 3)
        bank("BAR ROMA", "1,20", 4)

        assertEquals(2, expenses().size)
        assertEquals(240L, totalCents())
    }

    @Test
    fun repeatedNotificationIsSavedOnce() = runBlocking {
        repeat(2) { wallet("Bar Roma", "1,20", 0) }
        assertEquals(1, expenses().size)
    }

    @Test
    fun doubtfulExpenseCountsOnlyAfterConfirmation() = runBlocking {
        wallet("Mario Rossi", "10,00", 0)
        bank("SUMUP MARIO", "10,00", 1)
        assertEquals(1000L, totalCents())

        val doubtful = expenses().single { it.status == ExpenseStatus.DOUBTFUL }
        repository.resolveDoubt(doubtful.id, isDuplicate = false)
        assertEquals(2000L, totalCents())

        repository.resolveDoubt(doubtful.id, isDuplicate = true)
        assertEquals(1, expenses().size)
    }

    @Test
    fun categoryChoiceIsRemembered() = runBlocking {
        wallet("Da Gino", "10,00", 0)
        repository.save(expenses().single().toDraft().copy(category = Category.RESTAURANTS))
        wallet("Da Gino", "12,00", 60)

        assertTrue(expenses().all { it.category == Category.RESTAURANTS })
    }

    @Test
    fun securityCodesLeaveOnlyAPlaceholder() = runBlocking {
        repository.record(
            RawNotification(Source.BANK, "otp", 0, "isybank", "Usa 123456 per confermare il pagamento di 50,00 €"),
        )

        val saved = repository.observeSkipped().first().single()
        assertEquals("", saved.title + saved.text)
        assertEquals(SkipReason.SECURITY_CODE, saved.skipReason)
        assertEquals(0, expenses().size)
    }

    @Test
    fun deletedExpenseIsNotSilentlyRecreatedByTheBank() = runBlocking {
        wallet("Bar Roma", "1,20", 0)
        repository.delete(expenses().single().id)
        bank("BAR ROMA", "1,20", 1)

        assertEquals(ExpenseStatus.DOUBTFUL, expenses().single().status)
        assertEquals(0L, totalCents())
    }

    @Test
    fun lateBankNotificationIsAsked() = runBlocking {
        wallet("Bar Roma", "1,20", 0)
        bank("BAR ROMA", "1,20", 120)

        assertEquals(2, expenses().size)
        assertEquals(120L, totalCents())
    }

    @Test
    fun oldTextsAreErasedButExpensesRemain() = runBlocking {
        wallet("Bar Roma", "1,20", 0)
        repository.record(RawNotification(Source.BANK, "n", 0, "isybank", "Scopri le novità"))
        repository.deleteOldTexts(nowMillis = 91L * 24 * 60 * 60 * 1000)

        val expense = expenses().single()
        val text = repository.notificationsOf(expense.id).single()
        assertEquals("", text.title + text.text)
        assertEquals(0, repository.observeSkipped().first().size)
        assertEquals(120L, totalCents())
    }

    private fun ExpenseEntity.toDraft() =
        ExpenseDraft(id, null, amountCents, merchant, category, occurredAtMillis)

    @Test
    fun manualExpenseIsCategorised() = runBlocking {
        repository.save(ExpenseDraft(amountCents = 500, merchant = " Farmacia Rossi ", category = null, occurredAtMillis = 0))

        val expense = expenses().single()
        assertEquals("Farmacia Rossi", expense.merchant)
        assertEquals(Category.HEALTH, expense.category)
        assertEquals(Source.MANUAL, expense.source)
    }

    @Test
    fun correctionSurvivesTheNextNotification() = runBlocking {
        bank("ESSELUNGA MILANO", "18,42", 0)
        repository.save(expenses().single().toDraft().copy(merchant = "Esselunga viale Piave"))
        wallet("Esselunga", "18,42", 1)

        assertEquals("Esselunga viale Piave", expenses().single().merchant)
    }

    @Test
    fun deletedExpenseCanBeRestored() = runBlocking {
        wallet("Bar Roma", "1,20", 0)
        val expense = expenses().single()

        repository.delete(expense.id)
        assertEquals(0, expenses().size)
        repository.restore(expense.id, expense.status)
        assertEquals(120L, totalCents())
    }

    @Test
    fun unreadNotificationCanBecomeAnExpenseOrBeDismissed() = runBlocking {
        listOf("Transazione POS eseguita", "Scopri le novità").forEachIndexed { index, text ->
            repository.record(RawNotification(Source.BANK, "n$index", index.toLong(), "isybank", text))
        }
        val (promotion, transaction) = repository.observeSkipped().first()

        repository.dismissNotification(promotion.id)
        repository.save(ExpenseDraft(null, transaction.id, 900, "Edicola", null, transaction.postedAtMillis))

        assertEquals(0, repository.observeSkipped().first().size)
        val expense = expenses().single()
        assertEquals(transaction.id, repository.notificationsOf(expense.id).single().id)
    }
}
