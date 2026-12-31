package app.homebanking.tracker.ui

import java.time.YearMonth
import java.time.ZoneId

/** Intervallo mostrato: un mese oppure, con [month] nullo, l'anno intero. */
data class Period(val year: Int, val month: Int? = null) {

    constructor(yearMonth: YearMonth) : this(yearMonth.year, yearMonth.monthValue)

    val start: YearMonth get() = YearMonth.of(year, month ?: 1)
    val end: YearMonth get() = YearMonth.of(year, month ?: 12)

    fun previous(): Period = if (month == null) Period(year - 1) else Period(start.minusMonths(1))

    fun next(): Period = if (month == null) Period(year + 1) else Period(start.plusMonths(1))

    /** Il futuro non ha spese da mostrare. */
    fun hasNext(today: YearMonth): Boolean = next().start <= today

    operator fun contains(yearMonth: YearMonth): Boolean = yearMonth in start..end
}

fun YearMonth.startMillis(): Long = atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
