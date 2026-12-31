package app.homebanking.tracker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import app.homebanking.tracker.core.SkipReason
import app.homebanking.tracker.core.Source

/**
 * Archivio grezzo. L'indice unico scarta le copie: Android può riproporre la stessa notifica,
 * per esempio quando il servizio si ricollega.
 */
@Entity(
    tableName = "raw_notifications",
    indices = [
        Index("notificationKey", "postedAtMillis", "title", "text", unique = true),
        Index("expenseId"),
    ],
)
data class RawNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: Source,
    val notificationKey: String,
    val postedAtMillis: Long,
    val title: String,
    val text: String,
    /** Spesa a cui appartiene. Dopo un'unione, più notifiche puntano alla stessa spesa. */
    val expenseId: String? = null,
    val skipReason: SkipReason? = null,
    /** La persona l'ha vista e non le interessa: resta in archivio ma sparisce dall'elenco. */
    @ColumnInfo(defaultValue = "0") val dismissed: Boolean = false,
)

/**
 * Le spese eliminate restano come DISCARDED, così l'eliminazione si può annullare,
 * e si cancellano davvero quando hanno più di 90 giorni.
 */
enum class ExpenseStatus { CONFIRMED, DOUBTFUL, DISCARDED }

@Entity(tableName = "expenses", indices = [Index("occurredAtMillis"), Index("merchantKey")])
data class ExpenseEntity(
    /** UUID: resta valido anche quando le spese passeranno a un server. */
    @PrimaryKey val id: String,
    val source: Source,
    val notificationKey: String,
    val occurredAtMillis: Long,
    val amountCents: Long,
    val currency: String,
    val merchant: String?,
    val merchantKey: String?,
    val cardLast4: String?,
    @ColumnInfo(name = "category") val categoryId: String,
    val status: ExpenseStatus,
    /** Corretta a mano: una notifica successiva può confermarla, ma non riscriverne i dati. */
    @ColumnInfo(defaultValue = "0") val edited: Boolean = false,
    /** Fuori dall'ordinario, come una vacanza o una riparazione: conta nei totali ma non nelle medie. */
    @ColumnInfo(defaultValue = "0") val extraordinary: Boolean = false,
)

/** Spesa ridotta a ciò che serve per le medie, che ne leggono molti mesi alla volta. */
data class Spending(
    val occurredAtMillis: Long,
    val amountCents: Long,
    val categoryId: String,
    val extraordinary: Boolean = false,
)

/** Quante spese aspettano una risposta e quando è avvenuta la più recente. */
data class Doubts(val count: Int = 0, val latestMillis: Long? = null)

/** Categoria scelta a mano per un negozio: vale anche per i pagamenti futuri. */
@Entity(tableName = "category_rules")
data class CategoryRuleEntity(
    @PrimaryKey val merchantKey: String,
    @ColumnInfo(name = "category") val categoryId: String,
)

/** Macroarea (senza [parentId]) o sua sottocategoria. I livelli sono solo due. */
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val parentId: String?,
    /** Posizione nella tavolozza; per le sottocategorie conta quello della macroarea. */
    val color: Int,
    /** Ordine di creazione, usato negli elenchi. */
    val position: Int,
)
