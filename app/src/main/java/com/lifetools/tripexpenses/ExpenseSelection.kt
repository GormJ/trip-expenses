package com.lifetools.tripexpenses

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal fun Modifier.expenseRangeSelection(
    list: LazyListState,
    expenseIds: List<String>,
    enabled: Boolean,
    selection: () -> Set<String>,
    select: (Set<String>) -> Unit,
) = pointerInput(list, expenseIds, enabled) {
    if (!enabled) return@pointerInput
    val indexById = expenseIds.withIndex().associate { it.value to it.index }
    val inset = 18.dp.toPx()
    val edge = 64.dp.toPx()
    val maxScrollPerSecond = 550.dp.toPx()

    fun indexAt(y: Float): Int? {
        val layout = list.layoutInfo
        val offset = y + layout.viewportStartOffset
        return layout.visibleItemsInfo.firstNotNullOfOrNull { item ->
            indexById[item.key]?.takeIf { offset >= item.offset && offset < item.offset + item.size }
        }
    }

    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.position.x !in inset..(size.width - inset)) return@awaitEachGesture
            val anchor = indexAt(down.position.y) ?: return@awaitEachGesture
            val hold = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            val previouslySelected = selection()
            var endpoint = anchor
            var position = hold.position
            var dragging = false
            select(previouslySelected + expenseIds[anchor])

            fun updateRange(y: Float) {
                val next = indexAt(y) ?: return
                if (next == endpoint) return
                endpoint = next
                val range = expenseIds.subList(minOf(anchor, endpoint), maxOf(anchor, endpoint) + 1)
                select(previouslySelected + range)
            }

            // Read the live lazy-list layout while scrolling so a held finger can reach off-screen rows.
            val autoScroll = launch {
                var lastFrame = withFrameNanos { it }
                while (true) {
                    val frame = withFrameNanos { it }
                    if (dragging) {
                        val y = position.y.coerceIn(0f, size.height.toFloat() - 1f)
                        updateRange(y)
                        val strength = when {
                            y < edge -> (y - edge) / edge
                            y > size.height - edge -> (y - size.height + edge) / edge
                            else -> 0f
                        }
                        if (strength != 0f) {
                            list.dispatchRawDelta(strength * maxScrollPerSecond * ((frame - lastFrame) / 1_000_000_000f).coerceAtMost(.05f))
                        }
                    }
                    lastFrame = frame
                }
            }
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == hold.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                    position = change.position
                    dragging = dragging || (position - hold.position).getDistance() >= viewConfiguration.touchSlop
                    if (dragging) updateRange(position.y)
                }
            } finally {
                autoScroll.cancel()
            }
        }
    }
}
