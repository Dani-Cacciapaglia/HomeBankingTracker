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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Chi aggiorna l'app non deve perdere le spese già registrate. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MigrationTest {

    @Test
    fun versionOneKeepsItsExpenses() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        createFromSchema(context.getDatabasePath("old.db"), version = 1) {
            execSQL(
                """
                INSERT INTO expenses (id, source, notificationKey, occurredAtMillis, amountCents, currency, category, status)
                VALUES ('a', 'WALLET', 'k', 5, 1250, 'EUR', 'OTHER', 'CONFIRMED')
                """,
            )
        }

        // Aprendo il database, Room lo aggiorna e controlla che la struttura finale sia quella attesa.
        val database = TrackerDatabase.open(context, "old.db")
        val expense = database.dao().observeExpenses(0, 10).first().single()
        database.close()

        assertEquals(1250L, expense.amountCents)
        assertFalse(expense.edited)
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
