package app.daybook.expenses.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

/** All amounts are in hundredths. All days are epoch days, and [second] is the second of that day. */
fun newId(): String = UUID.randomUUID().toString()

fun moment(day: Long, second: Int): LocalDateTime = LocalDateTime.of(LocalDate.ofEpochDay(day), LocalTime.ofSecondOfDay(second.toLong()))

/**
 * One expense. [day] and [second] hold the wall-clock date and time it was recorded, so a record
 * keeps the time you saw on the phone even after a change of time zone.
 */
@Entity(tableName = "expense", indices = [Index("day", "second"), Index("type")])
data class Expense(
    @PrimaryKey val id: String = newId(),
    val day: Long,
    val second: Int,
    val type: String,
    val kind: String? = null,
    /** What it cost you. For a split bill this is your share; [bill] is the whole. */
    val amount: Long,
    val place: String = "",
    /** One name, or several separated by a comma and a space. */
    val person: String = "",
    val note: String = "",
    /** Moment of entry, in epoch milliseconds. Only used to order records made in the same second. */
    val created: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "") val method: String = "",
    /** File name of the receipt inside the app's photos folder. */
    val photo: String? = null,
    /** The whole bill when it was split, otherwise 0. */
    @ColumnInfo(defaultValue = "0") val bill: Long = 0,
    /** Who paid the whole split bill; empty when it was you. */
    @ColumnInfo(defaultValue = "") val payer: String = "",
) {
    val dateTime get() = moment(day, second)
}

@Entity(tableName = "income", indices = [Index("day", "second")])
data class Income(
    @PrimaryKey val id: String = newId(),
    val day: Long,
    val second: Int,
    val source: String,
    val amount: Long,
    val origin: String = "",
    val method: String = "",
    val note: String = "",
    val created: Long = System.currentTimeMillis(),
) {
    val dateTime get() = moment(day, second)
}

/**
 * Money between you and someone else. [owed] is how this changes what they owe you: above zero when
 * you lend or pay for them, below zero when you borrow, they pay for you, or they pay you back.
 */
@Entity(tableName = "tab", indices = [Index("person"), Index("expenseId"), Index("loanId")])
data class TabEntry(
    @PrimaryKey val id: String = newId(),
    val person: String,
    /** "loan" opens a loan, "share" is part of a split bill, "settle" is a payment that brings it down. */
    val kind: String,
    val owed: Long,
    val day: Long,
    val second: Int,
    val due: Long? = null,
    val note: String = "",
    val expenseId: String? = null,
    /** The loan a "settle" belongs to; null when it settles shared bills. */
    val loanId: String? = null,
    val created: Long = System.currentTimeMillis(),
) {
    val dateTime get() = moment(day, second)
}

/** A savings goal or an investment. */
@Entity(tableName = "pot")
data class Pot(
    @PrimaryKey val id: String = newId(),
    /** "goal" or "investment". */
    val kind: String,
    val name: String,
    val category: String = "",
    val target: Long = 0,
    val due: Long? = null,
    /** What an investment is worth now; null until you set it, when it counts as what you put in. */
    val value: Long? = null,
    val valueDay: Long? = null,
    val note: String = "",
    val created: Long = System.currentTimeMillis(),
)

/** [kind] is "in", "out", or "profit" for money an investment paid you while staying whole. */
@Entity(tableName = "pot_entry", indices = [Index("potId")])
data class PotEntry(
    @PrimaryKey val id: String = newId(),
    val potId: String,
    val kind: String,
    val amount: Long,
    val day: Long,
    val second: Int,
    val note: String = "",
    val created: Long = System.currentTimeMillis(),
)

/** A monthly limit. [type] is empty for the limit on everything. */
@Entity(tableName = "budget")
data class Budget(@PrimaryKey val type: String, val amount: Long)

@Entity(tableName = "custom_type")
data class CustomType(@PrimaryKey val key: String, val label: String, val icon: String, val color: Long, val hidden: Boolean = false, val created: Long = System.currentTimeMillis())

@Entity(tableName = "todo", indices = [Index("day")])
data class Todo(
    @PrimaryKey val id: String = newId(),
    val title: String,
    val note: String = "",
    val day: Long? = null,
    /** Minute of the day: when to remind you, or when an event starts. */
    val minute: Int? = null,
    /** "", "daily", "weekly", "monthly" or "yearly". */
    val repeat: String = "",
    /** Epoch milliseconds when it was ticked off; null while it is open. */
    val done: Long? = null,
    /** An event has a person, a place and an end, and can be shared as a card. */
    val event: Boolean = false,
    val person: String = "",
    val place: String = "",
    /** Minute of the day an event ends; null when you have not said. */
    val until: Int? = null,
    /** How many minutes before [minute] to remind you; null for no reminder. */
    val before: Int? = 0,
    val created: Long = System.currentTimeMillis(),
    /** Kept in the notifications and on the reminders widget until it is done. */
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
)

@Entity(tableName = "tour")
data class Tour(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val start: Long,
    /** The last day; null while you have not said. */
    val end: Long? = null,
    val note: String = "",
    /** Your share is also written into your own expenses. */
    val counted: Boolean = true,
    val created: Long = System.currentTimeMillis(),
)

/** [parts] is this person's weight in common costs: all equal at 1, or say 2 against 1 for double. */
@Entity(tableName = "tour_member", indices = [Index("tourId")])
data class TourMember(@PrimaryKey val id: String = newId(), val tourId: String, val name: String, val parts: Int = 1, val me: Boolean = false, val position: Int = 0)

@Entity(tableName = "tour_expense", indices = [Index("tourId")])
data class TourExpense(
    @PrimaryKey val id: String = newId(),
    val tourId: String,
    /** "common" is shared, "personal" is for [target] alone, "payment" is money handed from [payer] to [target]. */
    val kind: String,
    val title: String = "",
    val cost: String = "other",
    val amount: Long,
    val payer: String,
    val target: String? = null,
    /** Own proportions for this cost, as "memberId=parts" joined by ";". Empty follows the tour. */
    val parts: String = "",
    val day: Long,
    val second: Int,
    val note: String = "",
    val created: Long = System.currentTimeMillis(),
) {
    val dateTime get() = moment(day, second)
}

data class DayTotal(val day: Long, val total: Long, val count: Int)
data class Slice(val type: String, val kind: String?, val place: String, val person: String, val method: String, val total: Long, val count: Int)
data class Suggestion(val type: String, val text: String)
data class Flows(
    val income: Long, val spent: Long, /** Net of every tab: what people owe you minus what you owe. */ val owed: Long,
    val goals: Long, val invested: Long, val incomes: Int,
)
data class TypeUse(val type: String, val uses: Int)

private const val MATCH = """
    (:type IS NULL OR type = :type) AND day >= :from AND day < :until AND
    (:like = '' OR place LIKE :like ESCAPE '\' OR person LIKE :like ESCAPE '\' OR note LIKE :like ESCAPE '\'
     OR type IN (:types) OR kind IN (:kinds) OR (kind LIKE 'own/%' AND substr(kind, 5) LIKE :like ESCAPE '\') OR amount = :amount) AND
    (:person IS NULL OR ', ' || person || ',' LIKE '%, ' || :person || ',%') AND
    (:place IS NULL OR (place = :place COLLATE NOCASE AND type IN ('meal', 'hangout', 'outing'))) AND
    (:method IS NULL OR method = :method)"""

@Dao
interface DaybookDao {
    // Expenses

    @Upsert suspend fun save(expense: Expense)
    @Upsert suspend fun saveTabs(entries: List<TabEntry>)

    /** Saves an expense together with the shares other people have in it. */
    @Transaction
    suspend fun save(expense: Expense, shares: List<TabEntry>) {
        clearShares(expense.id)
        save(expense)
        saveTabs(shares)
    }

    @Query("DELETE FROM tab WHERE expenseId = :expenseId") suspend fun clearShares(expenseId: String)
    @Query("SELECT * FROM tab WHERE expenseId = :expenseId ORDER BY person") suspend fun shares(expenseId: String): List<TabEntry>

    /** Leaves records that are already here untouched; returns -1 for each of those. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addMissing(expenses: List<Expense>): List<Long>

    @Query("DELETE FROM expense WHERE id = :id") suspend fun deleteExpense(id: String)

    @Transaction
    suspend fun delete(id: String) { clearShares(id); deleteExpense(id) }

    @Query("SELECT * FROM expense WHERE id = :id") suspend fun get(id: String): Expense?
    @Query("SELECT * FROM expense ORDER BY day, second, created") suspend fun everything(): List<Expense>
    @Query("SELECT * FROM expense WHERE day >= :from AND day < :until ORDER BY day, second, created") suspend fun between(from: Long, until: Long): List<Expense>
    @Query("SELECT * FROM expense ORDER BY day DESC, second DESC, created DESC LIMIT :limit") fun latest(limit: Int): Flow<List<Expense>>
    /** Choices you wrote yourself inside a type, latest first. */
    @Query("SELECT kind FROM expense WHERE type = :type AND kind LIKE 'own/%' GROUP BY kind ORDER BY MAX(created) DESC LIMIT 12") fun ownKinds(type: String): Flow<List<String>>
    @Query("SELECT photo FROM expense WHERE photo IS NOT NULL") suspend fun photos(): List<String>
    @Query("SELECT id FROM todo") suspend fun todoIds(): List<String>

    @Query("SELECT * FROM expense WHERE $MATCH ORDER BY day DESC, second DESC, created DESC LIMIT :limit")
    fun list(
        type: String?, from: Long, until: Long, like: String, types: List<String>, kinds: List<String>, amount: Long?,
        person: String?, place: String?, method: String?, limit: Int,
    ): Flow<List<Expense>>

    @Query("SELECT day, SUM(amount) AS total, COUNT(*) AS count FROM expense WHERE $MATCH GROUP BY day ORDER BY day")
    fun dayTotals(
        type: String?, from: Long, until: Long, like: String, types: List<String>, kinds: List<String>, amount: Long?,
        person: String?, place: String?, method: String?,
    ): Flow<List<DayTotal>>

    @Query("SELECT day, SUM(amount) AS total, COUNT(*) AS count FROM expense GROUP BY day ORDER BY day")
    fun allDayTotals(): Flow<List<DayTotal>>

    @Query(
        "SELECT type, kind, place, person, method, SUM(amount) AS total, COUNT(*) AS count FROM expense " +
            "WHERE day >= :from AND day < :until GROUP BY type, kind, place, person, method",
    )
    fun slices(from: Long, until: Long): Flow<List<Slice>>

    @Query("SELECT type, place AS text FROM expense WHERE place != '' GROUP BY type, place ORDER BY MAX(day) DESC, COUNT(*) DESC LIMIT 400")
    fun places(): Flow<List<Suggestion>>

    @Query("SELECT '' AS type, person AS text FROM (SELECT person, day FROM expense WHERE person != '' UNION ALL SELECT person, day FROM tab) GROUP BY person ORDER BY MAX(day) DESC, COUNT(*) DESC LIMIT 400")
    fun people(): Flow<List<Suggestion>>

    @Query("SELECT type, COUNT(*) AS uses FROM expense WHERE day >= :since GROUP BY type ORDER BY uses DESC, MAX(created) DESC")
    fun typeUses(since: Long): Flow<List<TypeUse>>

    // Income

    @Upsert suspend fun save(income: Income)
    @Query("DELETE FROM income WHERE id = :id") suspend fun deleteIncome(id: String)
    @Query("SELECT * FROM income WHERE id = :id") suspend fun income(id: String): Income?
    @Query("SELECT * FROM income ORDER BY day DESC, second DESC, created DESC") fun incomes(): Flow<List<Income>>

    // The whole picture

    @Query(
        """SELECT
        (SELECT COALESCE(SUM(amount), 0) FROM income) AS income,
        (SELECT COUNT(*) FROM income) AS incomes,
        (SELECT COALESCE(SUM(amount), 0) FROM expense) AS spent,
        (SELECT COALESCE(SUM(owed), 0) FROM tab) AS owed,
        (SELECT COALESCE(SUM(CASE WHEN e.kind = 'in' THEN e.amount ELSE -e.amount END), 0) FROM pot_entry e JOIN pot p ON p.id = e.potId WHERE p.kind = 'goal') AS goals,
        (SELECT COALESCE(SUM(CASE WHEN e.kind = 'in' THEN e.amount ELSE -e.amount END), 0) FROM pot_entry e JOIN pot p ON p.id = e.potId WHERE p.kind = 'investment') AS invested""",
    )
    fun flows(): Flow<Flows>

    // Money between people

    @Upsert suspend fun save(entry: TabEntry)
    @Query("SELECT * FROM tab ORDER BY day DESC, second DESC, created DESC") fun tabs(): Flow<List<TabEntry>>
    @Query("SELECT * FROM tab WHERE id = :id OR loanId = :id") suspend fun loanWithPayments(id: String): List<TabEntry>
    @Query("DELETE FROM tab WHERE id = :id OR loanId = :id") suspend fun deleteTab(id: String)

    // Goals and investments

    @Upsert suspend fun save(pot: Pot)
    @Upsert suspend fun save(entry: PotEntry)
    @Upsert suspend fun savePotEntries(entries: List<PotEntry>)
    @Transaction suspend fun save(pot: Pot, entries: List<PotEntry>) { save(pot); savePotEntries(entries) }
    @Query("SELECT * FROM pot ORDER BY created DESC") fun pots(): Flow<List<Pot>>
    @Query("SELECT * FROM pot_entry ORDER BY day DESC, second DESC, created DESC") fun potEntries(): Flow<List<PotEntry>>
    @Query("DELETE FROM pot_entry WHERE potId = :id") suspend fun clearPot(id: String)
    @Query("DELETE FROM pot WHERE id = :id") suspend fun deletePotOnly(id: String)
    @Transaction suspend fun deletePot(id: String) { clearPot(id); deletePotOnly(id) }
    @Query("DELETE FROM pot_entry WHERE id = :id") suspend fun deletePotEntry(id: String)

    // Budgets and own types

    @Upsert suspend fun save(budget: Budget)
    @Query("DELETE FROM budget WHERE type = :type") suspend fun deleteBudget(type: String)
    @Query("SELECT * FROM budget") fun budgets(): Flow<List<Budget>>
    @Upsert suspend fun save(type: CustomType)
    @Query("SELECT * FROM custom_type ORDER BY created") fun customTypes(): Flow<List<CustomType>>

    // Tours

    @Query("SELECT * FROM tour ORDER BY start DESC, created DESC") fun tours(): Flow<List<Tour>>
    @Query("SELECT * FROM tour_member ORDER BY position") fun tourMembers(): Flow<List<TourMember>>
    @Query("SELECT * FROM tour_expense ORDER BY day DESC, second DESC, created DESC") fun tourExpenses(): Flow<List<TourExpense>>
    @Query("SELECT * FROM tour WHERE id = :id") suspend fun tour(id: String): Tour?
    @Query("SELECT * FROM tour_member WHERE tourId = :id ORDER BY position") suspend fun membersOf(id: String): List<TourMember>
    @Query("SELECT * FROM tour_expense WHERE tourId = :id ORDER BY day DESC, second DESC, created DESC") suspend fun expensesOf(id: String): List<TourExpense>
    @Query("SELECT * FROM tour_expense WHERE id = :id") suspend fun tourExpense(id: String): TourExpense?
    @Upsert suspend fun save(tour: Tour)
    @Upsert suspend fun saveMembers(members: List<TourMember>)
    @Upsert suspend fun save(expense: TourExpense)
    @Upsert suspend fun saveTourExpenses(expenses: List<TourExpense>)
    @Query("DELETE FROM tour_member WHERE tourId = :id") suspend fun clearMembers(id: String)
    @Query("DELETE FROM tour_expense WHERE id = :id") suspend fun deleteTourExpense(id: String)
    @Query("DELETE FROM tour_expense WHERE tourId = :id") suspend fun clearTourExpenses(id: String)
    @Query("DELETE FROM tour WHERE id = :id") suspend fun deleteTourOnly(id: String)
    @Query("DELETE FROM expense WHERE id LIKE 'tour-' || :id || '-%'") suspend fun clearMirror(id: String)

    @Transaction
    suspend fun save(tour: Tour, members: List<TourMember>) { save(tour); clearMembers(tour.id); saveMembers(members) }

    /** Replaces the records a tour keeps in your own expenses and in what people owe you. */
    @Transaction
    suspend fun mirror(tourId: String, expenses: List<Expense>, shares: List<TabEntry>) {
        clearMirror(tourId)
        clearShares("tour-$tourId")
        expenses.forEach { save(it) }
        saveTabs(shares)
    }

    @Transaction
    suspend fun deleteTour(id: String) {
        mirror(id, emptyList(), emptyList())
        clearTourExpenses(id)
        clearMembers(id)
        deleteTourOnly(id)
    }

    // To-dos

    @Upsert suspend fun save(todo: Todo)
    @Query("DELETE FROM todo WHERE id = :id") suspend fun deleteTodo(id: String)
    @Query("SELECT * FROM todo WHERE id = :id") suspend fun todo(id: String): Todo?
    @Query("SELECT * FROM todo ORDER BY day IS NULL, day, minute IS NULL, minute, created") fun todos(): Flow<List<Todo>>
    @Query("SELECT * FROM todo WHERE done IS NULL AND pinned = 1 ORDER BY day IS NULL, day, minute IS NULL, minute, created") suspend fun pinned(): List<Todo>
    @Query("SELECT * FROM todo WHERE done IS NULL AND day IS NOT NULL AND minute IS NOT NULL AND before IS NOT NULL") suspend fun withReminder(): List<Todo>
}

@Database(
    entities = [Expense::class, Income::class, TabEntry::class, Pot::class, PotEntry::class, Budget::class, CustomType::class, Todo::class, Tour::class, TourMember::class, TourExpense::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class DaybookDatabase : RoomDatabase() {
    abstract fun dao(): DaybookDao

    companion object {
        /** Tables in the order a restore fills them. */
        val TABLES = listOf("custom_type", "expense", "income", "tab", "pot", "pot_entry", "budget", "todo", "tour", "tour_member", "tour_expense")

        fun open(context: Context) = Room.databaseBuilder(context, DaybookDatabase::class.java, "daybook.db").build()
    }
}
