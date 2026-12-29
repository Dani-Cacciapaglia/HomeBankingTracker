package app.homebanking.tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.homebanking.tracker.TrackerApp
import app.homebanking.tracker.core.Category
import app.homebanking.tracker.core.Money
import app.homebanking.tracker.data.ExpenseEntity
import app.homebanking.tracker.data.ExpenseRepository
import app.homebanking.tracker.data.ExpenseStatus
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeState(
    val expenses: List<ExpenseEntity> = emptyList(),
    /** Un totale per valuta: sommare euro e dollari darebbe un numero senza senso. */
    val totals: List<Money> = emptyList(),
    /** Solo euro, dalla categoria più costosa. */
    val byCategory: List<Pair<Category, Long>> = emptyList(),
    val hiddenCount: Int = 0,
)

fun homeState(expenses: List<ExpenseEntity>, hiddenCount: Int): HomeState {
    // Le spese dubbie si vedono nell'elenco, ma non entrano nei totali finché non vengono confermate.
    val confirmed = expenses.filter { it.status == ExpenseStatus.CONFIRMED }
    return HomeState(
        expenses = expenses,
        totals = confirmed.groupBy { it.currency }
            .map { (currency, items) -> Money(items.sumOf { it.amountCents }, currency) }
            .sortedByDescending { it.currency == "EUR" },
        byCategory = confirmed.filter { it.currency == "EUR" }
            .groupBy { it.category }
            .map { (category, items) -> category to items.sumOf { it.amountCents } }
            .sortedByDescending { it.second },
        hiddenCount = hiddenCount,
    )
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val repository: ExpenseRepository) : ViewModel() {

    private val monthStart = MutableStateFlow(currentMonthStart())

    val state: StateFlow<HomeState> = monthStart
        .flatMapLatest { from ->
            combine(repository.observeExpenses(from), repository.observeHiddenCount(from), ::homeState)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    /** Da chiamare quando l'app torna visibile: nel frattempo può essere cambiato il mese. */
    fun refreshMonth() {
        monthStart.value = currentMonthStart()
    }

    fun resolveDoubt(expenseId: String, isDuplicate: Boolean) {
        viewModelScope.launch { repository.resolveDoubt(expenseId, isDuplicate) }
    }

    fun changeCategory(expenseId: String, category: Category) {
        viewModelScope.launch { repository.changeCategory(expenseId, category) }
    }

    private fun currentMonthStart(): Long =
        LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    companion object {
        val Factory = viewModelFactory {
            initializer { HomeViewModel((this[APPLICATION_KEY] as TrackerApp).repository) }
        }
    }
}
