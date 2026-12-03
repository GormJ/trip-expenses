package com.lifetools.tripexpenses

import androidx.compose.ui.geometry.Offset
import org.apache.commons.csv.CSVFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.io.OutputStream
import java.io.StringWriter
import java.math.BigInteger
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class TripAnalyticsTest {
    private val honeymoon = Trip("trip-1", "Honeymoon, 日本", "USD", 1)
    private val weekend = Trip("trip-2", "Weekend", "JPY", 2)
    private val card = PaymentSource("card-1", "Chase \"Travel\"", PaymentSource.CREDIT)
    private val sources = (PaymentSource.defaults + card).associateBy { it.id }

    private val expenses = listOf(
        expense("first", honeymoon, "2026-12-06", "USD", 1234),
        expense("second", honeymoon, "2026-12-07", "USD", 5000, wallet = true),
        expense("third", weekend, "2026-12-08", "JPY", 1200, wallet = true),
        expense("fourth", weekend, "2026-12-08", "USD", 616, source = null, category = "shopping"),
        expense("fifth", weekend, "2026-12-10", "JPY", 1500, source = PaymentSource.CASH_ID, category = "shopping"),
    )

    @Test fun moneyAcceptsCurrencyPrecisionAndUsesExactMinorUnits() {
        assertEquals(123456L, Money.parse("1234,56", "USD", Locale.GERMANY))
        assertEquals(1234L, Money.parse("١٫٢٣٤", "KWD", Locale.forLanguageTag("ar-EG")))
        assertEquals(2499L, Money.parse("2499", "JPY", Locale.US))
        assertNull(Money.parse("12.00", "JPY", Locale.US))
        assertNull(Money.parse("1.001", "USD", Locale.US))
        assertNull(Money.parse("9999999999999999999", "USD"))
        assertNull(Money.parse("0", "USD"))
        assertEquals("1.234", Money.decimal(1234L, "KWD"))
    }

    @Test fun dashboardKeepsCurrenciesSeparateAndShowsAllSelectedTrips() {
        val charts = spendingCharts(expenses, DashboardView.BY_TRIP, listOf(honeymoon, weekend), sources)
        assertEquals(listOf("JPY", "USD"), charts.map { it.code })
        assertEquals(listOf(2700, 6850), charts.map { it.total.toInt() })
        assertEquals(listOf(0, 2700), charts.first().bars.map { it.amount.toInt() })
        assertEquals(listOf(6234, 616), charts.last().bars.map { it.amount.toInt() })
        val large = expenses.first().copy(amountMinor = Long.MAX_VALUE)
        val total = spendingCharts(listOf(large, large), DashboardView.CATEGORIES, emptyList(), sources).single().total
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.TWO), total)
    }

    @Test fun filtersAndCardCountsUseTheMatchingTransactions() {
        val tripIds = setOf(honeymoon.id, weekend.id)
        val matching = DashboardFilter("2026-12-07", "2026-12-08", "food_drink", "USD", card.id)
            .apply(expenses, tripIds)
        assertEquals(listOf("second"), matching.map { it.id })
        assertEquals(CardUse(card.name, 0, 1), cardUsage(matching, sources).single())
        assertEquals(CardUse(card.name, 1, 2), cardUsage(expenses, sources).single())
        assertEquals(
            listOf("fourth"),
            DashboardFilter(source = DashboardFilter.UNSPECIFIED).apply(expenses, tripIds).map { it.id },
        )
    }

    @Test fun categorySharesUseTheFilteredTotalOfEachTripAndCurrency() {
        val emptyTrip = Trip("trip-3", "No matching spend", "USD", 3)
        val trips = listOf(honeymoon, weekend, emptyTrip)
        val matching = DashboardFilter(start = "2026-12-07").apply(expenses, trips.map { it.id }.toSet())
        val (first, second, empty) = categorySharesByTrip(matching, trips)
        assertEquals("USD", first.currencies.single().code)
        assertEquals(5000, first.currencies.single().total.toInt())
        assertEquals(listOf("JPY", "USD"), second.currencies.map { it.code })
        val yen = second.currencies.first()
        assertEquals(listOf("shopping", "food_drink"), yen.bars.map { it.categoryKey })
        assertEquals(1500.0 / 2700, spendingFraction(yen.bars.first().amount, yen.total), 0.00001)
        assertEquals(1.0, yen.bars.sumOf { spendingFraction(it.amount, yen.total) }, 0.00001)
        assertEquals(1.0, spendingFraction(second.currencies.last().bars.single().amount, BigInteger.valueOf(616)), 0.0)
        assertTrue(empty.currencies.isEmpty())
    }

    @Test fun ownerFiltersFollowCurrentSourcesAcrossTripsAndComposeWithOtherFilters() {
        val tripIds = setOf(honeymoon.id, weekend.id)
        val owned = sources + (card.id to card.copy(ownerName = "Alex"))
        val matching = DashboardFilter(owner = "alex").apply(expenses, tripIds, owned)
        assertEquals(listOf("first", "second", "third"), matching.map { it.id })
        assertEquals(CardUse(card.name, 1, 2), cardUsage(matching, owned).single())
        assertEquals(
            listOf("third"),
            DashboardFilter(owner = "alex", currency = "JPY").apply(expenses, tripIds, owned).map { it.id },
        )
        assertEquals(
            listOf("fourth", "fifth"),
            DashboardFilter(owner = DashboardFilter.UNASSIGNED_OWNER).apply(expenses, tripIds, owned).map { it.id },
        )
        assertEquals(emptyList<Expense>(), DashboardFilter(owner = "alex").apply(expenses, tripIds, sources))
    }

    @Test fun combinedCategorySharesPoolAmountsAcrossTripsInEachCurrency() {
        val combined = spendingCharts(expenses, DashboardView.CATEGORY_SHARE, listOf(honeymoon, weekend), sources)
        assertEquals(listOf("JPY", "USD"), combined.map { it.code })
        val usd = combined.last()
        assertEquals(6850, usd.total.toInt())
        assertEquals(listOf(6234, 616), usd.bars.map { it.amount.toInt() })
        assertEquals(6234.0 / 6850, spendingFraction(usd.bars.first().amount, usd.total), 0.00001)
    }

    @Test fun pieTapsFollowTheMovedSliceAndKeepTheGapAvailableToToggleItBack() {
        val sectors = listOf(PieSector(-90f, 180f), PieSector(90f, 180f))
        val resting = sectors.map { Offset.Zero }
        val lifted = listOf(sectors.first().offset(7f), Offset.Zero)
        assertEquals(0, pieSectorAt(Offset(31f, -18f), 50f, sectors, resting, -1))
        assertEquals(1, pieSectorAt(Offset(-24f, 10f), 50f, sectors, lifted, 0))
        assertEquals(0, pieSectorAt(Offset(55f, 0f), 50f, sectors, lifted, 0))
        assertEquals(0, pieSectorAt(Offset(2f, 0f), 50f, sectors, lifted, 0))
        assertNull(pieSectorAt(Offset(61f, 0f), 50f, sectors, lifted, 0))
    }

    @Test fun timelineUsesMondayWeeksAndCalendarMonthsAndFillsShortGaps() {
        fun timeline(period: Period) = spendingCharts(
            expenses.filter { it.currency == "JPY" },
            DashboardView.OVER_TIME,
            listOf(weekend), sources, period,
        ).single().bars
        assertEquals(listOf(1200, 0, 1500), timeline(Period.DAY).map { it.amount.toInt() })
        assertEquals("2026-12-07", timeline(Period.WEEK).single().label)
        assertEquals(2700, timeline(Period.WEEK).single().amount.toInt())
        assertEquals("2026-12", timeline(Period.MONTH).single().label)
    }

    @Test fun cumulativeTimelineStartsAtTheFilteredRangeAndKeepsCurrenciesSeparate() {
        val trips = listOf(honeymoon, weekend)
        val start = "2026-12-07"
        val end = "2026-12-11"
        val filtered = DashboardFilter(start = start, end = end).apply(expenses, trips.map { it.id }.toSet())
        val (jpy, usd) = spendingCharts(
            filtered, DashboardView.OVER_TIME, trips, sources,
            startDate = LocalDate.parse(start), endDate = LocalDate.parse(end),
        )
        assertEquals(start, jpy.bars.first().label)
        assertEquals(end, jpy.bars.last().label)
        assertEquals(listOf(0, 1200, 1200, 2700, 2700), runningSpendingTotals(jpy.bars).map { it.toInt() })
        assertEquals(listOf(5000, 5616, 5616, 5616, 5616), runningSpendingTotals(usd.bars).map { it.toInt() })
        assertEquals(usd.total, runningSpendingTotals(usd.bars).last())
    }

    @Test fun paymentBarsRetainSourceTypesAndUnspecifiedSpending() {
        val jpy = spendingCharts(expenses, DashboardView.PAYMENT, emptyList(), sources).first()
        assertEquals(listOf(PaymentSource.CASH, PaymentSource.CREDIT), jpy.bars.map { it.sourceType })
        val unspecified = spendingCharts(expenses, DashboardView.PAYMENT, emptyList(), sources).last()
            .bars.single { it.label == "Unspecified" }
        assertNull(unspecified.sourceType)
        assertNull(unspecified.sourceId)
        assertEquals(card.id, jpy.bars.single { it.label == card.name }.sourceId)
    }

    @Test fun timelineTicksUseRoundedMinorUnitsAndCoverTheLargestValue() {
        assertEquals(listOf(0, 1), timelineTicks(BigInteger.ONE).map { it.toInt() })
        assertEquals(listOf(0, 2000, 4000, 6000, 8000), timelineTicks(BigInteger.valueOf(6234)).map { it.toInt() })
        val peak = BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.TWO)
        val ticks = timelineTicks(peak)
        assertEquals(BigInteger.ZERO, ticks.first())
        assertTrue(ticks.last() >= peak)
        assertTrue(ticks.size <= 5)
    }

    @Test fun budgetProgressShowsOnlyMatchingCurrencyInTheBalance() {
        val plannedHoneymoon = honeymoon.copy(budgetMinor = 6000)
        val plannedWeekend = weekend.copy(budgetMinor = 3000)
        val (home, away) = budgetProgress(listOf(plannedHoneymoon, plannedWeekend), expenses)
        assertEquals(BigInteger.valueOf(6234), home.spent)
        assertEquals(BigInteger.valueOf(-234), home.remaining)
        assertEquals(BigInteger.valueOf(300), away.remaining)
        assertEquals(listOf("USD" to BigInteger.valueOf(616)), away.otherCurrencies)
        assertNull(budgetProgress(listOf(honeymoon), emptyList()).single().remaining)
    }

    @Test fun customCategoryNamesResolveInChartsAndReportsWithoutChangingTheCsvKey() {
        val category = CustomCategory("custom-example", "Train snacks", "train snacks", "FOOD")
        val entry = expenses[0].copy(category = category.id)
        val catalog = mapOf(category.id to category)
        val chart = categorySharesByTrip(listOf(entry), listOf(honeymoon), catalog).single().currencies.single()
        assertEquals(category.name, chart.bars.single().label)
        assertEquals(category.id, chart.bars.single().categoryKey)
        val report = TripReport(honeymoon, listOf(entry), sources, catalog)
        assertTrue(report.breakdown().contains(category.name))
        val csv = StringWriter().also(report::writeCsv).toString()
        CSVFormat.RFC4180.builder().setHeader().setSkipHeaderRecord(true).get().parse(csv.reader()).use {
            assertEquals(category.id, it.records.single()["category"])
        }
    }

    @Test fun categoryBudgetBalancesUseOnlyThatCategoryTripAndCurrency() {
        val plans = listOf(
            CategoryBudget(weekend.id, "shopping", 2000),
            CategoryBudget(honeymoon.id, "shopping", 1),
            CategoryBudget(weekend.id, "lodging", 900),
        )
        val rows = categoryBudgetProgress(weekend.copy(budgetMinor = 9999), expenses, plans, setOf("shopping", "lodging", "food_drink"))
        assertEquals(BigInteger.valueOf(500), rows.getValue("shopping").remaining)
        assertEquals(listOf("USD" to BigInteger.valueOf(616)), rows.getValue("shopping").otherCurrencies)
        assertEquals(BigInteger.valueOf(900), rows.getValue("lodging").remaining)
        assertNull(rows.getValue("food_drink").limit)
    }

    @Test fun fixedAndCalculatedBudgetPlansKeepAnExactAllocation() {
        val assignments = mapOf("transport" to 2500L, "lodging" to 3000L)
        val fixed = BudgetPlan(10000L, false, assignments)
        assertTrue(fixed.isValid)
        assertEquals(BigInteger.valueOf(4500), fixed.unassigned)
        assertTrue(!fixed.copy(fixedTotal = 5000L).isValid)
        assertTrue(!fixed.copy(fixedTotal = null).isValid)
        val calculated = fixed.copy(fromCategories = true)
        assertTrue(calculated.isValid)
        assertEquals(BigInteger.valueOf(5500), calculated.total)
        assertEquals(BigInteger.ZERO, calculated.unassigned)
        assertNull(calculated.copy(categories = emptyMap()).total)
    }

    @Test fun aBudgetKeepsItsCurrencyWhenTheExpenseDefaultChanges() {
        val trip = honeymoon.copy(defaultCurrency = "JPY", budgetCurrency = "USD", budgetFromCategories = true)
        val result = budgetProgress(listOf(trip), expenses, listOf(CategoryBudget(trip.id, "lodging", 7000))).single()
        assertEquals(BigInteger.valueOf(6234), result.spent)
        assertEquals(BigInteger.valueOf(7000), result.limit)
    }

    @Test fun csvRoundTripsTextAndPaymentDetailsWithIndependentParser() {
        val title = "Target, café \"près du port\""
        val description = "Gift\nTwo lines, with commas"
        val report = TripReport(
            honeymoon,
            listOf(
                expenses[1].copy(title = title, description = description),
                expenses[0].copy(paymentSourceId = null),
                expenses[0].copy(id = "cash", paymentSourceId = PaymentSource.CASH_ID),
            ),
            sources,
        )
        val csv = StringWriter().also(report::writeCsv).toString()
        CSVFormat.RFC4180.builder().setHeader().setSkipHeaderRecord(true).get().parse(csv.reader()).use { parsed ->
            assertEquals(TripReport.CSV_HEADER.split(","), parsed.headerNames)
            val (paid, unspecified, cash) = parsed.records
            assertEquals(honeymoon.name, paid["trip_name"])
            assertEquals("second", paid["expense_id"])
            assertEquals("2026-12-07", paid["expense_date"])
            assertEquals("50.00", paid["amount"])
            assertEquals(title, paid["title"])
            assertEquals(description, paid["description"])
            assertEquals(card.name, paid["payment_source_name"])
            assertEquals(card.id, paid["payment_source_id"])
            assertEquals("true", paid["digital_wallet"])
            assertTrue(parsed.headerNames.takeLast(4).all { unspecified[it].isEmpty() })
            assertEquals("false", cash["digital_wallet"])
        }
        assertEquals(TripReport.CSV_HEADER + "\r\n", StringWriter().also(report.copy(expenses = emptyList())::writeCsv).toString())
    }

    @Test fun csvOutputRejectsMissingStreamsAndPropagatesWriteFailure() {
        val report = TripReport(honeymoon, expenses, sources)
        assertThrows(IOException::class.java) { writeCsv(report) { null } }
        assertThrows(IOException::class.java) {
            writeCsv(report) {
                object : OutputStream() {
                    override fun write(value: Int) { throw IOException("Storage full") }
                }
            }
        }
    }

    @Test fun widgetSeriesUsesOneCurrencyAndStopsAtToday() {
        val trip = honeymoon.copy(defaultCurrency = "JPY", budgetCurrency = "USD")
        val history = expenses + expense("other-currency", trip, "2026-12-06", "JPY", 800)
        val plan = BudgetPlan(10000L, false, emptyMap())
        val chart = widgetSeries(trip, history, plan, null, LocalDate.parse("2026-12-06"))
        assertEquals("USD", chart.currency)
        assertEquals(listOf(BigInteger.valueOf(1234)), chart.amounts)
        assertEquals(BigInteger.valueOf(10000), chart.goal)
        val yen = widgetSeries(trip, history, plan, "JPY", LocalDate.parse("2026-12-10"))
        assertEquals(BigInteger.valueOf(800), yen.amounts.last())
        assertEquals(LocalDate.parse("2026-12-10"), yen.dates.last())
        assertNull(yen.goal)
    }

    @Test fun widgetTripOptionsKeepPinnedAndFollowingTripsSeparate() {
        val snapshot = TripData(trips = listOf(honeymoon, weekend), activeTripId = weekend.id)
        assertEquals(weekend, WidgetOptions().resolve(snapshot))
        assertEquals(honeymoon, WidgetOptions(trip = honeymoon.id).resolve(snapshot))
        assertNull(WidgetOptions(trip = "missing").resolve(snapshot))
    }

    @Test fun widgetDayRollsOverAtLocalMidnightAcrossDaylightSaving() {
        val zone = ZoneId.of("America/Denver")
        assertEquals(Instant.parse("2026-03-09T06:00:00Z"), nextWidgetDay(Instant.parse("2026-03-08T07:00:00Z"), zone))
        assertEquals(Instant.parse("2026-03-08T07:00:00Z"), nextWidgetDay(Instant.parse("2026-03-08T06:59:00Z"), zone))
    }

    private fun expense(
        id: String, trip: Trip, date: String, currency: String, amount: Long,
        source: String? = card.id, wallet: Boolean = false, category: String = "food_drink",
    ) = Expense(id, trip.id, date, category, "", amount, currency, "", source, wallet, 0)
}
