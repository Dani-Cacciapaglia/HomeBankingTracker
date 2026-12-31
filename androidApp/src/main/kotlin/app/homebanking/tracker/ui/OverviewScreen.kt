package app.homebanking.tracker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homebanking.tracker.R

/** Quanto si è speso, in cosa e con quale andamento. Ogni grafico porta al dettaglio. */
@Composable
fun OverviewScreen(
    state: UiState,
    hasNotificationAccess: Boolean,
    onOpenAccessSettings: () -> Unit,
    onChangePeriod: (Period) -> Unit,
    onOpenArea: (String) -> Unit,
    onOpenSkipped: () -> Unit,
    onOpenExtraordinary: () -> Unit,
    onOpenDoubts: () -> Unit,
) {
    val doubtful = state.doubts.count
    PeriodScreen(state, onChangePeriod, menu = { MoreMenu(onOpenExtraordinary, onOpenSkipped) }) {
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
                    isWarning = true,
                )
            }
        }
        if (doubtful > 0) {
            item {
                Notice(
                    pluralStringResource(R.plurals.doubtful_title, doubtful, doubtful),
                    stringResource(R.string.doubtful_body),
                    isWarning = true,
                    onClick = onOpenDoubts,
                )
            }
        }
        item {
            BreakdownPanel(
                items = state.insights.toChartItems(state.tree),
                insights = state.insights,
                period = state.period,
                onSelect = onOpenArea,
            )
        }
        item { AveragesPanel(state.averages, state.period) }
        item {
            Panel(title = stringResource(R.string.trend_title, state.period.year)) {
                MonthBars(
                    months = state.insights.months,
                    year = state.period.year,
                    selectedMonth = state.period.month,
                    lastMonth = if (state.period.year < state.today.year) 12 else state.today.monthValue,
                    color = MaterialTheme.colorScheme.primary,
                    onSelect = { onChangePeriod(Period(state.period.year, it)) },
                    extraordinary = state.insights.extraordinaryMonths,
                    average = state.averages.monthly,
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
                    Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** Anello con il totale e classifica delle voci: la stessa scheda vale per macroaree e sottocategorie. */
@Composable
fun BreakdownPanel(
    items: List<ChartItem>,
    insights: Insights,
    period: Period,
    selectedId: String? = null,
    hint: String? = null,
    onSelect: (String) -> Unit,
) {
    Panel {
        RingChart(
            items = remember(items) { items.forRing() },
            description = stringResource(R.string.ring_description, formatEuro(insights.totalCents)),
            onSelect = onSelect,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.spent),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    formatEuro(insights.totalCents),
                    // Un totale lungo, o un carattere di sistema grande, non deve toccare l'anello.
                    Modifier.widthIn(max = 156.dp),
                    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 28.sp),
                    maxLines = 1,
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
        }
        Text(
            stringResource(R.string.previous_total, period.previous().format(), formatEuro(insights.previousCents)),
            Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (insights.otherCurrencies.isNotEmpty()) {
            Text(
                stringResource(R.string.other_currencies, insights.otherCurrencies.joinToString { it.format() }),
                Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (items.isEmpty()) {
            Text(
                stringResource(R.string.empty_period),
                Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            RankedBars(items, insights.totalCents, onSelect, selectedId)
            hint?.let {
                Text(
                    it,
                    Modifier.padding(horizontal = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** @param areaId macroarea del dettaglio: le spese assegnate direttamente a lei non hanno una sottocategoria. */
@Composable
fun Insights.toChartItems(tree: CategoryTree, areaId: String? = null): List<ChartItem> {
    val withoutDetail = stringResource(R.string.without_detail)
    return remember(this, tree, areaId) {
        slices.map {
            val name = if (it.categoryId == areaId) withoutDetail else tree.nameOf(it.categoryId)
            // Grigio, perché un'altra sfumatura si confonderebbe con quelle delle sottocategorie.
            val color = if (it.categoryId == areaId) neutralCategoryColor else tree.displayColor(it.categoryId)
            ChartItem(it.categoryId, name, it.cents, color)
        }
    }
}

/** Lo spazio in fondo evita che il pulsante per aggiungere copra l'ultima voce. */
val screenPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp)
