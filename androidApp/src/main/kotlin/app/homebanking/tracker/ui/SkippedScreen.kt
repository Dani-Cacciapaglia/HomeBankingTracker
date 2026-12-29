package app.homebanking.tracker.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.homebanking.tracker.R
import app.homebanking.tracker.core.Anonymizer
import app.homebanking.tracker.core.SkipReason
import app.homebanking.tracker.data.RawNotificationEntity

/** Elenco delle notifiche che l'app ha ricevuto ma non ha trasformato in spese. */
@Composable
fun SkippedScreen(
    notifications: List<RawNotificationEntity>,
    onBack: () -> Unit,
    onCreateExpense: (RawNotificationEntity) -> Unit,
    onDismiss: (Long) -> Unit,
) {
    Scaffold { insets ->
        LazyColumn(
            modifier = Modifier.padding(insets),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
                Text(stringResource(R.string.skipped_title), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(if (notifications.isEmpty()) R.string.skipped_empty else R.string.skipped_help))
            }
            items(notifications, key = { it.id }) { notification ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        notification.skipReason?.let {
                            Text(stringResource(it.label()), style = MaterialTheme.typography.titleSmall)
                        }
                        NotificationText(notification)
                        Row {
                            TextButton(onClick = { onCreateExpense(notification) }) {
                                Text(stringResource(R.string.create_expense))
                            }
                            TextButton(onClick = { onDismiss(notification.id) }) {
                                Text(stringResource(R.string.dismiss))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Testo originale con il pulsante per copiarlo senza numeri di carta o di conto. */
@Composable
fun NotificationText(notification: RawNotificationEntity) {
    val context = LocalContext.current
    Column {
        Text(formatDateTime(notification.postedAtMillis), style = MaterialTheme.typography.bodySmall)
        // I codici non vengono salvati, quindi qui non c'è nulla da mostrare o copiare.
        if (notification.title.isEmpty() && notification.text.isEmpty()) return@Column
        Text(notification.title, style = MaterialTheme.typography.bodyLarge)
        Text(notification.text)
        TextButton(
            onClick = {
                val content = Anonymizer.mask("${notification.source}\n${notification.title}\n${notification.text}")
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText(null, content)
                // Da Android 13 evita l'anteprima del testo sullo schermo; prima viene ignorato.
                clip.description.extras = PersistableBundle().apply {
                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                }
                clipboard.setPrimaryClip(clip)
            },
        ) {
            Text(stringResource(R.string.copy_masked))
        }
    }
}

private fun SkipReason.label(): Int = when (this) {
    SkipReason.HIDDEN_BY_ANDROID -> R.string.reason_hidden
    SkipReason.SECURITY_CODE -> R.string.reason_code
    SkipReason.AUTHORIZATION_REQUEST -> R.string.reason_authorization
    SkipReason.DECLINED -> R.string.reason_declined
    SkipReason.REFUND -> R.string.reason_refund
    SkipReason.INCOMING -> R.string.reason_incoming
    SkipReason.TO_CHECK -> R.string.reason_to_check
    SkipReason.NO_AMOUNT -> R.string.reason_no_amount
}
