package app.daybook.expenses.logic

import app.daybook.expenses.data.Budget
import app.daybook.expenses.data.ExpenseType
import app.daybook.expenses.data.Flows
import app.daybook.expenses.data.Pot
import app.daybook.expenses.data.PotEntry
import app.daybook.expenses.data.Slice
import app.daybook.expenses.data.TabEntry
import app.daybook.expenses.data.Todo
import app.daybook.expenses.data.Types
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** Where the money is. [balance] is what should be in your pocket, phone wallet and bank together. */
data class Worth(
    val opening: Long, val income: Long, val spent: Long, val owedNet: Long, val goals: Long, val invested: Long,
    val owedToMe: Long, val iOwe: Long, val investmentsNow: Long,
    /** False until there is income or an opening amount; before that a balance would mean nothing. */
    val known: Boolean,
) {
    val balance get() = opening + income - spent - owedNet - goals - invested
    /** Everything you have, minus what you owe. */
    val everything get() = balance + owedNet + goals + investmentsNow
}

fun worth(opening: Long, openingSet: Boolean, f: Flows, tabs: List<TabEntry>, investments: List<Investment>): Worth {
    val perPerson = tabs.groupBy { it.person.trim().lowercase() }.values.map { rows -> rows.sumOf { it.owed } }
    return Worth(
        opening, f.income, f.spent, f.owed, f.goals, f.invested,
        owedToMe = perPerson.filter { it > 0 }.sum(), iOwe = -perPerson.filter { it < 0 }.sum(),
        investmentsNow = investments.sumOf { it.value }, known = openingSet || f.incomes > 0,
    )
}

/** One loan with its repayments. [lent] is true when they owe you. All amounts are above zero. */
data class Loan(val entry: TabEntry, val payments: List<TabEntry>) {
    val lent get() = entry.owed > 0
    val amount get() = abs(entry.owed)
    val repaid get() = payments.sumOf { abs(it.owed) }
    val left get() = (amount - repaid).coerceAtLeast(0)
    val settled get() = left == 0L
    val progress get() = if (amount == 0L) 1f else (repaid.toFloat() / amount).coerceIn(0f, 1f)
}

fun loans(tabs: List<TabEntry>): List<Loan> {
    val payments = tabs.filter { it.loanId != null }.groupBy { it.loanId }
    return tabs.filter { it.kind == "loan" }.map { Loan(it, payments[it.id].orEmpty()) }
        .sortedWith(compareBy<Loan> { it.settled }.thenBy { it.entry.due ?: Long.MAX_VALUE }.thenByDescending { it.entry.day })
}

/** Everything between you and one person. [shared] is the net of split bills, apart from loans. */
data class Person(
    val name: String, val spent: Long, val count: Int, val types: List<TypeShare>,
    val shared: Long, val loans: List<Loan>, val entries: List<TabEntry>,
) {
    /** Above zero: they owe you. Below zero: you owe them. */
    val owed get() = shared + loans.sumOf { if (it.lent) it.left else -it.left }
}

enum class PeopleSort(val label: String) { SPENT("Most spent"), OWED("Money owed"), NAME("Name"), MINE("My order") }

fun peopleList(slices: List<Slice>, tabs: List<TabEntry>, sort: PeopleSort, order: List<String> = emptyList()): List<Person> {
    val places = order.withIndex().associate { (i, n) -> n.lowercase() to i }
    val spending = slices.flatMap { s -> splitPeople(s.person).map { s.copy(person = it) } }.groupBy { it.person.lowercase() }
    val money = tabs.filter { it.person.isNotBlank() }.groupBy { it.person.trim().lowercase() }
    return (spending.keys + money.keys).map { key ->
        val rows = spending[key].orEmpty()
        val mine = money[key].orEmpty()
        val name = rows.groupBy { it.person }.maxByOrNull { (_, r) -> r.sumOf { it.count } }?.key ?: mine.first().person.trim()
        val total = rows.sumOf { it.total }
        Person(
            name, total, rows.sumOf { it.count }, types(rows, total),
            shared = mine.filter { it.kind != "loan" && it.loanId == null }.sumOf { it.owed },
            loans = loans(mine), entries = mine,
        )
    }.sortedWith(
        when (sort) {
            PeopleSort.SPENT -> compareByDescending<Person> { it.spent }.thenBy { it.name.lowercase() }
            PeopleSort.OWED -> compareByDescending<Person> { abs(it.owed) }.thenByDescending { it.spent }
            PeopleSort.NAME -> compareBy { it.name.lowercase() }
            // Someone you have not placed yet comes after those you have.
            PeopleSort.MINE -> compareBy<Person> { places[it.name.lowercase()] ?: Int.MAX_VALUE }.thenByDescending { it.spent }.thenBy { it.name.lowercase() }
        },
    )
}

/** Shares a bill equally between you and [others] people. Any odd paisa stays with you. */
fun equalShare(bill: Long, others: Int): Long {
    // Whole taka where the bill allows it, so nobody owes 333.33.
    val exact = bill / (others + 1)
    val whole = exact / 100 * 100
    return if (bill % 100 == 0L && whole > 0) whole else exact
}

data class Goal(val pot: Pot, val entries: List<PotEntry>) {
    val saved = entries.sumOf { if (it.kind == "in") it.amount else -it.amount }
    val left get() = (pot.target - saved).coerceAtLeast(0)
    val progress get() = if (pot.target <= 0) 0f else (saved.toFloat() / pot.target).coerceIn(0f, 1f)
    val reached get() = pot.target > 0 && saved >= pot.target

    /** What to put aside each month to get there by the date, or null without a date ahead. */
    fun monthly(today: LocalDate): Long? {
        val due = pot.due?.let(LocalDate::ofEpochDay) ?: return null
        if (reached || due <= today) return null
        val months = (ChronoUnit.DAYS.between(today, due) / 30.4).coerceAtLeast(1.0)
        return (left / months).toLong()
    }
}

data class Investment(val pot: Pot, val entries: List<PotEntry>) {
    val putIn = entries.filter { it.kind == "in" }.sumOf { it.amount }
    val takenOut = entries.filter { it.kind == "out" }.sumOf { it.amount }
    val profit = entries.filter { it.kind == "profit" }.sumOf { it.amount }
    val value = pot.value ?: (putIn - takenOut).coerceAtLeast(0)
    /** What you have made so far: today's value and everything it paid you, minus what you put in. */
    val gain get() = value + takenOut + profit - putIn
    val gainPercent get() = if (putIn == 0L) 0 else (gain * 100.0 / putIn).roundToInt()
}

fun goals(pots: List<Pot>, entries: List<PotEntry>): List<Goal> {
    val by = entries.groupBy { it.potId }
    return pots.filter { it.kind == "goal" }.map { Goal(it, by[it.id].orEmpty()) }.sortedBy { it.reached }
}

fun investments(pots: List<Pot>, entries: List<PotEntry>): List<Investment> {
    val by = entries.groupBy { it.potId }
    return pots.filter { it.kind == "investment" }.map { Investment(it, by[it.id].orEmpty()) }.sortedByDescending { it.value }
}

/** [type] is null for the limit on everything. */
data class BudgetUse(val type: ExpenseType?, val limit: Long, val spent: Long) {
    val left get() = limit - spent
    val percent get() = if (limit == 0L) 0 else (spent * 100.0 / limit).roundToInt()
    val progress get() = if (limit == 0L) 0f else (spent.toFloat() / limit).coerceIn(0f, 1f)
}

data class Budgets(val overall: BudgetUse?, val byType: List<BudgetUse>, val spent: Long, val daysLeft: Int) {
    /** What you can spend each remaining day, today included, and stay inside the limit. */
    val perDay get() = overall?.let { if (it.left <= 0) 0 else it.left / daysLeft }
}

fun budgets(limits: List<Budget>, month: List<Slice>, today: LocalDate): Budgets {
    val spent = month.groupBy { it.type }.mapValues { (_, r) -> r.sumOf { it.total } }
    val total = month.sumOf { it.total }
    return Budgets(
        overall = limits.firstOrNull { it.type.isEmpty() }?.let { BudgetUse(null, it.amount, total) },
        byType = limits.filter { it.type.isNotEmpty() }.map { BudgetUse(Types.of(it.type), it.amount, spent[it.type] ?: 0) }.sortedByDescending { it.percent },
        spent = total, daysLeft = today.lengthOfMonth() - today.dayOfMonth + 1,
    )
}

/** The next day a repeating to-do falls on after [day]. */
fun nextDay(day: LocalDate, repeat: String): LocalDate? = when (repeat) {
    "daily" -> day.plusDays(1)
    "weekly" -> day.plusWeeks(1)
    "monthly" -> day.plusMonths(1)
    "yearly" -> day.plusYears(1)
    else -> null
}

/** Ticks a to-do, or for a repeating one returns the ticked copy and the next one to do. */
fun complete(todo: Todo, now: Long, today: LocalDate, newId: () -> String): List<Todo> {
    val ticked = todo.copy(done = now)
    val day = todo.day?.let(LocalDate::ofEpochDay) ?: return listOf(ticked)
    var next = nextDay(day, todo.repeat) ?: return listOf(ticked)
    while (next <= today) next = nextDay(next, todo.repeat)!!
    return listOf(ticked.copy(repeat = ""), todo.copy(id = newId(), day = next.toEpochDay(), created = now))
}
