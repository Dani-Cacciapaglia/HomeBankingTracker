package app.homebanking.tracker.ui

import app.homebanking.tracker.core.Money
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

private val dateTime = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ITALY)
private val monthName = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.ITALY)

fun formatDateTime(millis: Long): String = dateTime.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

fun YearMonth.format(): String = monthName.format(this).replaceFirstChar { it.titlecase(Locale.ITALY) }

fun Money.format(): String = NumberFormat.getCurrencyInstance(Locale.ITALY)
    .apply { currency = Currency.getInstance(this@format.currency) }
    // BigDecimal e non Double: anche per la sola visualizzazione le cifre restano esatte.
    .format(BigDecimal.valueOf(cents, 2))
