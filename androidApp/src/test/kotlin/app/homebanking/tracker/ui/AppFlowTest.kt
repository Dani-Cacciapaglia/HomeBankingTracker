package app.homebanking.tracker.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import app.homebanking.tracker.MainActivity
import app.homebanking.tracker.TrackerApp
import app.homebanking.tracker.core.RawNotification
import app.homebanking.tracker.core.Source
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Usa l'app come farebbe una persona: schermate, ViewModel e database sono quelli veri. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class AppFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForExpense(merchant: String) = compose.waitUntil(10_000) {
        runCatching { compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(merchant)) }.isSuccess
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    @Test
    fun addCorrectAndDeleteAnExpense() {
        compose.onNodeWithText("Aggiungi spesa").performClick()
        waitFor("Nuova spesa")
        compose.onNodeWithText("Salva").assertIsNotEnabled()
        compose.onNodeWithText("Importo in EUR").performTextInput("12,50")
        compose.onNodeWithText("Negozio o descrizione").performTextInput("Edicola Centrale")
        tap("Salva")

        waitForExpense("Edicola Centrale")
        compose.onNodeWithText("Edicola Centrale").performClick()
        waitFor("Modifica spesa")
        compose.onNodeWithText("Negozio o descrizione").performTextReplacement("Edicola Nuova")
        tap("Salva")

        waitForExpense("Edicola Nuova")
        compose.onNodeWithText("Edicola Nuova").performClick()
        waitFor("Modifica spesa")
        tap("Elimina")

        waitFor("Spesa eliminata")
        compose.onNodeWithText("Annulla").performClick()
        waitForExpense("Edicola Nuova")
    }

    @Test
    fun turnAnUnreadNotificationIntoAnExpense() {
        val repository = (compose.activity.application as TrackerApp).repository
        runBlocking {
            repository.record(
                RawNotification(Source.BANK, "k", System.currentTimeMillis(), "isybank", "Transazione POS eseguita"),
            )
        }

        waitFor("1 notifica non registrata")
        compose.onNodeWithText("1 notifica non registrata").performClick()
        waitFor("Transazione POS eseguita")
        compose.onNodeWithText("Copia testo").performClick()
        compose.onNodeWithText("Crea spesa").performClick()
        waitFor("Notifica originale")
        compose.onNodeWithText("Importo in EUR").performTextInput("9")
        compose.onNodeWithText("Negozio o descrizione").performTextInput("Panificio")
        tap("Salva")

        waitFor("Nessuna notifica da controllare.")
        tap("Indietro")
        waitForExpense("Panificio")
    }
}
