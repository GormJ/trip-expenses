package com.lifetools.tripexpenses

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream

class TripViewModel(application: Application) : AndroidViewModel(application) {
    private val store = TripStore(application)
    private val appearance = application.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val _useWallpaperColors = MutableStateFlow(appearance.getBoolean("wallpaper_colors", false))
    private val _appearanceMode = MutableStateFlow(
        AppearanceMode.entries.firstOrNull { it.name == appearance.getString("mode", null) } ?: AppearanceMode.SYSTEM,
    )
    // Keep the original preference key so an upgrade preserves the selected bar style.
    private val _useMultiColorBars = MutableStateFlow(appearance.getBoolean("category_bar_colors", true))
    private val loadRequests = MutableStateFlow(0)
    private var sourcesInitialized = false
    private val _busy = MutableStateFlow(false)
    private val _loadFailed = MutableStateFlow(false)
    private val messages = Channel<String>(Channel.BUFFERED)
    internal val widgetRoute = MutableStateFlow<WidgetRoute?>(null)
    // The screen collects this only while STARTED. Stop Room observation when the last screen
    // leaves, but retain the most recent snapshot so returning to the app does not flash a spinner.
    @OptIn(ExperimentalCoroutinesApi::class)
    val data = loadRequests.flatMapLatest {
        flow {
            _loadFailed.value = false
            try {
                if (!sourcesInitialized) {
                    store.initialize()
                    sourcesInitialized = true
                }
                emitAll(store.observe())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _loadFailed.value = true
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)
    val busy = _busy.asStateFlow()
    val loadFailed = _loadFailed.asStateFlow()
    val notices = messages.receiveAsFlow()
    val useWallpaperColors = _useWallpaperColors.asStateFlow()
    internal val appearanceMode = _appearanceMode.asStateFlow()
    val useMultiColorBars = _useMultiColorBars.asStateFlow()

    fun setUseWallpaperColors(enabled: Boolean) {
        appearance.edit().putBoolean("wallpaper_colors", enabled).apply()
        _useWallpaperColors.value = enabled
        refreshWidgets()
    }

    internal fun setAppearanceMode(mode: AppearanceMode) {
        appearance.edit().putString("mode", mode.name).apply()
        _appearanceMode.value = mode
        refreshWidgets()
    }

    fun setUseMultiColorBars(enabled: Boolean) {
        appearance.edit().putBoolean("category_bar_colors", enabled).apply()
        _useMultiColorBars.value = enabled
    }

    fun load() {
        loadRequests.update { it + 1 }
    }

    fun createTrip(trip: Trip, done: () -> Unit) =
        perform("Couldn’t create the trip.") { store.createTrip(trip); refreshWidgets(); done() }

    fun selectTrip(id: String, done: () -> Unit) =
        perform("Couldn’t switch trips.") { store.selectTrip(id); refreshWidgets(); done() }

    fun deleteTrip(id: String, done: () -> Unit) =
        perform("Couldn’t delete the trip.") {
            store.deleteTrip(id)
            refreshWidgets()
            done()
            messages.send("Trip deleted")
        }

    fun saveCategory(category: CustomCategory, done: () -> Unit) =
        perform("Couldn’t save the category.") { store.saveCategory(category); refreshWidgets(); done() }

    internal fun moveCatalogItem(catalog: String, id: String, step: Int) =
        perform("Couldn’t change the order.") { store.moveCatalogItem(catalog, id, step) }

    internal fun saveTripSettings(trip: Trip, plan: BudgetPlan, done: () -> Unit) =
        perform("Couldn’t save the trip settings.") { store.saveTripSettings(trip, plan); refreshWidgets(); done() }

    fun saveExpense(expense: Expense, done: () -> Unit) =
        perform("Couldn’t save the expense.") {
            store.saveExpense(expense)
            refreshWidgets()
            val current = data.value
            if (current?.activeTrip?.id != expense.tripId) {
                current?.trips?.firstOrNull { it.id == expense.tripId }?.let {
                    messages.send("Expense saved to ${it.name}")
                }
            }
            done()
        }

    fun deleteExpense(id: String, done: () -> Unit) =
        deleteExpenses(setOf(id), done)

    fun deleteExpenses(ids: Set<String>, done: () -> Unit) =
        perform(if (ids.size == 1) "Couldn’t delete the expense." else "Couldn’t delete the selected expenses.") {
            store.deleteExpenses(ids)
            refreshWidgets()
            done()
        }

    fun saveSource(source: PaymentSource, done: () -> Unit) =
        perform("Couldn’t save the payment source.") { store.saveSource(source); done() }

    fun export(id: String, uri: Uri) = perform("Couldn’t write the CSV. Choose a writable location and try again.") {
        val report = store.report(id)
        withContext(Dispatchers.IO) {
            writeCsv(report) { getApplication<Application>().contentResolver.openOutputStream(uri, "wt") }
        }
        messages.send("Trip CSV saved")
    }

    fun share(id: String, done: (String) -> Unit) = perform("Couldn’t share the breakdown.") {
        val report = store.report(id)
        val breakdown = withContext(Dispatchers.Default) { report.breakdown() }
        done(breakdown)
    }

    // Send a refresh after the Room commit so home-screen reads see the complete change.
    private fun refreshWidgets() = WidgetClock.notifyChanged(getApplication())

    // Serialize short user-initiated writes and exports while allowing an in-flight save to finish.
    private fun perform(error: String, action: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                messages.send(error)
            } finally {
                _busy.value = false
            }
        }
    }

    override fun onCleared() { store.close() }
}

internal fun writeCsv(report: TripReport, open: () -> OutputStream?) {
    val stream = open() ?: throw IOException("No writable output stream")
    stream.bufferedWriter(Charsets.UTF_8).use(report::writeCsv)
}
