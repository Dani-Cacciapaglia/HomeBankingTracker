package app.homebanking.tracker.ui

import app.homebanking.tracker.core.DefaultCategories
import app.homebanking.tracker.core.Money
import app.homebanking.tracker.core.Source
import app.homebanking.tracker.data.CategoryEntity
import app.homebanking.tracker.data.ExpenseEntity
import app.homebanking.tracker.data.ExpenseStatus
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val tree = CategoryTree(
        DefaultCategories.all.mapIndexed { index, it -> CategoryEntity(it.id, it.name, it.parentId, it.color, index) },
    )

    private fun expense(
        date: String,
        cents: Long,
        category: String,
        currency: String = "EUR",
        status: ExpenseStatus = ExpenseStatus.CONFIRMED,
    ) = ExpenseEntity(
        id = "$date$cents$category",
        source = Source.MANUAL,
        notificationKey = "",
        occurredAtMillis = LocalDate.parse(date).atStartOfDay(rome).toInstant().toEpochMilli(),
        amountCents = cents,
        currency = currency,
        merchant = null,
        merchantKey = null,
        cardLast4 = null,
        categoryId = category,
        status = status,
    )

    private val expenses = listOf(
        expense("2025-12-31", 700, "HOME"),
        expense("2026-01-01", 1000, "HOME_BILLS"),
        expense("2026-01-31", 500, "HOME"),
        expense("2026-01-10", 2000, "GROCERIES_FOOD"),
        expense("2026-02-01", 9000, "HOME_RENT"),
        expense("2026-01-10", 300, "SHOPPING", currency = "USD"),
        expense("2026-01-10", 100, "SHOPPING", status = ExpenseStatus.DOUBTFUL),
        expense("2026-01-10", 50, "eliminata"),
    )

    private fun compute(period: Period, areaId: String? = null) = computeInsights(expenses, tree, period, areaId, rome)

    @Test
    fun monthIsGroupedByArea() {
        val january = compute(Period(2026, 1))
        assertEquals(3550L, january.totalCents)
        assertEquals(listOf(Slice("GROCERIES", 2000), Slice("HOME", 1500), Slice("OTHER", 50)), january.slices)
        assertEquals(700L, january.previousCents)
        assertEquals(listOf(Money(300, "USD")), january.otherCurrencies)
        assertEquals(listOf(3550L, 9000L), january.months.take(2))
    }

    @Test
    fun detailIsGroupedBySubcategory() {
        val home = compute(Period(2026, 1), "HOME")
        assertEquals(listOf(Slice("HOME_BILLS", 1000), Slice("HOME", 500)), home.slices)
        assertEquals(700L, home.previousCents)
        assertEquals(9000L, home.months[1])
    }

    @Test
    fun wholeYear() {
        assertEquals(12550L, compute(Period(2026)).totalCents)
        assertEquals(700L, compute(Period(2026)).previousCents)
    }

    @Test
    fun periodsMoveAcrossYears() {
        assertEquals(Period(2025, 12), Period(2026, 1).previous())
        assertEquals(Period(2027, 1), Period(2026, 12).next())
        assertEquals(Period(2025), Period(2026).previous())
        assertFalse(Period(2026, 3).hasNext(YearMonth.of(2026, 3)))
        assertTrue(Period(2026, 2).hasNext(YearMonth.of(2026, 3)))
        assertFalse(Period(2026).hasNext(YearMonth.of(2026, 3)))
    }

    @Test
    fun smallSlicesAreMerged() {
        val items = (1..9).map { ChartItem("$it", "$it", 10L, neutralCategoryColor) }
        val ring = items.forRing()
        assertEquals(6, ring.size)
        assertEquals(90L, ring.sumOf { it.cents })
        assertEquals(null, ring.last().id)
    }
}
