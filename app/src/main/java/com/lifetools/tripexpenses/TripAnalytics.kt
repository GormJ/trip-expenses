package com.lifetools.tripexpenses

import java.io.Writer
import java.math.BigDecimal
import java.math.BigInteger
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Currency
import java.util.Locale

enum class Category(val key: String, val label: String) {
    FOOD("food_drink", "Food & drink"),
    LODGING("lodging", "Lodging"),
    TRANSPORT("transport", "Transport"),
    ACTIVITIES("activities", "Activities"),
    SHOPPING("shopping", "Shopping"),
    OTHER("other", "Other");

    companion object {
        fun fromKey(key: String) = entries.firstOrNull { it.key == key }
        fun label(key: String) = fromKey(key)?.label ?: key
    }
}

object Money {
    val currencies: List<Currency> by lazy {
        Currency.getAvailableCurrencies().filter { it.defaultFractionDigits >= 0 }
            .sortedBy { it.currencyCode }
    }

    fun defaultCurrency(): String =
        runCatching { Currency.getInstance(Locale.getDefault()).currencyCode }
            .getOrDefault("USD").takeIf { code -> currencies.any { it.currencyCode == code } } ?: "USD"

    private fun digits(currency: String) = Currency.getInstance(currency).defaultFractionDigits

    // Keep money in integer minor units and reject extra decimal places instead of rounding an expense.
    fun parse(input: String, currency: String, locale: Locale = Locale.getDefault()): Long? {
        val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        val normalized = input.trim().map { character ->
            when {
                character == separator -> '.'
                character.isDigit() -> character.digitToInt().digitToChar()
                else -> character
            }
        }.joinToString("")
        if (!normalized.matches(Regex("[0-9]+(\\.[0-9]+)?|\\.[0-9]+"))) return null
        val amount = normalized.toBigDecimalOrNull() ?: return null
        if (amount.scale() > digits(currency)) return null
        return runCatching { amount.movePointRight(digits(currency)).longValueExact() }
            .getOrNull()?.takeIf { it > 0 }
    }

    fun decimal(amount: Long, currency: String): String =
        BigDecimal.valueOf(amount, digits(currency)).toPlainString()

    fun input(amount: Long, currency: String, locale: Locale = Locale.getDefault()): String =
        decimal(amount, currency).replace('.', DecimalFormatSymbols.getInstance(locale).decimalSeparator)

    fun display(amount: Long, currency: String): String = display(BigInteger.valueOf(amount), currency)

    fun display(amount: BigInteger, currency: String): String = "${displayNumber(amount, currency)} $currency"

    fun displayNumber(amount: BigInteger, currency: String): String {
        val precision = digits(currency)
        val formatter = NumberFormat.getNumberInstance().apply {
            minimumFractionDigits = precision
            maximumFractionDigits = precision
        }
        return formatter.format(BigDecimal(amount, precision))
    }
}

enum class DashboardView(val label: String) {
    CATEGORIES("Categories"), CATEGORY_SHARE("Category share"),
    OVER_TIME("Over time"), BY_TRIP("By trip"), PAYMENT("Payment sources"), BUDGET("Budget"),
}

enum class Period(val label: String) {
    DAY("Daily"), WEEK("Weekly"), MONTH("Monthly");

    fun start(date: LocalDate): LocalDate = when (this) {
        DAY -> date
        WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        MONTH -> date.withDayOfMonth(1)
    }

    fun next(date: LocalDate): LocalDate = when (this) {
        DAY -> date.plusDays(1)
        WEEK -> date.plusWeeks(1)
        MONTH -> date.plusMonths(1)
    }
}

data class DashboardFilter(
    val start: String? = null,
    val end: String? = null,
    val category: String? = null,
    val currency: String? = null,
    val source: String? = null,
    val owner: String? = null,
) {
    val count get() = listOf(start, end, category, currency, source, owner).count { it != null }

    fun apply(
        expenses: List<Expense>,
        tripIds: Set<String>,
        sources: Map<String, PaymentSource> = emptyMap(),
    ): List<Expense> = expenses.filter { expense ->
        expense.tripId in tripIds &&
            (start == null || expense.date >= start) &&
            (end == null || expense.date <= end) &&
            (category == null || expense.category == category) &&
            (currency == null || expense.currency == currency) &&
            (source == null || (expense.paymentSourceId ?: UNSPECIFIED) == source) &&
            (owner == null || (sources[expense.paymentSourceId]?.ownerKey ?: UNASSIGNED_OWNER) == owner)
    }

    companion object {
        const val UNSPECIFIED = "unspecified"
        const val UNASSIGNED_OWNER = "\n"
    }
}

data class SpendingBar(
    val label: String,
    val amount: BigInteger,
    val categoryKey: String? = null,
    val sourceType: String? = null,
    val sourceId: String? = null,
)
data class CurrencyChart(val code: String, val total: BigInteger, val bars: List<SpendingBar>)
data class TripCategoryShares(val trip: Trip, val currencies: List<CurrencyChart>)

data class CardUse(val name: String, val physical: Int, val wallet: Int) {
    val total get() = physical + wallet
    val walletRatio get() = if (total == 0) 0f else wallet.toFloat() / total
}

private fun List<Expense>.sumMinor(): BigInteger = fold(BigInteger.ZERO) { total, expense ->
    total + BigInteger.valueOf(expense.amountMinor)
}

internal fun currencyTotals(expenses: List<Expense>): List<Pair<String, BigInteger>> =
    expenses.groupBy { it.currency }.toSortedMap().map { (currency, entries) ->
        currency to entries.sumMinor()
    }

internal data class BudgetPlan(
    val fixedTotal: Long?,
    val fromCategories: Boolean,
    val categories: Map<String, Long>,
) {
    val allocated = categories.values.fold(BigInteger.ZERO) { sum, amount -> sum + BigInteger.valueOf(amount) }
    val total = if (fromCategories) allocated.takeIf { categories.isNotEmpty() } else fixedTotal?.let(BigInteger::valueOf)
    val unassigned = total?.subtract(allocated)
    val isValid get() = categories.values.all { it > 0 } &&
        (fromCategories || (fixedTotal == null && categories.isEmpty()) ||
            (fixedTotal != null && fixedTotal > 0 && unassigned?.signum() != -1))
}

internal fun Trip.budgetPlan(allocations: List<CategoryBudget>): BudgetPlan = BudgetPlan(
    budgetMinor, budgetFromCategories, allocations.filter { it.tripId == id }.associate { it.categoryKey to it.amountMinor },
)

internal data class BudgetProgress(
    val trip: Trip,
    val spent: BigInteger,
    val otherCurrencies: List<Pair<String, BigInteger>>,
    val limit: BigInteger?,
    val unassigned: BigInteger? = null,
) {
    val remaining get() = limit?.subtract(spent)
}

internal fun budgetProgress(
    trips: List<Trip>, expenses: List<Expense>, allocations: List<CategoryBudget> = emptyList(),
): List<BudgetProgress> {
    val byTrip = expenses.groupBy { it.tripId }
    val plans = allocations.groupBy { it.tripId }
    return trips.map { trip ->
        val plan = trip.budgetPlan(plans[trip.id].orEmpty())
        budgetProgressFor(trip, byTrip[trip.id].orEmpty(), plan.total)
            .copy(unassigned = plan.unassigned.takeUnless { plan.fromCategories })
    }
}

internal fun categoryBudgetProgress(
    trip: Trip,
    expenses: List<Expense>,
    budgets: List<CategoryBudget>,
    categories: Set<String>,
): Map<String, BudgetProgress> {
    val spendingByCategory = expenses.filter { it.tripId == trip.id }.groupBy { it.category }
    val planned = budgets.filter { it.tripId == trip.id }.associateBy { it.categoryKey }
    return categories.associateWith { key ->
        budgetProgressFor(trip, spendingByCategory[key].orEmpty(), planned[key]?.amountMinor?.let(BigInteger::valueOf))
    }
}

private fun budgetProgressFor(trip: Trip, expenses: List<Expense>, budget: BigInteger?): BudgetProgress {
    val totals = currencyTotals(expenses)
    return BudgetProgress(
        trip,
        totals.firstOrNull { it.first == trip.planCurrency }?.second ?: BigInteger.ZERO,
        totals.filter { it.first != trip.planCurrency },
        budget,
    )
}

fun spendingCharts(
    expenses: List<Expense>,
    view: DashboardView,
    trips: List<Trip>,
    sources: Map<String, PaymentSource>,
    period: Period = Period.DAY,
    startDate: LocalDate? = null,
    endDate: LocalDate? = null,
    categories: Map<String, CustomCategory> = emptyMap(),
): List<CurrencyChart> = expenses.groupBy { it.currency }.toSortedMap().map { (currency, items) ->
    val bars = when (view) {
        DashboardView.CATEGORIES, DashboardView.CATEGORY_SHARE -> items.groupBy { it.category }.map { (category, entries) ->
            SpendingBar(categories[category]?.name ?: Category.label(category), entries.sumMinor(), category)
        }.sortedByDescending { it.amount }
        DashboardView.PAYMENT -> items.groupBy { it.paymentSourceId }.map { (id, entries) ->
            val source = sources[id]
            SpendingBar(source?.name ?: "Unspecified", entries.sumMinor(), sourceType = source?.type, sourceId = id)
        }.sortedByDescending { it.amount }
        DashboardView.BY_TRIP -> {
            val byTrip = items.groupBy { it.tripId }
            trips.map { trip -> SpendingBar(trip.name, byTrip[trip.id].orEmpty().sumMinor()) }
        }
        DashboardView.OVER_TIME -> timeBars(items, period, startDate, endDate)
        DashboardView.BUDGET -> emptyList()
    }
    CurrencyChart(currency, items.sumMinor(), bars)
}

fun categorySharesByTrip(
    expenses: List<Expense>, trips: List<Trip>, categories: Map<String, CustomCategory> = emptyMap(),
): List<TripCategoryShares> {
    // Inputs have already passed the dashboard filters. Each trip and currency supplies its own pie denominator.
    val expensesByTrip = expenses.groupBy { it.tripId }
    return trips.map { trip ->
        TripCategoryShares(
            trip,
            spendingCharts(
                expensesByTrip[trip.id].orEmpty(), DashboardView.CATEGORY_SHARE, emptyList(), emptyMap(), categories = categories,
            ),
        )
    }
}

fun spendingFraction(amount: BigInteger, total: BigInteger): Double =
    if (total.signum() == 0) 0.0 else amount.toDouble() / total.toDouble()

internal fun runningSpendingTotals(bars: List<SpendingBar>): List<BigInteger> {
    var total = BigInteger.ZERO
    return bars.map { bar ->
        total += bar.amount
        total
    }
}

/** Ascending tick amounts in minor units, starting at zero and covering the chart peak. */
internal fun timelineTicks(peak: BigInteger): List<BigInteger> {
    if (peak <= BigInteger.ONE) return listOf(BigInteger.ZERO, BigInteger.ONE)
    val target = (peak + BigInteger.valueOf(3)) / BigInteger.valueOf(4)
    val magnitude = BigInteger.TEN.pow(target.toString().length - 1)
    val step = listOf(1L, 2L, 5L, 10L).map { magnitude * BigInteger.valueOf(it) }.first { it >= target }
    val intervals = ((peak + step - BigInteger.ONE) / step).toInt()
    return (0..intervals).map { step * BigInteger.valueOf(it.toLong()) }
}

private fun timeBars(
    expenses: List<Expense>,
    period: Period,
    startDate: LocalDate?,
    endDate: LocalDate?,
): List<SpendingBar> {
    val buckets = expenses.groupBy { period.start(LocalDate.parse(it.date)) }.toSortedMap()
    val first = minOf(startDate?.let(period::start) ?: buckets.firstKey(), buckets.firstKey())
    val last = maxOf(endDate?.let(period::start) ?: buckets.lastKey(), buckets.lastKey())
    val bucketDates = generateSequence(first, period::next).takeWhile { it <= last }.take(401).toList()
    // Sparse dates stay readable on very long histories and the selected period is preserved.
    val dates = if (bucketDates.size > 400) (buckets.keys + first + last).toSortedSet() else bucketDates
    return dates.map { date ->
        val label = if (period == Period.MONTH) date.toString().take(7) else date.toString()
        SpendingBar(label, buckets[date].orEmpty().sumMinor())
    }
}

fun cardUsage(expenses: List<Expense>, sources: Map<String, PaymentSource>): List<CardUse> =
    expenses.filter { sources[it.paymentSourceId]?.isCard == true }
        .groupBy { it.paymentSourceId }
        .map { (id, items) ->
            val wallet = items.count { it.digitalWallet }
            CardUse(sources.getValue(checkNotNull(id)).name, items.size - wallet, wallet)
        }.sortedBy { it.name.lowercase(Locale.ROOT) }

data class TripReport(
    val trip: Trip,
    val expenses: List<Expense>,
    val sources: Map<String, PaymentSource>,
    val categories: Map<String, CustomCategory> = emptyMap(),
) {
    fun writeCsv(writer: Writer) {
        writer.appendLine(CSV_HEADER, "\r\n")
        for (expense in expenses) {
            val source = sources[expense.paymentSourceId]
            val fields = listOf(
                trip.id, trip.name, expense.id, expense.date, expense.category, expense.title,
                Money.decimal(expense.amountMinor, expense.currency), expense.currency, expense.description,
                source?.id.orEmpty(), source?.type.orEmpty(), source?.name.orEmpty(),
                source?.let { (it.supportsWallet && expense.digitalWallet).toString() }.orEmpty(),
            )
            writer.appendLine(fields.joinToString(",") { csvCell(it) }, "\r\n")
        }
    }

    fun breakdown(): String = buildString {
        appendLine(trip.name)
        appendLine("${expenses.size} " + if (expenses.size == 1) "expense" else "expenses")
        val categoryCharts = spendingCharts(expenses, DashboardView.CATEGORIES, listOf(trip), sources, categories = categories)
        val payments = spendingCharts(expenses, DashboardView.PAYMENT, listOf(trip), sources).associateBy { it.code }
        for (chart in categoryCharts) {
            appendLine()
            appendLine(Money.display(chart.total, chart.code))
            chart.bars.forEach { appendLine("${it.label} · ${Money.display(it.amount, chart.code)}") }
            appendLine()
            appendLine("Payment sources")
            payments.getValue(chart.code).bars.forEach {
                appendLine("${it.label} · ${Money.display(it.amount, chart.code)}")
            }
        }
        val cardUses = cardUsage(expenses, sources)
        if (cardUses.isNotEmpty()) {
            appendLine()
            appendLine("Card use")
            cardUses.forEach { appendLine("${it.name} · ${it.physical} physical / ${it.wallet} digital wallet") }
        }
    }.trimEnd()

    companion object {
        const val CSV_HEADER = "trip_id,trip_name,expense_id,expense_date,category,title,amount,currency," +
            "description,payment_source_id,payment_source_type,payment_source_name,digital_wallet"

        private fun csvCell(value: String): String =
            if (value.any { it == ',' || it == '"' || it == '\r' || it == '\n' }) {
                "\"${value.replace("\"", "\"\"")}\""
            } else value

        private fun Writer.appendLine(value: String, separator: String) {
            write(value)
            write(separator)
        }
    }
}
