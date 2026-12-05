package com.lifetools.tripexpenses

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class WidgetConfiguration : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(Activity.RESULT_CANCELED, result)
        val kind = WidgetKind.resolve(this, id)
        if (kind == null) {
            finish()
            return
        }
        val initial = WidgetOptions.load(this, id)
        val prefs = getSharedPreferences("appearance", Context.MODE_PRIVATE)
        setContent {
            val mode = AppearanceMode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: AppearanceMode.SYSTEM
            TripTheme(prefs.getBoolean("wallpaper_colors", false), mode.isDark(androidx.compose.foundation.isSystemInDarkTheme())) {
                var data by remember { mutableStateOf<TripData?>(null) }
                var error by remember { mutableStateOf<String?>(null) }
                var selectedTrip by rememberSaveable { mutableStateOf(initial.trip) }
                var currency by rememberSaveable { mutableStateOf(initial.currency) }
                var category by rememberSaveable { mutableStateOf(initial.category) }
                var picker by rememberSaveable { mutableStateOf<String?>(null) }
                var saving by remember { mutableStateOf(false) }
                BackHandler(enabled = saving) {}
                LaunchedEffect(Unit) {
                    try {
                        data = readWidgetData(this@WidgetConfiguration)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        error = "Couldn’t open your trips."
                    }
                }
                val snapshot = data
                val trip = snapshot?.trips?.firstOrNull { it.id == selectedTrip }
                val categoryNames = categoryChoices(snapshot?.customCategories.orEmpty(), snapshot?.categoryOrder.orEmpty())
                Scaffold(topBar = {
                    TopAppBar(
                        title = { Text(kind.label) },
                        navigationIcon = { TextButton(onClick = { finish() }, enabled = !saving) { Text("Cancel") } },
                    )
                }) { padding ->
                    Column(
                        Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ChoiceField(
                            "Trip", if (selectedTrip == null) "Follow active trip" else trip?.name ?: "Choose a trip",
                            enabled = snapshot != null && !saving,
                        ) { picker = "trip" }
                        if (kind == WidgetKind.CATEGORY) {
                            ChoiceField(
                                "Category", categoryNames.firstOrNull { it.value == category }?.label ?: "Choose a category",
                                enabled = snapshot != null && !saving,
                            ) { picker = "category" }
                        }
                        if (kind == WidgetKind.CHART) {
                            ChoiceField("Chart currency", currency ?: "Automatic", enabled = snapshot != null && !saving) {
                                picker = "currency-mode"
                            }
                        }
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        if (snapshot != null && snapshot.trips.isEmpty()) {
                            Text("Create a trip in Trip Expenses. Widgets that follow the active trip will update automatically.")
                            TextButton(onClick = { startActivity(Intent(this@WidgetConfiguration, MainActivity::class.java)) }) {
                                Text("Open Trip Expenses")
                            }
                        }
                        Button(
                            enabled = snapshot != null && !saving && (selectedTrip == null || trip != null) &&
                                (kind != WidgetKind.CATEGORY || categoryNames.any { it.value == category }),
                            onClick = {
                                saving = true
                                lifecycleScope.launch {
                                    try {
                                        WidgetOptions(selectedTrip, currency, category).persist(this@WidgetConfiguration, id)
                                        val glance = GlanceAppWidgetManager(this@WidgetConfiguration).getGlanceIdBy(id)
                                        kind.createWidget().update(this@WidgetConfiguration, glance)
                                        WidgetClock.notifyChanged(this@WidgetConfiguration)
                                        setResult(Activity.RESULT_OK, result)
                                        finish()
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        initial.persist(this@WidgetConfiguration, id)
                                        error = "Couldn’t update this widget."
                                    } finally {
                                        saving = false
                                    }
                                }
                            },
                        ) { Text("Save widget") }
                    }
                }
                when (picker) {
                    "trip" -> ChoiceDialog(
                        "Widget trip",
                        listOf(Choice("", "Follow active trip")) + snapshot?.trips.orEmpty().map { Choice(it.id, it.name) },
                        selectedTrip.orEmpty(), { picker = null },
                    ) { selectedTrip = it.ifEmpty { null }; picker = null }
                    "category" -> ChoiceDialog("Widget category", categoryNames, category, { picker = null }) {
                        category = it; picker = null
                    }
                    "currency-mode" -> ChoiceDialog(
                        "Chart currency", listOf(Choice("", "Automatic"), Choice("choose", "Choose a currency")),
                        if (currency == null) "" else "choose", { picker = null },
                    ) {
                        if (it.isEmpty()) { currency = null; picker = null } else picker = "currency"
                    }
                    "currency" -> CurrencyPicker(currency ?: trip?.defaultCurrency ?: Money.defaultCurrency(), { picker = null }) {
                        currency = it; picker = null
                    }
                }
            }
        }
    }
}
