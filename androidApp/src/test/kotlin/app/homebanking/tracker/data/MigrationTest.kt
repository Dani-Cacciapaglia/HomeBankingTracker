package app.homebanking.tracker.data

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Chi aggiorna l'app non deve perdere le spese già registrate. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MigrationTest {

    @Test
    fun versionOneKeepsItsExpenses() = keepsExpensesAndRules(version = 1)

    @Test
    fun versionTwoKeepsItsExpenses() = keepsExpensesAndRules(version = 2)

    @Test
    fun versionThreeKeepsItsExpenses() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        createFromSchema(context.getDatabasePath("old3.db"), version = 3) {
            execSQL(
                """
                INSERT INTO expenses
                    (id, source, notificationKey, occurredAtMillis, amountCents, currency, category, status, edited)
                VALUES ('a', 'WALLET', 'k', 5, 1250, 'EUR', 'mia', 'CONFIRMED', 1)
                """,
            )
            execSQL("INSERT INTO categories (id, name, parentId, color, position) VALUES ('mia', 'Cane', NULL, 1, 0)")
        }

        val database = TrackerDatabase.open(context, "old3.db")
        val expense = database.dao().observeExpenses(0, 10).first().single()
        val category = database.dao().categories().single()
        database.close()

        assertEquals("mia", expense.categoryId)
        assertTrue(expense.edited)
        assertFalse(expense.extraordinary)
        assertEquals("Cane", category.name)
    }

    private fun keepsExpensesAndRules(version: Int) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val name = "old$version.db"
        createFromSchema(context.getDatabasePath(name), version) {
            execSQL(
                """
                INSERT INTO expenses (id, source, notificationKey, occurredAtMillis, amountCents, currency, category, status)
                VALUES ('a', 'WALLET', 'k', 5, 1250, 'EUR', 'RESTAURANTS', 'CONFIRMED')
                """,
            )
            execSQL("INSERT INTO category_rules (merchantKey, category) VALUES ('da gino', 'RESTAURANTS')")
            // Con il dettaglio nuovo: "enel" passa a Bollette, ma solo dove era già in Casa.
            listOf("b" to "HOME", "c" to "OTHER").forEach { (id, category) ->
                execSQL(
                    """
                    INSERT INTO expenses
                        (id, source, notificationKey, occurredAtMillis, amountCents, currency, merchantKey, category, status)
                    VALUES ('$id', 'WALLET', 'k', 5, 100, 'EUR', 'enel energia', '$category', 'CONFIRMED')
                    """,
                )
            }
        }

        // Aprendo il database, Room lo aggiorna e controlla che la struttura finale sia quella attesa.
        val database = TrackerDatabase.open(context, name)
        val dao = database.dao()
        val expenses = dao.observeExpenses(0, 10).first().associateBy { it.id }
        val expense = expenses.getValue("a")
        val categories = dao.categories().associateBy { it.id }
        val rule = dao.rules().single()
        database.close()

        assertEquals(1250L, expense.amountCents)
        assertFalse(expense.edited)
        assertFalse(expense.extraordinary)
        // La vecchia categoria ora è una sottocategoria di "Tempo libero", con lo stesso id.
        assertEquals("LEISURE", categories.getValue(expense.categoryId).parentId)
        assertEquals("RESTAURANTS", rule.categoryId)
        assertEquals("HOME_BILLS", expenses.getValue("b").categoryId)
        assertEquals("OTHER", expenses.getValue("c").categoryId)
    }

    /** Ricrea un database vecchio dallo schema salvato nel repository. */
    private fun createFromSchema(file: File, version: Int, fill: SQLiteDatabase.() -> Unit) {
        val schema = JSONObject(File("schemas/${TrackerDatabase::class.java.name}/$version.json").readText())
            .getJSONObject("database")
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { database ->
            schema.getJSONArray("entities").objects().forEach { entity ->
                val statements = listOf(entity) + entity.optJSONArray("indices")?.objects().orEmpty()
                statements.forEach {
                    database.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
                }
            }
            schema.getJSONArray("setupQueries").let { queries ->
                repeat(queries.length()) { database.execSQL(queries.getString(it)) }
            }
            database.version = version
            database.fill()
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = List(length(), ::getJSONObject)
}
