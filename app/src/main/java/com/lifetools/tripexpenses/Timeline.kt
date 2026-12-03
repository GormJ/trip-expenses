package com.lifetools.tripexpenses

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun Timeline(
    chart: CurrencyChart,
    period: Period,
    cumulative: List<BigInteger>,
    selectedPeriod: String?,
    select: (String) -> Unit,
) {
    val maxValue = cumulative.lastOrNull() ?: chart.bars.maxOf { it.amount }
    val ticks = remember(maxValue) { timelineTicks(maxValue) }
    val labels = ticks.map { Money.displayNumber(it, chart.code) }
    val theme = MaterialTheme.colorScheme
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = theme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val selectPeriod by rememberUpdatedState(select)
    val offsets = remember(chart.bars, period) {
        val dates = chart.bars.map { periodDate(it.label, period) }
        val unit = when (period) {
            Period.DAY -> ChronoUnit.DAYS
            Period.WEEK -> ChronoUnit.WEEKS
            Period.MONTH -> ChronoUnit.MONTHS
        }
        val span = unit.between(dates.first(), dates.last()).coerceAtLeast(1)
        dates.map { unit.between(dates.first(), it).toFloat() / span }
    }
    if (cumulative.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            TimelineLegend("Per period", theme.primary, dashed = false)
            TimelineLegend("Cumulative", theme.tertiary, dashed = true)
        }
    }
    val selectedIndex = chart.bars.indexOfFirst { it.label == selectedPeriod }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        fun axisLabel(value: String) = measurer.measure(
            value, style = axisStyle, maxLines = 1, overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = (constraints.maxWidth * 0.36f).toInt()),
        )
        val unit = axisLabel(chart.code)
        val marks = labels.map(::axisLabel)
        val lineHeight = unit.size.height.toFloat()
        val left = maxOf(marks.maxOf { it.size.width }, unit.size.width).toFloat()
        val tickInset = with(density) { 10.dp.toPx() }
        val plotLeft = left + tickInset
        val plotRight = (constraints.maxWidth - tickInset / 2).coerceAtLeast(plotLeft)
        val plotTop = lineHeight * 1.7f
        val plotBottom = plotTop + with(density) { 136.dp.toPx() }
        val chartHeight = with(density) { (plotBottom + lineHeight / 2f).toDp() }

        // Use the same plot coordinates for drawing, date selection and positioning the callout.
        fun y(amount: BigInteger) = plotBottom -
            (plotBottom - plotTop) * spendingFraction(amount, ticks.last()).toFloat()
        val points = chart.bars.mapIndexed { index, bar ->
            val x = if (offsets.size == 1) (plotLeft + plotRight) / 2f
            else plotLeft + (plotRight - plotLeft) * offsets[index]
            Offset(x, y(bar.amount))
        }
        val totals = cumulative.mapIndexed { index, amount -> Offset(points[index].x, y(amount)) }
        val chosen = points.getOrNull(selectedIndex)?.let { point ->
            totals.getOrNull(selectedIndex)?.let { total -> point.copy(y = minOf(point.y, total.y)) } ?: point
        }
        Box(Modifier.fillMaxWidth().height(chartHeight)) {
            Canvas(
                Modifier.matchParentSize().testTag("timeline-plot-${chart.code}")
                    .semantics {
                        contentDescription = "${chart.code} vertical axis, ${labels.joinToString()}. " +
                            "Select a period from the spending rows for exact amounts."
                    }
                    .pointerInput(chart.bars, points) {
                        val slop = 10.dp.toPx()
                        detectTapGestures { tap ->
                            if (tap.x in (plotLeft - slop)..(plotRight + slop) &&
                                tap.y in (plotTop - slop)..(plotBottom + slop)
                            ) {
                                val index = points.indices.minBy { abs(points[it].x - tap.x) }
                                selectPeriod(chart.bars[index].label)
                            }
                        }
                    }
                    .drawWithCache {
                        val line = timelinePath(points)
                        val stepped = timelinePath(totals, stepped = true)
                        val area = line?.let {
                            Path().apply {
                                addPath(it)
                                lineTo(points.last().x, plotBottom)
                                lineTo(points.first().x, plotBottom)
                                close()
                            }
                        }
                        val fill = Brush.verticalGradient(listOf(theme.primary.copy(alpha = 0.19f), Color.Transparent))
                        val stroke = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                        val cumulativeStroke = Stroke(2.dp.toPx(), join = StrokeJoin.Round, pathEffect = dash)
                        val tickWidth = 1.dp.toPx()
                        val pointRadius = 3.dp.toPx()
                        val tickPositions = ticks.map(::y)
                        onDrawBehind {
                            drawText(unit, topLeft = Offset(left - unit.size.width, 0f))
                            drawLine(
                                theme.outline, Offset(plotLeft, plotTop), Offset(plotLeft, plotBottom), tickWidth,
                            )
                            for ((index, position) in tickPositions.withIndex()) {
                                val mark = marks[index]
                                drawText(mark, topLeft = Offset(left - mark.size.width, position - mark.size.height / 2f))
                                drawLine(
                                    theme.outline, Offset(plotLeft - tickInset / 2, position), Offset(plotLeft, position), tickWidth,
                                )
                                drawLine(
                                    theme.outlineVariant, Offset(plotLeft, position), Offset(plotRight, position), tickWidth,
                                )
                            }
                            if (area != null) drawPath(area, fill)
                            if (line != null) drawPath(line, theme.primary, style = stroke)
                            if (points.size < 45) points.forEach { drawCircle(theme.primary, pointRadius, it) }
                            if (stepped != null) drawPath(stepped, theme.tertiary, style = cumulativeStroke)
                            if (totals.size == 1) drawCircle(theme.tertiary, pointRadius + tickWidth, totals.single(), style = stroke)
                            if (chosen != null) {
                                drawLine(theme.outline, Offset(chosen.x, plotTop), Offset(chosen.x, plotBottom), tickWidth, pathEffect = dash)
                                drawCircle(theme.primary, pointRadius + tickWidth * 2, points[selectedIndex], style = stroke)
                                totals.getOrNull(selectedIndex)?.let {
                                    drawCircle(theme.tertiary, pointRadius + tickWidth * 3, it, style = stroke)
                                }
                            }
                        }
                    },
            ) {}
            if (chosen != null) {
                val spacing = with(density) { 8.dp.roundToPx() }
                val position = remember(chosen, spacing) { timelineCalloutPosition(chosen, spacing) }
                Popup(position, properties = PopupProperties(focusable = false, dismissOnClickOutside = false)) {
                    Surface(
                        modifier = Modifier.testTag("timeline-callout-${chart.code}").widthIn(max = 252.dp),
                        color = theme.surfaceContainerHighest, shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, theme.outlineVariant), shadowElevation = 3.dp,
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            val bar = chart.bars[selectedIndex]
                            Text(periodLabel(bar.label, period), style = MaterialTheme.typography.titleSmall)
                            Text("Per period · ${Money.display(bar.amount, chart.code)}", color = theme.primary, style = MaterialTheme.typography.bodyMedium)
                            cumulative.getOrNull(selectedIndex)?.let {
                                Text("Cumulative · ${Money.display(it, chart.code)}", color = theme.tertiary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
    if (chart.bars.size > 1) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(periodLabel(chart.bars.first().label, period), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Text(
                periodLabel(chart.bars.last().label, period), Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End,
            )
        }
    }
}

private fun timelinePath(points: List<Offset>, stepped: Boolean = false): Path? {
    if (points.size < 2) return null
    return Path().apply {
        moveTo(points.first().x, points.first().y)
        for (index in 1 until points.size) {
            val point = points[index]
            if (stepped) lineTo(point.x, points[index - 1].y)
            lineTo(point.x, point.y)
        }
    }
}

private fun timelineCalloutPosition(point: Offset, gap: Int): PopupPositionProvider = object : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize,
    ): IntOffset {
        val x = anchorBounds.left + point.x.roundToInt() - popupContentSize.width / 2
        val anchorY = anchorBounds.top + point.y.roundToInt()
        val above = anchorY - popupContentSize.height - gap
        val y = if (above >= 0) above else anchorY + gap
        return IntOffset(
            x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)),
        )
    }
}

@Composable
private fun TimelineLegend(label: String, color: Color, dashed: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(20.dp).height(8.dp)) {
            val pattern = if (dashed) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())) else null
            drawLine(color, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx(), pathEffect = pattern)
        }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

private fun periodDate(label: String, period: Period): LocalDate =
    if (period == Period.MONTH) YearMonth.parse(label).atDay(1) else LocalDate.parse(label)

internal fun periodLabel(label: String, period: Period): String = when (period) {
    Period.DAY -> formatDate(label)
    Period.WEEK -> "Week of ${formatDate(label)}"
    Period.MONTH -> YearMonth.parse(label).format(DateTimeFormatter.ofPattern("MMM yyyy"))
}
