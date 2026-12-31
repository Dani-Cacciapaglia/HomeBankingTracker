package app.homebanking.tracker.ui

import app.homebanking.tracker.core.Money
import app.homebanking.tracker.data.ExpenseEntity
import app.homebanking.tracker.data.ExpenseStatus
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Parte di un totale: una macroarea o, nel dettaglio, una sottocategoria. */
data class Slice(val categoryId: String, val cents: Long)

/** Numeri dietro ai grafici. Riguardano solo gli euro: valute diverse non si possono sommare. */
data class Insights(
    val totalCents: Long = 0,
    /** Dalla voce più costosa. */
    val slices: List<Slice> = emptyList(),
    /** Dodici valori, da gennaio a dicembre, dell'anno mostrato. */
    val months: List<Long> = List(12) { 0L },
    /** Parte straordinaria di ognuno dei dodici mesi. */
    val extraordinaryMonths: List<Long> = List(12) { 0L },
    val previousCents: Long = 0,
    /** Totali nelle altre valute, da mostrare a parte. */
    val otherCurrencies: List<Money> = emptyList(),
)

/**
 * Calcola i numeri di un periodo.
 *
 * @param expenses spese dell'anno e, se serve il confronto, del mese precedente a gennaio.
 * @param areaId se presente, restringe tutto a quella macroarea e divide per sottocategoria.
 */
fun computeInsights(
    expenses: List<ExpenseEntity>,
    tree: CategoryTree,
    period: Period,
    areaId: String? = null,
    zone: ZoneId = ZoneId.systemDefault(),
): Insights {
    val months = LongArray(12)
    val extraordinaryMonths = LongArray(12)
    val bySlice = HashMap<String, Long>()
    val others = HashMap<String, Long>()
    val previous = period.previous()
    var total = 0L
    var previousTotal = 0L

    // Un solo passaggio sulle spese: con anni di dati la differenza si sente.
    for (expense in expenses) {
        // Le spese dubbie si vedono nell'elenco, ma non entrano nei totali finché non confermate.
        if (expense.status != ExpenseStatus.CONFIRMED) continue
        val area = tree.areaOf(expense.categoryId)
        if (areaId != null && area != areaId) continue

        val month = YearMonth.from(Instant.ofEpochMilli(expense.occurredAtMillis).atZone(zone))
        val cents = expense.amountCents
        if (expense.currency != "EUR") {
            if (month in period) others.merge(expense.currency, cents, Long::plus)
            continue
        }
        if (month.year == period.year) {
            months[month.monthValue - 1] += cents
            if (expense.extraordinary) extraordinaryMonths[month.monthValue - 1] += cents
        }
        if (month in previous) previousTotal += cents
        if (month in period) {
            total += cents
            bySlice.merge(if (areaId == null) area else expense.categoryId, cents, Long::plus)
        }
    }
    return Insights(
        totalCents = total,
        slices = bySlice.map { (id, cents) -> Slice(id, cents) }.sortedByDescending { it.cents },
        months = months.asList(),
        extraordinaryMonths = extraordinaryMonths.asList(),
        previousCents = previousTotal,
        otherCurrencies = others.map { (currency, cents) -> Money(cents, currency) }.sortedBy { it.currency },
    )
}
