package app.homebanking.tracker.ui

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.homebanking.tracker.TrackerApp
import app.homebanking.tracker.core.SkipReason
import app.homebanking.tracker.data.Doubts
import app.homebanking.tracker.data.ExpenseDraft
import app.homebanking.tracker.data.ExpenseEntity
import app.homebanking.tracker.data.ExpenseRepository
import app.homebanking.tracker.data.RawNotificationEntity
import app.homebanking.tracker.data.Spending
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val date: LocalDate = LocalDate.now(),
    val today: YearMonth = YearMonth.from(date),
    val period: Period = Period(today),
    val tree: CategoryTree = CategoryTree(),
    /** Spese dell'anno mostrato, più il dicembre precedente per il confronto. */
    val yearExpenses: List<ExpenseEntity> = emptyList(),
    /** Solo quelle del periodo, dalla più recente. */
    val expenses: List<ExpenseEntity> = emptyList(),
    val insights: Insights = Insights(),
    /** Spese anche dei mesi precedenti, da cui si ricavano le medie. */
    val spending: List<Spending> = emptyList(),
    val averages: Averages = Averages(),
    val skipped: List<RawNotificationEntity> = emptyList(),
    val lastReceivedMillis: Long? = null,
    /** Di tutti i mesi, non solo di quello mostrato. */
    val doubts: Doubts = Doubts(),
) {
    val hiddenCount: Int get() = skipped.count { it.skipReason == SkipReason.HIDDEN_BY_ANDROID }
}

enum class Tab { OVERVIEW, EXPENSES, CATEGORIES }

/** Schermata aperta sopra le tre principali. */
sealed interface Screen {
    /** Dettaglio di una macroarea. */
    data class Area(val areaId: String) : Screen

    data object Skipped : Screen

    /** Registro delle spese straordinarie. */
    data object Extraordinary : Screen

    /**
     * @property expense spesa da correggere, null se è nuova.
     * @property extraordinary se una spesa nuova nasce già straordinaria.
     */
    data class Editor(
        val expense: ExpenseEntity?,
        val notifications: List<RawNotificationEntity>,
        val extraordinary: Boolean = false,
    ) : Screen
}

@OptIn(ExperimentalCoroutinesApi::class)
class TrackerViewModel(private val repository: ExpenseRepository) : ViewModel() {

    private val today = MutableStateFlow(LocalDate.now())

    /** Null finché si guarda il mese in corso, così il primo del mese si passa da soli al nuovo. */
    private val chosenPeriod = MutableStateFlow<Period?>(null)

    private val _tab = MutableStateFlow(Tab.OVERVIEW)
    val tab: StateFlow<Tab> = _tab.asStateFlow()

    /** Schermate aperte una sopra l'altra: l'ultima è quella visibile. */
    private val _screens = MutableStateFlow<List<Screen>>(emptyList())
    val screens: StateFlow<List<Screen>> = _screens.asStateFlow()

    /** Ultima spesa eliminata, finché si può annullare. */
    private val _deleted = MutableStateFlow<ExpenseEntity?>(null)
    val deleted: StateFlow<ExpenseEntity?> = _deleted.asStateFlow()

    val state: StateFlow<UiState> = combine(today, chosenPeriod) { now, chosen ->
        now to (chosen ?: Period(YearMonth.from(now)))
    }
        .flatMapLatest { (now, period) ->
            // Dal dicembre prima, per confrontare gennaio con il mese precedente.
            val from = if (period.month == null) YearMonth.of(period.year - 1, 1) else YearMonth.of(period.year - 1, 12)
            val loading = combine(
                repository.observeExpenses(from.startMillis(), YearMonth.of(period.year + 1, 1).startMillis()),
                repository.observeSpending(averagesStart(period).startMillis(), period.end.plusMonths(1).startMillis()),
                ::Pair,
            )
            combine(
                loading,
                repository.observeCategories(),
                repository.observeSkipped(),
                repository.observeLastReceived(),
                repository.observeDoubts(),
            ) { (loaded, spending), categories, skipped, lastReceived, doubts ->
                val tree = CategoryTree(categories)
                val start = period.start.startMillis()
                val end = period.end.plusMonths(1).startMillis()
                UiState(
                    date = now,
                    period = period,
                    tree = tree,
                    yearExpenses = loaded,
                    expenses = loaded.filter { it.occurredAtMillis in start until end },
                    insights = computeInsights(loaded, tree, period),
                    spending = spending,
                    averages = computeAverages(spending, tree, period, now),
                    skipped = skipped,
                    lastReceivedMillis = lastReceived,
                    doubts = doubts,
                )
            }
        }
        // I conti si fanno fuori dal thread che disegna, così lo scorrimento resta fluido.
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    /** Letto solo mentre la sua pagina è aperta. Null finché il database non ha risposto. */
    val extraordinary: StateFlow<List<ExpenseEntity>?> = repository.observeExtraordinary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Da chiamare quando l'app torna visibile: nel frattempo può essere cambiato il giorno. */
    fun refresh() {
        today.value = LocalDate.now()
        viewModelScope.launch {
            try {
                repository.deleteOldTexts(System.currentTimeMillis())
            } catch (e: SQLiteException) {
                // La pulizia si ripete alla prossima apertura: non deve impedire di usare l'app.
                Log.e("TrackerViewModel", "Pulizia non riuscita: ${e.javaClass.simpleName}")
            }
        }
    }

    fun showPeriod(period: Period) {
        val now = YearMonth.from(today.value)
        chosenPeriod.value = period.takeIf { it != Period(now) && it.start <= now }
    }

    fun selectTab(tab: Tab) {
        _screens.value = emptyList()
        _tab.value = tab
    }

    /** Due tocchi veloci non devono aprire due volte la scheda della spesa. */
    fun open(screen: Screen) = _screens.update {
        if (screen is Screen.Editor && it.lastOrNull() is Screen.Editor) it else it + screen
    }

    /** Porta al mese della spesa dubbia più recente. */
    fun showDoubts() {
        state.value.doubts.latestMillis?.let { showPeriod(Period(YearMonth.from(it.toLocalDate()))) }
        selectTab(Tab.EXPENSES)
    }

    fun openExpense(expense: ExpenseEntity) {
        viewModelScope.launch { open(Screen.Editor(expense, repository.notificationsOf(expense.id))) }
    }

    fun goBack() = _screens.update { it.dropLast(1) }

    fun save(draft: ExpenseDraft) {
        viewModelScope.launch {
            repository.save(draft)
            // Si mostra il mese della spesa, altrimenti una data passata sembrerebbe non salvata.
            val month = YearMonth.from(draft.occurredAtMillis.toLocalDate())
            if (month !in state.value.period) showPeriod(Period(month))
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

    /** @param onSaved riceve l'id, per selezionare subito una categoria appena creata. */
    fun saveCategory(id: String?, name: String, parentId: String?, color: Int, onSaved: (String) -> Unit = {}) {
        viewModelScope.launch { onSaved(repository.saveCategory(id, name, parentId, color)) }
    }

    fun deleteCategory(id: String) {
        viewModelScope.launch { repository.deleteCategory(id) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { TrackerViewModel((this[APPLICATION_KEY] as TrackerApp).repository) }
        }
    }
}
