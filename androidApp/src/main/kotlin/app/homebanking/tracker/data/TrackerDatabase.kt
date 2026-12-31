package app.homebanking.tracker.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import app.homebanking.tracker.core.Categorizer
import app.homebanking.tracker.core.DefaultCategories
import app.homebanking.tracker.core.SkipReason
import app.homebanking.tracker.core.Source
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackerDao {
    /** Restituisce -1 se la notifica era già salvata. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRaw(raw: RawNotificationEntity): Long

    @Query("UPDATE raw_notifications SET expenseId = :expenseId, skipReason = :skipReason WHERE id = :id")
    suspend fun setRawOutcome(id: Long, expenseId: String?, skipReason: SkipReason?)

    @Query("SELECT DISTINCT source FROM raw_notifications WHERE expenseId = :expenseId")
    suspend fun sourcesOf(expenseId: String): List<Source>

    @Query("SELECT * FROM raw_notifications WHERE skipReason IS NOT NULL AND NOT dismissed ORDER BY postedAtMillis DESC")
    fun observeSkipped(): Flow<List<RawNotificationEntity>>

    @Query("SELECT * FROM raw_notifications WHERE id = :id")
    suspend fun raw(id: Long): RawNotificationEntity?

    @Query("SELECT * FROM raw_notifications WHERE expenseId = :expenseId ORDER BY postedAtMillis")
    suspend fun rawsOf(expenseId: String): List<RawNotificationEntity>

    @Query("SELECT MAX(postedAtMillis) FROM raw_notifications")
    fun observeLastReceived(): Flow<Long?>

    @Query("DELETE FROM raw_notifications WHERE postedAtMillis < :limit AND expenseId IS NULL")
    suspend fun deleteSkippedBefore(limit: Long)

    /** La riga resta, perché dice quali fonti hanno già confermato la spesa. */
    @Query("UPDATE OR IGNORE raw_notifications SET title = '', text = '' WHERE postedAtMillis < :limit AND (title != '' OR text != '')")
    suspend fun eraseTextsBefore(limit: Long)

    /** Righe che la cancellazione dei testi ha dovuto saltare perché sarebbero diventate identiche. */
    @Query("DELETE FROM raw_notifications WHERE postedAtMillis < :limit AND (title != '' OR text != '')")
    suspend fun deleteRemainingTextsBefore(limit: Long)

    @Query("DELETE FROM expenses WHERE occurredAtMillis < :limit AND status = 'DISCARDED'")
    suspend fun deleteDiscardedBefore(limit: Long)

    @Query("UPDATE raw_notifications SET dismissed = 1 WHERE id = :id")
    suspend fun dismissRaw(id: Long)

    @Insert
    suspend fun insertExpense(expense: ExpenseEntity)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun expense(id: String): ExpenseEntity?

    @Query(
        """
        SELECT * FROM expenses
        WHERE occurredAtMillis BETWEEN :fromMillis AND :toMillis
          AND amountCents = :amountCents AND currency = :currency
        """,
    )
    suspend fun sameAmountBetween(
        fromMillis: Long,
        toMillis: Long,
        amountCents: Long,
        currency: String,
    ): List<ExpenseEntity>

    @Query(
        """
        SELECT * FROM expenses
        WHERE occurredAtMillis >= :fromMillis AND occurredAtMillis < :toMillis AND status != 'DISCARDED'
        ORDER BY occurredAtMillis DESC
        """,
    )
    fun observeExpenses(fromMillis: Long, toMillis: Long): Flow<List<ExpenseEntity>>

    @Query(
        """
        SELECT occurredAtMillis, amountCents, category AS categoryId, extraordinary FROM expenses
        WHERE occurredAtMillis >= :fromMillis AND occurredAtMillis < :toMillis
          AND status = 'CONFIRMED' AND currency = 'EUR'
        """,
    )
    fun observeSpending(fromMillis: Long, toMillis: Long): Flow<List<Spending>>

    @Query("SELECT * FROM expenses WHERE extraordinary AND status != 'DISCARDED' ORDER BY occurredAtMillis DESC")
    fun observeExtraordinary(): Flow<List<ExpenseEntity>>

    /** Le spese dubbie di qualsiasi mese: fuori dal totale, non devono passare inosservate. */
    @Query("SELECT COUNT(*) AS count, MAX(occurredAtMillis) AS latestMillis FROM expenses WHERE status = 'DOUBTFUL'")
    fun observeDoubts(): Flow<Doubts>

    @Query("UPDATE expenses SET status = :status WHERE id = :id")
    suspend fun setStatus(id: String, status: ExpenseStatus)

    @Query("UPDATE expenses SET category = :categoryId WHERE merchantKey = :merchantKey")
    suspend fun setCategoryForMerchant(merchantKey: String, categoryId: String)

    @Query("SELECT * FROM categories ORDER BY position")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY position")
    suspend fun categories(): List<CategoryEntity>

    @Upsert
    suspend fun saveCategory(category: CategoryEntity)

    @Query("UPDATE expenses SET category = :to WHERE category IN (:from)")
    suspend fun moveExpenses(from: List<String>, to: String)

    @Query("UPDATE category_rules SET category = :to WHERE category IN (:from)")
    suspend fun moveRules(from: List<String>, to: String)

    @Query("DELETE FROM category_rules WHERE category IN (:categoryIds)")
    suspend fun deleteRules(categoryIds: List<String>)

    @Query("DELETE FROM categories WHERE id IN (:ids)")
    suspend fun deleteCategories(ids: List<String>)

    @Upsert
    suspend fun saveRule(rule: CategoryRuleEntity)

    @Query("SELECT * FROM category_rules")
    suspend fun rules(): List<CategoryRuleEntity>
}

@Database(
    entities = [
        RawNotificationEntity::class,
        ExpenseEntity::class,
        CategoryRuleEntity::class,
        CategoryEntity::class,
    ],
    version = 4,
    // Room ricava l'aggiornamento confrontando gli schemi salvati in androidApp/schemas.
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3, spec = AddDefaultCategories::class),
        AutoMigration(from = 3, to = 4),
    ],
)
abstract class TrackerDatabase : RoomDatabase() {
    abstract fun dao(): TrackerDao

    companion object {
        /** Con [name] nullo il database resta in memoria: serve solo ai test. */
        fun open(context: Context, name: String? = "tracker.db"): TrackerDatabase {
            // Il file sta nello spazio privato dell'app, che Android cifra insieme al telefono.
            // La cifratura propria del database arriverà con il backup.
            val builder = if (name == null) {
                Room.inMemoryDatabaseBuilder(context, TrackerDatabase::class.java)
            } else {
                Room.databaseBuilder(context, TrackerDatabase::class.java, name)
            }
            return builder
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) = insertDefaultCategories(db)
                })
                .build()
        }
    }
}

/** Chi aggiorna l'app riceve le categorie predefinite; quelle già usate dalle spese hanno gli stessi id. */
class AddDefaultCategories : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        insertDefaultCategories(db)
        addMissingDetail(db)
    }

    /**
     * Prima esistevano solo categorie generali: "Enel" era in Casa, ora può stare in Bollette.
     * Si aggiunge il dettaglio solo dentro la stessa macroarea, così nessuna scelta viene cambiata.
     */
    private fun addMissingDetail(db: SupportSQLiteDatabase) {
        val parents = DefaultCategories.all.associate { it.id to it.parentId }
        val categorizer = Categorizer(learned = emptyMap(), available = parents.keys)
        val merchants = db.query(
            "SELECT merchantKey FROM expenses WHERE merchantKey IS NOT NULL UNION SELECT merchantKey FROM category_rules",
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

        for (merchant in merchants) {
            val detail = categorizer.categorize(merchant)
            val area = parents[detail] ?: continue
            for (table in listOf("expenses", "category_rules")) {
                db.execSQL(
                    "UPDATE $table SET category = ? WHERE merchantKey = ? AND category = ?",
                    arrayOf<Any?>(detail, merchant, area),
                )
            }
        }
    }
}

private fun insertDefaultCategories(db: SupportSQLiteDatabase) {
    DefaultCategories.all.forEachIndexed { position, category ->
        db.execSQL(
            "INSERT OR IGNORE INTO categories (id, name, parentId, color, position) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(category.id, category.name, category.parentId, category.color, position),
        )
    }
}
