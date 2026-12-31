package app.homebanking.tracker.ui

import app.homebanking.tracker.data.Spending
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.roundToLong

enum class Span { DAY, WEEK, MONTH, YEAR }

enum class Direction { UP, DOWN, STEADY }

/**
 * Quanto si è speso rispetto al solito. Le spese straordinarie non contano da nessuna delle due parti.
 *
 * @property averageCents media di un periodo intero, null finché mancano dati.
 * @property usualCents media con cui si confronta davvero. Il 10 del mese vale la spesa media dei primi
 * dieci giorni: con quella del mese intero sembrerebbe sempre di spendere poco.
 * @property samples quanti giorni, settimane o mesi compongono la media.
 * @property availableFrom da quando ci saranno abbastanza dati.
 */
data class Comparison(
    val span: Span,
    val spentCents: Long,
    val excludedCents: Long = 0,
    val averageCents: Long? = null,
    val usualCents: Long? = null,
    val samples: Int = 0,
    val availableFrom: LocalDate? = null,
) {
    /** Positivo se si spende più del solito. Null se non c'è nulla con cui confrontare. */
    val percent: Long?
        get() = usualCents?.takeIf { it > 0 }?.let { ((spentCents - it) * 100.0 / it).roundToLong() }

    /** Pochi punti di differenza sono normali: non meritano una freccia. */
    val direction: Direction?
        get() = percent?.let {
            when {
                abs(it) < 5 -> Direction.STEADY
                it > 0 -> Direction.UP
                else -> Direction.DOWN
            }
        }
}

/**
 * Medie da mostrare per un periodo.
 *
 * Nel mese in corso si confrontano oggi, la settimana e il mese. Nei periodi passati si vede quanto si
 * spendeva in media ([perDay] e simili) e un solo confronto con ciò che c'era prima.
 */
data class Averages(
    val comparisons: List<Comparison> = emptyList(),
    val perDay: Long? = null,
    val perWeek: Long? = null,
    val perMonth: Long? = null,
) {
    /** Media mensile da segnare sul grafico dell'anno. */
    val monthly: Long? get() = perMonth ?: comparisons.find { it.span == Span.MONTH }?.averageCents
}

private const val DAYS = 90L
private const val WEEKS = 12L
private const val MONTHS = 6L
private const val MIN_DAYS = 7
private const val MIN_WEEKS = 2
private const val MIN_MONTHS = 1

/** Oltre questo vuoto si considera che l'app non fosse in uso, non che non si spendesse nulla. */
private const val MAX_GAP_DAYS = 21
private const val DAYS_PER_MONTH = 365.25 / 12

/** Da quando servono le spese per calcolare le medie di [period]. Un mese in più dice se il primo è completo. */
fun averagesStart(period: Period): YearMonth =
    if (period.month == null) period.start.minusYears(1) else period.start.minusMonths(MONTHS + 1)

/**
 * @param spending spese in euro confermate, da [averagesStart] alla fine del periodo.
 * @param areaId se presente, considera solo quella macroarea.
 */
fun computeAverages(
    spending: List<Spending>,
    tree: CategoryTree,
    period: Period,
    today: LocalDate,
    areaId: String? = null,
    zone: ZoneId = ZoneId.systemDefault(),
): Averages {
    val totals = DailyTotals(spending, tree, areaId, zone)
    // L'inizio si cerca tra tutte le spese: in una macroarea è normale che per mesi non ci sia nulla.
    val tracked = totals.trackedSince ?: return Averages()
    val current = YearMonth.from(today)
    return when {
        period.month == null -> yearAverages(totals, period, tracked, today)
        period.start == current -> Averages(
            listOf(dayComparison(totals, tracked, today), weekComparison(totals, tracked, today), monthComparison(totals, tracked, today)),
        )
        else -> monthAverages(totals, period.start, tracked)
    }
}

private fun dayComparison(totals: DailyTotals, tracked: LocalDate, today: LocalDate): Comparison {
    val from = maxOf(today.minusDays(DAYS), tracked)
    val days = ChronoUnit.DAYS.between(from, today).toInt()
    val average = if (days >= MIN_DAYS) totals.between(from, today) / days else null
    return Comparison(
        span = Span.DAY,
        spentCents = totals.between(today, today.plusDays(1)),
        excludedCents = totals.excludedBetween(today, today.plusDays(1)),
        averageCents = average,
        usualCents = average,
        samples = days,
        availableFrom = tracked.plusDays(MIN_DAYS.toLong()),
    )
}

private fun weekComparison(totals: DailyTotals, tracked: LocalDate, today: LocalDate): Comparison {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val elapsed = ChronoUnit.DAYS.between(monday, today) + 1
    val weeks = (1..WEEKS).map(monday::minusWeeks).filter { it >= tracked }
    return comparison(
        span = Span.WEEK,
        totals = totals,
        current = monday to today.plusDays(1),
        whole = weeks.map { it to it.plusWeeks(1) },
        soFar = weeks.map { it to it.plusDays(elapsed) },
        minimum = MIN_WEEKS,
        availableFrom = tracked.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)).plusWeeks(MIN_WEEKS.toLong()),
    )
}

/** @param last ultimo giorno da contare: oggi, oppure la fine di un mese passato. */
private fun monthComparison(totals: DailyTotals, tracked: LocalDate, last: LocalDate): Comparison {
    val month = YearMonth.from(last)
    val firstWhole = tracked.firstWholeMonth()
    val months = (1..MONTHS).map(month::minusMonths).filter { it >= firstWhole }
    return comparison(
        span = Span.MONTH,
        totals = totals,
        current = month.atDay(1) to last.plusDays(1),
        whole = months.map { it.atDay(1) to it.plusMonths(1).atDay(1) },
        soFar = months.map {
            // A fine mese si confrontano mesi interi, anche se hanno un numero diverso di giorni.
            val isComplete = last == month.atEndOfMonth() || last.dayOfMonth >= it.lengthOfMonth()
            it.atDay(1) to if (isComplete) it.plusMonths(1).atDay(1) else it.atDay(last.dayOfMonth + 1)
        },
        minimum = MIN_MONTHS,
        availableFrom = firstWhole.plusMonths(MIN_MONTHS.toLong()).atDay(1),
    )
}

private fun comparison(
    span: Span,
    totals: DailyTotals,
    current: Pair<LocalDate, LocalDate>,
    whole: List<Pair<LocalDate, LocalDate>>,
    soFar: List<Pair<LocalDate, LocalDate>>,
    minimum: Int,
    availableFrom: LocalDate,
): Comparison {
    fun average(ranges: List<Pair<LocalDate, LocalDate>>) =
        if (ranges.size < minimum) null else ranges.sumOf { (from, to) -> totals.between(from, to) } / ranges.size
    return Comparison(
        span = span,
        spentCents = totals.between(current.first, current.second),
        excludedCents = totals.excludedBetween(current.first, current.second),
        averageCents = average(whole),
        usualCents = average(soFar),
        samples = whole.size,
        availableFrom = availableFrom,
    )
}

private fun monthAverages(totals: DailyTotals, month: YearMonth, tracked: LocalDate): Averages {
    val perDay = totals.perDay(month.atDay(1), month.plusMonths(1).atDay(1), tracked) ?: return Averages()
    return Averages(
        comparisons = listOf(monthComparison(totals, tracked, month.atEndOfMonth())),
        perDay = perDay.roundToLong(),
        perWeek = (perDay * 7).roundToLong(),
    )
}

private fun yearAverages(totals: DailyTotals, period: Period, tracked: LocalDate, today: LocalDate): Averages {
    val start = period.start.atDay(1)
    val end = minOf(start.plusYears(1), today.plusDays(1))
    val perDay = totals.perDay(start, end, tracked) ?: return Averages()
    val perMonth = (perDay * DAYS_PER_MONTH).roundToLong()
    val before = totals.perDay(start.minusYears(1), start, tracked)?.let { (it * DAYS_PER_MONTH).roundToLong() }
    return Averages(
        comparisons = listOf(
            Comparison(
                span = Span.YEAR,
                spentCents = perMonth,
                excludedCents = totals.excludedBetween(start, end),
                averageCents = before,
                usualCents = before,
            ),
        ),
        perDay = perDay.roundToLong(),
        perWeek = (perDay * 7).roundToLong(),
        perMonth = perMonth,
    )
}

/** Chi comincia nei primissimi giorni ha comunque un mese che vale come intero. */
private fun LocalDate.firstWholeMonth(): YearMonth =
    YearMonth.from(this).let { if (dayOfMonth <= 4) it else it.plusMonths(1) }

/** Spese sommate giorno per giorno una volta sola: poi ogni intervallo si ottiene con una ricerca. */
private class DailyTotals(spending: List<Spending>, tree: CategoryTree, areaId: String?, zone: ZoneId) {
    private val ordinary = java.util.TreeMap<LocalDate, Long>()
    private val excluded = java.util.TreeMap<LocalDate, Long>()

    /** Primo giorno di uso continuato dell'app. */
    val trackedSince: LocalDate?

    init {
        val days = java.util.TreeSet<LocalDate>()
        for (item in spending) {
            val day = item.occurredAtMillis.toLocalDate(zone)
            days += day
            if (areaId != null && tree.areaOf(item.categoryId) != areaId) continue
            (if (item.extraordinary) excluded else ordinary).merge(day, item.amountCents, Long::plus)
        }
        var since = days.lastOrNull()
        for (day in days.descendingSet()) {
            if (ChronoUnit.DAYS.between(day, since) > MAX_GAP_DAYS) break
            since = day
        }
        trackedSince = since
    }

    fun between(from: LocalDate, to: LocalDate): Long = ordinary.subMap(from, to).values.sum()

    fun excludedBetween(from: LocalDate, to: LocalDate): Long = excluded.subMap(from, to).values.sum()

    /** Media al giorno contando solo i giorni in cui l'app era in uso. */
    fun perDay(from: LocalDate, to: LocalDate, tracked: LocalDate): Double? {
        val start = maxOf(from, tracked)
        val days = ChronoUnit.DAYS.between(start, to)
        return if (days <= 0) null else between(start, to).toDouble() / days
    }
}
