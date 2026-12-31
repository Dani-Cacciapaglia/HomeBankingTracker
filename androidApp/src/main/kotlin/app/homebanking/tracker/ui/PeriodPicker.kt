package app.homebanking.tracker.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homebanking.tracker.R
import java.time.YearMonth
import kotlin.math.abs

/** Elenco con il periodo sempre in vista: scorrendo di lato si vede subito dove si è arrivati. */
@Composable
fun PeriodScreen(
    state: UiState,
    onChange: (Period) -> Unit,
    title: @Composable () -> Unit = {},
    menu: @Composable () -> Unit = {},
    shortcuts: @Composable () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(16.dp),
    content: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().swipeToChange(state.period, state.today, onChange)) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp)) {
            title()
            Row(verticalAlignment = Alignment.CenterVertically) {
                PeriodBar(state.period, state.today, onChange, Modifier.weight(1f))
                menu()
            }
        }
        shortcuts()
        LazyColumn(Modifier.fillMaxSize(), listState, screenPadding, verticalArrangement = verticalArrangement) {
            content()
        }
    }
}

/** Periodo mostrato, con le frecce per spostarsi di uno e il tocco per scegliere mese e anno. */
@Composable
fun PeriodBar(period: Period, today: YearMonth, onChange: (Period) -> Unit, modifier: Modifier = Modifier) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onChange(period.previous()) }) {
            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.previous))
        }
        TextButton(onClick = { picking = true }, Modifier.weight(1f)) {
            Text(
                period.format(),
                Modifier.weight(1f, fill = false),
                // Con il carattere di sistema molto grande si rimpicciolisce, invece di nascondere l'anno.
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 22.sp),
                maxLines = 1,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Icon(
                painterResource(R.drawable.ic_expand),
                stringResource(R.string.choose_period),
                Modifier.padding(start = 6.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { onChange(period.next()) }, enabled = period.hasNext(today)) {
            Icon(painterResource(R.drawable.ic_forward), stringResource(R.string.next))
        }
    }
    if (picking) {
        PeriodSheet(
            period = period,
            today = today,
            onDismiss = { picking = false },
            onChoose = {
                picking = false
                onChange(it)
            },
        )
    }
}

/** Qualunque mese di qualunque anno in pochi tocchi, oppure l'anno intero. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodSheet(period: Period, today: YearMonth, onDismiss: () -> Unit, onChoose: (Period) -> Unit) {
    var year by rememberSaveable { mutableIntStateOf(period.year) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { year-- }) {
                    Icon(painterResource(R.drawable.ic_back), stringResource(R.string.previous_year))
                }
                Text(year.toString(), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = { year++ }, enabled = year < today.year) {
                    Icon(painterResource(R.drawable.ic_forward), stringResource(R.string.next_year))
                }
            }
            (1..12).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { month ->
                        val option = Period(year, month)
                        PeriodButton(
                            text = monthName(month),
                            selected = option == period,
                            enabled = option.start <= today,
                            modifier = Modifier.weight(1f),
                            onClick = { onChoose(option) },
                        )
                    }
                }
            }
            PeriodButton(
                text = stringResource(R.string.whole_year, year),
                selected = period == Period(year),
                enabled = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onChoose(Period(year)) },
            )
            TextButton(onClick = { onChoose(Period(today)) }, Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.current_month))
            }
        }
    }
}

@Composable
private fun PeriodButton(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val padding = PaddingValues(horizontal = 4.dp, vertical = 12.dp)
    if (selected) {
        Button(onClick, modifier.semantics { this.selected = true }, enabled, contentPadding = padding) { Text(text, maxLines = 1) }
    } else {
        FilledTonalButton(
            onClick,
            modifier,
            enabled,
            contentPadding = padding,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) { Text(text, maxLines = 1) }
    }
}

/** Scorrere di lato cambia periodo: a destra si va indietro, come sfogliando un calendario. */
@Composable
fun Modifier.swipeToChange(period: Period, today: YearMonth, onChange: (Period) -> Unit): Modifier {
    val currentPeriod by rememberUpdatedState(period)
    val currentOnChange by rememberUpdatedState(onChange)
    return pointerInput(today) {
        var distance = 0f
        detectHorizontalDragGestures(
            onDragStart = { distance = 0f },
            onDragEnd = {
                if (abs(distance) >= 72.dp.toPx()) {
                    if (distance > 0) {
                        currentOnChange(currentPeriod.previous())
                    } else if (currentPeriod.hasNext(today)) {
                        currentOnChange(currentPeriod.next())
                    }
                }
            },
            onHorizontalDrag = { change, amount ->
                change.consume()
                distance += amount
            },
        )
    }
}
