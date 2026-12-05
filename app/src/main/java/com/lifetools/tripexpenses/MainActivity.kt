package com.lifetools.tripexpenses

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.math.BigInteger
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

private const val EXPENSES_PAGE = 0
private const val DASHBOARD_PAGE = 1

// AGP 9.5 lint reports this at the superclass constructor despite the explicit call below.
@SuppressLint("MissingSuperCall")
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model = ViewModelProvider(this)[TripViewModel::class.java]
        if (savedInstanceState == null) model.widgetRoute.value = WidgetRoute.from(intent)
        setContent {
            val useWallpaperColors by model.useWallpaperColors.collectAsStateWithLifecycle()
            val mode by model.appearanceMode.collectAsStateWithLifecycle()
            val dark = mode.isDark(isSystemInDarkTheme())
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            TripTheme(useWallpaperColors, dark) { TripExpensesApp(model, mode, useWallpaperColors) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        WidgetRoute.from(intent)?.let { ViewModelProvider(this)[TripViewModel::class.java].widgetRoute.value = it }
    }
}

@Composable
internal fun TripExpensesApp(model: TripViewModel, mode: AppearanceMode, useWallpaperColors: Boolean) {
    val data by model.data.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val widgetRoute by model.widgetRoute.collectAsStateWithLifecycle()
    val loadFailed by model.loadFailed.collectAsStateWithLifecycle()
    val useMultiColorBars by model.useMultiColorBars.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val snackbar = remember { SnackbarHostState() }
    val dashboardState = rememberSaveableStateHolder()
    val pager = rememberPagerState { 2 }
    val navigationScope = rememberCoroutineScope()
    val dashboardSelected = pager.currentPage == DASHBOARD_PAGE
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var editorTripId by rememberSaveable { mutableStateOf<String?>(null) }
    var editorExpenseId by rememberSaveable { mutableStateOf<String?>(null) }
    var settingsTripId by rememberSaveable { mutableStateOf<String?>(null) }
    var budgetSettingsOnly by rememberSaveable { mutableStateOf(false) }
    var settingsCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var exportTripId by rememberSaveable { mutableStateOf<String?>(null) }
    var widgetTripId by rememberSaveable { mutableStateOf<String?>(null) }
    var widgetDashboardKey by rememberSaveable { mutableStateOf<String?>(null) }
    var widgetView by rememberSaveable { mutableStateOf<String?>(null) }
    var widgetCurrency by rememberSaveable { mutableStateOf<String?>(null) }
    var widgetCategory by rememberSaveable { mutableStateOf<String?>(null) }
    val saveDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val tripId = exportTripId
        exportTripId = null
        if (uri != null && tripId != null) model.export(tripId, uri)
    }
    LaunchedEffect(model, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.notices.collect { snackbar.showSnackbar(it) }
        }
    }
    val ready = data
    val trip = ready?.trips?.firstOrNull { it.id == widgetTripId } ?: ready?.activeTrip
    var selectedExpenses by remember(trip?.id) { mutableStateOf(emptySet<String>()) }
    fun clearExpenseSelection() { selectedExpenses = emptySet() }
    val editorTrip = ready?.trips?.firstOrNull { it.id == editorTripId }
    fun closeEditor() { editorTripId = null; editorExpenseId = null }
    fun openEditor(expense: Expense? = null) {
        editorExpenseId = expense?.id
        editorTripId = expense?.tripId ?: trip?.id
    }
    fun openTripSettings(id: String, budgetOnly: Boolean, category: String?) {
        settingsTripId = id
        budgetSettingsOnly = budgetOnly
        settingsCategory = category
    }
    fun closeTripSettings() {
        settingsTripId = null
        settingsCategory = null
    }
    fun clearWidgetScope() {
        widgetDashboardKey?.let(dashboardState::removeState)
        widgetDashboardKey = null
        widgetTripId = null
        widgetView = null
        widgetCurrency = null
        widgetCategory = null
    }
    LaunchedEffect(widgetRoute, ready, busy) {
        val route = widgetRoute ?: return@LaunchedEffect
        val snapshot = ready ?: return@LaunchedEffect
        if (busy) return@LaunchedEffect
        model.widgetRoute.value = null
        val target = if (route.tripId == null) snapshot.activeTrip else snapshot.trips.firstOrNull { it.id == route.tripId }
        if (target == null) {
            if (route.tripId != null) snackbar.showSnackbar("Choose a trip for this widget.")
            return@LaunchedEffect
        }
        dialog = null
        clearExpenseSelection()
        closeEditor()
        closeTripSettings()
        clearWidgetScope()
        widgetTripId = target.id
        val openDashboard = route.destination in WidgetRoute.dashboardDestinations
        pager.requestScrollToPage(if (openDashboard) DASHBOARD_PAGE else EXPENSES_PAGE)
        if (openDashboard) {
            widgetDashboardKey = "widget-${route.requestId}"
            widgetView = route.destination
            widgetCurrency = route.currency
            widgetCategory = route.category
        }
        if (route.destination == WidgetRoute.ADD || route.destination == WidgetRoute.EDIT) {
            val entry = snapshot.expenses.firstOrNull { it.id == route.expenseId && it.tripId == target.id }
            if (route.destination == WidgetRoute.ADD || entry != null) {
                editorTripId = target.id
                editorExpenseId = entry?.id
            }
        }
    }

    val settingsTrip = ready?.trips?.firstOrNull { it.id == settingsTripId }
    if (ready != null && settingsTrip != null) {
        TripSettings(
            settingsTrip, ready.customCategories, ready.categoryOrder, ready.categoryBudgets, budgetSettingsOnly, settingsCategory,
            busy, snackbar, ::closeTripSettings,
            delete = {
                model.deleteTrip(settingsTrip.id) {
                    dashboardState.removeState(settingsTrip.id)
                    if (widgetTripId == settingsTrip.id) clearWidgetScope()
                    pager.requestScrollToPage(EXPENSES_PAGE)
                    closeTripSettings()
                }
            },
        ) { edited, plan -> model.saveTripSettings(edited, plan, ::closeTripSettings) }
        return
    }

    if (ready != null && editorTrip != null) {
        ExpenseEditor(
            trip = editorTrip,
            trips = ready.trips,
            expense = ready.expenses.firstOrNull { it.id == editorExpenseId },
            sources = ready.sources,
            customCategories = ready.customCategories,
            categoryOrder = ready.categoryOrder,
            busy = busy,
            snackbar = snackbar,
            onBack = ::closeEditor,
            onSave = { model.saveExpense(it, ::closeEditor) },
            onDelete = { editorExpenseId?.let { model.deleteExpense(it, ::closeEditor) } },
            onSaveSource = model::saveSource,
            onSaveCategory = model::saveCategory,
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    Box(Modifier.padding(start = 16.dp, end = 4.dp)) {
                        LedgerMark(R.drawable.ic_ledger)
                    }
                },
                title = {
                    if (trip == null) {
                        Text("Trip Expenses")
                    } else {
                        TextButton(onClick = { dialog = "trips" }) {
                            Text(
                                trip.name, style = MaterialTheme.typography.titleMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Filled.KeyboardArrowDown, "Switch trip")
                        }
                    }
                },
                actions = {
                    if (trip != null && dashboardSelected) {
                        FilledTonalIconButton(onClick = { openEditor() }, enabled = !busy) {
                            Icon(Icons.Filled.Add, "Add expense")
                        }
                    }
                    var menu by remember { mutableStateOf(false) }
                    IconButton(onClick = { menu = true }, enabled = !busy) {
                        Icon(Icons.Filled.MoreVert, if (trip == null) "App menu" else "Trip actions")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (trip != null) {
                            DropdownMenuItem(text = { Text("Export trip CSV") }, onClick = {
                                menu = false
                                exportTripId = trip.id
                                val name = trip.name.replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-').take(60)
                                saveDocument.launch("${name.ifEmpty { "trip" }}-expenses.csv")
                            })
                            DropdownMenuItem(text = { Text("Share trip breakdown") }, onClick = {
                                menu = false
                                model.share(trip.id) { text ->
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Share trip breakdown"))
                                }
                            })
                            DropdownMenuItem(text = { Text("Manage payment sources") }, onClick = {
                                menu = false
                                dialog = "sources"
                            })
                        }
                        DropdownMenuItem(text = { Text("Manage categories") }, onClick = {
                            menu = false
                            dialog = "categories"
                        })
                        DropdownMenuItem(text = { Text("Settings") }, onClick = {
                            menu = false
                            dialog = "settings"
                        })
                    }
                },
            )
        },
        bottomBar = {
            if (trip != null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    NavigationBarItem(
                        selected = !dashboardSelected,
                        onClick = { navigationScope.launch { pager.animateScrollToPage(EXPENSES_PAGE) } },
                        icon = { LedgerGlyph(R.drawable.ic_ledger) }, label = { Text("Expenses") },
                    )
                    NavigationBarItem(
                        selected = dashboardSelected,
                        onClick = {
                            clearExpenseSelection()
                            navigationScope.launch { pager.animateScrollToPage(DASHBOARD_PAGE) }
                        },
                        icon = { LedgerGlyph(R.drawable.ic_dashboard) }, label = { Text("Dashboard") },
                    )
                }
            }
        },
        floatingActionButton = {
            if (trip != null && !dashboardSelected && selectedExpenses.isEmpty()) {
                ExtendedFloatingActionButton(
                    text = { Text("Add expense") },
                    icon = { Icon(Icons.Filled.Add, null) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    onClick = { if (!busy) openEditor() },
                    modifier = Modifier.semantics { contentDescription = "Add expense" },
                )
            }
        },
    ) { padding ->
        when {
            loadFailed -> EmptyScreen("Couldn’t open your trips", "Try opening your local data again.", padding, "Retry", model::load)
            ready == null -> Column(
                Modifier.fillMaxSize().padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { CircularProgressIndicator() }
            trip == null -> EmptyScreen(
                "Your trips", "Create a trip to start logging expenses.", padding, "Create trip",
            ) { dialog = "create" }
            else -> HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize().padding(padding).testTag("trip-pages"),
                userScrollEnabled = !busy && dialog == null && selectedExpenses.isEmpty(),
                // A deliberate swipe can cover only a small part of a wide phone screen.
                flingBehavior = PagerDefaults.flingBehavior(state = pager, snapPositionalThreshold = 0.14f),
            ) { page ->
                if (page == DASHBOARD_PAGE) {
                    dashboardState.SaveableStateProvider(widgetDashboardKey ?: trip.id) {
                        DashboardScreen(
                            ready, trip, PaddingValues(0.dp), useMultiColorBars, busy, ::openEditor, ::openTripSettings,
                            widgetView, widgetCurrency, widgetCategory, activePage = dashboardSelected,
                        )
                    }
                } else key(trip.id) {
                    ExpenseList(
                        ready, trip, selectedExpenses, { selectedExpenses = it }, busy,
                        { openTripSettings(trip.id, false, null) }, ::openEditor,
                        { ids -> model.deleteExpenses(ids, ::clearExpenseSelection) },
                    )
                }
            }
        }
    }
    if (dialog == "settings") {
        AppearanceSettings(
            mode, useWallpaperColors, useMultiColorBars,
            model::setAppearanceMode, model::setUseWallpaperColors, model::setUseMultiColorBars,
        ) { dialog = null }
    } else if (ready != null) {
        when (dialog) {
            "trips" -> TripPicker(
                ready.trips, trip?.id, busy,
                onSelect = { model.selectTrip(it) { clearWidgetScope(); pager.requestScrollToPage(EXPENSES_PAGE); dialog = null } },
                onCreate = { dialog = "create" },
                onCancel = { dialog = null },
            )
            "create" -> TripEditor(busy, onCancel = { dialog = null }) {
                model.createTrip(it) { clearWidgetScope(); pager.requestScrollToPage(EXPENSES_PAGE); dialog = null }
            }
            "sources" -> ManageSources(ready.sources, busy, { dialog = null }, model::saveSource) { id, step ->
                model.moveCatalogItem("sources", id, step)
            }
            "categories" -> ManageCategories(ready.customCategories, ready.categoryOrder, busy, { dialog = null }, model::saveCategory) { id, step ->
                model.moveCatalogItem("categories", id, step)
            }
        }
    }
}

@Composable
private fun AppearanceSettings(
    mode: AppearanceMode,
    useWallpaperColors: Boolean,
    useMultiColorBars: Boolean,
    onModeChange: (AppearanceMode) -> Unit,
    onPaletteChange: (Boolean) -> Unit,
    onBarStyleChange: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val available = Build.VERSION.SDK_INT >= 31
    val shape = MaterialTheme.shapes.large
    AlertDialog(
        onDismissRequest = onClose,
        title = { DialogHeading("Settings", R.drawable.ic_appearance) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = shape) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("Appearance", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppearanceMode.entries.forEach { option ->
                                FilterChip(
                                    selected = mode == option, onClick = { onModeChange(option) },
                                    label = { Text(option.label) },
                                )
                            }
                        }
                    }
                }
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = shape) {
                    Row(
                        Modifier.fillMaxWidth().clip(shape)
                            .toggleable(
                                value = useWallpaperColors && available,
                                enabled = available,
                                role = Role.Switch,
                                onValueChange = onPaletteChange,
                            ).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Wallpaper colors", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (available) "Use your phone’s colors. Turn off for forest green."
                                else "Wallpaper colors require Android 12.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        Switch(checked = useWallpaperColors && available, onCheckedChange = null, enabled = available)
                    }
                }
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = shape) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text("Dashboard bar colors", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = useMultiColorBars, onClick = { onBarStyleChange(true) },
                                label = { Text("By category or source type") },
                            )
                            FilterChip(
                                selected = !useMultiColorBars, onClick = { onBarStyleChange(false) },
                                label = { Text("Single color") },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
    )
}

@Composable
private fun ExpenseList(
    data: TripData, trip: Trip, selection: Set<String>, select: (Set<String>) -> Unit,
    busy: Boolean, editTrip: () -> Unit, edit: (Expense) -> Unit, delete: (Set<String>) -> Unit,
) {
    val expenses = remember(data.expenses, trip.id) { data.expenses.filter { it.tripId == trip.id } }
    val sources = remember(data.sources) { data.sourcesById }
    val categories = remember(data.customCategories) { data.categoriesById }
    val totals = remember(expenses) { currencyTotals(expenses) }
    val days = remember(expenses) { expenses.groupBy { it.date } }
    val plan = remember(trip, data.categoryBudgets) { trip.budgetPlan(data.categoryBudgets) }
    val ids = remember(expenses) { expenses.map { it.id } }
    val list = rememberLazyListState()
    val latestSelection by rememberUpdatedState(selection)
    val latestSelect by rememberUpdatedState(select)
    var pendingDelete by remember { mutableStateOf<Set<String>>(emptySet()) }
    BackHandler(selection.isNotEmpty() && pendingDelete.isEmpty() && !busy) { select(emptySet()) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().testTag("expense-list")
                .expenseRangeSelection(list, ids, !busy && pendingDelete.isEmpty(), { latestSelection }, { latestSelect(it) }),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 94.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                LedgerSummary(
                    label = "Trip spending",
                    amounts = totals.ifEmpty { listOf(trip.defaultCurrency to BigInteger.ZERO) },
                    count = expenses.size,
                    budget = plan.total?.let { Money.display(it, trip.planCurrency) },
                    editTrip = editTrip.takeIf { selection.isEmpty() },
                )
            }
            if (expenses.isEmpty()) {
                item { Text("No expenses yet. Tap Add expense to log your first purchase.", Modifier.padding(top = 14.dp)) }
            }
            for ((date, entries) in days) {
                item(key = date) {
                    Text(
                        formatDate(date),
                        modifier = Modifier.padding(start = 4.dp, top = 9.dp).semantics { heading() },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                items(entries, key = { it.id }) { expense ->
                    val selected = expense.id in selection
                    ExpenseRow(
                        expense, sources[expense.paymentSourceId], categories[expense.category],
                        isSelected = selected.takeIf { selection.isNotEmpty() },
                        modifier = Modifier.semantics {
                            onLongClick("Select expense") {
                                if (busy) false else {
                                    select(selection + expense.id)
                                    true
                                }
                            }
                        },
                    ) {
                        if (!busy) {
                            if (selection.isEmpty()) edit(expense)
                            else select(if (selected) selection - expense.id else selection + expense.id)
                        }
                    }
                }
            }
        }
        if (selection.isNotEmpty()) {
            Surface(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${selection.size} selected", Modifier.weight(1f))
                    TextButton(onClick = { select(emptySet()) }, enabled = !busy) { Text("Clear") }
                    TextButton(onClick = { pendingDelete = selection }, enabled = !busy) {
                        Text("Delete selected", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    if (pendingDelete.isNotEmpty()) {
        ExpenseDeleteConfirmation(pendingDelete.size, busy, { pendingDelete = emptySet() }) {
            val confirmed = pendingDelete
            pendingDelete = emptySet()
            delete(confirmed)
        }
    }
}

@Composable
internal fun ExpenseRow(
    expense: Expense, source: PaymentSource?, customCategory: CustomCategory?, contextLabel: String? = null,
    modifier: Modifier = Modifier, isSelected: Boolean? = null,
    edit: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val category = customCategory?.name ?: Category.label(expense.category)
    val detail = listOfNotNull(
        category.takeIf { expense.title.isNotBlank() },
        source?.name,
        "Digital wallet".takeIf { expense.digitalWallet },
        "Receipt".takeIf { expense.receiptId != null },
    ).joinToString(" · ")
    Card(
        onClick = edit,
        modifier = if (isSelected == null) modifier else modifier.semantics { selected = isSelected },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected == true) colors.secondaryContainer else colors.surfaceContainerLowest,
        ),
        border = BorderStroke(1.dp, if (isSelected == true) colors.primary else colors.outlineVariant),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isSelected == true) {
                Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Check, null) }
            } else CategoryBadge(expense.category, size = 38.dp, custom = customCategory)
            Column(Modifier.weight(0.65f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(expense.title.ifBlank { category }, style = typography.titleSmall)
                if (detail.isNotEmpty()) {
                    Text(detail, style = typography.bodySmall, color = colors.onSurfaceVariant)
                }
                if (contextLabel != null) Text(contextLabel, style = typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Column(
                modifier = Modifier.weight(0.35f),
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    Money.displayNumber(BigInteger.valueOf(expense.amountMinor), expense.currency),
                    textAlign = TextAlign.End,
                    color = colors.primary,
                    style = typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                )
                Text(expense.currency, style = typography.labelSmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EmptyScreen(title: String, details: String, padding: PaddingValues, action: String, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(padding).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 400.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LedgerMark(R.drawable.ic_ledger, size = 56.dp)
                Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text(details, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                FilledTonalButton(onClick = onAction) { Text(action) }
            }
        }
    }
}

internal fun formatDate(date: String): String =
    LocalDate.parse(date).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
