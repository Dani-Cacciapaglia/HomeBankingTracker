package app.homebanking.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.homebanking.tracker.R
import app.homebanking.tracker.data.ExpenseEntity
import app.homebanking.tracker.data.ExpenseStatus

/**
 * Registro delle spese straordinarie di sempre, divise per anno. Niente medie: sono spese che non si
 * ripetono, quindi una media non direbbe nulla.
 *
 * @param expenses null finché non sono state lette.
 */
@Composable
fun ExtraordinaryScreen(
    expenses: List<ExpenseEntity>?,
    tree: CategoryTree,
    onBack: () -> Unit,
    onEdit: (ExpenseEntity) -> Unit,
    onResolveDoubt: (String, Boolean) -> Unit,
) {
    val years = remember(expenses) { expenses.orEmpty().groupBy { it.occurredAtMillis.toLocalDate().year } }
    LazyColumn(contentPadding = screenPadding) {
        item {
            BackHeader(stringResource(R.string.extraordinary_title), onBack)
            Text(
                stringResource(R.string.extraordinary_intro),
                Modifier.padding(horizontal = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (expenses?.isEmpty() == true) {
                Text(stringResource(R.string.extraordinary_empty), Modifier.padding(horizontal = 4.dp, vertical = 24.dp))
            }
        }
        years.forEach { (year, items) ->
            item(key = year) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 24.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val total = items
                        .filter { it.currency == "EUR" && it.status == ExpenseStatus.CONFIRMED }
                        .sumOf { it.amountCents }
                    Text(year.toString(), style = MaterialTheme.typography.titleMedium)
                    Text(formatEuro(total), style = MaterialTheme.typography.titleMedium)
                }
            }
            items(items, key = { it.id }) {
                ExpenseRow(it, tree, onEdit, onResolveDoubt, showDate = true, showExtraordinary = false)
            }
        }
    }
}
