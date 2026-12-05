package com.lifetools.tripexpenses

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import java.math.BigInteger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.Locale

@Entity(tableName = "trips")
data class Trip(
    @PrimaryKey val id: String,
    val name: String,
    val defaultCurrency: String,
    val createdAt: Long,
    val budgetMinor: Long? = null,
    @androidx.room.ColumnInfo(defaultValue = "''") val locations: String = "",
    @androidx.room.ColumnInfo(defaultValue = "''") val description: String = "",
    @androidx.room.ColumnInfo(defaultValue = "0") val budgetFromCategories: Boolean = false,
    val budgetCurrency: String? = null,
) {
    val planCurrency get() = budgetCurrency ?: defaultCurrency
}

@Entity(tableName = "custom_categories", indices = [Index(value = ["nameKey"], unique = true)])
data class CustomCategory(
    @PrimaryKey val id: String,
    val name: String,
    val nameKey: String,
    val iconKey: String,
)

@Entity(
    tableName = "category_budgets",
    primaryKeys = ["tripId", "categoryKey"],
    foreignKeys = [ForeignKey(entity = Trip::class, parentColumns = ["id"], childColumns = ["tripId"], onDelete = ForeignKey.CASCADE)],
)
data class CategoryBudget(val tripId: String, val categoryKey: String, val amountMinor: Long)

@Entity(tableName = "payment_sources")
data class PaymentSource(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val ownerName: String? = null,
) {
    val isCard get() = type == CREDIT || type == DEBIT
    val supportsWallet get() = type != CASH
    val isBuiltIn get() = id == CASH_ID || id == OTHER_ID
    val ownerKey get() = ownerName?.lowercase(Locale.ROOT)

    companion object {
        const val CASH = "cash"
        const val CREDIT = "credit_card"
        const val DEBIT = "debit_card"
        const val OTHER = "other"
        const val CASH_ID = "builtin-cash"
        const val OTHER_ID = "builtin-other"

        val defaults = listOf(
            PaymentSource(CASH_ID, "Cash", CASH),
            PaymentSource(OTHER_ID, "Other", OTHER),
        )
    }
}

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(entity = Trip::class, parentColumns = ["id"], childColumns = ["tripId"]),
        ForeignKey(
            entity = PaymentSource::class,
            parentColumns = ["id"],
            childColumns = ["paymentSourceId"],
        ),
    ],
    indices = [Index("tripId", "date"), Index("paymentSourceId")],
)
data class Expense(
    @PrimaryKey val id: String,
    val tripId: String,
    val date: String,
    val category: String,
    val title: String,
    val amountMinor: Long,
    val currency: String,
    val description: String,
    val paymentSourceId: String?,
    val digitalWallet: Boolean,
    val createdAt: Long,
    val receiptId: String? = null,
)

@Entity(tableName = "preferences")
data class TripPreference(@PrimaryKey val id: Int = 0, val activeTripId: String)

@Entity(tableName = "catalog_order", primaryKeys = ["catalog", "itemId"])
data class CatalogPosition(val catalog: String, val itemId: String, val position: Int)

data class TripData(
    val trips: List<Trip> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val sources: List<PaymentSource> = emptyList(),
    val activeTripId: String? = null,
    val customCategories: List<CustomCategory> = emptyList(),
    val categoryBudgets: List<CategoryBudget> = emptyList(),
    val categoryOrder: List<String> = emptyList(),
) {
    val activeTrip get() = trips.firstOrNull { it.id == activeTripId } ?: trips.firstOrNull()
    val sourcesById get() = sources.associateBy { it.id }
    val categoriesById get() = customCategories.associateBy { it.id }
}

// A name can be reused across sources. Use one display spelling for the dashboard.
internal fun List<PaymentSource>.owners(): Map<String, String> =
    mapNotNull { source -> source.ownerKey?.let { it to checkNotNull(source.ownerName) } }
        .distinctBy { it.first }.sortedBy { it.first }.toMap()

@Dao
interface TripDao {
    @Query("SELECT itemId FROM catalog_order WHERE catalog = :catalog ORDER BY position")
    suspend fun catalogOrder(catalog: String): List<String>

    @Query("DELETE FROM catalog_order WHERE catalog = :catalog")
    suspend fun clearCatalogOrder(catalog: String)

    @Insert
    suspend fun insertCatalogOrder(positions: List<CatalogPosition>)

    @Query("SELECT * FROM trips ORDER BY createdAt DESC, id")
    suspend fun trips(): List<Trip>

    @Query("SELECT * FROM expenses ORDER BY date DESC, createdAt DESC, id")
    suspend fun expenses(): List<Expense>

    @Query("SELECT * FROM expenses WHERE tripId = :id ORDER BY date, createdAt, id")
    suspend fun tripExpenses(id: String): List<Expense>

    @Query("SELECT receiptId FROM expenses WHERE id = :id")
    suspend fun receiptId(id: String): String?

    @Query("SELECT receiptId FROM expenses WHERE receiptId IS NOT NULL")
    suspend fun receiptIds(): List<String>

    @Query("SELECT * FROM trips WHERE id = :id")
    suspend fun trip(id: String): Trip?

    @Query("SELECT * FROM payment_sources ORDER BY name COLLATE NOCASE, id")
    suspend fun sources(): List<PaymentSource>

    @Query("SELECT * FROM custom_categories ORDER BY nameKey, id")
    suspend fun categories(): List<CustomCategory>

    @Query("SELECT * FROM preferences WHERE id = 0")
    suspend fun preference(): TripPreference?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seedSources(sources: List<PaymentSource>)

    @Upsert
    suspend fun saveTrip(trip: Trip)

    @Query("DELETE FROM trips WHERE id = :id")
    suspend fun deleteTrip(id: String)

    @Query("DELETE FROM expenses WHERE tripId = :tripId")
    suspend fun deleteTripExpenses(tripId: String)

    @Query("SELECT * FROM category_budgets ORDER BY tripId, categoryKey")
    suspend fun categoryBudgets(): List<CategoryBudget>

    @Insert
    suspend fun insertCategoryBudgets(budgets: List<CategoryBudget>)

    @Query("DELETE FROM category_budgets WHERE tripId = :tripId")
    suspend fun deleteCategoryBudgets(tripId: String)

    @Upsert
    suspend fun saveCategory(category: CustomCategory)

    @Upsert
    suspend fun savePreference(preference: TripPreference)

    @Query("DELETE FROM preferences WHERE id = 0")
    suspend fun clearTripPreference()

    @Upsert
    suspend fun saveExpense(expense: Expense)

    @Upsert
    suspend fun saveSource(source: PaymentSource)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpense(id: String)
}

@Database(
    entities = [Trip::class, Expense::class, PaymentSource::class, TripPreference::class, CustomCategory::class, CategoryBudget::class, CatalogPosition::class],
    version = 6,
    exportSchema = true,
)
abstract class TripDatabase : RoomDatabase() {
    abstract fun dao(): TripDao
}

private val migration1To2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN receiptId TEXT")
        db.execSQL("ALTER TABLE payment_sources ADD COLUMN ownerName TEXT")
    }
}

private val migration2To3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE trips ADD COLUMN budgetMinor INTEGER")
        db.execSQL(
            "CREATE TABLE custom_categories (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, nameKey TEXT NOT NULL, iconKey TEXT NOT NULL)",
        )
        db.execSQL("CREATE UNIQUE INDEX index_custom_categories_nameKey ON custom_categories (nameKey)")
    }
}

private val migration3To4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE category_budgets (tripId TEXT NOT NULL, categoryKey TEXT NOT NULL, amountMinor INTEGER NOT NULL, " +
                "PRIMARY KEY(tripId, categoryKey), FOREIGN KEY(tripId) REFERENCES trips(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
    }
}

private val migration4To5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE trips ADD COLUMN locations TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE trips ADD COLUMN description TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE trips ADD COLUMN budgetFromCategories INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE trips ADD COLUMN budgetCurrency TEXT")
        val allocations = mutableMapOf<String, BigInteger>()
        db.query("SELECT tripId, amountMinor FROM category_budgets").use { rows ->
            while (rows.moveToNext()) {
                val id = rows.getString(0)
                allocations[id] = (allocations[id] ?: BigInteger.ZERO) + BigInteger.valueOf(rows.getLong(1))
            }
        }
        val derivedTrips = mutableListOf<String>()
        db.query("SELECT id, budgetMinor FROM trips").use { rows ->
            while (rows.moveToNext()) {
                val id = rows.getString(0)
                val allocated = allocations[id] ?: continue
                // Older versions allowed categories to exceed the total. Keep every allocation.
                if (rows.isNull(1) || allocated > BigInteger.valueOf(rows.getLong(1))) derivedTrips += id
            }
        }
        db.execSQL("UPDATE trips SET budgetCurrency = defaultCurrency WHERE budgetMinor IS NOT NULL")
        derivedTrips.forEach { id ->
            db.execSQL(
                "UPDATE trips SET budgetFromCategories = 1, budgetCurrency = defaultCurrency, budgetMinor = NULL WHERE id = ?",
                arrayOf(id),
            )
        }
    }
}

private val migration5To6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE catalog_order (catalog TEXT NOT NULL, itemId TEXT NOT NULL, position INTEGER NOT NULL, PRIMARY KEY(catalog, itemId))",
        )
    }
}

class TripStore(context: Context) {
    private val database = Room.databaseBuilder(
        context.applicationContext, TripDatabase::class.java, "trip-expenses.db",
    ).addMigrations(migration1To2, migration2To3, migration3To4, migration4To5, migration5To6).build()
    private val dao = database.dao()
    private val receipts = ReceiptFiles(context.applicationContext)

    // Room signals actual table writes. Read one transaction so a new trip and its active-trip
    // preference reach the UI together, even when inserts or exports overlap a screen update.
    fun observe(): Flow<TripData> = database.invalidationTracker
        .createFlow("trips", "expenses", "payment_sources", "preferences", "custom_categories", "category_budgets", "catalog_order")
        .map { snapshot() }.distinctUntilChanged()

    internal suspend fun snapshot(): TripData = database.withTransaction {
        TripData(
            dao.trips(), dao.expenses(), dao.sources().inCatalogOrder(dao.catalogOrder("sources"), PaymentSource::id),
            dao.preference()?.activeTripId,
            dao.categories(), dao.categoryBudgets(), dao.catalogOrder("categories"),
        )
    }

    internal suspend fun moveCatalogItem(catalog: String, id: String, step: Int) = database.withTransaction {
        val existing = when (catalog) {
            "sources" -> dao.sources().map { it.id }
            "categories" -> Category.entries.map { it.key } + dao.categories().map { it.id }
            else -> error("Unknown catalog")
        }
        val order = existing.inCatalogOrder(dao.catalogOrder(catalog)) { it }.toMutableList()
        val from = order.indexOf(id)
        val to = from + step
        if (from < 0 || to !in order.indices) return@withTransaction
        order.add(to, order.removeAt(from))
        dao.clearCatalogOrder(catalog)
        dao.insertCatalogOrder(order.mapIndexed { index, key -> CatalogPosition(catalog, key, index) })
    }

    suspend fun initialize() {
        dao.seedSources(PaymentSource.defaults)
        val receiptIds = dao.receiptIds().toSet()
        withContext(Dispatchers.IO) { receipts.prune(receiptIds) }
    }

    suspend fun createTrip(trip: Trip) = database.withTransaction {
        dao.saveTrip(trip.copy(budgetCurrency = trip.defaultCurrency.takeIf { trip.budgetMinor != null }))
        selectTrip(trip.id)
    }

    suspend fun selectTrip(id: String) = dao.savePreference(TripPreference(activeTripId = id))

    suspend fun deleteTrip(id: String) = withContext(Dispatchers.IO + NonCancellable) {
        val deletedReceipts = database.withTransaction {
            val receiptIds = dao.tripExpenses(id).mapNotNull { it.receiptId }
            // Expenses must be removed before their parent. Category budgets cascade.
            dao.deleteTripExpenses(id)
            dao.deleteTrip(id)
            if (dao.preference()?.activeTripId == id) {
                val next = dao.trips().firstOrNull()
                if (next == null) dao.clearTripPreference() else selectTrip(next.id)
            }
            receiptIds
        }
        deletedReceipts.forEach(receipts::removeSaved)
    }
    suspend fun saveCategory(category: CustomCategory) = dao.saveCategory(category)
    internal suspend fun saveTripSettings(trip: Trip, plan: BudgetPlan) = database.withTransaction {
        require(plan.isValid)
        checkNotNull(dao.trip(trip.id))
        dao.saveTrip(trip.copy(
            budgetMinor = plan.fixedTotal.takeUnless { plan.fromCategories },
            budgetFromCategories = plan.fromCategories,
            budgetCurrency = trip.planCurrency.takeIf { plan.total != null },
        ))
        dao.deleteCategoryBudgets(trip.id)
        dao.insertCategoryBudgets(plan.categories.map { (key, amount) -> CategoryBudget(trip.id, key, amount) })
    }
    // Publish the photo before the row. Keep the previous photo until the database write succeeds.
    // Startup prunes any unreferenced photo left by a process death between those operations.
    suspend fun saveExpense(expense: Expense) = withContext(Dispatchers.IO + NonCancellable) {
        val previous = dao.receiptId(expense.id)
        val next = expense.receiptId
        if (next != null && next != previous) receipts.publish(next)
        try {
            dao.saveExpense(expense)
        } catch (error: Exception) {
            if (next != null && next != previous) receipts.removeSaved(next)
            throw error
        }
        if (previous != null && previous != next) receipts.removeSaved(previous)
        if (next != null) receipts.discardDraft(next)
    }

    suspend fun deleteExpenses(ids: Set<String>) = withContext(Dispatchers.IO + NonCancellable) {
        val deletedReceipts = database.withTransaction {
            ids.mapNotNull { id -> dao.receiptId(id).also { dao.deleteExpense(id) } }
        }
        deletedReceipts.forEach(receipts::removeSaved)
    }
    suspend fun saveSource(source: PaymentSource) = dao.saveSource(source)

    // Take an immutable snapshot before exporting or formatting so edits cannot produce a partial report.
    suspend fun report(id: String): TripReport = database.withTransaction {
        val trip = checkNotNull(dao.trip(id))
        TripReport(trip, dao.tripExpenses(id), dao.sources().associateBy { it.id }, dao.categories().associateBy { it.id })
    }

    internal fun close() = database.close()
}
