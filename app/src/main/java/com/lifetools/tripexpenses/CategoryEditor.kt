package com.lifetools.tripexpenses

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Locale
import java.util.UUID

// Persist icon keys, rather than generated Android resource IDs, across app releases.
internal enum class CategoryIcon(val label: String, val drawable: Int, val color: Category) {
    RECEIPT("Receipt", R.drawable.ic_receipt, Category.OTHER),
    FOOD("Food", R.drawable.ic_food, Category.FOOD),
    STAY("Bed", R.drawable.ic_stay, Category.LODGING),
    TRANSPORT("Train", R.drawable.ic_transport, Category.TRANSPORT),
    ACTIVITY("Ticket", R.drawable.ic_activity, Category.ACTIVITIES),
    SHOPPING("Bag", R.drawable.ic_shopping, Category.SHOPPING),
    CARD("Card", R.drawable.ic_card, Category.ACTIVITIES),
    WALLET("Wallet", R.drawable.ic_wallet, Category.LODGING),
    CURRENCY("Money", R.drawable.ic_currency, Category.SHOPPING),
    LEDGER("Notebook", R.drawable.ic_ledger, Category.TRANSPORT),
    SUN("Sun", R.drawable.ic_appearance, Category.FOOD);

    companion object {
        fun fromKey(key: String): CategoryIcon = entries.firstOrNull { it.name == key } ?: RECEIPT

        fun forCategory(key: String, custom: CustomCategory?): CategoryIcon = when {
            custom != null -> fromKey(custom.iconKey)
            else -> when (Category.fromKey(key)) {
                Category.FOOD -> FOOD
                Category.LODGING -> STAY
                Category.TRANSPORT -> TRANSPORT
                Category.ACTIVITIES -> ACTIVITY
                Category.SHOPPING -> SHOPPING
                Category.OTHER, null -> RECEIPT
            }
        }
    }
}

internal fun categoryChoices(customCategories: List<CustomCategory>, order: List<String> = emptyList()): List<Choice> =
    (Category.entries.map { Choice(it.key, it.label, optionIcon = CategoryIcon.forCategory(it.key, null).drawable) } +
        customCategories.map { Choice(it.id, it.name, optionIcon = CategoryIcon.fromKey(it.iconKey).drawable) })
        .inCatalogOrder(order, Choice::value)

@Composable
internal fun ManageCategories(
    categories: List<CustomCategory>,
    order: List<String>,
    busy: Boolean,
    close: () -> Unit,
    save: (CustomCategory, () -> Unit) -> Unit,
    move: (String, Int) -> Unit,
) {
    var editorKey by rememberSaveable { mutableStateOf<String?>(null) }
    if (editorKey != null) {
        CategoryEditor(categories, categories.firstOrNull { it.id == editorKey }, busy, { editorKey = null }) {
            save(it) { editorKey = null }
        }
    } else {
        val choices = categoryChoices(categories, order)
        val custom = categories.associateBy { it.id }
        AlertDialog(
            onDismissRequest = close,
            title = { DialogHeading("Manage categories", R.drawable.ic_receipt) },
            text = {
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    itemsIndexed(choices, key = { _, choice -> choice.value }) { index, choice ->
                        val category = custom[choice.value]
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            val edit = if (category == null) Modifier
                                else Modifier.clickable(enabled = !busy) { editorKey = category.id }
                            Row(
                                Modifier.weight(1f).then(edit).padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CategoryBadge(choice.value, size = 28.dp, custom = category)
                                Column {
                                    Text(choice.label)
                                    if (category != null) Text("Edit", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            CatalogMoveButtons(choice.label, index, choices.size, busy) { move(choice.value, it) }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { editorKey = "" }, enabled = !busy) { Text("Add category") } },
            dismissButton = { TextButton(onClick = close, enabled = !busy) { Text("Close") } },
        )
    }
}

@Composable
internal fun CategoryEditor(
    categories: List<CustomCategory>,
    category: CustomCategory?,
    busy: Boolean,
    cancel: () -> Unit,
    save: (CustomCategory) -> Unit,
) {
    var name by rememberSaveable(category?.id) { mutableStateOf(category?.name.orEmpty()) }
    var icon by rememberSaveable(category?.id) { mutableStateOf(category?.iconKey ?: CategoryIcon.RECEIPT.name) }
    val nameKey = name.trim().lowercase(Locale.ROOT)
    val duplicate = Category.entries.any { it.label.lowercase(Locale.ROOT) == nameKey } ||
        categories.any { it.id != category?.id && it.nameKey == nameKey }
    AlertDialog(
        onDismissRequest = { if (!busy) cancel() },
        title = { DialogHeading(if (category == null) "New category" else "Edit category", R.drawable.ic_receipt) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Category name") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !busy, isError = duplicate,
                    supportingText = if (duplicate) ({ Text("This category name is already in use.") }) else null,
                )
                Text("Icon", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    CategoryIcon.entries.forEach { option ->
                        FilterChip(
                            selected = icon == option.name, onClick = { icon = option.name }, enabled = !busy,
                            label = { Text(option.label) }, leadingIcon = { LedgerGlyph(option.drawable, 18.dp) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { save(CustomCategory(category?.id ?: "custom-${UUID.randomUUID()}", name.trim(), nameKey, icon)) },
                enabled = !busy && name.isNotBlank() && !duplicate,
            ) { Text("Save category") }
        },
        dismissButton = { TextButton(onClick = cancel, enabled = !busy) { Text("Cancel") } },
    )
}
