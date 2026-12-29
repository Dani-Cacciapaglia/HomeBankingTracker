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
import app.homebanking.tracker.core.Category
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

    @Query("UPDATE expenses SET status = :status WHERE id = :id")
    suspend fun setStatus(id: String, status: ExpenseStatus)

    @Query("UPDATE expenses SET category = :category WHERE merchantKey = :merchantKey")
    suspend fun setCategoryForMerchant(merchantKey: String, category: Category)

    @Upsert
    suspend fun saveRule(rule: CategoryRuleEntity)

    @Query("SELECT * FROM category_rules")
    suspend fun rules(): List<CategoryRuleEntity>
}

@Database(
    entities = [RawNotificationEntity::class, ExpenseEntity::class, CategoryRuleEntity::class],
    version = 2,
    // Room ricava l'aggiornamento confrontando gli schemi salvati in androidApp/schemas.
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class TrackerDatabase : RoomDatabase() {
    abstract fun dao(): TrackerDao

    companion object {
        // Il file sta nello spazio privato dell'app, che Android cifra insieme al telefono.
        // La cifratura propria del database arriverà con il backup.
        fun open(context: Context, name: String = "tracker.db"): TrackerDatabase =
            Room.databaseBuilder(context, TrackerDatabase::class.java, name).build()
    }
}
