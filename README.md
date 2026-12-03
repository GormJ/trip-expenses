# Trip Expenses

An offline Android app for recording trip spending, comparing trips, and exporting expenses to a future Life Tools importer. Supports Android 8.0 and newer, with a forest green Material 3 theme in light and dark modes.

## Screenshots

These examples show [Trip Expenses 1.14](https://github.com/GormJ/trip-expenses/releases/tag/v1.14) with a fictional trip. The [latest release](https://github.com/GormJ/trip-expenses/releases/latest) may look different.

| Expense list | Add expense | Spending dashboard |
| --- | --- | --- |
| ![Expense list showing trip spending and budget in Trip Expenses 1.14](docs/screenshots/v1.14/expenses.png) | ![Add expense form in Trip Expenses 1.14](docs/screenshots/v1.14/expense-editor.png) | ![Spending dashboard in Trip Expenses 1.14](docs/screenshots/v1.14/dashboard.png) |

## Test on Windows

The workspace already has an Android 15 emulator set up. Open PowerShell in this project folder and run:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\Test-TripExpenses.ps1
```

The script opens a virtual phone with a cold boot, waits for Android to finish starting, then installs and opens the signed `TripExpenses.apk`. Allow a minute or two for startup. If the emulator loses its connection, the script can restart it once while keeping its apps and data. The execution policy option applies only to that PowerShell process. If Windows Firewall asks about `adb.exe`, leave Public and Private access unchecked. The script communicates with the emulator locally.

1. Create two test trips and add expenses in different categories. In **Add expense**, change **Trip** and save one expense to the other trip.
2. Add a named card and log one expense with the wallet checkbox on and one with it off. Check **Dashboard → Payment sources**.
3. Try both bar styles under **Settings → Dashboard bar colors** and compare the **Categories** and **Payment sources** tabs. Turn on **Cumulative spending** under **Dashboard → Over time**. In **Category share**, select **All trips** and compare **Separate pies** with **Combined pie** under the same spending summary.
4. Use the top-right menu to export CSV. Choose **Downloads** in the virtual phone’s file picker and open it in the emulator’s **Files** app.
5. Toggle the virtual phone’s dark theme and try **Settings → Wallpaper colors** in Trip Expenses. Close and reopen the app to check that your preference and expenses persist.
6. In the expense editor, scroll to **Receipt photo (optional)**. Take or choose a photo, save the expense, then reopen it to view, replace, or remove the attachment. Save again to commit a change.
7. Open **Manage payment sources**, edit a source, and give it an owner such as Alex. In **Dashboard → Filters → Payment source owner**, select Alex. The filter includes expenses paid from all of Alex’s assigned sources.

If the local emulator files are missing, start an Android virtual device in Android Studio’s **Device Manager**, then drag `TripExpenses.apk` from File Explorer onto the running emulator. Open **Trip Expenses** from its app drawer.

## Install on your phone

1. Sign in to GitHub on your phone with an account that has access to this private repository. [Download the latest signed APK](https://github.com/GormJ/trip-expenses/releases/latest/download/TripExpenses.apk) and open it from Downloads.
2. If Android asks to allow installs from Files, enable **Allow from this source** for the installation. You can turn it off afterward.
3. Open **Trip Expenses**, create a trip, and tap **Add expense**.

For an update, install the new APK over the existing app to keep your trip data. See the [changelog](CHANGELOG.md) and [all releases](https://github.com/GormJ/trip-expenses/releases).

### Verify the APK signature

Download the [public signing certificate](https://github.com/GormJ/trip-expenses/releases/latest/download/TripExpenses-signing-certificate.pem) for reference. Android verifies the signature when installing the APK. To check it yourself with Android SDK Build Tools, run `apksigner verify --print-certs TripExpenses.apk` and compare the signer certificate SHA-256 digest with `2babd29a96a7174125ce6daefcd18082d1ffc6b2e4a42af54740b1cf02d92cb2`. Keep the private signing key and password in a secure backup outside GitHub.

Use the trip name in the top bar to switch trips. When adding an expense, the **Trip** field starts with the open trip and lets you save to another trip without changing the open trip. The currency follows the selected trip’s default until you pick a currency yourself. The trip menu contains **Export trip CSV**, **Share trip breakdown**, and **Manage payment sources**.

In **Dashboard**, use **Trips** to compare several trips and **Filters** to narrow the spending charts. The summary keeps currency totals separate. In **Over time**, use the currency ticks to read the scale. Tap a point or select its row to see the exact period amount. **Cumulative spending** adds a running total to the plot and callout. The running total starts with the filtered expenses and is calculated separately for each currency.

Use **Add category** in the expense category picker, or **Manage categories** in the trip menu, to create a category with your choice of icon. Categories are available on every trip. Tap a bar in **Dashboard → Categories** or **Payment sources → Spending by source** to see the expenses behind it, then tap an expense to edit it. The list uses the same trips, currency, and filters as the bar.

Tap the summary card in **Expenses** or **Dashboard** to edit a trip’s name, locations, default currency, description, and budget. If the dashboard shows several trips, choose the trip to edit. Changing the default currency affects new expenses. Existing expenses and budgets keep their own currencies.

Use **Set trip total** to assign category amounts within a fixed limit. **Unassigned** shows the space left in the plan before any spending. Use **Sum categories** to calculate the trip total from the category amounts. **Dashboard → Budget → Overview** compares full-trip spending with the total, and **By category** lets you filter and edit individual allocations. Spending in other currencies is shown separately.

During an upgrade from 1.9, a trip with category budgets that exceed its previous total or have no total switches to **Sum categories** so each saved allocation is preserved.

**Settings → Dashboard bar colors** controls the bars in **Categories** and **Payment sources**. The default uses category colors and distinct colors for credit cards, debit cards, cash, other, and unspecified sources. **Category share** can show each trip’s pie or a combined pie for each currency. Tap a slice or legend row to highlight it. Tap it again to clear the highlight, or tap another category to switch. Card-use percentages count matching transactions for each card.

Open **Settings** to choose **System**, **Light**, or **Dark**. **Wallpaper colors** is a separate preference on Android 12 and newer. Forest green is the default palette.

Each expense can have one optional receipt photo. The camera or photo picker supplies the image, and the app keeps a private local copy when you save. The app accepts images up to 24 MB. [Android photo picker](https://developer.android.com/training/data-storage/shared/photo-picker)

The dashboard uses each payment source’s current owner for past and future expenses. Cash and Other can stay unassigned, or be assigned in **Manage payment sources**. Create a named cash source if different travelers keep separate cash.

Trips and expenses stay in the app’s local database. Export any trips you want to keep before clearing app data or uninstalling. The CSV is a record you can keep outside the app.

### Galaxy S24 Ultra check

The S24 Ultra shipped with Android 14 and an ARM64 Snapdragon processor. The signed APK supports Android 8.0 and newer and includes ARM64 libraries. Install it over an earlier signed build to keep your trips. [Samsung Galaxy S24 specifications](https://images.samsung.com/is/content/samsung/assets/us/2401/business/mobile/phones/galaxy/Galaxy_S24_Series_B2B_Spec_Sheet.pdf#page=2)

1. Open an existing trip and try adding or editing an expense in airplane mode. Check the currency and date pickers, and make sure the keyboard leaves **Save expense** reachable.
2. Try the dashboard and CSV export with your preferred display size, font size, and light or dark theme. Reopen the app after locking the screen and confirm that your trip and saved expenses are still there.
3. To check real battery usage, use the app normally, then leave the phone idle. Open **Settings → Battery → View details** to review the app’s usage. Samsung’s labels can vary with One UI updates. [Samsung battery usage guide](https://www.samsung.com/us/support/answer/ANS10002534/)

## Source guide

- The activity owns navigation, dialogs, and Android’s file picker and share sheet. [MainActivity.kt](app/src/main/java/com/lifetools/tripexpenses/MainActivity.kt)
- The view model owns screen state and starts Room observation only while a visible screen collects it. Short user-initiated saves and exports can finish if the app is backgrounded. [TripViewModel.kt](app/src/main/java/com/lifetools/tripexpenses/TripViewModel.kt)
- The Room store owns transactions and stable IDs. Reports use a consistent snapshot, and amounts are stored in integer minor units. [TripStore.kt](app/src/main/java/com/lifetools/tripexpenses/TripStore.kt) · [TripAnalytics.kt](app/src/main/java/com/lifetools/tripexpenses/TripAnalytics.kt)
- The editor preserves a trip’s default currency until the user picks a currency. The dashboard applies filters before aggregating, keeps currencies separate, and caches timeline drawing objects. [Editors.kt](app/src/main/java/com/lifetools/tripexpenses/Editors.kt) · [Dashboard.kt](app/src/main/java/com/lifetools/tripexpenses/Dashboard.kt)
- Pie drawing and touch detection share the same slice geometry. Each chart has its own selection, and legend rows expose that selection to accessibility services. [SelectablePie.kt](app/src/main/java/com/lifetools/tripexpenses/SelectablePie.kt)
- Forest palettes, wallpaper colors, and the shared ledger components live together in the appearance code. [TripTheme.kt](app/src/main/java/com/lifetools/tripexpenses/TripTheme.kt) · [LedgerUi.kt](app/src/main/java/com/lifetools/tripexpenses/LedgerUi.kt)

### Home-screen widgets

Touch and hold an empty area on your Android home screen, open **Widgets**, and find **Trip Expenses**. Each widget can follow the active trip or stay pinned to a trip chosen during setup. On launchers that support editing a placed widget, touch and hold it and choose its settings.

- **Trip snapshot** shows the trip total, budget balance, and a progress bar on taller tiles. Tap it to open the budget dashboard.
- **Quick add** opens the expense form with the destination trip, date, and currency prefilled. The amount field is focused. Review and save the expense in the app.
- **Cumulative spending** shows the daily running total for one currency and a dashed budget line when the currencies match. Tap it to open the interactive timeline.
- **Today & recent** shows today’s totals and expense count. Resize it taller for up to three recent expenses. Tap a row to edit that expense.
- **Category watch** shows spending against one built-in or custom category budget. Tap the card to open that category’s budget view.

Widget previews use sample data. Your widget replaces it with local trip data after setup. Widget amounts stay separated by currency.

### Battery behavior

The app schedules no polling. Widgets update after relevant changes and use a single inexact, non-waking day rollover while a date-sensitive widget is placed. Glance uses Android’s job scheduler for short rendering sessions. Charts inside the app are static between interactions. Hardware battery usage should be measured on the phone. [Android dumpsys reference](https://developer.android.com/tools/dumpsys)

In the v1.3 Android 15 emulator smoke check, the open dashboard rendered zero additional frames and used zero app CPU ticks during 15 seconds of idle time. A 12-second background sample used three app CPU ticks. The emulator reported zero scheduled jobs, alarms, active services, and held wake locks for the app at the time of the check.

## CSV v1 for Life Tools

```csv
trip_id,trip_name,expense_id,expense_date,category,title,amount,currency,description,payment_source_id,payment_source_type,payment_source_name,digital_wallet
```

- The file uses UTF-8, CRLF record endings, and standard double-quote CSV escaping for commas, quotes, and line breaks. A trip with no expenses exports just the header.
- One row represents one expense. Use `expense_id` to match the same entry across repeated exports and `trip_id` to group a trip. Both are UUIDs. A source ID is a UUID or the built-in ID `builtin-cash` or `builtin-other`.
- `expense_date` is a local calendar date in `YYYY-MM-DD` format. `amount` is a positive decimal in major units with a period as decimal separator and the precision of the ISO 4217 `currency`, such as `1200,JPY` or `12.50,USD`.
- Built-in category keys are `food_drink`, `lodging`, `transport`, `activities`, `shopping`, and `other`. Custom categories use `custom-` followed by a UUID, which stays the same when the category is renamed. Unfilled titles and descriptions are empty fields.
- Source types are `cash`, `credit_card`, `debit_card`, and `other`. The four payment fields are empty when the source is unspecified. Otherwise, `digital_wallet` is `true` or `false`. A card’s ID stays the same whether you use it physically or through a digital wallet, and when you rename it.
- Receipt photos and payment-source owners are available in the app. CSV v1 keeps its existing columns.

## Build from source

Use JDK 17 and the Android SDK with platform API 37.1 and Build Tools 36.0.0. In Android Studio, open the repository folder. For a command-line build, set `JAVA_HOME` and `ANDROID_HOME` in your shell.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest
.\gradlew.bat :app:assembleRelease
```

Run the connected tests on a fresh emulator or test install. The release build produces an unsigned APK in `app/build/outputs/apk/release`. Align it with the SDK’s `zipalign` and sign it with `apksigner`. Use the same private signing key for in-place updates and increase `versionCode` for each release. The local build’s key is in the ignored `.signing` directory. Its saved password is protected by Windows for the account that generated it. Keep both files private.
