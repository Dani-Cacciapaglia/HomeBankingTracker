package app.homebanking.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.homebanking.tracker.R
import app.homebanking.tracker.core.Category
import app.homebanking.tracker.core.MoneyParser
import app.homebanking.tracker.data.ExpenseDraft
import app.homebanking.tracker.data.ExpenseEntity
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Crea o corregge una spesa. Sotto i campi mostra le notifiche da cui è nata. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    editor: Screen.Editor,
    onBack: () -> Unit,
    onSave: (ExpenseDraft) -> Unit,
    onDelete: (ExpenseEntity) -> Unit,
) {
    val expense = editor.expense
    val notification = editor.notifications.firstOrNull()

    // Se nasce da una notifica, si propone l'importo che vi compare, con la sua valuta.
    val suggested = notification?.takeIf { expense == null }?.let { MoneyParser.findFirst("${it.title}\n${it.text}") }
    val currency = expense?.currency ?: suggested?.currency ?: "EUR"

    // rememberSaveable conserva ciò che si sta scrivendo anche ruotando il telefono.
    var amount by rememberSaveable {
        mutableStateOf((expense?.amountCents ?: suggested?.cents)?.let(::toEditableAmount).orEmpty())
     }
    var merchant by rememberSaveable { mutableStateOf(expense?.merchant.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(expense?.category) }
    var dateTime by rememberSaveable {
        mutableLongStateOf(expense?.occurredAtMillis ?: notification?.postedAtMillis ?: System.currentTimeMillis())
    }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    // Due tocchi veloci su Salva non devono creare due spese.
    var saving by remember { mutableStateOf(false) }

    val cents = MoneyParser.parseInput(amount)

    Scaffold { insets ->
        Column(
            Modifier.padding(insets).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Text(
                stringResource(if (expense == null) R.string.new_expense else R.string.edit_expense),
                style = MaterialTheme.typography.headlineSmall,
            )
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it },
                label = { Text(stringResource(R.string.amount_label, currency)) },
                isError = amount.isNotEmpty() && cents == null,
                supportingText = {
                    if (amount.isNotEmpty() && cents == null) Text(stringResource(R.string.amount_error))
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text(stringResource(R.string.merchant_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = { pickingDate = true }) { Text(formatDateTime(dateTime)) }

            Text(stringResource(R.string.category_help), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (expense == null) {
                    FilterChip(
                        selected = category == null,
                        onClick = { category = null },
                        label = { Text(stringResource(R.string.automatic)) },
                    )
                }
                Category.entries.forEach {
                    FilterChip(selected = category == it, onClick = { category = it }, label = { Text(it.label) })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    enabled = cents != null && !saving,
                    onClick = {
                        saving = true
                        onSave(
                            ExpenseDraft(
                                expenseId = expense?.id,
                                rawNotificationId = notification?.id.takeIf { expense == null },
                                amountCents = cents ?: return@Button,
                                merchant = merchant,
                                category = category,
                                occurredAtMillis = dateTime,
                                currency = currency,
                            ),
                        )
                    },
                ) { Text(stringResource(R.string.save)) }
                if (expense != null) {
                    TextButton(onClick = { onDelete(expense) }) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (editor.notifications.isNotEmpty()) {
                Text(stringResource(R.string.original_text), style = MaterialTheme.typography.titleMedium)
                editor.notifications.forEach { NotificationText(it) }
            }
        }
    }

    if (pickingDate) {
        PastDatePicker(
            initialMillis = dateTime,
            onDismiss = { pickingDate = false },
            onPick = {
                dateTime = it
                pickingDate = false
            },
        )
    }
}

/** Il calendario di Material ragiona in UTC: si converte solo il giorno e si conserva l'ora locale. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastDatePicker(initialMillis: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val initial = Instant.ofEpochMilli(initialMillis).atZone(zone)
    val today = LocalDate.now(zone)
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = initial.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.toUtcDate() <= today
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = picker.selectedDateMillis != null,
                onClick = {
                    val day = picker.selectedDateMillis?.toUtcDate() ?: return@TextButton
                    onPick(day.atTime(initial.toLocalTime()).atZone(zone).toInstant().toEpochMilli())
                },
            ) { Text(stringResource(R.string.confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(picker)
    }
}

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

private fun toEditableAmount(cents: Long): String =
    BigDecimal.valueOf(cents, 2).toPlainString().replace('.', ',')
