package app.homebanking.tracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.homebanking.tracker.R
import app.homebanking.tracker.core.Money
import app.homebanking.tracker.data.ExpenseEntity
import app.homebanking.tracker.data.ExpenseStatus
import java.time.YearMonth

/** La schermata mostra uno stato e segnala le azioni: non conosce né database né servizio. */
@Composable
fun HomeScreen(
    state: HomeState,
    hasNotificationAccess: Boolean,
    deleted: ExpenseEntity?,
    onOpenAccessSettings: () -> Unit,
    onShowMonth: (YearMonth) -> Unit,
    onOpenSkipped: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (ExpenseEntity) -> Unit,
    onResolveDoubt: (expenseId: String, isDuplicate: Boolean) -> Unit,
    onUndoDelete: () -> Unit,
    onDeleteSeen: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val deletedMessage = stringResource(R.string.deleted)
    val undo = stringResource(R.string.undo)
    LaunchedEffect(deleted) {
        if (deleted == null) return@LaunchedEffect
        val result = snackbar.showSnackbar(deletedMessage, undo, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) onUndoDelete() else onDeleteSeen()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd) { Text(stringResource(R.string.add_expense)) }
        },
    ) { insets ->
        LazyColumn(
            modifier = Modifier.padding(insets),
            // Lo spazio in fondo evita che il pulsante copra l'ultima spesa.
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!hasNotificationAccess) {
                item {
                    Notice(stringResource(R.string.access_title), stringResource(R.string.access_body)) {
                        Button(onClick = onOpenAccessSettings) { Text(stringResource(R.string.access_button)) }
                    }
                }
            }
            if (state.hiddenCount > 0) {
                item {
                    Notice(
                        stringResource(R.string.hidden_title),
                        pluralStringResource(R.plurals.hidden_body, state.hiddenCount, state.hiddenCount),
                    )
                }
            }
            if (state.skipped.isNotEmpty()) {
                item {
                    OutlinedButton(onClick = onOpenSkipped, modifier = Modifier.fillMaxWidth()) {
                        Text(pluralStringResource(R.plurals.skipped_button, state.skipped.size, state.skipped.size))
                    }
                }
            }
            if (hasNotificationAccess) {
                item {
                    Text(
                        state.lastReceivedMillis
                            ?.let { stringResource(R.string.last_received, formatDateTime(it)) }
                            ?: stringResource(R.string.never_received),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            item { MonthPicker(state, onShowMonth) }
            item { MonthSummary(state.summary) }
            if (state.expenses.isEmpty()) {
                item {
                    Text(stringResource(if (state.isCurrentMonth) R.string.empty else R.string.empty_month))
                }
            }
            items(state.expenses, key = { it.id }) { expense ->
                ExpenseRow(expense, onEdit = { onEdit(expense) }, onResolveDoubt = onResolveDoubt)
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun Notice(title: String, body: String, action: @Composable () -> Unit = {}) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body)
            action()
        }
    }
}

@Composable
private fun MonthPicker(state: HomeState, onShowMonth: (YearMonth) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = { onShowMonth(state.month.minusMonths(1)) }) { Text(stringResource(R.string.previous)) }
        Text(state.month.format(), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { onShowMonth(state.month.plusMonths(1)) }, enabled = !state.isCurrentMonth) {
            Text(stringResource(R.string.next))
        }
    }
}

@Composable
private fun MonthSummary(summary: Summary) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        summary.totals.ifEmpty { listOf(Money(0, "EUR")) }.forEach {
            Text(it.format(), style = MaterialTheme.typography.displaySmall)
        }
        // La categoria più costosa riempie la barra, le altre sono in proporzione.
        val largest = summary.byCategory.firstOrNull()?.second ?: 1L
        summary.byCategory.forEach { (category, cents) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(category.label)
                Text(Money(cents, "EUR").format())
            }
            LinearProgressIndicator(
                progress = { cents.toFloat() / largest },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ExpenseRow(
    expense: ExpenseEntity,
    onEdit: () -> Unit,
    onResolveDoubt: (String, Boolean) -> Unit,
) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(expense.merchant ?: stringResource(R.string.unknown_merchant))
                Text(
                    "${expense.category.label} · ${formatDateTime(expense.occurredAtMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(Money(expense.amountCents, expense.currency).format())
        }
        if (expense.status == ExpenseStatus.DOUBTFUL) {
            Text(
                stringResource(R.string.doubtful),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
            Row {
                TextButton(onClick = { onResolveDoubt(expense.id, true) }) {
                    Text(stringResource(R.string.is_duplicate))
                }
                TextButton(onClick = { onResolveDoubt(expense.id, false) }) {
                    Text(stringResource(R.string.is_real))
                }
            }
        }
    }
}
