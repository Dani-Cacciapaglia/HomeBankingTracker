package app.homebanking.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.homebanking.tracker.R
import app.homebanking.tracker.core.DefaultCategories
import app.homebanking.tracker.core.MoneyParser
import app.homebanking.tracker.data.ExpenseDraft
import app.homebanking.tracker.data.ExpenseEntity
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Crea o corregge una spesa. Sotto i campi mostra le notifiche da cui è nata. */
@Composable
fun EditorScreen(
    editor: Screen.Editor,
    tree: CategoryTree,
    onBack: () -> Unit,
    onSave: (ExpenseDraft) -> Unit,
    onDelete: (ExpenseEntity) -> Unit,
    onCreateCategory: (name: String, parentId: String?, color: Int, onSaved: (String) -> Unit) -> Unit,
) {
    val expense = editor.expense
    val notification = editor.notifications.firstOrNull()

    // Se nasce da una notifica, si propone l'importo che vi compare, con la sua valuta.
    val suggested = remember(editor) {
        notification?.takeIf { expense == null }?.let { MoneyParser.findFirst("${it.title}\n${it.text}") }
    }
    val currency = expense?.currency ?: suggested?.currency ?: "EUR"

    // rememberSaveable conserva ciò che si sta scrivendo anche ruotando il telefono.
    var amount by rememberSaveable {
        mutableStateOf((expense?.amountCents ?: suggested?.cents)?.let(::toEditableAmount).orEmpty())
    }
    var merchant by rememberSaveable { mutableStateOf(expense?.merchant.orEmpty()) }
    var categoryId by rememberSaveable { mutableStateOf(expense?.categoryId) }
    var applyToMerchant by rememberSaveable { mutableStateOf(true) }
    var extraordinary by rememberSaveable { mutableStateOf(expense?.extraordinary ?: editor.extraordinary) }
    var dateTime by rememberSaveable {
        mutableLongStateOf(expense?.occurredAtMillis ?: notification?.postedAtMillis ?: System.currentTimeMillis())
    }
    // Due tocchi veloci su Salva non devono creare due spese.
    var saving by remember { mutableStateOf(false) }
    val cents = MoneyParser.parseInput(amount)

    Column(
        Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BackHeader(stringResource(if (expense == null) R.string.new_expense else R.string.edit_expense), onBack)
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it },
            label = { Text(stringResource(R.string.amount_label, currency)) },
            textStyle = MaterialTheme.typography.displaySmall,
            isError = amount.isNotEmpty() && cents == null,
            supportingText = {
                if (amount.isNotEmpty() && cents == null) Text(stringResource(R.string.amount_error))
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = merchant,
            onValueChange = { merchant = it },
            label = { Text(stringResource(R.string.merchant_label)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        DateChoice(dateTime, onPick = { dateTime = it })
        CategoryChoice(
            tree = tree,
            selectedId = categoryId,
            allowAutomatic = expense == null,
            onSelect = { categoryId = it },
            onCreate = onCreateCategory,
        )
        // Senza una nuova categoria o senza il nome del negozio non c'è nulla da applicare.
        if (categoryId != null && categoryId != expense?.categoryId && merchant.isNotBlank()) {
            SwitchRow(stringResource(R.string.apply_to_merchant), applyToMerchant) { applyToMerchant = it }
        }
        SwitchRow(
            stringResource(R.string.extraordinary),
            extraordinary,
            help = stringResource(R.string.extraordinary_help),
        ) { extraordinary = it }
        Button(
            enabled = cents != null && !saving,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                saving = true
                onSave(
                    ExpenseDraft(
                        expenseId = expense?.id,
                        rawNotificationId = notification?.id.takeIf { expense == null },
                        amountCents = cents ?: return@Button,
                        merchant = merchant,
                        categoryId = categoryId,
                        occurredAtMillis = dateTime,
                        currency = currency,
                        applyToMerchant = applyToMerchant,
                        extraordinary = extraordinary,
                    ),
                )
            },
        ) { Text(stringResource(R.string.save)) }
        if (expense != null) {
            TextButton(onClick = { onDelete(expense) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
            }
        }
        if (editor.notifications.isNotEmpty()) {
            Panel(title = stringResource(R.string.original_text)) {
                editor.notifications.forEach { NotificationText(it) }
            }
        }
    }
}

@Composable
private fun SwitchRow(text: String, checked: Boolean, help: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text)
            help?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        // Si tocca l'intera riga: l'interruttore mostra solo lo stato.
        Switch(checked, onCheckedChange = null)
    }
}

/** Oggi e ieri con un tocco, gli altri giorni dal calendario. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DateChoice(millis: Long, onPick: (Long) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()
    val chosen = millis.toLocalDate()
    val isRecent = chosen == today || chosen == today.minusDays(1)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.date), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(today, today.minusDays(1)).forEach { day ->
                FilterChip(chosen == day, onClick = { onPick(millis.movedTo(day)) }, label = { Text(day.format(today)) })
            }
            FilterChip(
                selected = !isRecent,
                onClick = { picking = true },
                label = { Text(if (isRecent) stringResource(R.string.other_day) else chosen.format(today)) },
            )
        }
    }
    if (picking) {
        PastDatePicker(
            initial = chosen,
            today = today,
            onDismiss = { picking = false },
            onPick = {
                onPick(millis.movedTo(it))
                picking = false
            },
        )
    }
}

/** Cambia il giorno e conserva l'ora. */
private fun Long.movedTo(day: LocalDate): Long {
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(this).atZone(zone).toLocalTime()
    return day.atTime(time).atZone(zone).toInstant().toEpochMilli()
}

/** Prima la macroarea, poi le sue sottocategorie: così l'elenco resta corto. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChoice(
    tree: CategoryTree,
    selectedId: String?,
    allowAutomatic: Boolean,
    onSelect: (String?) -> Unit,
    onCreate: (name: String, parentId: String?, color: Int, onSaved: (String) -> Unit) -> Unit,
) {
    var creatingArea by rememberSaveable { mutableStateOf(false) }
    var creatingDetail by rememberSaveable { mutableStateOf(false) }
    val areaId = selectedId?.let(tree::areaOf)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.category), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (allowAutomatic) {
                FilterChip(
                    selected = selectedId == null,
                    onClick = { onSelect(null) },
                    label = { Text(stringResource(R.string.automatic)) },
                )
            }
            tree.areas.forEach { area ->
                FilterChip(
                    selected = area.id == areaId,
                    // Ritoccare quella già scelta non deve cancellare la sottocategoria.
                    onClick = { if (area.id != areaId) onSelect(area.id) },
                    label = { Text(area.name) },
                )
            }
            AddChip(stringResource(R.string.new_area)) { creatingArea = true }
        }
        if (areaId != null && areaId != DefaultCategories.OTHER) {
            Text(
                stringResource(R.string.detail_of, tree.nameOf(areaId)),
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tree.childrenOf(areaId).forEach { child ->
                    FilterChip(
                        selected = child.id == selectedId,
                        // Un secondo tocco toglie il dettaglio e lascia la macroarea.
                        onClick = { onSelect(if (child.id == selectedId) areaId else child.id) },
                        label = { Text(child.name) },
                    )
                }
                AddChip(stringResource(R.string.add_new)) { creatingDetail = true }
            }
        }
    }
    if (creatingArea || creatingDetail) {
        val close = {
            creatingArea = false
            creatingDetail = false
        }
        CategoryDialog(
            tree = tree,
            category = null,
            initialParentId = areaId.takeIf { creatingDetail },
            onDismiss = close,
            onSave = { name, parentId, color ->
                close()
                onCreate(name, parentId, color) { onSelect(it) }
            },
            onDelete = {},
        )
    }
}

@Composable
private fun AddChip(text: String, onClick: () -> Unit) {
    FilterChip(
        selected = false,
        onClick = onClick,
        label = { Text(text) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp)) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastDatePicker(initial: LocalDate, today: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    // Il calendario di Material ragiona in UTC, quindi i giorni si convertono in entrambe le direzioni.
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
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
                onClick = { picker.selectedDateMillis?.let { onPick(it.toUtcDate()) } },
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
