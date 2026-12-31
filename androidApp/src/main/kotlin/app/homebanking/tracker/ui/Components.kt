package app.homebanking.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.homebanking.tracker.R
import app.homebanking.tracker.core.Money
import app.homebanking.tracker.data.ExpenseEntity
import app.homebanking.tracker.data.ExpenseStatus

@Composable
fun Panel(modifier: Modifier = Modifier, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            title?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            content()
        }
    }
}

/** Avviso in cima al riepilogo. Con [onClick] l'intera scheda si tocca e una freccia lo segnala. */
@Composable
fun Notice(
    title: String,
    body: String,
    isWarning: Boolean = false,
    onClick: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val container = if (isWarning) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Row(
            Modifier
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodyMedium)
                action?.invoke()
            }
            if (onClick != null) Icon(painterResource(R.drawable.ic_forward), null)
        }
    }
}

/** Ciò che si consulta di rado sta qui, dietro ai tre puntini. */
@Composable
fun MoreMenu(onOpenExtraordinary: () -> Unit, onOpenSkipped: () -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { isOpen = true }) {
            Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more))
        }
        DropdownMenu(
            expanded = isOpen,
            onDismissRequest = { isOpen = false },
            shape = MaterialTheme.shapes.medium,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            listOf(
                R.string.extraordinary_title to onOpenExtraordinary,
                R.string.skipped_title to onOpenSkipped,
            ).forEach { (label, open) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        isOpen = false
                        open()
                    },
                )
            }
        }
    }
}

@Composable
fun BackHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back)) }
        Text(title, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.headlineSmall)
    }
}

/** Iniziale su sfondo colorato. Il nome intero è sempre scritto accanto, quindi non va riletto. */
@Composable
fun CategoryBadge(name: String, color: Color) {
    Box(
        Modifier.size(40.dp).background(color, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.initial(),
            color = MaterialTheme.colorScheme.background,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun ExpenseRow(
    expense: ExpenseEntity,
    tree: CategoryTree,
    onEdit: (ExpenseEntity) -> Unit,
    onResolveDoubt: (String, Boolean) -> Unit,
    /** Dove l'elenco non è diviso per giorno serve anche la data. */
    showDate: Boolean = false,
    /** Nel registro delle straordinarie lo sono tutte: ripeterlo non serve. */
    showExtraordinary: Boolean = true,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable { onEdit(expense) }
            .padding(horizontal = 4.dp, vertical = 8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            // Il colore dice già la macroarea: la lettera serve a riconoscere il negozio.
            CategoryBadge(expense.merchant ?: "?", tree.displayColor(tree.areaOf(expense.categoryId)))
            Column(Modifier.weight(1f)) {
                Text(
                    expense.merchant ?: stringResource(R.string.unknown_merchant),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                )
                val time = if (showDate) formatDateTime(expense.occurredAtMillis) else formatTime(expense.occurredAtMillis)
                Text(
                    "${if (showDate) tree.nameOf(expense.categoryId) else tree.fullNameOf(expense.categoryId)} · $time",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(Money(expense.amountCents, expense.currency).format(), style = MaterialTheme.typography.titleMedium)
        }
        if (expense.extraordinary && showExtraordinary) {
            Text(
                stringResource(R.string.extraordinary_mark),
                Modifier.padding(start = 52.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (expense.status == ExpenseStatus.DOUBTFUL) {
            Column(Modifier.padding(start = 52.dp)) {
                Text(
                    stringResource(R.string.doubtful),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                Row {
                    TextButton(onClick = { onResolveDoubt(expense.id, true) }) {
                        Text(stringResource(R.string.is_duplicate))
                    }
                    TextButton(onClick = { onResolveDoubt(expense.id, false) }) {
                        Text(stringResource(R.string.is_real))
                    }
                }
            }
        }
    }
}
