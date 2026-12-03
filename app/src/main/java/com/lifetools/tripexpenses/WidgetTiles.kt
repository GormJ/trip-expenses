@file:OptIn(androidx.glance.ExperimentalGlanceApi::class)

package com.lifetools.tripexpenses

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import java.math.BigInteger
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// Keep core figures visible as the launcher gives us less room or text gets larger.
private class TileRoom(val width: Float, val height: Float, val fontScale: Float) {
    val dense get() = height / fontScale < 112f
    val detail get() = height / fontScale >= 132f
    val spacious get() = height / fontScale >= 176f
    val budgetPanel get() = height / fontScale >= 156f
    val wide get() = width / fontScale >= 200f
}

@Composable
private fun tileRoom(): TileRoom = TileRoom(
    LocalSize.current.width.value, LocalSize.current.height.value,
    LocalContext.current.resources.configuration.fontScale.coerceAtLeast(1f),
)

@Composable
internal fun WidgetUnavailable(kind: WidgetKind, colors: ColorScheme, click: GlanceModifier, message: String) {
    val room = tileRoom()
    TileSurface(colors, click, room) {
        TileHeader(kind, colors, room)
        Gap(5)
        TileText(message, colors.onSurface, 15, FontWeight.Bold, maxLines = 2)
    }
}

@Composable
internal fun TripWidgetTile(
    kind: WidgetKind,
    context: Context,
    widgetId: Int,
    trip: Trip,
    expenses: List<Expense>,
    plan: BudgetPlan,
    categories: Map<String, CustomCategory>,
    categoryKey: String?,
    today: LocalDate,
    series: WidgetSeries?,
    chart: Bitmap?,
    colors: ColorScheme,
    click: GlanceModifier,
) {
    val room = tileRoom()
    if (kind == WidgetKind.QUICK) {
        QuickTile(trip.name, colors, click, room)
        return
    }
    TileSurface(colors, click, room) {
        when (kind) {
            WidgetKind.QUICK -> Unit
            WidgetKind.SNAPSHOT -> {
                TileHeader(kind, colors, room, compactLabel = trip.name)
                BudgetTile(trip.name, expenses, trip.planCurrency, plan.total, colors, room)
            }
            WidgetKind.CATEGORY -> {
                val key = checkNotNull(categoryKey)
                val custom = categories[key]
                val label = custom?.name ?: Category.label(key)
                TileHeader(kind, colors, room, CategoryIcon.forCategory(key, custom).drawable, label)
                BudgetTile(if (room.dense) null else label, expenses.filter { it.category == key }, trip.planCurrency,
                    plan.categories[key]?.let(BigInteger::valueOf), colors, room, trip.name)
            }
            WidgetKind.CHART -> if (series != null) {
                TileHeader(kind, colors, room, compactLabel = "Cumulative spend")
                ChartTile(trip.name, series, chart, colors, room)
            }
            WidgetKind.TODAY -> {
                TileHeader(kind, colors, room, compactLabel = "Today's spending")
                TodayTile(context, widgetId, trip, expenses, categories, today, colors, room)
            }
        }
    }
}

@Composable
private fun TileSurface(colors: ColorScheme, click: GlanceModifier, room: TileRoom, content: @Composable () -> Unit) {
    Column(
        click.fillMaxSize().cornerRadius(24.dp).background(colors.surfaceContainerLow)
            .padding(horizontal = if (room.dense) 10.dp else 14.dp, vertical = if (room.dense) 5.dp else 11.dp),
    ) { content() }
}

@Composable
private fun TileHeader(
    kind: WidgetKind,
    colors: ColorScheme,
    room: TileRoom,
    icon: Int = when (kind) {
        WidgetKind.SNAPSHOT -> R.drawable.ic_currency
        WidgetKind.CHART -> R.drawable.ic_dashboard
        WidgetKind.TODAY -> R.drawable.ic_ledger
        WidgetKind.CATEGORY -> R.drawable.ic_transport
        WidgetKind.QUICK -> R.drawable.ic_receipt
    },
    compactLabel: String = kind.label,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (room.dense) {
            Image(ImageProvider(icon), null, GlanceModifier.size(13.dp), colorFilter = ColorFilter.tint(ColorProvider(colors.primary)))
        } else {
            Box(
                GlanceModifier.size(23.dp).cornerRadius(8.dp).background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Image(ImageProvider(icon), null, GlanceModifier.size(14.dp), colorFilter = ColorFilter.tint(ColorProvider(colors.onPrimaryContainer)))
            }
        }
        Spacer(GlanceModifier.width(6.dp))
        TileText(if (room.dense) compactLabel else kind.label, colors.primary, 12, FontWeight.Bold)
    }
}

@Composable
private fun QuickTile(trip: String, colors: ColorScheme, click: GlanceModifier, room: TileRoom) {
    val small = room.width / room.fontScale < 105f
    if (small) {
        Column(
            click.fillMaxSize().cornerRadius(24.dp).background(colors.primary)
                .padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TileText("+", colors.onPrimary, if (room.height / room.fontScale < 52f) 23 else 29, FontWeight.Bold)
            if (room.height / room.fontScale >= 57f && room.width / room.fontScale >= 60f) {
                TileText("Expense", colors.onPrimary, 11, FontWeight.Bold)
            }
        }
    } else {
        Row(
            click.fillMaxSize().cornerRadius(24.dp).background(colors.primary).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                GlanceModifier.size(33.dp).cornerRadius(12.dp).background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { TileText("+", colors.onPrimaryContainer, 23, FontWeight.Bold) }
            Spacer(GlanceModifier.width(9.dp))
            Column(GlanceModifier.defaultWeight()) {
                TileText("Add expense", colors.onPrimary, 16, FontWeight.Bold)
                if (room.height / room.fontScale >= 58f) TileText(trip, colors.onPrimary, 11)
            }
        }
    }
}

@Composable
private fun TileText(
    text: String, color: Color, size: Int, weight: FontWeight = FontWeight.Normal, maxLines: Int = 1,
) {
    Text(text, maxLines = maxLines, style = TextStyle(color = ColorProvider(color), fontSize = size.sp, fontWeight = weight))
}

@Composable
private fun Gap(height: Int) = Spacer(GlanceModifier.height(height.dp))

@Composable
private fun HeroMoney(amount: BigInteger, currency: String, colors: ColorScheme, room: TileRoom, spending: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            Money.displayNumber(amount, currency),
            maxLines = 1,
            style = TextStyle(
                color = ColorProvider(colors.onSurface), fontSize = (if (room.dense) 23 else 31).sp,
                fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium,
            ),
        )
        Spacer(GlanceModifier.width(6.dp))
        Box(GlanceModifier.cornerRadius(6.dp).background(colors.secondaryContainer).padding(horizontal = 5.dp, vertical = 2.dp)) {
            TileText(currency, colors.onSecondaryContainer, 10, FontWeight.Bold)
        }
        if (spending && (room.wide || Money.displayNumber(amount, currency).length <= 6)) {
            Spacer(GlanceModifier.width(6.dp))
            TileText("spent", colors.onSurfaceVariant, 11)
        }
    }
}

@Composable
private fun BudgetTile(
    title: String?, expenses: List<Expense>, currency: String, limit: BigInteger?,
    colors: ColorScheme, room: TileRoom, tripCaption: String? = null,
) {
    val totals = currencyTotals(expenses)
    val preferred = if (limit == null && totals.none { it.first == currency }) totals.firstOrNull()?.first ?: currency else currency
    val amount = totals.firstOrNull { it.first == preferred }?.second ?: BigInteger.ZERO
    val other = totals.filter { it.first != preferred }
    if (title != null && !room.dense) {
        Gap(7)
        TileText(title, colors.onSurface, 15, FontWeight.Bold)
    }
    HeroMoney(amount, preferred, colors, room, spending = true)
    if (limit != null) {
        val balance = limit - amount
        val over = balance.signum() < 0
        val ink = if (over) colors.onErrorContainer else colors.onSecondaryContainer
        val fill = if (over) colors.errorContainer else colors.secondaryContainer
        val status = when (balance.signum()) {
            -1 -> "Over budget"
            0 -> "On budget"
            else -> "Remaining"
        }
        if (!room.budgetPanel) {
            val caption = if (balance.signum() == 0) status else "${Money.display(balance.abs(), currency)} ${if (over) "over budget" else "left"}"
            TileText(caption + if (room.dense && other.isNotEmpty()) " · +${other.size} FX" else "", if (over) colors.error else colors.primary, 11, FontWeight.Bold)
        } else {
            Gap(6)
            Column(
                GlanceModifier.fillMaxWidth().cornerRadius(13.dp).background(fill).padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight()) {
                        TileText("Budget", ink, 10)
                        TileText(Money.display(limit, currency), ink, 13, FontWeight.Bold)
                    }
                    Column(
                        GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.End,
                    ) {
                        TileText(status, ink, 10)
                        TileText(Money.display(balance.abs(), currency), ink, 13, FontWeight.Bold)
                    }
                }
                Gap(5)
                LinearProgressIndicator(
                    spendingFraction(amount, limit).coerceIn(0.0, 1.0).toFloat(),
                    GlanceModifier.fillMaxWidth().height(4.dp),
                    ColorProvider(if (over) colors.error else colors.primary), ColorProvider(colors.surfaceContainerLowest),
                )
            }
        }
    } else if (room.detail) {
        TileText("Spent · No budget set", colors.onSurfaceVariant, 11)
    }
    if ((limit == null || !room.dense) && other.isNotEmpty()) {
        Gap(3)
        TileText(
            other.singleOrNull()?.let { "Also spent ${Money.display(it.second, it.first)}" }
                ?: "Also spent in ${other.size} other currencies",
            colors.onSurfaceVariant, 11,
        )
    }
    if (tripCaption != null && room.spacious) {
        Gap(5)
        TileText(tripCaption, colors.onSurfaceVariant, 11)
    }
}

@Composable
private fun ChartTile(trip: String, series: WidgetSeries, chart: Bitmap?, colors: ColorScheme, room: TileRoom) {
    val total = series.amounts.lastOrNull() ?: BigInteger.ZERO
    if (room.detail) { Gap(3); TileText(trip, colors.onSurfaceVariant, 12) }
    HeroMoney(total, series.currency, colors, room)
    if (chart == null) {
        Gap(5)
        TileText("No spending in ${series.currency}", colors.onSurfaceVariant, 12)
        return
    }
    val showLegend = room.height / room.fontScale >= 98f
    if (showLegend) {
        Gap(3)
        val dateFormat = DateTimeFormatter.ofPattern("MMM d")
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (room.wide || series.goal == null) {
                Column(GlanceModifier.defaultWeight()) {
                    val start = series.dates.first().format(dateFormat)
                    val end = series.dates.last().format(dateFormat)
                    TileText(if (start == end) start else "$start – $end", colors.onSurfaceVariant, 11)
                }
            }
            series.goal?.let { TileText("┄ Budget ${Money.display(it, series.currency)}", colors.tertiary, 11, FontWeight.Bold) }
        }
    }
    Gap(4)
    val linesHeight = when {
        room.detail -> 126f
        showLegend && !room.dense -> 103f
        showLegend -> 76f
        else -> 57f
    }
    Image(
        ImageProvider(chart),
        "Cumulative spending · ${Money.display(total, series.currency)}" +
            (series.goal?.let { " · Budget ${Money.display(it, series.currency)}" } ?: ""),
        GlanceModifier.fillMaxWidth().height((room.height - linesHeight * room.fontScale).coerceIn(23f, 155f).dp)
            .cornerRadius(10.dp).background(colors.surfaceContainerLowest).padding(3.dp),
        contentScale = ContentScale.FillBounds,
    )
}

@Composable
private fun TodayTile(
    context: Context, widgetId: Int, trip: Trip, expenses: List<Expense>,
    categories: Map<String, CustomCategory>, today: LocalDate, colors: ColorScheme, room: TileRoom,
) {
    val todayKey = today.toString()
    val todayEntries = expenses.filter { it.date == todayKey }
    val totals = currencyTotals(todayEntries)
    val primary = totals.firstOrNull { it.first == trip.defaultCurrency } ?: totals.firstOrNull()
    val other = totals.filter { it.first != primary?.first }
    if (!room.dense) { Gap(4); TileText(trip.name, colors.onSurfaceVariant, 12) }
    HeroMoney(primary?.second ?: BigInteger.ZERO, primary?.first ?: trip.defaultCurrency, colors, room)
    val count = todayEntries.size
    val secondary = other.singleOrNull()?.let { " · ${Money.display(it.second, it.first)}" }
        ?: if (other.isNotEmpty()) " · +${other.size} currencies" else ""
    TileText("$count ${if (count == 1) "expense" else "expenses"} today$secondary", colors.onSurfaceVariant, 11)
    val rowCount = ((room.height / room.fontScale - 122f) / 24f).toInt().coerceIn(0, 3)
    val recent = expenses.asSequence().filter { it.date <= todayKey }.take(rowCount).toList()
    if (recent.isEmpty()) return
    Column(GlanceModifier.fillMaxWidth()) {
        Gap(7)
        Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(colors.outlineVariant))
        Gap(5)
        TileText("Recent expenses", colors.primary, 11, FontWeight.Bold)
        recent.forEach { expense ->
            val label = expense.title.ifBlank { categories[expense.category]?.name ?: Category.label(expense.category) }
            Row(
                GlanceModifier.fillMaxWidth().clickable(actionStartActivity(
                    WidgetRoute.intent(context, widgetId, WidgetRoute.EDIT, trip.id, expense.id),
                )).padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(GlanceModifier.defaultWeight()) { TileText(label, colors.onSurface, 12) }
                Spacer(GlanceModifier.width(7.dp))
                TileText(Money.display(expense.amountMinor, expense.currency), colors.onSurface, 12, FontWeight.Bold)
            }
        }
    }
}
