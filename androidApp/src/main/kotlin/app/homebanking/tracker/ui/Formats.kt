package app.homebanking.tracker.ui

import app.homebanking.tracker.core.Money
import java.math.BigDecimal
import java.text.BreakIterator
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Currency
import java.util.Locale

private val dateTime = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ITALY)
private val time = DateTimeFormatter.ofPattern("HH:mm", Locale.ITALY)
private val day = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALY)
private val shortDay = DateTimeFormatter.ofPattern("EEE d", Locale.ITALY)
private val dayAndMonth = DateTimeFormatter.ofPattern("d MMMM", Locale.ITALY)
private val dayAndYear = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALY)
private val monthAndYear = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.ITALY)

fun Long.toLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

fun formatDateTime(millis: Long): String = dateTime.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

fun formatTime(millis: Long): String = time.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

fun LocalDate.format(today: LocalDate = LocalDate.now()): String = when {
    this == today -> "Oggi"
    this == today.minusDays(1) -> "Ieri"
    year == today.year -> day.format(this).capitalized()
    else -> dayAndYear.format(this)
}

/** "Mar 29", per i pulsanti stretti. */
fun LocalDate.formatShort(): String = shortDay.format(this).capitalized()

/** "7 gennaio". */
fun LocalDate.formatDayAndMonth(): String = dayAndMonth.format(this)

fun Period.format(): String =
    if (month == null) year.toString() else monthAndYear.format(YearMonth.of(year, month)).capitalized()

fun monthName(month: Int): String =
    java.time.Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, Locale.ITALY).capitalized()

fun Money.format(): String = currencyFormat(currency)
    // BigDecimal e non Double: anche per la sola visualizzazione le cifre restano esatte.
    .format(BigDecimal.valueOf(cents, 2))

fun formatEuro(cents: Long): String = Money(cents, "EUR").format()

fun formatPercent(part: Long, total: Long): String {
    if (total <= 0) return "0%"
    val percent = part * 100.0 / total
    return if (percent in 0.0..<1.0 && part > 0) "<1%" else "${Math.round(percent)}%"
}

private fun currencyFormat(currency: String): NumberFormat =
    NumberFormat.getCurrencyInstance(Locale.ITALY).apply { this.currency = Currency.getInstance(currency) }

private fun String.capitalized(): String = replaceFirstChar { it.titlecase(Locale.ITALY) }

/** Prima lettera o emoji: un'emoji occupa più caratteri e prenderne uno solo la romperebbe. */
fun String.initial(): String {
    val text = trim()
    val end = BreakIterator.getCharacterInstance().apply { setText(text) }.next()
    return if (end == BreakIterator.DONE) "" else text.substring(0, end).uppercase()
}
