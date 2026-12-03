package com.lifetools.tripexpenses

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.math.BigInteger
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

internal data class WidgetRoute(
    val destination: String,
    val tripId: String?,
    val expenseId: String?,
    val currency: String?,
    val category: String?,
    val requestId: String = UUID.randomUUID().toString(),
) {
    companion object {
        const val ADD = "add"
        const val EDIT = "edit"
        const val EXPENSES = "expenses"
        const val BUDGET = "budget"
        const val CHART = "chart"
        const val CATEGORY = "category"
        val dashboardDestinations = setOf(BUDGET, CHART, CATEGORY)

        fun from(intent: Intent): WidgetRoute? {
            if (intent.action != "com.lifetools.tripexpenses.OPEN_WIDGET") return null
            val destination = intent.data?.lastPathSegment ?: return null
            if (destination !in dashboardDestinations && destination !in setOf(ADD, EDIT, EXPENSES)) return null
            return WidgetRoute(
                destination, intent.getStringExtra("trip"), intent.getStringExtra("expense"),
                intent.getStringExtra("currency")?.takeIf { code -> Money.currencies.any { it.currencyCode == code } },
                intent.getStringExtra("category"),
            )
        }

        fun intent(
            context: Context, widgetId: Int, destination: String, trip: String? = null,
            expense: String? = null, currency: String? = null, category: String? = null,
        ): Intent = Intent(context, MainActivity::class.java)
            .setAction("com.lifetools.tripexpenses.OPEN_WIDGET")
            // Distinct identities prevent launcher PendingIntents from sharing stale widget extras.
            .setData(Uri.Builder().scheme("tripwidget").authority(context.packageName)
                .appendPath(widgetId.toString()).appendPath(trip.orEmpty()).appendPath(expense.orEmpty())
                .appendPath(currency.orEmpty()).appendPath(category.orEmpty()).appendPath(destination).build())
            .putExtra("trip", trip).putExtra("expense", expense).putExtra("currency", currency).putExtra("category", category)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

internal data class WidgetOptions(val trip: String? = null, val currency: String? = null, val category: String? = null) {
    fun resolve(data: TripData): Trip? = if (trip == null) data.activeTrip else data.trips.firstOrNull { it.id == trip }

    fun persist(context: Context, id: Int) {
        preferences(context).edit()
            .putString("$id.trip", trip).putString("$id.currency", currency).putString("$id.category", category).apply()
    }

    companion object {
        private fun preferences(context: Context) = context.getSharedPreferences("trip_widgets", Context.MODE_PRIVATE)
        fun load(context: Context, id: Int): WidgetOptions = preferences(context).let {
            WidgetOptions(it.getString("$id.trip", null), it.getString("$id.currency", null), it.getString("$id.category", null))
        }
        fun delete(context: Context, id: Int) {
            preferences(context).edit().remove("$id.trip").remove("$id.currency").remove("$id.category").apply()
        }
    }
}

internal data class WidgetSeries(
    val currency: String, val dates: List<LocalDate>, val amounts: List<BigInteger>, val goal: BigInteger?,
)

internal fun widgetSeries(
    trip: Trip, expenses: List<Expense>, plan: BudgetPlan, chosen: String?, today: LocalDate,
): WidgetSeries {
    val history = expenses.filter { it.tripId == trip.id && it.date <= today.toString() }
    val currencies = history.map { it.currency }.toSortedSet()
    val code = chosen ?: when {
        plan.total != null -> trip.planCurrency
        trip.defaultCurrency in currencies -> trip.defaultCurrency
        else -> currencies.firstOrNull() ?: trip.defaultCurrency
    }
    val bars = spendingCharts(
        history.filter { it.currency == code }, DashboardView.OVER_TIME, listOf(trip), emptyMap(), endDate = today,
    ).firstOrNull()?.bars.orEmpty()
    return WidgetSeries(
        code, bars.map { LocalDate.parse(it.label) }, runningSpendingTotals(bars),
        plan.total.takeIf { code == trip.planCurrency },
    )
}

internal suspend fun readWidgetData(context: Context): TripData {
    val store = TripStore(context)
    return try { store.snapshot() } finally { store.close() }
}

internal fun nextWidgetDay(now: Instant, zone: ZoneId): Instant =
    now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
