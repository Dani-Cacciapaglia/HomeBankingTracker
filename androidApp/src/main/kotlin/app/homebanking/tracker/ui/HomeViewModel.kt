package app.homebanking.tracker.ui

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.homebanking.tracker.TrackerApp
import app.homebanking.tracker.core.Category
import app.homebanking.tracker.core.Money
import app.homebanking.tracker.core.SkipReason
import app.homebanking.tracker.data.ExpenseDraft
import app.homebanking.tracker.data.ExpenseEntity
import app.homebanking.tracker.data.ExpenseRepository
import app.homebanking.tracker.data.ExpenseStatus
import app.homebanking.tracker.data.RawNotificationEntity
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class Summary(
    /** Un totale per valuta: sommare euro e dollari darebbe un numero senza senso. */
    val totals: List<Money> = emptyList(),
    /** Solo euro, dalla categoria più costosa. */
    val byCategory: List<Pair<Category, Long>> = emptyList(),
)

fun summarize(expenses: List<ExpenseEntity>): Summary {
    // Le spese dubbie si vedono nell'elenco, ma non entrano nei totali finché non vengono confermate.
    val confirmed = expenses.filter { it.status == ExpenseStatus.CONFIRMED }
    return Summary(
        totals = confirmed.groupBy { it.currency }
            .map { (currency, items) -> Money(items.sumOf { it.amountCents }, currency) }
            .sortedByDescending { it.currency == "EUR" },
        byCategory = confirmed.filter { it.currency == "EUR" }
            .groupBy { it.category }
            .map { (category, items) -> category to items.sumOf { it.amountCents } }
            .sortedByDescending { it.second },
    )
}

data class HomeState(
    val month: YearMonth = YearMonth.now(),
    val isCurrentMonth: Boolean = true,
    val expenses: List<ExpenseEntity> = emptyList(),
    val summary: Summary = Summary(),
    val skipped: List<RawNotificationEntity> = emptyList(),
    val lastReceivedMillis: Long? = null,
) {
    val hiddenCount: Int get() = skipped.count { it.skipReason == SkipReason.HIDDEN_BY_ANDROID }
}

/** Schermata aperta. Tre schermate non giustificano ancora una libreria di navigazione. */
sealed interface Screen {
    data object Home : Screen
    data object Skipped : Screen

    /** @property expense spesa da correggere, null se è nuova. */
    data class Editor(
        val expense: ExpenseEntity?,
        val notifications: List<RawNotificationEntity>,
        val returnTo: Screen,
    ) : Screen
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val repository: ExpenseRepository) : ViewModel() {

    private val today = MutableStateFlow(YearMonth.now())

    /** Null finché si guarda il mese in corso, così a mezzanotte del primo si passa al nuovo. */
    private val chosenMonth = MutableStateFlow<YearMonth?>(null)

    private val _screen = MutableStateFlow<Screen>(Screen.Home)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    /** Ultima spesa eliminata, finché si può annullare. */
    private val _deleted = MutableStateFlow<ExpenseEntity?>(null)
    val deleted: StateFlow<ExpenseEntity?> = _deleted.asStateFlow()

    val state: StateFlow<HomeState> = combine(today, chosenMonth) { now, chosen -> (chosen ?: now) to now }
        .flatMapLatest { (month, now) ->
            combine(
                repository.observeExpenses(month.startMillis(), month.plusMonths(1).startMillis()),
                repository.observeSkipped(),
                repository.observeLastReceived(),
            ) { expenses, skipped, lastReceived ->
                HomeState(month, month == now, expenses, summarize(expenses), skipped, lastReceived)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    /** Da chiamare quando l'app torna visibile: nel frattempo può essere cambiato il mese. */
    fun refresh() {
        today.value = YearMonth.now()
        viewModelScope.launch {
            try {
                repository.deleteOldTexts(System.currentTimeMillis())
            } catch (e: SQLiteException) {
                // La pulizia si ripete alla prossima apertura: non deve impedire di usare l'app.
                Log.e("HomeViewModel", "Pulizia non riuscita: ${e.javaClass.simpleName}")
            }
        }
    }

    fun showMonth(month: YearMonth) {
        chosenMonth.value = month.takeIf { it < today.value }
    }

    fun openSkipped() {
        _screen.value = Screen.Skipped
    }

    fun openNewExpense() {
        _screen.value = Screen.Editor(null, emptyList(), Screen.Home)
    }

    fun openExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            _screen.value = Screen.Editor(expense, repository.notificationsOf(expense.id), Screen.Home)
        }
    }

    fun openNotification(notification: RawNotificationEntity) {
        _screen.value = Screen.Editor(null, listOf(notification), Screen.Skipped)
    }

    fun goBack() {
        _screen.value = (_screen.value as? Screen.Editor)?.returnTo ?: Screen.Home
    }

    fun save(draft: ExpenseDraft) {
        viewModelScope.launch {
            repository.save(draft)
            // Si mostra il mese della spesa, altrimenti una data passata sembrerebbe non salvata.
            showMonth(YearMonth.from(Instant.ofEpochMilli(draft.occurredAtMillis).atZone(ZoneId.systemDefault())))
            goBack()
        }
    }

    fun delete(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.delete(expense.id)
            _deleted.value = expense
            goBack()
        }
    }

    fun undoDelete() {
        val expense = _deleted.value ?: return
        _deleted.value = null
        viewModelScope.launch { repository.restore(expense.id, expense.status) }
    }

    fun forgetDeleted() {
        _deleted.value = null
    }

    fun resolveDoubt(expenseId: String, isDuplicate: Boolean) {
        viewModelScope.launch { repository.resolveDoubt(expenseId, isDuplicate) }
    }

    fun dismissNotification(rawId: Long) {
        viewModelScope.launch { repository.dismissNotification(rawId) }
    }

    private fun YearMonth.startMillis(): Long =
        atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    companion object {
        val Factory = viewModelFactory {
            initializer { HomeViewModel((this[APPLICATION_KEY] as TrackerApp).repository) }
        }
    }
}
