package app.homebanking.tracker

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.homebanking.tracker.capture.PaymentListenerService
import app.homebanking.tracker.ui.TrackerScreen
import app.homebanking.tracker.ui.TrackerTheme
import app.homebanking.tracker.ui.TrackerViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: TrackerViewModel by viewModels { TrackerViewModel.Factory }
    private var hasNotificationAccess by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Icone chiare nelle barre di sistema, perché l'app è sempre scura.
        val transparent = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = transparent, navigationBarStyle = transparent)
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        setContent {
            TrackerTheme {
                TrackerScreen(
                    viewModel = viewModel,
                    hasNotificationAccess = hasNotificationAccess,
                    version = version,
                    onOpenAccessSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                )
            }
        }
    }

    /** L'accesso si concede fuori dall'app, quindi si ricontrolla ogni volta che si torna qui. */
    override fun onResume() {
        super.onResume()
        hasNotificationAccess = isListenerEnabled()
        if (hasNotificationAccess) PaymentListenerService.reconnect(this)
        viewModel.refresh()
    }

    private fun isListenerEnabled(): Boolean {
        val listener = ComponentName(this, PaymentListenerService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            return getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(listener)
        }
        // Android 8.0 non ha il controllo diretto: si legge l'elenco dei servizi autorizzati.
        return Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            .orEmpty()
            .split(':')
            .any { ComponentName.unflattenFromString(it) == listener }
    }
}
