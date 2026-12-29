package app.homebanking.tracker.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.homebanking.tracker.core.Category
import app.homebanking.tracker.core.RawNotification
import app.homebanking.tracker.core.Source
import app.homebanking.tracker.ui.homeState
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

    private suspend fun expenses() = repository.observeExpenses(0).first()

    private suspend fun totalCents() = homeState(expenses(), 0).totals.sumOf { it.cents }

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
        repository.changeCategory(expenses().single().id, Category.RESTAURANTS)
        wallet("Da Gino", "12,00", 60)

        assertTrue(expenses().all { it.category == Category.RESTAURANTS })
    }

    @Test
    fun securityCodesAreNeverStored() = runBlocking {
        repository.record(RawNotification(Source.BANK, "otp", 0, "isybank", "Il tuo codice di sicurezza è 123456"))

        database.query("SELECT COUNT(*) FROM raw_notifications", null).use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }
}
