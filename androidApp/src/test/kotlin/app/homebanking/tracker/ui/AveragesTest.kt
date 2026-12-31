package app.homebanking.tracker.ui

import app.homebanking.tracker.core.DefaultCategories
import app.homebanking.tracker.data.CategoryEntity
import app.homebanking.tracker.data.Spending
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AveragesTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val tree = CategoryTree(
        DefaultCategories.all.mapIndexed { index, it -> CategoryEntity(it.id, it.name, it.parentId, it.color, index) },
    )

    private fun spending(date: LocalDate, cents: Long, category: String = "HOME", extraordinary: Boolean = false) =
        Spending(date.atTime(12, 0).atZone(rome).toInstant().toEpochMilli(), cents, category, extraordinary)

    /** La stessa spesa ogni giorno, estremi compresi. */
    private fun everyDay(from: String, to: String, cents: Long) =
        generateSequence(LocalDate.parse(from)) { it.plusDays(1) }
            .takeWhile { it <= LocalDate.parse(to) }
            .map { spending(it, cents) }
            .toList()

    private fun compute(items: List<Spending>, today: String, period: Period? = null, areaId: String? = null): Averages {
        val date = LocalDate.parse(today)
        return computeAverages(items, tree, period ?: Period(YearMonth.from(date)), date, areaId, rome)
    }

    private fun Averages.of(span: Span) = comparisons.single { it.span == span }

    @Test
    fun steadySpendingIsInLine() {
        // Mercoledì 10 giugno 2026.
        val averages = compute(everyDay("2025-11-01", "2026-06-10", 1000), "2026-06-10")

        assertEquals(1000L, averages.of(Span.DAY).averageCents)
        assertEquals(7000L, averages.of(Span.WEEK).averageCents)
        averages.comparisons.forEach { assertEquals(Direction.STEADY, it.direction) }
        // La settimana si confronta fino al mercoledì, il mese fino al giorno 10.
        assertEquals(3000L, averages.of(Span.WEEK).usualCents)
        assertEquals(10_000L, averages.of(Span.MONTH).usualCents)
        assertEquals(6, averages.of(Span.MONTH).samples)
    }

    @Test
    fun percentageAndDirectionFollowTheDifference() {
        val before = everyDay("2026-03-01", "2026-06-09", 1000)
        val more = compute(before + spending(LocalDate.parse("2026-06-10"), 1500), "2026-06-10").of(Span.DAY)
        assertEquals(50L, more.percent)
        assertEquals(Direction.UP, more.direction)

        val less = compute(before + spending(LocalDate.parse("2026-06-10"), 250), "2026-06-10").of(Span.DAY)
        assertEquals(-75L, less.percent)
        assertEquals(Direction.DOWN, less.direction)
    }

    @Test
    fun extraordinaryExpensesNeverCount() {
        val ordinary = everyDay("2026-01-01", "2026-06-10", 1000)
        val special = listOf("2026-02-10", "2026-06-10").map { spending(LocalDate.parse(it), 90_000, extraordinary = true) }
        val averages = compute(ordinary + special, "2026-06-10")

        assertEquals(1000L, averages.of(Span.DAY).averageCents)
        assertEquals(1000L, averages.of(Span.DAY).spentCents)
        assertEquals(90_000L, averages.of(Span.DAY).excludedCents)
        averages.comparisons.forEach { assertEquals(Direction.STEADY, it.direction) }
    }

    @Test
    fun newUserIsToldWhenAveragesStart() {
        // Giovedì 31 dicembre: prima spesa in assoluto.
        val averages = compute(listOf(spending(LocalDate.parse("2026-12-31"), 500)), "2026-12-31")
        averages.comparisons.forEach { assertNull(it.direction) }

        assertEquals(LocalDate.parse("2027-01-07"), averages.of(Span.DAY).availableFrom)
        assertEquals(LocalDate.parse("2027-01-18"), averages.of(Span.WEEK).availableFrom)
        assertEquals(LocalDate.parse("2027-02-01"), averages.of(Span.MONTH).availableFrom)
    }

    @Test
    fun averagesReallyStartOnTheAnnouncedDay() {
        val from = "2026-12-31"
        fun on(day: String) = compute(everyDay(from, day, 100), day)
        assertNull(on("2027-01-06").of(Span.DAY).direction)
        assertEquals(Direction.STEADY, on("2027-01-07").of(Span.DAY).direction)
        assertNull(on("2027-01-17").of(Span.WEEK).direction)
        assertEquals(Direction.STEADY, on("2027-01-18").of(Span.WEEK).direction)
        assertNull(on("2027-01-31").of(Span.MONTH).direction)
        assertEquals(Direction.STEADY, on("2027-02-01").of(Span.MONTH).direction)
    }

    @Test
    fun anOldIsolatedExpenseDoesNotLowerTheAverages() {
        val recent = everyDay("2026-05-01", "2026-06-10", 1000)
        val averages = compute(recent + spending(LocalDate.parse("2026-01-15"), 500), "2026-06-10")
        assertEquals(1000L, averages.of(Span.DAY).averageCents)
        assertEquals(31_000L, averages.of(Span.MONTH).averageCents)
    }

    @Test
    fun wholeMonthsAreComparedAtMonthEnd() {
        // Febbraio finito contro gennaio intero, non contro i suoi primi 28 giorni.
        val averages = compute(everyDay("2026-01-01", "2026-02-28", 1000), "2026-02-28")
        assertEquals(31_000L, averages.of(Span.MONTH).usualCents)
    }

    @Test
    fun pastMonthShowsItsOwnAverages() {
        val items = everyDay("2026-01-01", "2026-03-31", 1000) + everyDay("2026-04-01", "2026-04-30", 2000)
        val april = compute(items, "2026-06-10", Period(2026, 4))
        assertEquals(2000L, april.perDay)
        assertEquals(14_000L, april.perWeek)
        assertEquals(60_000L, april.comparisons.single().spentCents)
        assertEquals(30_000L, april.comparisons.single().averageCents)
        assertEquals(100L, april.comparisons.single().percent)
    }

    @Test
    fun yearIsComparedWithTheOneBefore() {
        val items = everyDay("2025-09-01", "2025-12-31", 1000) + everyDay("2026-01-01", "2026-06-10", 1500)
        val year = compute(items, "2026-06-10", Period(2026))
        assertEquals(1500L, year.perDay)
        assertEquals(50L, year.comparisons.single().percent)
    }

    @Test
    fun areaUsesOnlyItsExpenses() {
        val items = everyDay("2026-01-01", "2026-06-10", 1000) +
            spending(LocalDate.parse("2026-05-05"), 4000, "GROCERIES_FOOD")
        val groceries = compute(items, "2026-06-10", areaId = "GROCERIES").of(Span.MONTH)
        assertEquals(0L, groceries.spentCents)
        assertEquals(4000L / 5, groceries.averageCents)
        assertEquals(Averages(), compute(emptyList(), "2026-06-10"))
    }
}
