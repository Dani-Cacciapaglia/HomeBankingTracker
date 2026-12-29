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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.homebanking.tracker.R
import app.homebanking.tracker.core.Category
import app.homebanking.tracker.core.Money
import app.homebanking.tracker.data.ExpenseEntity
import app.homebanking.tracker.data.ExpenseStatus
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

/** La schermata mostra uno stato e segnala le azioni: non conosce né database né servizio. */
@Composable
fun HomeScreen(
    state: HomeState,
    hasNotificationAccess: Boolean,
    onOpenAccessSettings: () -> Unit,
    onResolveDoubt: (expenseId: String, isDuplicate: Boolean) -> Unit,
    onChangeCategory: (expenseId: String, category: Category) -> Unit,
) {
    var editing by remember { mutableStateOf<ExpenseEntity?>(null) }

    Scaffold { insets ->
        LazyColumn(
            modifier = Modifier.padding(insets),
            contentPadding = PaddingValues(16.dp),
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
                        stringResource(R.string.hidden_body, state.hiddenCount),
                    )
                }
            }
            item { MonthSummary(state) }
            if (state.expenses.isEmpty()) {
                item { Text(stringResource(R.string.empty)) }
            }
            items(state.expenses, key = { it.id }) { expense ->
                ExpenseRow(expense, onEdit = { editing = expense }, onResolveDoubt = onResolveDoubt)
                HorizontalDivider()
            }
        }
    }

    editing?.let { expense ->
        CategoryDialog(
            onDismiss = { editing = null },
            onChoose = { category ->
                onChangeCategory(expense.id, category)
                editing = null
            },
        )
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
private fun MonthSummary(state: HomeState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.month_total), style = MaterialTheme.typography.titleMedium)
        state.totals.ifEmpty { listOf(Money(0, "EUR")) }.forEach {
            Text(it.format(), style = MaterialTheme.typography.displaySmall)
        }
        // La categoria più costosa riempie la barra, le altre sono in proporzione.
        val largest = state.byCategory.firstOrNull()?.second ?: 1L
        state.byCategory.forEach { (category, cents) ->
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
                    "${expense.category.label} · ${dateFormat.format(Instant.ofEpochMilli(expense.occurredAtMillis))}",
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

@Composable
private fun CategoryDialog(onDismiss: () -> Unit, onChoose: (Category) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_category)) },
        text = {
            LazyColumn {
                items(Category.entries) { category ->
                    TextButton(onClick = { onChoose(category) }) { Text(category.label) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private val dateFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ITALY).withZone(ZoneId.systemDefault())

private fun Money.format(): String = NumberFormat.getCurrencyInstance(Locale.ITALY)
    .apply { currency = Currency.getInstance(this@format.currency) }
    // BigDecimal e non Double: anche per la sola visualizzazione le cifre restano esatte.
    .format(BigDecimal.valueOf(cents, 2))
