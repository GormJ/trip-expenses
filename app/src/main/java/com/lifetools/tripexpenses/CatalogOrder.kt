package com.lifetools.tripexpenses

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable

// Stable sorting leaves unsaved entries at the end in their original default order.
internal fun <T> List<T>.inCatalogOrder(order: List<String>, id: (T) -> String): List<T> {
    if (order.isEmpty()) return this
    val positions = order.withIndex().associate { it.value to it.index }
    return sortedBy { positions[id(it)] ?: Int.MAX_VALUE }
}

@Composable
internal fun CatalogMoveButtons(label: String, index: Int, count: Int, busy: Boolean, move: (Int) -> Unit) {
    Row {
        IconButton(onClick = { move(-1) }, enabled = !busy && index > 0) {
            Icon(Icons.Filled.KeyboardArrowUp, "Move $label up")
        }
        IconButton(onClick = { move(1) }, enabled = !busy && index < count - 1) {
            Icon(Icons.Filled.KeyboardArrowDown, "Move $label down")
        }
    }
}
