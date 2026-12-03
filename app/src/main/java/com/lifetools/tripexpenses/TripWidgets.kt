@file:OptIn(androidx.glance.ExperimentalGlanceApi::class)

package com.lifetools.tripexpenses

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.net.Uri
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.math.BigInteger
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId

internal enum class WidgetKind(val label: String) {
    SNAPSHOT("Trip snapshot"), QUICK("Quick add"), CHART("Cumulative spending"),
    TODAY("Today & recent"), CATEGORY("Category watch");

    val receiver: Class<out AppWidgetProvider> get() = when (this) {
        SNAPSHOT -> TripSnapshotWidget::class.java
        QUICK -> QuickExpenseWidget::class.java
        CHART -> CumulativeTripWidget::class.java
        TODAY -> TodayTripWidget::class.java
        CATEGORY -> CategoryWatchWidget::class.java
    }

    fun instances(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, receiver))

    fun createWidget(): GlanceAppWidget = when (this) {
        SNAPSHOT -> SnapshotContent()
        QUICK -> QuickExpenseContent()
        CHART -> CumulativeContent()
        TODAY -> TodayContent()
        CATEGORY -> CategoryContent()
    }

    companion object {
        fun resolve(context: Context, id: Int): WidgetKind? {
            val component = AppWidgetManager.getInstance(context).getAppWidgetInfo(id)?.provider ?: return null
            return entries.firstOrNull { ComponentName(context, it.receiver) == component }
        }
    }
}

class TripSnapshotWidget : TripWidgetReceiver() { override val glanceAppWidget = WidgetKind.SNAPSHOT.createWidget() }
class QuickExpenseWidget : TripWidgetReceiver() { override val glanceAppWidget = WidgetKind.QUICK.createWidget() }
class CumulativeTripWidget : TripWidgetReceiver() { override val glanceAppWidget = WidgetKind.CHART.createWidget() }
class TodayTripWidget : TripWidgetReceiver() { override val glanceAppWidget = WidgetKind.TODAY.createWidget() }
class CategoryWatchWidget : TripWidgetReceiver() { override val glanceAppWidget = WidgetKind.CATEGORY.createWidget() }

// Glance associates provider identity with the content class. Give every kind a distinct class.
private class SnapshotContent : TripWidget(WidgetKind.SNAPSHOT)
private class QuickExpenseContent : TripWidget(WidgetKind.QUICK)
private class CumulativeContent : TripWidget(WidgetKind.CHART)
private class TodayContent : TripWidget(WidgetKind.TODAY)
private class CategoryContent : TripWidget(WidgetKind.CATEGORY)

abstract class TripWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        super.onUpdate(context, manager, ids)
        WidgetClock.schedule(context)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        super.onDeleted(context, ids)
        ids.forEach { WidgetOptions.delete(context, it) }
        WidgetClock.schedule(context, excluding = ids.toSet())
    }
}

class TripWidgetApplication : Application() {
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        WidgetClock.notifyChanged(this)
    }
}

// The alarm is inexact and non-waking. Only the two date-sensitive widgets need it.
class WidgetClock : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        schedule(context)
        invalidations.update { it + 1 }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val manager = GlanceAppWidgetManager(context)
                WidgetKind.entries.forEach { kind ->
                    val widget = kind.createWidget()
                    kind.instances(context).forEach { id ->
                        try {
                            widget.update(context, manager.getGlanceIdBy(id))
                        } catch (_: IllegalArgumentException) {
                            // The launcher can remove this instance after the IDs were listed.
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val REFRESH = "com.lifetools.tripexpenses.REFRESH_WIDGETS"
        internal val invalidations = MutableStateFlow(0L)

        internal fun notifyChanged(context: Context) {
            if (WidgetKind.entries.any { it.instances(context).isNotEmpty() }) {
                context.sendBroadcast(Intent(context, WidgetClock::class.java).setAction(REFRESH))
            }
        }

        internal fun schedule(context: Context, excluding: Set<Int> = emptySet()) {
            val token = PendingIntent.getBroadcast(
                context, 1, Intent(context, WidgetClock::class.java).setAction(REFRESH), PendingIntent.FLAG_IMMUTABLE,
            )
            val alarms = context.getSystemService(AlarmManager::class.java)
            if (listOf(WidgetKind.TODAY, WidgetKind.CHART).none { kind -> kind.instances(context).any { it !in excluding } }) {
                alarms.cancel(token)
            } else {
                val next = nextWidgetDay(Instant.now(), ZoneId.systemDefault())
                alarms.set(AlarmManager.RTC, next.toEpochMilli() + 1000, token)
            }
        }
    }
}

private abstract class TripWidget(private val kind: WidgetKind) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        suspend fun load(): TripData? = try {
            readWidgetData(context)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { null }
        val initialRevision = WidgetClock.invalidations.value
        val initial = load()
        provideContent {
            // Glance keeps sessions alive briefly. Updates also invalidate an already-active session.
            val revision by WidgetClock.invalidations.collectAsState()
            var lastLoaded by remember { mutableStateOf(initialRevision) }
            var data by remember { mutableStateOf(initial) }
            LaunchedEffect(revision) {
                if (revision != lastLoaded) {
                    data = load()
                    lastLoaded = revision
                }
            }
            val snapshot = data
            val options = remember(revision) { WidgetOptions.load(context, widgetId) }
            val colors = widgetColors(context)
            val today = LocalDate.now()
            val trip = snapshot?.let(options::resolve)
            val entries = remember(snapshot, trip) { snapshot?.expenses.orEmpty().filter { it.tripId == trip?.id } }
            val plan = remember(snapshot, trip) { trip?.budgetPlan(snapshot?.categoryBudgets.orEmpty()) }
            val series = remember(trip, entries, plan, options, today) {
                if (kind == WidgetKind.CHART && trip != null && plan != null) widgetSeries(trip, entries, plan, options.currency, today)
                else null
            }
            val chart = remember(series, colors) { series?.let { plotBitmap(it, colors) } }
            val settings = Intent(context, WidgetConfiguration::class.java)
                .setData(Uri.parse("tripwidget://${context.packageName}/configure/$widgetId"))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val recovery = GlanceModifier.clickable(actionStartActivity(settings))
            if (snapshot == null || trip == null || plan == null ||
                (kind == WidgetKind.CATEGORY && options.category == null)
            ) {
                WidgetUnavailable(
                    kind, colors, recovery, when {
                        snapshot == null -> "Open to reload"
                        snapshot.trips.isEmpty() -> "Add a trip to get started"
                        trip == null -> "Choose a trip"
                        else -> "Choose a category"
                    },
                )
            } else {
                val destination = when (kind) {
                    WidgetKind.QUICK -> WidgetRoute.ADD
                    WidgetKind.CHART -> WidgetRoute.CHART
                    WidgetKind.TODAY -> WidgetRoute.EXPENSES
                    WidgetKind.CATEGORY -> WidgetRoute.CATEGORY
                    WidgetKind.SNAPSHOT -> WidgetRoute.BUDGET
                }
                val click = GlanceModifier.clickable(actionStartActivity(
                    WidgetRoute.intent(context, widgetId, destination, trip.id, currency = series?.currency, category = options.category),
                )).let {
                    if (kind == WidgetKind.QUICK) it.semantics { contentDescription = "Add expense to ${trip.name}" }
                    else it
                }
                TripWidgetTile(kind, context, widgetId, trip, entries, plan, snapshot.categoriesById,
                    options.category, today, series, chart, colors, click)
            }
        }
    }
}

private fun widgetColors(context: Context): ColorScheme {
    val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    val mode = AppearanceMode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: AppearanceMode.SYSTEM
    val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    return tripColors(context, mode.isDark(dark), prefs.getBoolean("wallpaper_colors", false))
}

// The small bitmap avoids keeping a Compose chart alive on the launcher.
private fun plotBitmap(series: WidgetSeries, colors: ColorScheme): Bitmap? {
    if (series.amounts.isEmpty()) return null
    val bitmap = Bitmap.createBitmap(560, 210, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 4f; strokeCap = Paint.Cap.ROUND }
    val peak = maxOf(series.amounts.last(), series.goal ?: BigInteger.ZERO)
    val first = series.dates.first().toEpochDay()
    val days = (series.dates.last().toEpochDay() - first).coerceAtLeast(1)
    fun x(index: Int): Float = if (series.dates.size == 1) 280f
        else 7f + (series.dates[index].toEpochDay() - first).toFloat() / days * 546f
    fun y(value: BigInteger): Float = 202f - spendingFraction(value, peak).toFloat() * 194f
    val line = Path().apply {
        moveTo(x(0), y(series.amounts.first()))
        for (i in 1 until series.amounts.size) {
            lineTo(x(i), y(series.amounts[i - 1]))
            lineTo(x(i), y(series.amounts[i]))
        }
    }
    if (series.amounts.size > 1) {
        val area = Path(line).apply {
            lineTo(x(series.amounts.lastIndex), 202f)
            lineTo(x(0), 202f)
            close()
        }
        pen.shader = LinearGradient(
            0f, 8f, 0f, 202f, colors.primary.copy(alpha = 0.22f).toArgb(),
            colors.primary.copy(alpha = 0.03f).toArgb(), Shader.TileMode.CLAMP,
        )
        canvas.drawPath(area, pen)
        pen.shader = null
    }
    pen.color = colors.outlineVariant.copy(alpha = 0.74f).toArgb()
    pen.strokeWidth = 2f
    canvas.drawLine(7f, 105f, 553f, 105f, pen)
    canvas.drawLine(7f, 202f, 553f, 202f, pen)
    series.goal?.let { goal ->
        pen.strokeWidth = 4f
        pen.color = colors.tertiary.toArgb()
        pen.pathEffect = DashPathEffect(floatArrayOf(11f, 8f), 0f)
        canvas.drawLine(7f, y(goal), 553f, y(goal), pen)
        pen.pathEffect = null
    }
    pen.color = colors.primary.toArgb()
    pen.strokeWidth = 6f
    pen.strokeJoin = Paint.Join.ROUND
    pen.style = Paint.Style.STROKE
    canvas.drawPath(line, pen)
    pen.style = Paint.Style.FILL
    val finalX = x(series.amounts.lastIndex)
    val finalY = y(series.amounts.last())
    canvas.drawCircle(finalX, finalY, 8f, pen)
    pen.color = colors.surfaceContainerLowest.toArgb()
    canvas.drawCircle(finalX, finalY, 3f, pen)
    return bitmap
}
