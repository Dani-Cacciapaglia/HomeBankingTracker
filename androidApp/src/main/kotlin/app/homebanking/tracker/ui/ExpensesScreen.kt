package app.homebanking.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.homebanking.tracker.R
import app.homebanking.tracker.data.ExpenseEntity
import app.homebanking.tracker.data.ExpenseStatus
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Tutte le spese del periodo, giorno per giorno. In alto i giorni con spese, per saltarci subito. */
@Composable
fun ExpensesScreen(
    state: UiState,
    onChangePeriod: (Period) -> Unit,
    onEdit: (ExpenseEntity) -> Unit,
    onResolveDoubt: (String, Boolean) -> Unit,
    onOpenSkipped: () -> Unit,
    onOpenExtraordinary: () -> Unit,
) {
    val days = remember(state.expenses) { state.expenses.groupBy { it.occurredAtMillis.toLocalDate() } }
    // Ogni giorno occupa la riga con la data più le sue spese: da qui la posizione a cui scorrere.
    val positions = remember(days) {
        var next = 0
        days.mapValues { (_, expenses) -> next.also { next += expenses.size + 1 } }
    }
    // Cambiando mese si riparte dall'inizio; tornando da una spesa si ritrova il punto di prima.
    val listState = rememberSaveable(state.period, saver = LazyListState.Saver) { LazyListState() }
    val visibleDay by remember(positions, listState) {
        derivedStateOf { positions.entries.lastOrNull { it.value <= listState.firstVisibleItemIndex }?.key }
    }
    val scope = rememberCoroutineScope()

    PeriodScreen(
        state = state,
        onChange = onChangePeriod,
        menu = { MoreMenu(onOpenExtraordinary, onOpenSkipped) },
        shortcuts = {
            if (state.period.month != null && days.size > 1) {
                DayStrip(positions.keys.toList(), visibleDay) { day ->
                    scope.launch { listState.animateScrollToItem(positions.getValue(day)) }
                }
            }
        },
        listState = listState,
        verticalArrangement = Arrangement.Top,
    ) {
        if (days.isEmpty()) {
            item { Text(stringResource(R.string.empty_period), Modifier.padding(vertical = 24.dp)) }
        }
        days.forEach { (day, expenses) ->
            item(key = day.toString()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val total = expenses
                        .filter { it.currency == "EUR" && it.status == ExpenseStatus.CONFIRMED }
                        .sumOf { it.amountCents }
                    val style = MaterialTheme.typography.bodyMedium
                    Text(day.format(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = style)
                    Text(formatEuro(total), color = MaterialTheme.colorScheme.onSurfaceVariant, style = style)
                }
            }
            items(expenses, key = { it.id }) { ExpenseRow(it, state.tree, onEdit, onResolveDoubt) }
        }
    }
}

/** Dal giorno più recente, nello stesso ordine dell'elenco. */
@Composable
private fun DayStrip(days: List<LocalDate>, visibleDay: LocalDate?, onSelect: (LocalDate) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(days, key = { it.toString() }) { day ->
            FilterChip(
                selected = day == visibleDay,
                onClick = { onSelect(day) },
                label = { Text(day.formatShort()) },
            )
        }
    }
}
