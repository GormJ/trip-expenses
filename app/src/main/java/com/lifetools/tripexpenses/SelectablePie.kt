package com.lifetools.tripexpenses

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val sliceTravel = 7.dp
private const val sliceDurationMillis = 150

internal val SpendingBar.pieKey: String get() = categoryKey ?: label

internal data class PieSector(val start: Float, val sweep: Float) {
    private val middleRadians = (start + sweep / 2f) * PI / 180.0
    private val direction = Offset(cos(middleRadians).toFloat(), sin(middleRadians).toFloat())

    fun offset(distance: Float): Offset = direction * distance

    fun contains(point: Offset, radius: Float): Boolean {
        if (sweep <= 0f || radius <= 0f || point.getDistanceSquared() > radius * radius) return false
        val angle = atan2(point.y, point.x) * 180f / PI.toFloat()
        val angleFromStart = ((angle - start) % 360f + 360f) % 360f
        return angleFromStart < sweep
    }
}

// Tap the visible wedges in reverse draw order. The old footprint of the selected wedge is
// also a target where it leaves an empty gap, so a second tap can toggle it back reliably.
internal fun pieSectorAt(
    pointFromCenter: Offset,
    radius: Float,
    sectors: List<PieSector>,
    shifts: List<Offset>,
    selectedIndex: Int,
): Int? {
    if (selectedIndex >= 0 && sectors[selectedIndex].contains(pointFromCenter - shifts[selectedIndex], radius)) {
        return selectedIndex
    }
    for (index in sectors.indices.reversed()) {
        if (index != selectedIndex && sectors[index].contains(pointFromCenter - shifts[index], radius)) return index
    }
    return selectedIndex.takeIf { it >= 0 && sectors[it].contains(pointFromCenter, radius) }
}

@Composable
internal fun SelectablePie(
    chart: CurrencyChart,
    colors: List<Color>,
    selectedCategory: String?,
    onToggle: (String) -> Unit,
) {
    val sectorKeys = remember(chart.bars) { chart.bars.map { it.pieKey } }
    val sectors = remember(chart) {
        var start = -90f
        chart.bars.mapIndexed { index, bar ->
            val sweep = if (index == chart.bars.lastIndex) (270f - start).coerceAtLeast(0f)
            else (spendingFraction(bar.amount, chart.total) * 360.0).toFloat()
            PieSector(start, sweep).also { start += sweep }
        }
    }
    val selectedIndex = sectorKeys.indexOfFirst { it == selectedCategory }
    val motion = sectors.indices.map { index ->
        key(sectorKeys[index]) {
            animateFloatAsState(
                targetValue = if (index == selectedIndex) 1f else 0f,
                animationSpec = tween(sliceDurationMillis, easing = FastOutSlowInEasing),
                label = "Pie slice offset",
            )
        }
    }
    val onTap by rememberUpdatedState(onToggle)

    // The chart reserves enough space for the lift so the card and legend never shift.
    // Draw and hit-test using the same animated offsets. The legend supplies the accessible controls.
    Box(Modifier.testTag("category-pie-${chart.code}")) {
        Canvas(
            Modifier.size(120.dp).clearAndSetSemantics { }
                .pointerInput(chart, selectedIndex) {
                    detectTapGestures { tap ->
                        val travel = sliceTravel.toPx()
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = minOf(size.width, size.height) / 2f - travel
                        val shifts = sectors.mapIndexed { index, sector -> sector.offset(motion[index].value * travel) }
                        pieSectorAt(tap - center, radius, sectors, shifts, selectedIndex)?.let { onTap(sectorKeys[it]) }
                    }
                },
        ) {
            val travel = sliceTravel.toPx()
            val radius = size.minDimension / 2f - travel
            for ((index, sector) in sectors.withIndex()) {
                if (index != selectedIndex) drawSector(sector, colors[index], radius, motion[index].value * travel)
            }
            if (selectedIndex >= 0) {
                drawSector(sectors[selectedIndex], colors[selectedIndex], radius, motion[selectedIndex].value * travel)
            }
        }
    }
}

private fun DrawScope.drawSector(sector: PieSector, color: Color, radius: Float, distance: Float) {
    drawArc(
        color = color, startAngle = sector.start, sweepAngle = sector.sweep, useCenter = true,
        topLeft = center - Offset(radius, radius) + sector.offset(distance),
        size = Size(radius * 2, radius * 2),
    )
}
