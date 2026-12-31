package app.homebanking.tracker.ui

import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.homebanking.tracker.R
import app.homebanking.tracker.data.ExpenseEntity

/** Dettaglio di una macroarea, diviso per sottocategoria. Toccandone una si filtrano le spese sotto. */
@Composable
fun AreaScreen(
    state: UiState,
    areaId: String,
    onBack: () -> Unit,
    onChangePeriod: (Period) -> Unit,
    onEdit: (ExpenseEntity) -> Unit,
    onResolveDoubt: (String, Boolean) -> Unit,
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val insights = remember(state, areaId) { computeInsights(state.yearExpenses, state.tree, state.period, areaId) }
    val averages = remember(state, areaId) {
        val all = computeAverages(state.spending, state.tree, state.period, state.date, areaId)
        // Per una sola macroarea il giorno e la settimana oscillano troppo per dire qualcosa.
        all.copy(comparisons = all.comparisons.filter { it.span == Span.MONTH || it.span == Span.YEAR })
    }
    val expenses = remember(state, areaId, selectedId) {
        state.expenses.filter {
            if (selectedId == null) state.tree.areaOf(it.categoryId) == areaId else it.categoryId == selectedId
        }
    }

    PeriodScreen(state, onChangePeriod, title = { BackHeader(state.tree.nameOf(areaId), onBack) }) {
        item {
            BreakdownPanel(
                items = insights.toChartItems(state.tree, areaId),
                insights = insights,
                period = state.period,
                selectedId = selectedId,
                // Senza sottocategorie il grafico non dice nulla: meglio spiegare come ottenerle.
                hint = stringResource(R.string.assign_detail)
                    .takeIf { insights.slices.isNotEmpty() && insights.slices.all { it.categoryId == areaId } },
                onSelect = { selectedId = if (selectedId == it) null else it },
            )
        }
        item { AveragesPanel(averages, state.period) }
        item {
            Panel(title = stringResource(R.string.trend_title, state.period.year)) {
                MonthBars(
                    months = insights.months,
                    year = state.period.year,
                    selectedMonth = state.period.month,
                    lastMonth = if (state.period.year < state.today.year) 12 else state.today.monthValue,
                    color = state.tree.displayColor(areaId),
                    onSelect = { onChangePeriod(Period(state.period.year, it)) },
                    extraordinary = insights.extraordinaryMonths,
                    average = averages.monthly,
                )
            }
        }
        item {
            val filter = selectedId?.let {
                if (it == areaId) stringResource(R.string.without_detail) else state.tree.nameOf(it)
            }
            Text(
                filter ?: stringResource(R.string.all_expenses),
                style = MaterialTheme.typography.titleMedium,
            )
            if (filter != null) {
                TextButton(onClick = { selectedId = null }) { Text(stringResource(R.string.show_all)) }
            }
        }
        if (expenses.isEmpty()) {
            item { Text(stringResource(R.string.empty_period), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(expenses, key = { it.id }) { ExpenseRow(it, state.tree, onEdit, onResolveDoubt, showDate = true) }
    }
}
