package com.lifetools.tripexpenses

import androidx.annotation.DrawableRes
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID

internal data class Choice(
    val value: String, val label: String, val detail: String? = null, @get:DrawableRes val optionIcon: Int? = null,
)

@Composable
internal fun ChoiceField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 54.dp),
        shape = MaterialTheme.shapes.large,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall)
        }
        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
    }
}

@Composable
internal fun ChoiceDialog(
    title: String,
    options: List<Choice>,
    current: String?,
    onCancel: () -> Unit,
    searchable: Boolean = false,
    @DrawableRes icon: Int = R.drawable.ic_filters,
    onSelect: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(options, query) { options.filter { it.label.contains(query.trim(), ignoreCase = true) } }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { DialogHeading(title, icon) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (searchable) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        label = { Text("Search currencies") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                LazyColumn(Modifier.heightIn(max = 300.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(results, key = { it.value }) { option ->
                        SelectionRow(option.label, option.detail, current == option.value, icon = option.optionIcon) {
                            onSelect(option.value)
                        }
                    }
                    if (results.isEmpty()) item { Text("No matches", Modifier.padding(vertical = 12.dp)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

@Composable
private fun SelectionRow(
    label: String, detail: String?, selected: Boolean, enabled: Boolean = true,
    @DrawableRes icon: Int? = null, select: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerLow)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = select)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, enabled = enabled, onClick = null)
        if (icon != null) LedgerGlyph(icon, 19.dp)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = if (selected) colors.onPrimaryContainer else colors.onSurface)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun CurrencyPicker(current: String, onCancel: () -> Unit, onSelect: (String) -> Unit) {
    val options = remember {
        Money.currencies.map { Choice(it.currencyCode, "${it.currencyCode} · ${it.getDisplayName(Locale.getDefault())}") }
    }
    ChoiceDialog("Choose currency", options, current, onCancel, searchable = true, icon = R.drawable.ic_currency, onSelect = onSelect)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateDialog(initial: String?, onCancel: () -> Unit, onDate: (String) -> Unit) {
    val start = initial?.let(LocalDate::parse) ?: LocalDate.now()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = 1900..2100,
    )
    DatePickerDialog(
        onDismissRequest = onCancel,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let {
                        onDate(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate().toString())
                    }
                },
                enabled = state.selectedDateMillis != null,
            ) { Text("Set date") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) { DatePicker(state = state) }
    }
}

@Composable
internal fun TripPicker(
    trips: List<Trip>,
    selected: String?,
    busy: Boolean,
    onSelect: (String) -> Unit,
    onCreate: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { DialogHeading("Your trips", R.drawable.ic_ledger) },
        text = {
            LazyColumn(Modifier.heightIn(max = 300.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(trips, key = { it.id }) { trip ->
                    SelectionRow(trip.name, trip.defaultCurrency, trip.id == selected, enabled = !busy) { onSelect(trip.id) }
                }
            }
        },
        confirmButton = { Button(onClick = onCreate, enabled = !busy) { Text("Create trip") } },
        dismissButton = { TextButton(onClick = onCancel, enabled = !busy) { Text("Close") } },
    )
}

@Composable
internal fun TripEditor(busy: Boolean, onCancel: () -> Unit, onSave: (Trip) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf(Money.defaultCurrency()) }
    var budget by rememberSaveable { mutableStateOf("") }
    var picker by rememberSaveable { mutableStateOf(false) }
    val budgetMinor = Money.parse(budget.trim(), currency)
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { DialogHeading("New trip", R.drawable.ic_ledger) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Trip name") },
                    singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                )
                ChoiceField("Default currency", currency, enabled = !busy) { picker = true }
                BudgetField(budget, currency, budget.isNotBlank() && budgetMinor == null, busy) { budget = it }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(Trip(UUID.randomUUID().toString(), name.trim(), currency, System.currentTimeMillis(), budgetMinor)) },
                enabled = name.isNotBlank() && (budget.isBlank() || budgetMinor != null) && !busy,
                modifier = Modifier.testTag("confirm-trip"),
            ) { Text("Create trip") }
        },
        dismissButton = { TextButton(onClick = onCancel, enabled = !busy) { Text("Cancel") } },
    )
    if (picker) CurrencyPicker(currency, { picker = false }) { currency = it; picker = false }
}

@Composable
internal fun BudgetField(
    value: String, currency: String, error: Boolean, busy: Boolean,
    label: String = "Budget ($currency, optional)", change: (String) -> Unit,
) {
    OutlinedTextField(
        value = value, onValueChange = change, label = { Text(label) },
        supportingText = if (error) ({ Text("Enter a positive amount using $currency precision.") }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy, isError = error,
    )
}

private val sourceTypes = listOf(
    Choice(PaymentSource.CREDIT, "Credit card"),
    Choice(PaymentSource.DEBIT, "Debit card"),
    Choice(PaymentSource.CASH, "Cash"),
    Choice(PaymentSource.OTHER, "Other"),
)

private fun PaymentSource.typeLabel(): String =
    sourceTypes.firstOrNull { it.value == type }?.label ?: "Cash"

private fun PaymentSource.detail(): String? = listOfNotNull(
    typeLabel().takeUnless { it == name }, ownerName?.let { "Owned by $it" },
).joinToString(" · ").ifEmpty { null }

@Composable
internal fun ManageSources(
    sources: List<PaymentSource>,
    busy: Boolean,
    onClose: () -> Unit,
    onSave: (PaymentSource, () -> Unit) -> Unit,
    move: (String, Int) -> Unit,
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = sources.firstOrNull { it.id == selectedId }
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { DialogHeading("Payment sources", R.drawable.ic_wallet) },
        text = {
            LazyColumn(Modifier.heightIn(max = 350.dp)) {
                itemsIndexed(sources, key = { _, source -> source.id }) { index, source ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            Modifier.weight(1f).clickable(enabled = !busy) { selectedId = source.id }
                                .padding(vertical = 8.dp),
                        ) {
                            Text(source.name)
                            source.detail()?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                            Text("Edit", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        }
                        CatalogMoveButtons(source.name, index, sources.size, busy) { move(source.id, it) }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { selectedId = "" }, enabled = !busy) { Text("Add source") }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !busy) { Text("Close") } },
    )
    if (selectedId != null) {
        SourceEditor(selected, sources, busy, { selectedId = null }) { source ->
            onSave(source) { selectedId = null }
        }
    }
}

@Composable
private fun SourceEditor(
    source: PaymentSource?,
    sources: List<PaymentSource>,
    busy: Boolean,
    onCancel: () -> Unit,
    onSave: (PaymentSource) -> Unit,
) {
    var name by rememberSaveable(source?.id) { mutableStateOf(source?.name.orEmpty()) }
    var type by rememberSaveable(source?.id) { mutableStateOf(source?.type ?: PaymentSource.CREDIT) }
    var owner by rememberSaveable(source?.id) { mutableStateOf(source?.ownerName.orEmpty()) }
    var chooseType by rememberSaveable(source?.id) { mutableStateOf(false) }
    var chooseOwner by rememberSaveable(source?.id) { mutableStateOf(false) }
    val owners = remember(sources) { sources.owners() }
    val duplicate = sources.any { it.id != source?.id && it.name.equals(name.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text(if (source == null) "New payment source" else "Edit payment source") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Source name") },
                    placeholder = { Text("Chase Sapphire") },
                    supportingText = if (duplicate) ({ Text("A source already uses this name.") }) else null,
                    isError = duplicate, singleLine = true, enabled = !busy && source?.isBuiltIn != true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (source == null) {
                    ChoiceField("Source type", sourceTypes.first { it.value == type }.label, enabled = !busy) {
                        chooseType = true
                    }
                }
                OutlinedTextField(
                    value = owner, onValueChange = { owner = it },
                    label = { Text("Owner (optional)") },
                    placeholder = { Text("Me, Alex, or another traveler") },
                    singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                )
                if (owners.isNotEmpty()) {
                    TextButton(onClick = { chooseOwner = true }, enabled = !busy) { Text("Choose existing owner") }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val ownerName = owner.trim().ifEmpty { null }
                    val canonicalName = ownerName?.let { owners[it.lowercase(Locale.ROOT)] ?: it }
                    onSave(PaymentSource(source?.id ?: UUID.randomUUID().toString(), name.trim(), type, canonicalName))
                },
                enabled = name.isNotBlank() && !duplicate && !busy,
            ) { Text("Save source") }
        },
        dismissButton = { TextButton(onClick = onCancel, enabled = !busy) { Text("Cancel") } },
    )
    if (chooseType) ChoiceDialog("Source type", sourceTypes, type, { chooseType = false }) { type = it; chooseType = false }
    if (chooseOwner) ChoiceDialog(
        "Payment source owner", listOf(Choice("", "Unassigned")) + owners.map { (key, label) -> Choice(key, label) },
        owner.trim().lowercase(Locale.ROOT), { chooseOwner = false },
    ) { key -> owner = owners[key].orEmpty(); chooseOwner = false }
}

@Composable
internal fun ExpenseEditor(
    trip: Trip,
    trips: List<Trip>,
    expense: Expense?,
    sources: List<PaymentSource>,
    customCategories: List<CustomCategory>,
    categoryOrder: List<String>,
    busy: Boolean,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onSave: (Expense) -> Unit,
    onDelete: () -> Unit,
    onSaveSource: (PaymentSource, () -> Unit) -> Unit,
    onSaveCategory: (CustomCategory, () -> Unit) -> Unit,
) {
    var selectedTripId by rememberSaveable { mutableStateOf(trip.id) }
    val selectedTrip = trips.firstOrNull { it.id == selectedTripId } ?: trip
    var currency by rememberSaveable { mutableStateOf(expense?.currency ?: trip.defaultCurrency) }
    var currencyWasChosen by rememberSaveable { mutableStateOf(false) }
    var amount by rememberSaveable { mutableStateOf(expense?.let { Money.input(it.amountMinor, it.currency) }.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(expense?.date ?: LocalDate.now().toString()) }
    var category by rememberSaveable { mutableStateOf(expense?.category ?: Category.OTHER.key) }
    var title by rememberSaveable { mutableStateOf(expense?.title.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(expense?.description.orEmpty()) }
    var receiptId by rememberSaveable { mutableStateOf(expense?.receiptId) }
    var loadingPhoto by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val receiptFiles = remember(context) { ReceiptFiles(context.applicationContext) }
    var sourceId by rememberSaveable { mutableStateOf(expense?.paymentSourceId) }
    var wallet by rememberSaveable { mutableStateOf(expense?.digitalWallet ?: false) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var showAmountError by rememberSaveable { mutableStateOf(false) }
    var pendingSource by remember { mutableStateOf<PaymentSource?>(null) }
    var pendingCategory by remember { mutableStateOf<CustomCategory?>(null) }
    val source = sources.firstOrNull { it.id == sourceId } ?: pendingSource?.takeIf { it.id == sourceId }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    var needsInitialFocus by rememberSaveable { mutableStateOf(expense == null) }
    LaunchedEffect(Unit) {
        if (needsInitialFocus) {
            withFrameNanos { }
            focus.requestFocus()
            keyboard?.show()
            needsInitialFocus = false
        }
    }

    fun changeReceipt(next: String?) {
        receiptId?.takeIf { it != next && it != expense?.receiptId }?.let(receiptFiles::discardDraft)
        receiptId = next
    }

    fun close() {
        if (busy || loadingPhoto) return
        changeReceipt(null)
        onBack()
    }
    BackHandler { close() }

    fun save() {
        val minor = Money.parse(amount, currency)
        if (minor == null) {
            showAmountError = true
            focus.requestFocus()
            keyboard?.show()
            return
        }
        keyboard?.hide()
        onSave(
            Expense(
                id = expense?.id ?: UUID.randomUUID().toString(), tripId = selectedTrip.id,
                date = date, category = category, title = title.trim(), amountMinor = minor,
                currency = currency, description = description, paymentSourceId = source?.id,
                digitalWallet = wallet && source?.supportsWallet == true,
                createdAt = expense?.createdAt ?: System.currentTimeMillis(),
                receiptId = receiptId,
            ),
        )
    }

    fun choose(field: String) {
        focusManager.clearFocus()
        keyboard?.hide()
        dialog = field
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (expense == null) "Add expense" else "Edit expense", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = ::close, enabled = !busy && !loadingPhoto) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    Button(onClick = ::save, enabled = !busy && !loadingPhoto, modifier = Modifier.padding(end = 12.dp)) {
                        Text("Save expense")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.extraLarge,
            ) {
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it },
                    label = { Text("Amount ($currency)") },
                    isError = showAmountError && Money.parse(amount, currency) == null,
                    supportingText = if (showAmountError && Money.parse(amount, currency) == null) {
                        { Text("Enter a positive amount using $currency precision.") }
                    } else null,
                    textStyle = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Serif),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    singleLine = true, enabled = !busy, shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp).focusRequester(focus),
                )
            }
            if (expense == null) {
                ChoiceField("Trip", selectedTrip.name, enabled = !busy) { choose("trip") }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.25f) 1 else 2,
            ) {
                ChoiceField("Currency", currency, Modifier.weight(0.42f), enabled = !busy) { choose("currency") }
                ChoiceField("Date", formatDate(date), Modifier.weight(0.58f), enabled = !busy) { choose("date") }
            }
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                label = { Text("Title or merchant (optional)") }, enabled = !busy,
                singleLine = true, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
            )
            val categoryName = customCategories.firstOrNull { it.id == category }?.name
                ?: pendingCategory?.takeIf { it.id == category }?.name ?: Category.label(category)
            ChoiceField("Category", categoryName, enabled = !busy) { choose("category") }
            Text(
                "Payment", modifier = Modifier.padding(start = 3.dp, top = 4.dp).semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
            )
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ChoiceField("Payment source", source?.name ?: "Unspecified", enabled = !busy) { choose("source") }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(
                                value = wallet, enabled = source?.supportsWallet == true && !busy,
                                role = Role.Checkbox, onValueChange = { wallet = it },
                            ).padding(horizontal = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = wallet, onCheckedChange = null, enabled = source?.supportsWallet == true && !busy)
                        Text(
                            "Paid through a digital wallet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (source?.supportsWallet == true) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            OutlinedTextField(
                value = description, onValueChange = { description = it },
                label = { Text("Description (optional)") }, enabled = !busy,
                minLines = 2, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
            )
            ReceiptEditor(receiptFiles, receiptId, busy, loadingPhoto, { loadingPhoto = it }, ::changeReceipt) {
                focusManager.clearFocus()
                keyboard?.hide()
            }
            if (expense != null) {
                TextButton(onClick = { dialog = "delete" }, enabled = !busy && !loadingPhoto, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Delete expense", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    when (dialog) {
        "trip" -> ChoiceDialog(
            "Choose trip",
            trips.map { Choice(it.id, it.name, it.defaultCurrency) },
            selectedTripId, { dialog = null }, icon = R.drawable.ic_ledger,
        ) { id ->
            selectedTripId = id
            // Follow the destination's default currency until the user explicitly picks one.
            if (!currencyWasChosen) currency = trips.first { it.id == id }.defaultCurrency
            dialog = null
        }
        "currency" -> CurrencyPicker(currency, { dialog = null }) {
            currency = it
            currencyWasChosen = true
            dialog = null
        }
        "date" -> DateDialog(date, { dialog = null }) { date = it; dialog = null }
        "category" -> ChoiceDialog(
            "Choose category", listOf(Choice("new-category", "Add category")) + categoryChoices(customCategories, categoryOrder),
            category, { dialog = null },
        ) {
            if (it == "new-category") dialog = "new-category"
            else { category = it; dialog = null }
        }
        "new-category" -> CategoryEditor(customCategories, null, busy, { dialog = "category" }) { created ->
            onSaveCategory(created) {
                pendingCategory = created
                category = created.id
                dialog = null
            }
        }
        "source" -> ChoiceDialog(
            "Payment source",
            listOf(Choice("", "Unspecified")) + sources.map {
                Choice(it.id, it.name, it.detail())
            } + Choice("new", "Add payment source"),
            sourceId.orEmpty(), { dialog = null }, icon = R.drawable.ic_wallet,
        ) {
            if (it == "new") {
                dialog = "new-source"
            } else {
                sourceId = it.ifEmpty { null }
                if (sources.firstOrNull { source -> source.id == sourceId }?.supportsWallet != true) wallet = false
                dialog = null
            }
        }
        "new-source" -> SourceEditor(null, sources, busy, { dialog = "source" }) { newSource ->
            onSaveSource(newSource) {
                pendingSource = newSource
                sourceId = newSource.id
                dialog = null
            }
        }
        "delete" -> ExpenseDeleteConfirmation(1, busy, { dialog = null }, onDelete)
    }
}

@Composable
internal fun ExpenseDeleteConfirmation(count: Int, busy: Boolean, cancel: () -> Unit, delete: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!busy) cancel() },
        title = { Text(if (count == 1) "Delete expense?" else "Delete $count expenses?") },
        text = {
            Text(if (count == 1) "This removes the expense from your trip and dashboard."
            else "This removes the selected expenses from your trip and dashboard.")
        },
        confirmButton = { Button(onClick = delete, enabled = !busy) { Text("Delete") } },
        dismissButton = { TextButton(onClick = cancel, enabled = !busy) { Text("Cancel") } },
    )
}
