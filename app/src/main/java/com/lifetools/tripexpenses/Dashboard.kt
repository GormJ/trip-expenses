package com.lifetools.tripexpenses

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.math.BigInteger
import java.text.NumberFormat
import java.time.LocalDate

private val filterSaver = listSaver<DashboardFilter, String>(
    save = { listOf(it.start, it.end, it.category, it.currency, it.source, it.owner).map { value -> value.orEmpty() } },
    restore = { values ->
        val (start, end, category, currency, source) = values.map { it.ifEmpty { null } }
        DashboardFilter(start, end, category, currency, source, values.getOrNull(5)?.ifEmpty { null })
    },
)
private val tripIdsSaver = listSaver<List<String>, String>(save = { it }, restore = { it.toList() })

@Composable
internal fun DashboardScreen(
    data: TripData,
    currentTrip: Trip,
    padding: PaddingValues,
    useMultiColorBars: Boolean,
    busy: Boolean,
    openExpense: (Expense) -> Unit,
    openTripSettings: (String, Boolean, String?) -> Unit,
    widgetView: String? = null,
    widgetCurrency: String? = null,
    widgetCategory: String? = null,
    activePage: Boolean = true,
) {
    var allTrips by rememberSaveable(currentTrip.id) { mutableStateOf(false) }
    var tripIds by rememberSaveable(currentTrip.id, stateSaver = tripIdsSaver) { mutableStateOf(listOf(currentTrip.id)) }
    val widgetTimeline = widgetView == WidgetRoute.CHART
    var viewName by rememberSaveable(currentTrip.id) {
        mutableStateOf(when {
            widgetTimeline -> DashboardView.OVER_TIME.name
            widgetView != null -> DashboardView.BUDGET.name
            else -> DashboardView.CATEGORIES.name
        })
    }
    var periodName by rememberSaveable(currentTrip.id) { mutableStateOf(Period.DAY.name) }
    var showCumulative by rememberSaveable(currentTrip.id) { mutableStateOf(widgetTimeline) }
    var combineShares by rememberSaveable(currentTrip.id) { mutableStateOf(false) }
    var filter by rememberSaveable(currentTrip.id, stateSaver = filterSaver) {
        mutableStateOf(if (widgetTimeline) DashboardFilter(end = LocalDate.now().toString(), currency = widgetCurrency) else DashboardFilter())
    }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var drillKind by rememberSaveable(currentTrip.id) { mutableStateOf<String?>(null) }
    var drillKey by rememberSaveable(currentTrip.id) { mutableStateOf<String?>(null) }
    var drillCurrency by rememberSaveable(currentTrip.id) { mutableStateOf<String?>(null) }
    var categoryBudgetTripId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCategoryBudgets by rememberSaveable { mutableStateOf(widgetCategory != null) }
    var budgetCategoryFilter by rememberSaveable { mutableStateOf(widgetCategory ?: BUDGETED_CATEGORIES) }
    val listState = rememberLazyListState()
    val view = DashboardView.valueOf(viewName)
    val period = Period.valueOf(periodName)
    val trips = remember(data.trips, allTrips, tripIds) {
        data.trips.filter { allTrips || it.id in tripIds }
    }
    val selectedIds = remember(trips) { trips.map { it.id }.toSet() }
    val sources = remember(data.sources) { data.sourcesById }
    val categories = remember(data.customCategories) { data.categoriesById }
    val filtered = remember(data.expenses, filter, selectedIds, sources) {
        filter.apply(data.expenses, selectedIds, sources)
    }
    var timelineSelection by remember(filtered, view, period) { mutableStateOf<Pair<String, String>?>(null) }
    val summaryExpenses = remember(view, data.expenses, selectedIds, filtered) {
        if (view == DashboardView.BUDGET) data.expenses.filter { it.tripId in selectedIds } else filtered
    }
    val totals = remember(summaryExpenses) { currencyTotals(summaryExpenses) }
    val budgets = remember(view, trips, summaryExpenses, data.categoryBudgets) {
        if (view == DashboardView.BUDGET) budgetProgress(trips, summaryExpenses, data.categoryBudgets) else emptyList()
    }
    val budgetCategories = remember(data.customCategories, data.categoryOrder) { categoryChoices(data.customCategories, data.categoryOrder) }
    val budgetCategoryRows = remember(view, showCategoryBudgets, trips, summaryExpenses, data.categoryBudgets, budgetCategoryFilter) {
        if (view != DashboardView.BUDGET || !showCategoryBudgets) emptyMap()
        else {
            val spendingByTrip = summaryExpenses.groupBy { it.tripId }
            val budgetsByTrip = data.categoryBudgets.groupBy { it.tripId }
            trips.associate { trip ->
                val tripExpenses = spendingByTrip[trip.id].orEmpty()
                val planned = budgetsByTrip[trip.id].orEmpty()
                val keys = when (budgetCategoryFilter) {
                    BUDGETED_CATEGORIES -> planned.map { it.categoryKey }.toSet()
                    ACTIVE_CATEGORIES -> (planned.map { it.categoryKey } + tripExpenses.map { it.category }).toSet()
                    else -> setOf(budgetCategoryFilter)
                }
                trip.id to categoryBudgetProgress(trip, tripExpenses, planned, keys)
            }
        }
    }
    val charts = remember(filtered, view, trips, sources, period, filter.start, filter.end, categories) {
        if (view == DashboardView.CATEGORY_SHARE || view == DashboardView.BUDGET) emptyList()
        else spendingCharts(
            filtered, view, trips, sources, period,
            startDate = filter.start?.let(LocalDate::parse),
            endDate = filter.end?.let(LocalDate::parse),
            categories = categories,
        )
    }
    val separatingShares = view == DashboardView.CATEGORY_SHARE && !combineShares
    val categoryShares = remember(filtered, trips, separatingShares, categories) {
        if (separatingShares) categorySharesByTrip(filtered, trips, categories) else emptyList()
    }
    val combiningShares = view == DashboardView.CATEGORY_SHARE && combineShares
    val combinedShares = remember(filtered, combiningShares, categories) {
        if (combiningShares) spendingCharts(filtered, DashboardView.CATEGORY_SHARE, emptyList(), emptyMap(), categories = categories)
        else emptyList()
    }
    val cards = remember(filtered, sources, view) {
        if (view == DashboardView.PAYMENT) cardUsage(filtered, sources) else emptyList()
    }
    val scope = when {
        allTrips -> "All trips"
        trips.size == 1 -> trips.first().name
        else -> "${trips.size} selected trips"
    }
    val activeDrillKey = drillKey
    val currency = drillCurrency
    if (activeDrillKey != null && currency != null && drillKind != null) {
        val byCategory = drillKind == DashboardView.CATEGORIES.name
        val matching = remember(filtered, activeDrillKey, currency, byCategory) {
            filtered.filter { expense ->
                expense.currency == currency && if (byCategory) expense.category == activeDrillKey
                else (expense.paymentSourceId ?: DashboardFilter.UNSPECIFIED) == activeDrillKey
            }
        }
        val name = if (byCategory) categories[activeDrillKey]?.name ?: Category.label(activeDrillKey)
        else sources[activeDrillKey]?.name ?: "Unspecified"
        SpendingExpenseList(
            name, currency, matching, byCategory, activeDrillKey, categories, trips, sources, padding,
            activePage,
            close = { drillKind = null; drillKey = null; drillCurrency = null }, openExpense = openExpense,
        )
        return
    }
    fun openDrill(kind: DashboardView, key: String, currency: String) {
        drillKind = kind.name
        drillKey = key
        drillCurrency = currency
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding).testTag("dashboard"),
        state = listState,
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 94.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "spending-summary") {
            LedgerSummary(
                "Spending dashboard", totals, summaryExpenses.size, compact = true,
                editTrip = if (busy) null else ({
                    val singleTrip = trips.singleOrNull()
                    if (singleTrip != null) openTripSettings(singleTrip.id, false, null)
                    else dialog = "edit-dashboard-trip"
                }),
            )
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChoiceField("Trips", scope, modifier = Modifier.weight(1f)) { dialog = "trips" }
                if (view != DashboardView.BUDGET) FilledTonalButton(
                    onClick = { dialog = "filters" },
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        LedgerGlyph(R.drawable.ic_filters, 17.dp)
                        Text(if (filter.count == 0) "Filters" else "Filters (${filter.count})")
                    }
                }
            }
        }
        item {
            Column {
                val moreRoomForLabels = LocalDensity.current.fontScale > 1.25f ||
                    LocalConfiguration.current.screenWidthDp < 360
                val rows = if (moreRoomForLabels) dashboardViewRowsForLargeText else dashboardViewRows
                for (options in rows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        options.forEach { option ->
                            FilterChip(
                                selected = view == option, onClick = { viewName = option.name },
                                label = { Text(option.label) },
                                shape = MaterialTheme.shapes.large,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                modifier = Modifier.weight(if (option == DashboardView.PAYMENT) 1.4f else 1f),
                            )
                        }
                    }
                }
                if (view == DashboardView.OVER_TIME) {
                    ChoiceField("Group by", period.label) { dialog = "period" }
                    FilterChip(
                        selected = showCumulative, onClick = { showCumulative = !showCumulative },
                        label = { Text("Cumulative spending") },
                    )
                }
            }
        }
        if (view == DashboardView.CATEGORY_SHARE) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = !combineShares, onClick = { combineShares = false },
                        label = { Text("Separate pies") }, modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = combineShares, onClick = { combineShares = true },
                        label = { Text("Combined pie") }, modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (view == DashboardView.BUDGET) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !showCategoryBudgets, onClick = { showCategoryBudgets = false },
                            label = { Text("Overview") }, modifier = Modifier.weight(1f),
                        )
                        FilterChip(
                            selected = showCategoryBudgets, onClick = { showCategoryBudgets = true },
                            label = { Text("By category") }, modifier = Modifier.weight(1f),
                        )
                    }
                    if (showCategoryBudgets) {
                        val label = when (budgetCategoryFilter) {
                            BUDGETED_CATEGORIES -> "Budgeted only"
                            ACTIVE_CATEGORIES -> "With spending or a budget"
                            else -> categories[budgetCategoryFilter]?.name ?: Category.label(budgetCategoryFilter)
                        }
                        ChoiceField("Category filter", label) { dialog = "category-budget-filter" }
                    } else {
                        Text(
                            "Budgets compare all expenses for each selected trip.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 3.dp),
                        )
                    }
                }
            }
            if (showCategoryBudgets) {
                for (trip in trips) {
                    item(key = "category-budget-heading-${trip.id}") {
                        Column(Modifier.padding(horizontal = 3.dp)) {
                            Text(trip.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                            TextButton(onClick = { categoryBudgetTripId = trip.id }, enabled = !busy) {
                                Text("Add category budget")
                            }
                        }
                    }
                    val rows = budgetCategoryRows[trip.id].orEmpty().toList().sortedBy { (key, _) ->
                        categories[key]?.name ?: Category.label(key)
                    }
                    if (rows.isEmpty()) item { Text("No categories match this filter.", Modifier.padding(horizontal = 3.dp)) }
                    items(rows, key = { (key, _) -> "category-budget-${trip.id}-$key" }) { (key, progress) ->
                        BudgetCard(progress, busy, categoryKey = key, customCategory = categories[key]) {
                            openTripSettings(trip.id, true, key)
                        }
                    }
                }
            } else {
                items(budgets, key = { it.trip.id }) { budget ->
                    BudgetCard(budget, busy) { openTripSettings(budget.trip.id, true, null) }
                }
            }
        } else if (filtered.isEmpty()) {
            item {
                Text(
                    if (filter.count == 0) "No expenses for the selected trips yet." else "No expenses match these filters.",
                    modifier = Modifier.padding(vertical = 14.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        if (view == DashboardView.CATEGORY_SHARE && filtered.isNotEmpty()) {
            item {
                Column(Modifier.padding(start = 3.dp, top = 5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        if (combineShares) "Share of combined spending" else "Share of each trip",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        if (filter.count == 0) "Percent of spending in each currency."
                        else "Percent of filtered spending in each currency.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(combinedShares, key = { it.code }) { chart ->
                val title = when {
                    allTrips -> "All trips combined"
                    trips.size > 1 -> "${trips.size} trips combined"
                    else -> scope
                }
                TripShareCard(title, chart, categories)
            }
            items(categoryShares, key = { it.trip.id }) { group ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (group.currencies.isEmpty()) {
                        ChartSurface {
                            Text(group.trip.name, style = MaterialTheme.typography.titleMedium)
                            Text("No matching expenses", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    for (chart in group.currencies) key(chart.code) { TripShareCard(group.trip.name, chart, categories) }
                }
            }
        }
        for (chart in charts) {
            val sectionTitle = when (view) {
                DashboardView.CATEGORIES -> "Category breakdown"
                DashboardView.CATEGORY_SHARE -> "Share of each trip"
                DashboardView.OVER_TIME -> "Spending over time"
                DashboardView.BY_TRIP -> "Trip totals"
                DashboardView.PAYMENT -> "Spending by source"
                DashboardView.BUDGET -> "Budget"
            }
            item(key = "heading-${chart.code}") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, top = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        sectionTitle, modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(chart.code, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when (view) {
                DashboardView.CATEGORIES -> item(key = "categories-${chart.code}") {
                    CategoryBreakdown(chart, useMultiColorBars, categories) { selectedCategory ->
                        openDrill(DashboardView.CATEGORIES, selectedCategory, chart.code)
                    }
                }
                DashboardView.CATEGORY_SHARE, DashboardView.BUDGET -> Unit
                DashboardView.BY_TRIP -> item(key = "compare-${chart.code}") {
                    ChartSurface { TripComparison(chart) }
                }
                DashboardView.OVER_TIME -> {
                    val cumulative = if (showCumulative) runningSpendingTotals(chart.bars) else emptyList()
                    val selectedPeriod = timelineSelection?.takeIf { it.first == chart.code }?.second
                    fun selectPeriod(label: String) {
                        val target = chart.code to label
                        timelineSelection = target.takeUnless { timelineSelection == it }
                    }
                    item(key = "plot-${chart.code}") {
                        ChartSurface {
                            Timeline(chart, period, cumulative, selectedPeriod) { selectPeriod(it) }
                        }
                    }
                    items(chart.bars.size) { index ->
                        val bar = chart.bars[index]
                        val selected = selectedPeriod == bar.label
                        val shape = MaterialTheme.shapes.medium
                        Column(
                            Modifier.fillMaxWidth().clip(shape)
                                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                .selectable(selected, onClick = { selectPeriod(bar.label) }, role = Role.Button)
                                .heightIn(min = 48.dp).padding(horizontal = 7.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                        ) {
                            AmountRow(periodLabel(bar.label, period), Money.display(bar.amount, chart.code))
                            cumulative.getOrNull(index)?.let {
                                AmountRow("Cumulative", Money.display(it, chart.code))
                            }
                        }
                    }
                }
                DashboardView.PAYMENT -> {
                    val chartMax = chart.bars.maxOf { it.amount }
                    items(chart.bars) { bar ->
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                                .clickable(role = Role.Button) {
                                    openDrill(DashboardView.PAYMENT, bar.sourceId ?: DashboardFilter.UNSPECIFIED, chart.code)
                                }.heightIn(min = 48.dp).padding(horizontal = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                AmountRow(bar.label, Money.display(bar.amount, chart.code))
                                Meter(
                                    chartFraction(bar.amount, chartMax),
                                    color = if (useMultiColorBars) paymentSourceAccent(bar.sourceType)
                                    else MaterialTheme.colorScheme.primary,
                                )
                            }
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        if (view == DashboardView.PAYMENT && filtered.isNotEmpty()) {
            item {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Card use", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (cards.isEmpty()) "No card payments match." else "Transaction counts per card",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(cards) { card -> CardUsageRow(card) }
        }
    }

    trips.firstOrNull { it.id == categoryBudgetTripId }?.let { editable ->
        ChoiceDialog("Choose a budget category", budgetCategories, null, { categoryBudgetTripId = null }) {
            categoryBudgetTripId = null
            openTripSettings(editable.id, true, it)
        }
    }
    when (dialog) {
        "trips" -> DashboardTripPicker(data.trips, allTrips, tripIds, { dialog = null }) { all, ids ->
            allTrips = all
            tripIds = ids
            dialog = null
        }
        "filters" -> FilterEditor(filter, data, selectedIds, { dialog = null }) {
            filter = it
            dialog = null
        }
        "edit-dashboard-trip" -> ChoiceDialog(
            "Choose a trip to edit", trips.map { Choice(it.id, it.name, it.defaultCurrency) }, null, { dialog = null },
        ) {
            dialog = null
            openTripSettings(it, false, null)
        }
        "period" -> ChoiceDialog(
            "Group spending", Period.entries.map { Choice(it.name, it.label) }, periodName, { dialog = null },
        ) { periodName = it; dialog = null }
        "category-budget-filter" -> ChoiceDialog(
            "Filter category budgets",
            listOf(
                Choice(BUDGETED_CATEGORIES, "Budgeted only"),
                Choice(ACTIVE_CATEGORIES, "With spending or a budget"),
            ) + budgetCategories,
            budgetCategoryFilter, { dialog = null },
        ) { budgetCategoryFilter = it; dialog = null }
    }
}

private const val BUDGETED_CATEGORIES = "budgeted-only"
private const val ACTIVE_CATEGORIES = "active-categories"

private val dashboardViewRows = listOf(
    listOf(DashboardView.CATEGORIES, DashboardView.CATEGORY_SHARE),
    listOf(DashboardView.OVER_TIME, DashboardView.BY_TRIP),
    listOf(DashboardView.PAYMENT, DashboardView.BUDGET),
)

private val dashboardViewRowsForLargeText = listOf(
    listOf(DashboardView.CATEGORIES, DashboardView.CATEGORY_SHARE),
    listOf(DashboardView.OVER_TIME, DashboardView.BY_TRIP),
    listOf(DashboardView.PAYMENT),
    listOf(DashboardView.BUDGET),
)

@Composable
private fun ChartSurface(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}

@Composable
private fun CategoryBreakdown(
    chart: CurrencyChart, useMultiColorBars: Boolean, categories: Map<String, CustomCategory>,
    openCategory: (String) -> Unit,
) {
    val maximum = chart.bars.maxOf { it.amount }
    ChartSurface {
        for (bar in chart.bars) {
            val category = bar.categoryKey ?: Category.OTHER.key
            val custom = categories[category]
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button) { openCategory(category) }.heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryBadge(category, size = 32.dp, custom = custom)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    AmountRow(bar.label, Money.displayNumber(bar.amount, chart.code))
                    Meter(
                        chartFraction(bar.amount, maximum),
                        color = if (useMultiColorBars) categoryAccent(category, custom) else MaterialTheme.colorScheme.primary,
                    )
                }
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SpendingExpenseList(
    name: String,
    currency: String,
    expenses: List<Expense>,
    byCategory: Boolean,
    key: String,
    categories: Map<String, CustomCategory>,
    trips: List<Trip>,
    sources: Map<String, PaymentSource>,
    padding: PaddingValues,
    activePage: Boolean,
    close: () -> Unit,
    openExpense: (Expense) -> Unit,
) {
    BackHandler(enabled = activePage, onBack = close)
    val totals = remember(expenses) { currencyTotals(expenses) }
    val tripNames = remember(trips) { trips.associate { it.id to it.name } }
    LazyColumn(
        Modifier.fillMaxSize().padding(padding).testTag(if (byCategory) "category-expenses" else "source-expenses"),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalIconButton(onClick = close) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, if (byCategory) "Back to categories" else "Back to payment sources")
                }
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                    Text("${currency} expenses", style = MaterialTheme.typography.bodySmall)
                }
                if (byCategory) CategoryBadge(key, size = 38.dp, custom = categories[key])
                else LedgerMark(R.drawable.ic_wallet, 38.dp)
            }
        }
        item { LedgerSummary(if (byCategory) "Category spending" else "Spending by source", totals, expenses.size, compact = true) }
        if (expenses.isEmpty()) item { Text("No expenses match this selection.") }
        items(expenses, key = { it.id }) { expense ->
            val detail = listOfNotNull(formatDate(expense.date), tripNames[expense.tripId].takeIf { trips.size > 1 })
            ExpenseRow(expense, sources[expense.paymentSourceId], categories[expense.category], detail.joinToString(" · ")) {
                openExpense(expense)
            }
        }
    }
}

@Composable
private fun BudgetCard(
    progress: BudgetProgress, busy: Boolean, categoryKey: String? = null, customCategory: CustomCategory? = null,
    edit: () -> Unit,
) {
    val currency = progress.trip.planCurrency
    val limit = progress.limit
    val balance = progress.remaining
    val percent = remember { NumberFormat.getPercentInstance().apply { maximumFractionDigits = 1 } }
    ChartSurface {
        if (categoryKey == null) {
            Text(progress.trip.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CategoryBadge(categoryKey, size = 34.dp, custom = customCategory)
                Text(
                    customCategory?.name ?: Category.label(categoryKey), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        AmountRow("Spent", Money.display(progress.spent, currency))
        if (limit != null && balance != null) {
            AmountRow("Budget", Money.display(limit, currency))
            if (categoryKey == null) {
                progress.unassigned?.let { AmountRow("Unassigned", Money.display(it, currency)) }
                if (progress.trip.budgetFromCategories) {
                    Text("Sum of category budgets", style = MaterialTheme.typography.bodySmall)
                }
            }
            val ratio = spendingFraction(progress.spent, limit)
            val overBudget = balance.signum() < 0
            Meter(
                ratio.coerceIn(0.0, 1.0).toFloat(),
                color = if (overBudget) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            Text(
                "${percent.format(ratio)} of budget used",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val label = when (balance.signum()) {
                -1 -> "Over budget"
                0 -> "At budget"
                else -> "Remaining"
            }
            AmountRow(label, Money.display(balance.abs(), currency))
        } else {
            Text("No budget set", style = MaterialTheme.typography.bodyMedium)
        }
        if (progress.otherCurrencies.isNotEmpty()) {
            Text("Spending in other currencies", style = MaterialTheme.typography.titleSmall)
            for ((code, amount) in progress.otherCurrencies) {
                AmountRow(code, Money.displayNumber(amount, code))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = edit, enabled = !busy) {
                Text(if (limit == null) "Set budget" else "Edit budget")
            }
        }
    }
}

@Composable
private fun TripShareCard(name: String, chart: CurrencyChart, categories: Map<String, CustomCategory>) {
    val colors = chart.bars.map {
        val key = it.categoryKey ?: Category.OTHER.key
        categoryAccent(key, categories[key])
    }
    val categoryKeys = remember(chart.bars) { chart.bars.map { it.pieKey }.toSet() }
    var selectedCategory by rememberSaveable(name, chart.code, categoryKeys) { mutableStateOf<String?>(null) }
    val toggle: (String) -> Unit = { selectedCategory = it.takeUnless { it == selectedCategory } }
    ChartSurface {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(
                Money.display(chart.total, chart.code),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 296.dp && LocalDensity.current.fontScale <= 1.25f) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SelectablePie(chart, colors, selectedCategory, toggle)
                    ShareLegend(chart, colors, selectedCategory, toggle, Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SelectablePie(chart, colors, selectedCategory, toggle)
                    }
                    ShareLegend(chart, colors, selectedCategory, toggle, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ShareLegend(
    chart: CurrencyChart,
    colors: List<Color>,
    selectedCategory: String?,
    onToggle: (String) -> Unit,
    modifier: Modifier,
) {
    val percent = remember { NumberFormat.getPercentInstance().apply { maximumFractionDigits = 1 } }
    val shape = MaterialTheme.shapes.small
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for ((index, bar) in chart.bars.withIndex()) {
            val selected = selectedCategory == bar.pieKey
            val accent = colors[index]
            val ratio = spendingFraction(bar.amount, chart.total)
            val share = if (ratio > 0.0 && ratio < 0.001) "<${percent.format(0.001)}" else percent.format(ratio)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 38.dp).clip(shape)
                    .background(if (selected) accent.copy(alpha = 0.14f) else Color.Transparent)
                    .selectable(selected = selected, role = Role.Button) { onToggle(bar.pieKey) }
                    .testTag("pie-legend-${chart.code}-${bar.pieKey}")
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val marker = if (selected) Modifier.border(1.dp, accent, CircleShape) else Modifier
                Box(Modifier.size(15.dp).then(marker), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(8.dp).background(accent, CircleShape))
                }
                Text(bar.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Text(share, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun AmountRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, modifier = Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
    }
}

private fun chartFraction(value: BigInteger, max: BigInteger): Float =
    spendingFraction(value, max).toFloat()

@Composable
private fun Meter(
    fraction: Float,
    compare: Boolean = false,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val shape = RoundedCornerShape(12.dp)
    val remainder = if (compare) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHigh
    Box(
        Modifier.fillMaxWidth().height(if (compare) 14.dp else 8.dp)
            .clearAndSetSemantics { }.background(remainder, shape),
    ) {
        if (fraction > 0f) {
            Box(Modifier.fillMaxWidth(fraction).height(if (compare) 14.dp else 8.dp)
                .background(color, shape))
        }
    }
}

@Composable
private fun CardUsageRow(card: CardUse) {
    val percent = remember { NumberFormat.getPercentInstance() }
    val colors = MaterialTheme.colorScheme
    ChartSurface {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LedgerMark(R.drawable.ic_card)
            Text(card.name, style = MaterialTheme.typography.titleMedium)
        }
        Meter(card.walletRatio, compare = true)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).background(colors.primary, CircleShape))
            Text("Digital wallet: ${card.wallet} (${percent.format(card.wallet.toDouble() / card.total)})")
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).background(colors.tertiary, CircleShape))
            Text("Physical card: ${card.physical} (${percent.format(card.physical.toDouble() / card.total)})")
        }
    }
}

@Composable
private fun TripComparison(chart: CurrencyChart) {
    val maximum = chart.bars.maxOf { it.amount }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        chart.bars.forEach { bar ->
            Column(
                Modifier.width(124.dp).padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(Modifier.height(108.dp).clearAndSetSemantics { }, contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.width(24.dp).height(108.dp * chartFraction(bar.amount, maximum))
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)))
                }
                Text(bar.label, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                Text(Money.display(bar.amount, chart.code), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun DashboardTripPicker(
    trips: List<Trip>,
    initiallyAll: Boolean,
    initialIds: List<String>,
    cancel: () -> Unit,
    apply: (Boolean, List<String>) -> Unit,
) {
    var all by rememberSaveable { mutableStateOf(initiallyAll) }
    var selected by rememberSaveable(stateSaver = tripIdsSaver) { mutableStateOf(initialIds) }
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text("Dashboard trips") },
        text = {
            LazyColumn(Modifier.heightIn(max = 350.dp)) {
                item {
                    CheckRow("All trips", all) { checked ->
                        all = checked
                        if (!checked) selected = trips.map { it.id }
                    }
                }
                items(trips, key = { it.id }) { trip ->
                    CheckRow(trip.name, all || trip.id in selected) { checked ->
                        val previous = if (all) trips.map { it.id } else selected
                        all = false
                        selected = if (checked) previous + trip.id else previous - trip.id
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { apply(all, selected) }, enabled = all || selected.isNotEmpty()) { Text("Apply trips") }
        },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null, modifier = Modifier.padding(horizontal = 10.dp))
        Text(label, Modifier.padding(vertical = 7.dp))
    }
}

@Composable
private fun FilterEditor(
    initial: DashboardFilter,
    data: TripData,
    selectedTrips: Set<String>,
    cancel: () -> Unit,
    apply: (DashboardFilter) -> Unit,
) {
    var draft by rememberSaveable(stateSaver = filterSaver) { mutableStateOf(initial) }
    var choice by rememberSaveable { mutableStateOf<String?>(null) }
    val codes = remember(data.expenses, selectedTrips, draft.currency) {
        (data.expenses.filter { it.tripId in selectedTrips }.map { it.currency } + listOfNotNull(draft.currency))
            .toSortedSet()
    }
    val error = draft.start?.let { start -> draft.end?.let { start > it } } == true
    val owners = remember(data.sources) { data.sources.owners() }
    val ownerName = when (draft.owner) {
        null -> "All owners"
        DashboardFilter.UNASSIGNED_OWNER -> "Unassigned"
        else -> owners[draft.owner] ?: draft.owner.orEmpty()
    }
    val sourceName = when (draft.source) {
        null -> "Any payment source"
        DashboardFilter.UNSPECIFIED -> "Unspecified"
        else -> data.sources.firstOrNull { it.id == draft.source }?.name ?: "Any payment source"
    }
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text("Dashboard filters") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChoiceField("From", draft.start?.let(::formatDate) ?: "Any date") { choice = "start" }
                ChoiceField("Through", draft.end?.let(::formatDate) ?: "Any date") { choice = "end" }
                Row {
                    if (draft.start != null) TextButton(onClick = { draft = draft.copy(start = null) }) { Text("Clear from") }
                    if (draft.end != null) TextButton(onClick = { draft = draft.copy(end = null) }) { Text("Clear through") }
                }
                if (error) Text("The end date must be on or after the start date.", color = MaterialTheme.colorScheme.error)
                ChoiceField("Category", draft.category?.let(Category::label) ?: "All categories") { choice = "category" }
                ChoiceField("Currency", draft.currency ?: "All currencies") { choice = "currency" }
                ChoiceField("Payment source", sourceName) { choice = "source" }
                ChoiceField("Payment source owner", ownerName) { choice = "owner" }
                if (draft.count > 0) TextButton(onClick = { draft = DashboardFilter() }) { Text("Clear filters") }
            }
        },
        confirmButton = { Button(onClick = { apply(draft) }, enabled = !error) { Text("Apply filters") } },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
    )
    when (choice) {
        "start" -> DateDialog(draft.start, { choice = null }) { draft = draft.copy(start = it); choice = null }
        "end" -> DateDialog(draft.end, { choice = null }) { draft = draft.copy(end = it); choice = null }
        "category" -> ChoiceDialog(
            "Category", listOf(Choice("", "All categories")) + categoryChoices(data.customCategories, data.categoryOrder),
            draft.category.orEmpty(), { choice = null },
        ) { draft = draft.copy(category = it.ifEmpty { null }); choice = null }
        "currency" -> ChoiceDialog(
            "Currency", listOf(Choice("", "All currencies")) + codes.map { Choice(it, it) },
            draft.currency.orEmpty(), { choice = null },
        ) { draft = draft.copy(currency = it.ifEmpty { null }); choice = null }
        "source" -> ChoiceDialog(
            "Payment source",
            listOf(Choice("", "Any payment source"), Choice(DashboardFilter.UNSPECIFIED, "Unspecified")) +
                data.sources.map { Choice(it.id, it.name, it.ownerName) },
            draft.source.orEmpty(), { choice = null },
        ) { draft = draft.copy(source = it.ifEmpty { null }); choice = null }
        "owner" -> ChoiceDialog(
            "Payment source owner",
            listOf(Choice("", "All owners"), Choice(DashboardFilter.UNASSIGNED_OWNER, "Unassigned")) +
                owners.map { (key, name) -> Choice(key, name) },
            draft.owner.orEmpty(), { choice = null },
        ) { draft = draft.copy(owner = it.ifEmpty { null }); choice = null }
    }
}
