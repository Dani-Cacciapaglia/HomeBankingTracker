package app.homebanking.tracker.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import app.homebanking.tracker.TrackerApp
import app.homebanking.tracker.core.RawNotification
import app.homebanking.tracker.core.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Riceve da Android tutte le notifiche e tiene solo quelle delle app di pagamento.
 * Le altre non vengono né salvate né lette nel contenuto.
 */
class PaymentListenerService : NotificationListenerService() {

    // SupervisorJob: un errore su una notifica non deve fermare le successive.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn?.let(::capture)
    }

    /** Recupera le notifiche ancora visibili arrivate mentre il servizio era scollegato. */
    override fun onListenerConnected() {
        activeNotifications?.forEach(::capture)
    }

    private fun capture(sbn: StatusBarNotification) {
        val source = sources[sbn.packageName] ?: return
        val notification = sbn.notification ?: return
        // Il riepilogo di un gruppo ripete notifiche già ricevute una per una.
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = notification.extras
        // Il testo esteso, quando c'è, contiene la frase completa e non quella troncata.
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)
        val raw = RawNotification(
            source = source,
            key = sbn.key,
            postedAtMillis = sbn.postTime,
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            text = text?.toString().orEmpty(),
        )

        val repository = (application as TrackerApp).repository
        scope.launch {
            try {
                repository.record(raw)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Nel log mai il contenuto della notifica.
                Log.e(TAG, "Notifica non registrata", e)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "PaymentListener"

        /** Per aggiungere una banca basta una riga con il suo identificativo Android. */
        val sources = mapOf(
            "com.google.android.apps.walletnfcrel" to Source.WALLET,
            "com.intesasanpaolo.isybank.mobile" to Source.BANK,
        )
    }
}
