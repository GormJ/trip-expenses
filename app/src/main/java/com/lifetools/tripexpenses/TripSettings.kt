package com.lifetools.tripexpenses

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val budgetDraftSaver = listSaver<Map<String, String>, String>(
    save = { entries -> entries.flatMap { (key, text) -> listOf(key, text) } },
    restore = { fields -> fields.chunked(2).associate { it[0] to it[1] } },
)

@Composable
internal fun TripSettings(
    trip: Trip,
    catalog: List<CustomCategory>,
    categoryOrder: List<String>,
    allocations: List<CategoryBudget>,
    budgetOnly: Boolean,
    initialCategory: String?,
    busy: Boolean,
    snackbar: SnackbarHostState,
    close: () -> Unit,
    delete: () -> Unit,
    save: (Trip, BudgetPlan) -> Unit,
) {
    val initial = remember(trip, allocations) { trip.budgetPlan(allocations) }
    var name by rememberSaveable(trip.id) { mutableStateOf(trip.name) }
    var locations by rememberSaveable(trip.id) { mutableStateOf(trip.locations) }
    var description by rememberSaveable(trip.id) { mutableStateOf(trip.description) }
    var currency by rememberSaveable(trip.id) { mutableStateOf(trip.defaultCurrency) }
    var fixed by rememberSaveable(trip.id) {
        mutableStateOf(initial.fixedTotal?.let { Money.input(it, trip.planCurrency) }.orEmpty())
    }
    var fromCategories by rememberSaveable(trip.id) { mutableStateOf(initial.fromCategories) }
    var draft by rememberSaveable(trip.id, initialCategory, stateSaver = budgetDraftSaver) {
        val existing = initial.categories.mapValues { (_, amount) -> Money.input(amount, trip.planCurrency) }
        mutableStateOf(if (initialCategory != null && initialCategory !in existing) existing + (initialCategory to "") else existing)
    }
    var picker by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable(trip.id) { mutableStateOf(false) }
    // Trips with an existing budget keep its currency when the expense default changes.
    val budgetCurrency = trip.budgetCurrency ?: currency
    val parsed = draft.filterValues { it.isNotBlank() }.mapValues { (_, text) -> Money.parse(text.trim(), budgetCurrency) }
    val amounts = parsed.mapNotNull { (key, amount) -> amount?.let { key to it } }.toMap()
    val total = Money.parse(fixed.trim(), budgetCurrency)
    val plan = BudgetPlan(total, fromCategories, amounts)
    val invalidTotal = !fromCategories && fixed.isNotBlank() && total == null
    val valid = name.isNotBlank() && !invalidTotal && parsed.values.none { it == null } && plan.isValid
    val options = remember(catalog, categoryOrder) { categoryChoices(catalog, categoryOrder) }
    val labels = remember(options) { options.associate { it.value to it.label } }

    BackHandler(enabled = busy) {}
    BackHandler(enabled = !busy, onBack = close)
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (budgetOnly) "Budget plan" else "Edit trip") },
                navigationIcon = {
                    IconButton(onClick = close, enabled = !busy) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    Button(
                        onClick = {
                            save(trip.copy(
                                name = name.trim(), locations = locations.trim(), description = description.trim(),
                                defaultCurrency = currency, budgetCurrency = budgetCurrency,
                            ), plan)
                        },
                        enabled = valid && !busy, modifier = Modifier.padding(end = 12.dp),
                    ) { Text("Save changes") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                .imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!budgetOnly) {
                OutlinedTextField(
                    name, { name = it }, label = { Text("Trip name") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), enabled = !busy,
                )
                OutlinedTextField(
                    locations, { locations = it }, label = { Text("Locations (optional)") },
                    placeholder = { Text("Lisbon, Porto") }, modifier = Modifier.fillMaxWidth(), enabled = !busy,
                )
                ChoiceField("Default currency", currency, enabled = !busy) { picker = "currency" }
                if (budgetCurrency != currency) {
                    Text("The trip budget uses $budgetCurrency.", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    description, { description = it }, label = { Text("Trip description (optional)") },
                    minLines = 2, modifier = Modifier.fillMaxWidth(), enabled = !busy,
                )
            } else {
                Text(trip.name, style = MaterialTheme.typography.titleMedium)
            }
            Text("Trip budget", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !fromCategories, onClick = { fromCategories = false }, enabled = !busy,
                    label = { Text("Set trip total") },
                )
                FilterChip(
                    selected = fromCategories, onClick = { fromCategories = true }, enabled = !busy,
                    label = { Text("Sum categories") },
                )
            }
            if (!fromCategories) {
                BudgetField(fixed, budgetCurrency, invalidTotal, busy) { fixed = it }
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large,
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (fromCategories) {
                        Text("Trip total", style = MaterialTheme.typography.labelLarge)
                        Text(
                            Money.display(plan.allocated, budgetCurrency),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    } else {
                        val remaining = plan.unassigned
                        val label = if (remaining?.signum() == -1) "Overallocated" else "Unassigned"
                        Text(label, style = MaterialTheme.typography.labelLarge)
                        Text(
                            Money.display((remaining ?: java.math.BigInteger.ZERO).abs(), budgetCurrency),
                            style = MaterialTheme.typography.headlineSmall,
                            color = if (remaining?.signum() == -1) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (remaining?.signum() == -1) {
                            Text("Category amounts must fit within the trip total.", style = MaterialTheme.typography.bodySmall)
                        } else if (remaining == null && amounts.isNotEmpty()) {
                            Text("Enter a trip total or choose Sum categories.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Text("Category budgets", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            val orderedKeys = draft.keys.sortedWith(compareBy({ it != initialCategory }, { labels[it] ?: it }))
            for (key in orderedKeys) {
                val value = draft.getValue(key)
                val label = labels[key] ?: Category.label(key)
                BudgetField(
                    value, budgetCurrency, value.isNotBlank() && parsed[key] == null, busy,
                    label = "$label ($budgetCurrency)",
                ) { draft = draft + (key to it) }
            }
            Row {
                FilledTonalButton(onClick = { picker = "category" }, enabled = !busy && options.any { it.value !in draft }) {
                    Text("Add category budget")
                }
            }
            if (!budgetOnly) {
                TextButton(onClick = { confirmDelete = true }, enabled = !busy) {
                    Text("Delete trip", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this trip?") },
            text = { Text("“${trip.name}” and all its expenses, receipt photos, and budgets will be permanently deleted.") },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        confirmDelete = false
                        delete()
                    },
                ) { Text("Delete trip", color = MaterialTheme.colorScheme.error) }
            },
        )
    }
    when (picker) {
        "currency" -> CurrencyPicker(currency, { picker = null }) { currency = it; picker = null }
        "category" -> ChoiceDialog(
            "Choose a budget category", options.filterNot { it.value in draft }, null, { picker = null },
        ) { draft = draft + (it to ""); picker = null }
    }
}
