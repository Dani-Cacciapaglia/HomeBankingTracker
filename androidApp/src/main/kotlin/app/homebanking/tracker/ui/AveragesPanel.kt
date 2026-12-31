package app.homebanking.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.homebanking.tracker.R
import kotlin.math.abs

/** Medie e confronto con il solito. Toccando una riga si apre la finestrella con la percentuale. */
@Composable
fun AveragesPanel(averages: Averages, period: Period) {
    if (averages.comparisons.isEmpty()) return
    Panel(title = stringResource(R.string.averages_title)) {
        val means = listOf(
            R.string.per_day to averages.perDay,
            R.string.per_week to averages.perWeek,
        ).filter { it.second != null }
        if (means.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                means.forEach { (label, cents) ->
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(label),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(formatEuro(cents ?: 0), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        Column { averages.comparisons.forEach { ComparisonRow(it, period) } }
    }
}

@Composable
private fun ComparisonRow(comparison: Comparison, period: Period) {
    var isOpen by rememberSaveable(comparison.span) { mutableStateOf(false) }
    val direction = comparison.direction
    val title = comparison.title(period)
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .then(
                    if (direction != null) {
                        Modifier.clickable(role = Role.Button) { isOpen = true }
                    } else {
                        Modifier
                    },
                )
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    comparison.subtitle(period),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(formatEuro(comparison.spentCents), style = MaterialTheme.typography.titleMedium)
            if (direction != null) TrendArrow(direction)
        }
        if (direction != null) {
            // Ancorata a destra, vicino alla freccia che spiega.
            Box(Modifier.align(Alignment.BottomEnd)) {
                DropdownMenu(
                    expanded = isOpen,
                    onDismissRequest = { isOpen = false },
                    shape = MaterialTheme.shapes.large,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) { ComparisonDetail(title, comparison, direction) }
            }
        }
    }
}

@Composable
private fun TrendArrow(direction: Direction) {
    val color = direction.color()
    Box(
        Modifier.size(36.dp).background(color.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        // Forma e testo dicono la stessa cosa del colore, per chi non lo distingue o non vede lo schermo.
        val (icon, description) = when (direction) {
            Direction.UP -> R.drawable.ic_trend_up to R.string.trend_up
            Direction.DOWN -> R.drawable.ic_trend_down to R.string.trend_down
            Direction.STEADY -> R.drawable.ic_trend_steady to R.string.trend_steady
        }
        Icon(painterResource(icon), stringResource(description), Modifier.size(20.dp), tint = color)
    }
}

@Composable
private fun ComparisonDetail(title: String, comparison: Comparison, direction: Direction) {
    Column(
        Modifier.widthIn(max = 300.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val percent = formatTrend(comparison.percent ?: 0)
        Text(
            when (direction) {
                Direction.UP -> stringResource(R.string.percent_above, percent)
                Direction.DOWN -> stringResource(R.string.percent_below, percent)
                Direction.STEADY -> stringResource(R.string.trend_steady)
            },
            color = direction.color(),
            style = MaterialTheme.typography.titleLarge,
        )
        DetailLine(title, comparison.spentCents)
        DetailLine(
            stringResource(
                when {
                    comparison.span == Span.YEAR -> R.string.usual_year
                    comparison.usualCents == comparison.averageCents -> R.string.usual
                    comparison.span == Span.WEEK -> R.string.usual_week
                    else -> R.string.usual_month
                },
            ),
            comparison.usualCents ?: 0,
        )
        // A periodo finito le due medie coincidono e la seconda riga sarebbe un doppione.
        comparison.averageCents?.takeIf { it != comparison.usualCents }?.let {
            DetailLine(
                stringResource(if (comparison.span == Span.WEEK) R.string.whole_week else R.string.whole_month),
                it,
            )
        }
        if (comparison.excludedCents > 0) {
            DetailLine(stringResource(R.string.excluded), comparison.excludedCents)
        }
        val samples = when (comparison.span) {
            Span.DAY -> R.plurals.samples_days
            Span.WEEK -> R.plurals.samples_weeks
            Span.MONTH -> R.plurals.samples_months
            Span.YEAR -> null
        }
        if (samples != null) {
            Text(
                pluralStringResource(samples, comparison.samples, comparison.samples),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun DetailLine(label: String, cents: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            Modifier.weight(1f).padding(end = 16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(formatEuro(cents), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Comparison.title(period: Period): String = when (span) {
    Span.DAY -> stringResource(R.string.today)
    Span.WEEK -> stringResource(R.string.this_week)
    Span.MONTH -> period.format()
    Span.YEAR -> stringResource(R.string.monthly_in, period.year)
}

@Composable
private fun Comparison.subtitle(period: Period): String {
    val average = averageCents
    return when {
        average != null && span == Span.YEAR -> stringResource(R.string.monthly_before, period.year - 1, formatEuro(average))
        // A metà settimana o mese il confronto è con la spesa abituale fino a oggi, quindi va detta.
        average != null && usualCents != null && usualCents != average ->
            stringResource(R.string.on_average_so_far, formatEuro(average), formatEuro(usualCents))
        average != null -> stringResource(R.string.on_average, formatEuro(average))
        availableFrom != null -> stringResource(R.string.average_from, availableFrom.formatDayAndMonth())
        else -> stringResource(R.string.no_comparison)
    }
}

/** Spendere di più è un avviso, spendere di meno no. */
@Composable
private fun Direction.color(): Color = when (this) {
    Direction.UP -> MaterialTheme.colorScheme.error
    Direction.DOWN -> MaterialTheme.colorScheme.primary
    Direction.STEADY -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Con una media quasi a zero la percentuale esplode e non dice più nulla. */
private fun formatTrend(percent: Long): String = if (abs(percent) > 999) "oltre 999%" else "${abs(percent)}%"
