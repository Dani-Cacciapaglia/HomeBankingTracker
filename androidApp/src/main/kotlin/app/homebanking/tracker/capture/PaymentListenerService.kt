package app.homebanking.tracker.capture

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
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
        isConnected = true
        guarded { activeNotifications?.forEach(::capture) }
        scope.launch { guarded { repository.deleteOldTexts(System.currentTimeMillis()) } }
    }

    override fun onListenerDisconnected() {
        isConnected = false
        guarded { requestRebind(ComponentName(this, PaymentListenerService::class.java)) }
    }

    private val repository get() = (application as TrackerApp).repository

    private fun capture(sbn: StatusBarNotification) {
        guarded {
            val source = sources[sbn.packageName] ?: return
            val notification = sbn.notification ?: return
            // Il riepilogo di un gruppo ripete notifiche già ricevute una per una.
            if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

            val raw = RawNotification(
                source = source,
                key = sbn.key,
                postedAtMillis = sbn.postTime,
                title = notification.extras.firstText(Notification.EXTRA_TITLE),
                // Il testo esteso, quando c'è, contiene la frase completa e non quella troncata.
                text = notification.extras.firstText(Notification.EXTRA_BIG_TEXT, Notification.EXTRA_TEXT),
            )
            scope.launch { guarded { repository.record(raw) } }
        }
    }

    /**
     * Un errore su una notifica non deve chiudere l'app: la notifica resta visibile, quindi
     * verrebbe riletta a ogni riavvio provocando un ciclo di chiusure.
     */
    private inline fun guarded(action: () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Solo il tipo di errore: il messaggio potrebbe citare il contenuto della notifica.
            Log.e(TAG, "Notifica non registrata: ${e.javaClass.simpleName}")
        }
    }

    override fun onDestroy() {
        isConnected = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** Vero mentre Android tiene collegato il servizio. */
        @Volatile
        var isConnected = false
            private set

        /** Prova a far ricollegare il servizio: decide Android se e quando farlo. */
        fun reconnect(context: Context) {
            if (!isConnected) requestRebind(ComponentName(context, PaymentListenerService::class.java))
        }

        private const val TAG = "PaymentListener"

        /** Per aggiungere una banca basta una riga con il suo identificativo Android. */
        private val sources = mapOf(
            "com.google.android.apps.walletnfcrel" to Source.WALLET,
            "com.intesasanpaolo.isybank.mobile" to Source.BANK,
        )
    }
}

/** Una ricevuta è lunga poche righe: oltre questo limite il testo rallenterebbe solo la lettura. */
private const val MAX_TEXT_LENGTH = 2_000

/** Primo testo non vuoto: alcune app riempiono un campo e lasciano vuoto l'altro. */
internal fun Bundle.firstText(vararg keys: String): String = keys
    .firstNotNullOfOrNull { key -> getCharSequence(key)?.toString()?.takeIf(String::isNotBlank) }
    .orEmpty()
    .take(MAX_TEXT_LENGTH)
