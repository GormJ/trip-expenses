package com.lifetools.tripexpenses

import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import org.junit.Rule
import org.junit.Test
import java.util.Currency

class TripExpensesTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun tripLoggingDashboardAndRoomPersistence() {
        check(WidgetKind.entries.map { it.createWidget()::class }.toSet().size == WidgetKind.entries.size)
        awaitText("Create trip")
        ui.onNodeWithContentDescription("App menu").performClick()
        click("Settings")
        val wallpaper = ui.onNode(hasText("Wallpaper colors") and hasClickAction())
        wallpaper.assertIsOff()
        ui.onNode(hasText("System") and hasClickAction()).assertIsSelected()
        ui.onNode(hasText("Dark") and hasClickAction()).performClick().assertIsSelected()
        if (Build.VERSION.SDK_INT >= 31) {
            wallpaper.performClick().assertIsOn()
            ui.onNode(hasText("Dark") and hasClickAction()).assertIsSelected()
            wallpaper.performClick().assertIsOff()
        } else {
            wallpaper.assertIsNotEnabled()
        }
        ui.activityRule.scenario.recreate()
        ui.onNode(hasText("Dark") and hasClickAction()).assertIsSelected()
        ui.onNode(hasText("Light") and hasClickAction()).performClick().assertIsSelected()
        ui.onNode(hasText("System") and hasClickAction()).performClick().assertIsSelected()
        ui.onNodeWithText("Single color").performScrollTo().performClick().assertIsSelected()
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText("Single color").performScrollTo().assertIsSelected()
        ui.onNodeWithText("By category or source type").performScrollTo().performClick().assertIsSelected()
        click("Done")

        click("Create trip")
        enter("Trip name", "Honeymoon draft")
        val homeCurrency = Money.defaultCurrency()
        enter("Budget ($homeCurrency, optional)", "100", scroll = true)
        confirmTrip()
        ui.waitUntil(8_000) {
            runCatching { ui.onNodeWithContentDescription("Add expense").fetchSemanticsNode() }.isSuccess
        }
        awaitText("Trip budget · ${Money.display(10000L, homeCurrency)}")
        click("Edit trip")
        ui.onNodeWithText("Trip name").performTextReplacement("Honeymoon")
        enter("Locations (optional)", "Lisbon, Porto")
        enter("Trip description (optional)", "City break", scroll = true)
        click("Save changes")
        awaitText("Honeymoon")

        startExpense("14.25")
        enter("Title or merchant (optional)", "Target")
        click("Payment source", scroll = true)
        click("Add payment source")
        enter("Source name", "Chase Sapphire")
        enter("Owner (optional)", "Alex")
        click("Save source")
        awaitText("Chase Sapphire")
        ui.onNode(hasText("Paid through a digital wallet") and hasClickAction())
            .performScrollTo().assertIsOff().performClick().assertIsOn()
        enter("Description (optional)", "Sunscreen, snacks", scroll = true)
        click("Save expense")
        awaitText("Target")

        startExpense("5.75")
        enter("Title or merchant (optional)", "Hotel deposit")
        click("Category", scroll = true)
        click("Lodging")
        click("Payment source", scroll = true)
        click("Chase Sapphire")
        ui.onNode(hasText("Paid through a digital wallet") and hasClickAction()).performScrollTo().assertIsOff()
        click("Save expense")
        awaitText("2 expenses")

        ui.onNodeWithText("Target").performClick()
        ui.onNode(hasText("Paid through a digital wallet") and hasClickAction()).performScrollTo().assertIsOn()
        ui.onNodeWithText("Title or merchant (optional)").performScrollTo().performTextReplacement("Target Express")
        click("Save expense")
        awaitText("Target Express")

        ui.onNodeWithContentDescription("Trip actions").performClick()
        click("Manage payment sources")
        ui.onNode(hasText("Chase Sapphire") and hasText("Edit") and hasClickAction()).performClick()
        ui.onNodeWithText("Alex").assertIsDisplayed()
        ui.onNodeWithText("Source name").performTextReplacement("Travel Visa")
        click("Save source")
        awaitText("Travel Visa")
        click("Close")
        val pages = ui.onNodeWithTag("trip-pages")
        ui.onNodeWithText("Expenses").assertIsSelected()
        pages.performTouchInput {
            swipe(Offset(width * .58f, height * .65f), Offset(width * .53f, height * .65f), durationMillis = 450)
        }
        ui.onNodeWithText("Expenses").assertIsSelected()
        pages.performTouchInput {
            swipe(Offset(width * .58f, height * .65f), Offset(width * .37f, height * .68f), durationMillis = 850)
        }
        ui.onNodeWithText("Dashboard").assertIsSelected()
        check(ui.onAllNodesWithText("Single color").fetchSemanticsNodes().isEmpty())
        val dashboard = ui.onNodeWithTag("dashboard")
        dashboard.performScrollToNode(hasText("Lodging"))
        click("Lodging")
        ui.onNodeWithTag("category-expenses").assertIsDisplayed()
        pages.performTouchInput {
            swipe(Offset(width * .37f, height * .65f), Offset(width * .58f, height * .68f), durationMillis = 850)
        }
        ui.onNodeWithText("Expenses").assertIsSelected()
        ui.onNodeWithText("Target Express").assertIsDisplayed()
        click("Dashboard")
        ui.onNodeWithText("Dashboard").assertIsSelected()
        ui.onNodeWithTag("category-expenses").assertIsDisplayed().performScrollToNode(hasText("Hotel deposit"))
        ui.onNode(hasText("Hotel deposit") and hasClickAction() and hasAnyAncestor(hasTestTag("category-expenses")))
            .assertIsDisplayed().performClick()
        awaitText("Edit expense")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("category-expenses").assertIsDisplayed()
        ui.onNodeWithContentDescription("Back to categories").performClick()
        dashboard.performScrollToNode(hasText("Budget"))
        click("Budget")
        dashboard.performScrollToNode(hasText("Remaining"))
        check(ui.onAllNodesWithText(Money.display(8000L, homeCurrency)).fetchSemanticsNodes().isNotEmpty())
        dashboard.performScrollToNode(hasText("By category"))
        click("By category")
        dashboard.performScrollToNode(hasText("Add category budget"))
        click("Add category budget")
        click("Lodging")
        enter("Lodging ($homeCurrency)", "125", scroll = true)
        ui.onNodeWithText("Save changes").assertIsNotEnabled()
        ui.onNodeWithText("Lodging ($homeCurrency)").performTextReplacement("25")
        ui.onNodeWithText(Money.display(7500L, homeCurrency)).performScrollTo().assertIsDisplayed()
        click("Save changes")
        dashboard.performScrollToNode(hasText(Money.display(1925L, homeCurrency)))
        ui.onNodeWithText(Money.display(1925L, homeCurrency)).assertIsDisplayed()
        dashboard.performScrollToNode(hasText("Category filter"))
        click("Category filter")
        click("With spending or a budget")
        dashboard.performScrollToNode(hasText("Other"))
        ui.onNodeWithText("Other").assertIsDisplayed()
        dashboard.performScrollToNode(hasText("Over time"))
        click("Over time")
        dashboard.performScrollToNode(hasText("Cumulative spending"))
        ui.onNodeWithText("Cumulative spending").assertIsNotSelected().performClick().assertIsSelected()
        dashboard.performScrollToNode(hasText("Per period"))
        ui.onNodeWithText("Per period").assertIsDisplayed()
        val timelineCurrency = Money.defaultCurrency()
        val timelineTag = "timeline-plot-$timelineCurrency"
        dashboard.performScrollToNode(hasTestTag(timelineTag))
        val timeline = ui.onNodeWithTag(timelineTag)
        val callout = ui.onNodeWithTag("timeline-callout-$timelineCurrency")
        ui.onNodeWithContentDescription("$timelineCurrency vertical axis", substring = true).assertIsDisplayed()
        timeline.performTouchInput { click(center) }
        callout.assertIsDisplayed()
        ui.onNodeWithText("Per period · ${Money.display(2000L, timelineCurrency)}").assertIsDisplayed()
        ui.onNodeWithText("Cumulative · ${Money.display(2000L, timelineCurrency)}").assertIsDisplayed()
        timeline.performTouchInput { click(center) }
        callout.assertDoesNotExist()
        dashboard.performScrollToNode(hasText("Cumulative spending"))
        ui.onNodeWithText("Cumulative spending").performClick().assertIsNotSelected()
        dashboard.performScrollToNode(hasTestTag(timelineTag))
        timeline.performTouchInput { click(center) }
        ui.onNodeWithText("Per period · ${Money.display(2000L, timelineCurrency)}").assertIsDisplayed()
        ui.onNodeWithText("Cumulative · ${Money.display(2000L, timelineCurrency)}").assertDoesNotExist()
        dashboard.performScrollToNode(hasText("Payment sources"))
        click("Payment sources")
        dashboard.performScrollToNode(hasText("Travel Visa"))
        click("Travel Visa")
        ui.onNodeWithTag("source-expenses").assertIsDisplayed()
        click("Target Express")
        awaitText("Edit expense")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithTag("source-expenses").assertIsDisplayed()
        ui.onNodeWithContentDescription("Back to payment sources").performClick()
        dashboard.performScrollToNode(hasText("Digital wallet: 1 (50%)"))
        ui.onNodeWithText("Digital wallet: 1 (50%)").assertIsDisplayed()
        dashboard.performScrollToNode(hasText("Physical card: 1 (50%)"))
        ui.onNodeWithText("Physical card: 1 (50%)").assertIsDisplayed()

        click("Honeymoon")
        click("Create trip")
        enter("Trip name", "Weekend")
        val defaultCurrency = Money.defaultCurrency()
        val weekendCurrency = if (defaultCurrency == "JPY") "USD" else "JPY"
        click("Default currency")
        selectCurrency(weekendCurrency)
        confirmTrip()
        awaitText("Weekend")
        ui.onNodeWithText("Trip budget", substring = true).assertDoesNotExist()
        startExpense("12", weekendCurrency)
        click("Payment source", scroll = true)
        click("Cash")
        click("Save expense")
        awaitText("1 expense")
        click("Dashboard")
        click("Trips")
        click("All trips")
        click("Apply trips")
        click("Category share")
        dashboard.performScrollToNode(hasText("Spending dashboard"))
        ui.onNodeWithText("Spending dashboard").assertIsDisplayed()
        dashboard.performScrollToNode(hasText("100%"))
        check(ui.onAllNodesWithText("100%").fetchSemanticsNodes().isNotEmpty())
        dashboard.performScrollToNode(hasText("Honeymoon"))
        ui.onNodeWithText("Honeymoon").assertIsDisplayed()
        checkPieSelection(defaultCurrency, dashboard)
        dashboard.performScrollToNode(hasText("Combined pie"))
        click("Combined pie")
        dashboard.performScrollToNode(hasText("All trips combined"))
        check(ui.onAllNodesWithText("All trips combined").fetchSemanticsNodes().isNotEmpty())
        dashboard.performScrollToNode(hasText("Separate pies"))
        click("Separate pies")
        dashboard.performScrollToNode(hasText("Honeymoon"))
        dashboard.performScrollToNode(hasText("By trip"))
        click("By trip")
        dashboard.performScrollToNode(hasText("3 expenses"))
        ui.onNodeWithText("3 expenses").assertIsDisplayed()
        dashboard.performScrollToNode(hasText("Filters"))
        click("Filters")
        click("Payment source owner", scroll = true)
        click("Alex")
        click("Apply filters")
        awaitText("2 expenses")

        ui.activityRule.scenario.recreate()
        awaitText("Weekend")
        click("Expenses")
        awaitText("1 expense")

        startExpense("9", weekendCurrency)
        ui.onNode(hasText("Trip") and hasText("Weekend") and hasClickAction()).assertIsDisplayed()
        click("Trip")
        click("Honeymoon")
        ui.onNodeWithText("Amount ($defaultCurrency)").assertIsDisplayed()
        click("Currency")
        selectCurrency(weekendCurrency)
        click("Trip")
        click("Weekend")
        click("Trip")
        click("Honeymoon")
        ui.onNodeWithText("Amount ($weekendCurrency)").assertIsDisplayed()
        enter("Title or merchant (optional)", "Trip picker receipt")
        click("Category", scroll = true)
        click("Add category")
        enter("Category name", "Travel supplies")
        ui.onNodeWithText("Bag").performScrollTo().performClick()
        click("Save category")
        click("Save expense")
        awaitText("Expense saved to Honeymoon")
        awaitText("1 expense")
        click("Weekend")
        click("Honeymoon")
        awaitText("Trip picker receipt")
        ui.onNodeWithText("Travel supplies").assertIsDisplayed()

        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        awaitText("Trip picker receipt")
        click("Dashboard")
        click("Edit trip")
        ui.onNodeWithText("Lisbon, Porto").assertIsDisplayed()
        ui.onNodeWithText("City break").assertIsDisplayed()
        click("Sum categories", scroll = true)
        ui.onNodeWithText(Money.display(2500L, homeCurrency)).performScrollTo().assertIsDisplayed()
        click("Save changes")
        click("Expenses")
        awaitText("Trip budget · ${Money.display(2500L, homeCurrency)}")

        ui.activityRule.scenario.onActivity { activity ->
            val model = ViewModelProvider(activity)[TripViewModel::class.java]
            val pinned = checkNotNull(model.data.value?.trips?.firstOrNull { it.name == "Weekend" })
            model.widgetRoute.value = checkNotNull(WidgetRoute.from(
                WidgetRoute.intent(activity, 101, WidgetRoute.ADD, pinned.id),
            ))
        }
        awaitText("Amount ($weekendCurrency)")
        ui.onNodeWithText("Amount ($weekendCurrency)").assertIsDisplayed().performTextInput("7")
        enter("Title or merchant (optional)", "Widget purchase")
        click("Save expense")
        awaitText("Widget purchase")
        ui.activityRule.scenario.onActivity { activity ->
            check(ViewModelProvider(activity)[TripViewModel::class.java].data.value?.activeTrip?.name == "Honeymoon")
        }
        val expenseList = ui.onNodeWithTag("expense-list")
        val row = ui.onNode(hasText("Widget purchase") and hasClickAction() and hasAnyAncestor(hasTestTag("expense-list")))
        val otherRow = ui.onNode(hasText("Cash") and hasClickAction() and hasAnyAncestor(hasTestTag("expense-list")))
        row.performTouchInput { longClick() }
        row.assertIsSelected()
        otherRow.performClick().assertIsSelected()
        val deleteSelected = ui.onNode(hasText("Delete selected") and hasClickAction())
        deleteSelected.performSemanticsAction(SemanticsActions.OnClick) { it() }
        awaitText("Delete 2 expenses?")
        click("Cancel")
        row.assertIsSelected()
        click("Clear")
        val origin = expenseList.fetchSemanticsNode().boundsInRoot.topLeft
        val start = row.fetchSemanticsNode().boundsInRoot.center - origin
        val end = otherRow.fetchSemanticsNode().boundsInRoot.center - origin
        expenseList.performTouchInput {
            down(start)
            advanceEventTime(650)
            moveTo(start + (end - start) / 2f)
            moveTo(end)
            up()
        }
        row.assertIsSelected()
        otherRow.assertIsSelected()
        deleteSelected.performSemanticsAction(SemanticsActions.OnClick) { it() }
        click("Delete")
        awaitText("No expenses yet. Tap Add expense to log your first purchase.")
    }

    private fun startExpense(amount: String, currency: String = Money.defaultCurrency()) {
        ui.onNodeWithContentDescription("Add expense").performClick()
        val field = ui.onNodeWithText("Amount ($currency)")
        field.performTextInput(amount)
        field.performImeAction()
    }

    private fun checkPieSelection(currency: String, dashboard: SemanticsNodeInteraction) {
        val lodging = ui.onNodeWithTag("pie-legend-$currency-lodging")
        val other = ui.onNodeWithTag("pie-legend-$currency-other")
        val pie = ui.onNodeWithTag("category-pie-$currency")
        dashboard.performScrollToNode(hasTestTag("category-pie-$currency"))
        lodging.assertIsNotSelected().performClick().assertIsSelected()
        pie.performTouchInput { click(center + Offset(width * 0.24f, 0f)) }
        lodging.assertIsNotSelected()
        other.assertIsSelected()
        pie.performTouchInput { click(center + Offset(width * 0.24f, 0f)) }
        other.assertIsNotSelected()
        pie.performTouchInput { click(center + Offset(-width * 0.24f, -height * 0.20f)) }
        lodging.assertIsSelected().performClick().assertIsNotSelected()
    }

    private fun selectCurrency(code: String) {
        enter("Search currencies", code)
        click("$code · ${Currency.getInstance(code).displayName}")
    }

    private fun confirmTrip() {
        ui.onNodeWithTag("confirm-trip").assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
    }

    private fun click(text: String, scroll: Boolean = false) {
        val nodes = ui.onAllNodes(hasText(text) and hasClickAction())
        val matching = nodes.fetchSemanticsNodes()
        val node = if (matching.isEmpty()) ui.onNodeWithText(text) else nodes[matching.lastIndex]
        if (scroll) node.performScrollTo()
        node.performClick()
    }

    private fun enter(label: String, value: String, scroll: Boolean = false) {
        val node = ui.onNodeWithText(label)
        if (scroll) node.performScrollTo()
        node.performTextInput(value)
    }

    private fun awaitText(text: String) {
        ui.waitUntil(8_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
}
