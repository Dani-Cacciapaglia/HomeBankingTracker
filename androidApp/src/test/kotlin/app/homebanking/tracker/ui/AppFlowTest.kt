package app.homebanking.tracker.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import app.homebanking.tracker.data.ExpenseDraft
import java.time.YearMonth
import java.time.ZoneId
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
        compose.onNodeWithContentDescription("Aggiungi spesa").performClick()
        waitFor("Nuova spesa")
        compose.onNodeWithText("Salva").assertIsNotEnabled()
        compose.onNodeWithText("Importo in EUR").performTextInput("12,50")
        compose.onNodeWithText("Negozio o descrizione").performTextInput("Edicola Centrale")
        tap("Salva")

        waitFor("Riepilogo")
        compose.onNodeWithText("Spese").performClick()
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

        waitForExpense("1 notifica non registrata")
        compose.onNodeWithText("1 notifica non registrata").performClick()
        waitFor("Transazione POS eseguita")
        compose.onNodeWithText("Copia testo").performClick()
        compose.onNodeWithText("Crea spesa").performClick()
        waitFor("Notifica originale")
        compose.onNodeWithText("Importo in EUR").performTextInput("9")
        compose.onNodeWithText("Negozio o descrizione").performTextInput("Panificio")
        tap("Salva")

        waitFor("Nessuna notifica da controllare.")
        compose.onNodeWithText("Spese").performClick()
        waitForExpense("Panificio")
    }

    @Test
    fun createASubcategoryAndSeeItsDetail() {
        compose.onNodeWithContentDescription("Aggiungi spesa").performClick()
        waitFor("Nuova spesa")
        compose.onNodeWithText("Importo in EUR").performTextInput("40")
        compose.onNodeWithText("Negozio o descrizione").performTextInput("Zoo Shop")
        tap("Casa")
        waitFor("Dettaglio di Casa")
        tap("Nuova")
        waitFor("Nuova sottocategoria")
        compose.onNodeWithText("Nome").performTextInput("Cane")
        compose.onNode(hasText("Salva") and hasAnyAncestor(isDialog())).performClick()
        waitFor("Cane")
        tap("Salva")

        // Dal grafico generale alla macroarea, e lì la sottocategoria appena creata.
        waitForExpense("Casa")
        compose.onNodeWithText("Casa").performClick()
        waitForExpense("Cane")
        waitForExpense("Zoo Shop")
    }

    @Test
    fun jumpToAnotherYearInAFewTaps() {
        val year = YearMonth.now().year - 1
        compose.onNodeWithContentDescription("Scegli mese e anno", useUnmergedTree = true).performClick()
        waitFor("Tutto il ${year + 1}")
        compose.onNodeWithContentDescription("Anno precedente").performClick()
        compose.onNodeWithText("Marzo").performClick()
        waitFor("Marzo $year")
    }

    /** Dieci euro al giorno da tre settimane, più quaranta oggi. */
    private fun addThreeWeeks() = runBlocking {
        val repository = (compose.activity.application as TrackerApp).repository
        val now = System.currentTimeMillis()
        (0L..20L).forEach { days ->
            repository.save(
                ExpenseDraft(
                    amountCents = 1000,
                    merchant = "Bar $days",
                    categoryId = null,
                    occurredAtMillis = now - days * 24 * 60 * 60 * 1000,
                ),
            )
        }
        repository.save(ExpenseDraft(amountCents = 4000, merchant = "Gommista", categoryId = null, occurredAtMillis = now))
    }

    @Test
    fun openTheTrendWindow() {
        addThreeWeeks()
        waitForExpense("Oggi")
        compose.onNodeWithText("Oggi").performClick()
        waitFor("400% sopra la media")
    }

    @Test
    fun extraordinaryExpenseLeavesTheAverages() {
        addThreeWeeks()
        compose.onNodeWithText("Spese").performClick()
        waitFor("Gommista")
        compose.onNodeWithText("Gommista").performClick()
        waitFor("Modifica spesa")
        tap("Spesa straordinaria")
        tap("Salva")
        waitFor("Straordinaria")

        compose.onNodeWithText("Riepilogo").performClick()
        waitForExpense("Oggi")
        compose.onNodeWithText("Oggi").performClick()
        waitFor("Straordinarie escluse")
        // Senza i quaranta euro la giornata è come le altre.
        compose.onNodeWithText("In linea con la media").assertExists()
    }

    @Test
    fun extraordinaryExpensesHaveTheirOwnPage() {
        compose.onNodeWithContentDescription("Altro").performClick()
        waitFor("Spese straordinarie")
        compose.onNodeWithText("Spese straordinarie").performClick()
        waitFor("Non ce ne sono ancora.")

        // Aggiunta da qui, la spesa nasce già straordinaria.
        compose.onNodeWithContentDescription("Aggiungi spesa").performClick()
        waitFor("Nuova spesa")
        compose.onNodeWithText("Importo in EUR").performTextInput("350")
        compose.onNodeWithText("Negozio o descrizione").performTextInput("Gommista")
        tap("Salva")
        // L'anno è scritto solo nel registro: aspettarlo garantisce che la scheda si sia chiusa.
        waitFor(YearMonth.now().year.toString())
        compose.onNodeWithText("Gommista").assertExists()
        compose.onNodeWithText("Non ce ne sono ancora.").assertDoesNotExist()
    }

    @Test
    fun jumpToADay() {
        val repository = (compose.activity.application as TrackerApp).repository
        val month = YearMonth.now().minusMonths(1)
        fun millis(day: Int) = month.atDay(day).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        runBlocking {
            repository.save(
                ExpenseDraft(amountCents = 500, merchant = "Fioraio", categoryId = null, occurredAtMillis = millis(3)),
            )
            repeat(30) {
                repository.save(
                    ExpenseDraft(amountCents = 100, merchant = "Edicola", categoryId = null, occurredAtMillis = millis(20)),
                )
            }
        }
        compose.onNodeWithContentDescription("Periodo precedente").performClick()
        compose.onNodeWithText("Spese").performClick()
        val day = month.atDay(3).formatShort()
        waitFor(day)
        compose.onNodeWithText("Fioraio").assertDoesNotExist()
        compose.onNodeWithText(day).performClick()
        waitFor("Fioraio")
    }
}
