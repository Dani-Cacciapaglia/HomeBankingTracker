package app.homebanking.tracker.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/** Voce di un grafico, già pronta da disegnare. [id] nullo indica il gruppo "Altre". */
data class ChartItem(val id: String?, val name: String, val cents: Long, val color: Color)

private const val MAX_RING_ITEMS = 6

/** Con troppe fette l'anello non si legge più: le più piccole diventano una sola, "Altre". */
fun List<ChartItem>.forRing(): List<ChartItem> {
    if (size <= MAX_RING_ITEMS) return this
    val visible = take(MAX_RING_ITEMS - 1)
    val rest = drop(MAX_RING_ITEMS - 1)
    return visible + ChartItem(null, "Altre", rest.sumOf { it.cents }, groupedCategoryColor)
}

/**
 * Anello con il totale al centro: mostra le proporzioni a colpo d'occhio, mentre per confrontare
 * le voci c'è l'elenco a barre. Toccando una fetta se ne apre il dettaglio.
 */
@Composable
fun RingChart(
    items: List<ChartItem>,
    description: String,
    onSelect: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val total = items.sumOf { it.cents }
    val sweep by animateFloatAsState(
        targetValue = if (total > 0) 1f else 0f,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "anello",
    )
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val currentItems by rememberUpdatedState(items)
    val currentOnSelect by rememberUpdatedState(onSelect)

    Box(modifier.size(216.dp), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxSize()
                .semantics { contentDescription = description }
                .pointerInput(Unit) {
                    detectTapGestures { position ->
                        val id = itemAt(position, Size(size.width.toFloat(), size.height.toFloat()), currentItems)?.id
                        if (id != null) currentOnSelect?.invoke(id)
                    }
                },
        ) {
            val thickness = size.minDimension * RING_THICKNESS
            val radius = (size.minDimension - thickness) / 2
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2, radius * 2)
            if (total <= 0) {
                drawCircle(track, radius, style = Stroke(thickness))
                return@Canvas
            }
            // Uno spazio di 2 dp tra le fette le separa anche quando i colori si somigliano.
            val gap = if (items.size > 1) (2.dp.toPx() / radius * 180 / PI).toFloat() else 0f
            var start = -90f
            items.forEach { item ->
                val angle = 360f * item.cents / total * sweep
                drawArc(
                    color = item.color,
                    startAngle = start + gap / 2,
                    sweepAngle = (angle - gap).coerceAtLeast(0.6f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(thickness),
                )
                start += angle
            }
        }
        content()
    }
}

private const val RING_THICKNESS = 0.11f

/** Fetta sotto il dito, con un margine perché l'anello è sottile. */
private fun itemAt(position: Offset, size: Size, items: List<ChartItem>): ChartItem? {
    val x = position.x - size.width / 2
    val y = position.y - size.height / 2
    val outer = size.minDimension / 2
    if (hypot(x, y) !in outer * (1 - RING_THICKNESS * 2)..outer * 1.05f) return null

    // Gradi in senso orario partendo dall'alto, come nel disegno.
    val angle = (Math.toDegrees(atan2(y, x).toDouble()) + 450) % 360
    val target = angle / 360 * items.sumOf { it.cents }
    var sum = 0L
    return items.firstOrNull {
        sum += it.cents
        target < sum
    }
}

/** Classifica: nome, importo, quota e una barra in proporzione alla voce più alta. */
@Composable
fun RankedBars(items: List<ChartItem>, totalCents: Long, onSelect: ((String) -> Unit)?, selectedId: String? = null) {
    val largest = items.maxOfOrNull { it.cents } ?: return
    Column {
        items.forEach { item ->
            val id = item.id
            val selected = id != null && id == selectedId
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                    .then(
                        if (id != null && onSelect != null) {
                            Modifier
                                .clickable(role = Role.Button) { onSelect(id) }
                                .semantics { this.selected = selected }
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(item.color, CircleShape))
                    Text(
                        item.name,
                        Modifier.weight(1f).padding(horizontal = 10.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatPercent(item.cents, totalCents),
                        Modifier.padding(end = 10.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(formatEuro(item.cents), style = MaterialTheme.typography.titleMedium)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((item.cents.toFloat() / largest).coerceIn(0.01f, 1f))
                            .fillMaxHeight()
                            .background(item.color, CircleShape),
                    )
                }
            }
        }
    }
}

/** I dodici mesi dell'anno. È anche il modo più veloce per cambiare mese: basta toccare una colonna. */
@Composable
fun MonthBars(
    months: List<Long>,
    year: Int,
    selectedMonth: Int?,
    lastMonth: Int,
    color: Color,
    onSelect: (Int) -> Unit,
    /** Parte di ogni mese da distinguere, perché fuori dalle medie. */
    extraordinary: List<Long>,
    /** Media mensile, segnata con una linea. */
    average: Long?,
) {
    val largest = maxOf(months.max(), average ?: 0, 1)
    val lineColor = MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            listOfNotNull(
                "Mese più alto: ${formatEuro(months.max())}",
                average?.let { "Linea: media ${formatEuro(it)}" },
                "In grigio: straordinarie".takeIf { extraordinary.any { it > 0 } },
            ).joinToString("\n"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth().height(132.dp)) {
            months.forEachIndexed { index, cents ->
                val month = index + 1
                val selected = month == selectedMonth
                val enabled = month <= lastMonth
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = enabled, role = Role.Button) { onSelect(month) }
                        .clearAndSetSemantics {
                            contentDescription = "${monthName(month)} $year: ${formatEuro(cents)}"
                            this.selected = selected
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .drawWithContent {
                                drawContent()
                                // Ogni colonna disegna il suo tratto: accostati formano una linea sola.
                                if (average != null && average > 0) {
                                    val y = size.height * (1 - average.toFloat() / largest)
                                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                                }
                            }
                            .padding(horizontal = 4.dp),
                        Alignment.BottomCenter,
                    ) {
                        if (cents > 0) {
                            // Con un mese scelto gli altri restano come sfondo per il confronto.
                            val alpha = if (selected || selectedMonth == null) 1f else 0.45f
                            val apart = extraordinary[index]
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight((cents.toFloat() / largest).coerceAtLeast(0.02f))
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
                            ) {
                                if (apart > 0) {
                                    Spacer(
                                        Modifier.fillMaxWidth().weight(apart.toFloat())
                                            .background(neutralCategoryColor.copy(alpha = alpha)),
                                    )
                                }
                                if (cents > apart) {
                                    Spacer(
                                        Modifier.fillMaxWidth().weight((cents - apart).toFloat())
                                            .background(color.copy(alpha = alpha)),
                                    )
                                }
                            }
                        }
                    }
                    Spacer(
                        Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    Text(
                        monthName(month).take(1),
                        Modifier.padding(top = 6.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            selected -> MaterialTheme.colorScheme.onSurface
                            enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.outlineVariant
                        },
                    )
                }
            }
        }
    }
}
