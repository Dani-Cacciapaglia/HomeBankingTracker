package app.homebanking.tracker

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.homebanking.tracker.capture.PaymentListenerService
import app.homebanking.tracker.ui.EditorScreen
import app.homebanking.tracker.ui.HomeScreen
import app.homebanking.tracker.ui.HomeViewModel
import app.homebanking.tracker.ui.Screen
import app.homebanking.tracker.ui.SkippedScreen

class MainActivity : ComponentActivity() {
    private val viewModel: HomeViewModel by viewModels { HomeViewModel.Factory }
    private var hasNotificationAccess by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val deleted by viewModel.deleted.collectAsStateWithLifecycle()
                val screen by viewModel.screen.collectAsStateWithLifecycle()

                BackHandler(enabled = screen != Screen.Home, onBack = viewModel::goBack)
                when (val current = screen) {
                    Screen.Home -> HomeScreen(
                        state = state,
                        hasNotificationAccess = hasNotificationAccess,
                        deleted = deleted,
                        onOpenAccessSettings = {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        onShowMonth = viewModel::showMonth,
                        onOpenSkipped = viewModel::openSkipped,
                        onAdd = viewModel::openNewExpense,
                        onEdit = viewModel::openExpense,
                        onResolveDoubt = viewModel::resolveDoubt,
                        onUndoDelete = viewModel::undoDelete,
                        onDeleteSeen = viewModel::forgetDeleted,
                    )
                    Screen.Skipped -> SkippedScreen(
                        notifications = state.skipped,
                        onBack = viewModel::goBack,
                        onCreateExpense = viewModel::openNotification,
                        onDismiss = viewModel::dismissNotification,
                    )
                    is Screen.Editor -> EditorScreen(
                        editor = current,
                        onBack = viewModel::goBack,
                        onSave = viewModel::save,
                        onDelete = viewModel::delete,
                    )
                }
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
