package app.daybook.expenses.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.daybook.expenses.DaybookApp
import app.daybook.expenses.backup.Backup
import app.daybook.expenses.data.CardBack
import app.daybook.expenses.data.Budget
import app.daybook.expenses.data.CustomType
import app.daybook.expenses.data.DayTotal
import app.daybook.expenses.data.Expense
import app.daybook.expenses.data.ExpenseType
import app.daybook.expenses.data.Income
import app.daybook.expenses.data.Method
import app.daybook.expenses.data.Pot
import app.daybook.expenses.data.PotEntry
import app.daybook.expenses.data.SettingsState
import app.daybook.expenses.data.Slice
import app.daybook.expenses.data.Suggestion
import app.daybook.expenses.data.TabEntry
import app.daybook.expenses.data.Todo
import app.daybook.expenses.data.Tour
import app.daybook.expenses.data.TourExpense
import app.daybook.expenses.data.TourMember
import app.daybook.expenses.data.Types
import app.daybook.expenses.data.newId
import app.daybook.expenses.data.title
import app.daybook.expenses.data.toType
import app.daybook.expenses.logic.Budgets
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.Dashboard
import app.daybook.expenses.logic.Goal
import app.daybook.expenses.logic.Investment
import app.daybook.expenses.logic.Loan
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.Named
import app.daybook.expenses.logic.Now
import app.daybook.expenses.logic.PeopleSort
import app.daybook.expenses.logic.Period
import app.daybook.expenses.logic.Person
import app.daybook.expenses.logic.Span
import app.daybook.expenses.logic.TourView
import app.daybook.expenses.logic.Worth
import app.daybook.expenses.logic.between
import app.daybook.expenses.logic.budgets
import app.daybook.expenses.logic.buildDashboard
import app.daybook.expenses.logic.complete
import app.daybook.expenses.logic.dueName
import app.daybook.expenses.logic.goals
import app.daybook.expenses.logic.investments
import app.daybook.expenses.logic.loans
import app.daybook.expenses.logic.people
import app.daybook.expenses.logic.peopleList
import app.daybook.expenses.logic.splitPeople
import app.daybook.expenses.logic.tours
import app.daybook.expenses.logic.types
import app.daybook.expenses.logic.worth
import app.daybook.expenses.phone.CardStyle
import app.daybook.expenses.phone.Invite
import app.daybook.expenses.phone.Photos
import app.daybook.expenses.phone.Report
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Filter(
    val query: String = "", val type: ExpenseType? = null, val period: Period? = null,
    val person: String? = null, val place: String? = null, val method: Method? = null,
) {
    val active get() = query.isNotBlank() || type != null || period != null || person != null || place != null || method != null
}

sealed interface HistoryRow {
    data class Day(val date: LocalDate, val total: Long) : HistoryRow
    /** [first] and [last] in its day, which round the corners of the card the day sits in. */
    data class Item(val expense: Expense, val first: Boolean, val last: Boolean) : HistoryRow
}

data class History(
    val filter: Filter, val today: LocalDate, val rows: List<HistoryRow>, val hasMore: Boolean,
    val total: Long, val count: Int, val empty: Boolean,
)

data class HomeDay(val date: LocalDate, val total: Long)
data class Home(
    val today: LocalDate, val todayTotal: Long, val monthTotal: Long, val monthIncome: Long, val week: List<HomeDay>,
    val recent: List<Expense>, val empty: Boolean,
)

data class FamilyView(val total: Long, val thisYear: Long, val thisMonth: Long, val purposes: List<Named>, val members: List<Named>)

class Message(val text: String, val action: String? = null, val onAction: () -> Unit = {})

@OptIn(ExperimentalCoroutinesApi::class)
class DaybookViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DaybookApp
    private val dao = app.database.dao()

    val settings: StateFlow<SettingsState> = app.settings.state
    val currency: Currency get() = settings.value.currency

    private val outbox = Channel<Message>(Channel.BUFFERED)
    val messages: Flow<Message> = outbox.receiveAsFlow()
    private suspend fun say(text: String) = outbox.send(Message(text))
    fun tell(text: String) { viewModelScope.launch { say(text) } }

    private fun <T> Flow<T>.keep(first: T): StateFlow<T> = flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), first)

    private val pulls = MutableStateFlow(0)
    private val busy = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = busy.asStateFlow()

    /**
     * What a pull from the top does. Everything is on the phone and already up to date, so there is nothing to fetch:
     * the records are read again, the date is checked, and reminders and widgets are drawn afresh.
     */
    fun refresh() {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            val turn = launch { delay(TURN) }
            pulls.update { it + 1 }
            withContext(Dispatchers.Default) { runCatching { app.database.invalidationTracker.refreshAsync(); app.redraw() } }
            turn.join()
            busy.value = false
        }
    }

    // Re-read often enough that the figures roll over at midnight while the app is open.
    val today: StateFlow<LocalDate> = pulls.flatMapLatest { flow { while (true) { emit(Now.date()); delay(20_000) } } }.distinctUntilChanged().keep(Now.date())
    private val allDays: StateFlow<List<DayTotal>?> = dao.allDayTotals().keep(null)
    private val days: Flow<List<DayTotal>> = allDays.filterNotNull()
    private val tabs: StateFlow<List<TabEntry>?> = dao.tabs().keep(null)
    private val pots = combine(dao.pots(), dao.potEntries()) { p, e -> p to e }.keep(null)

    // Home

    val home: StateFlow<Home?> = combine(today, days, dao.latest(5), dao.incomes()) { today, days, recent, incomes ->
        val month = Period.of(Span.MONTH, today)
        Home(
            today, days.between(today, today.plusDays(1)), days.between(month.start, month.end),
            incomes.filter { LocalDate.ofEpochDay(it.day) in month }.sumOf { it.amount },
            (6L downTo 0L).map { today.minusDays(it) }.map { HomeDay(it, days.between(it, it.plusDays(1))) },
            recent, days.isEmpty() && incomes.isEmpty(),
        )
    }.keep(null)

    val worth: StateFlow<Worth?> = combine(dao.flows(), tabs.filterNotNull(), pots.filterNotNull(), settings) { f, tabs, (pots, entries), s ->
        worth(s.opening, s.openingSet, f, tabs, investments(pots, entries))
    }.keep(null)

    // History

    private val filterState = MutableStateFlow(Filter())
    val filter: StateFlow<Filter> = filterState.asStateFlow()
    private val limit = MutableStateFlow(PAGE)

    private class Match(filter: Filter) {
        val word = filter.query.trim()
        val like = if (word.isEmpty()) "" else "%" + word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        val types = if (word.isEmpty()) emptyList() else (Types.builtIn + Types.custom).filter { it.label.contains(word, true) }.map { it.key }
        val kinds = if (word.isEmpty()) emptyList()
        else Types.builtIn.flatMap { it.kinds }.filter { it.label.contains(word, true) || it.title.contains(word, true) }.map { it.key }
        val amount = Money.clean(word).takeIf { word.isNotEmpty() && word.all { c -> c.isDigit() || c in ".," } }?.let(Money::parse)
        val from = filter.period?.start?.toEpochDay() ?: Long.MIN_VALUE
        val until = filter.period?.end?.toEpochDay() ?: Long.MAX_VALUE
    }

    val history: StateFlow<History?> = filterState.flatMapLatest { f ->
        val m = Match(f)
        val list = limit.flatMapLatest { n ->
            dao.list(f.type?.key, m.from, m.until, m.like, m.types, m.kinds, m.amount, f.person, f.place, f.method?.key, n).map { it to (it.size == n) }
        }
        val matching = dao.dayTotals(f.type?.key, m.from, m.until, m.like, m.types, m.kinds, m.amount, f.person, f.place, f.method?.key)
        combine(list, matching, days, today) { (expenses, more), dayTotals, all, today ->
            val totals = dayTotals.associateBy { it.day }
            val rows = ArrayList<HistoryRow>(expenses.size + 64)
            expenses.forEachIndexed { i, e ->
                val first = i == 0 || expenses[i - 1].day != e.day
                if (first) rows += HistoryRow.Day(LocalDate.ofEpochDay(e.day), totals[e.day]?.total ?: 0)
                rows += HistoryRow.Item(e, first, i == expenses.lastIndex || expenses[i + 1].day != e.day)
            }
            History(f, today, rows, more, dayTotals.sumOf { it.total }, dayTotals.sumOf { it.count }, all.isEmpty())
        }
    }.keep(null)

    val incomes: StateFlow<List<Income>?> = dao.incomes().keep(null)

    fun showMore() = limit.update { it + PAGE }

    fun setFilter(change: (Filter) -> Filter) {
        limit.value = PAGE
        filterState.update(change)
    }

    // Insights

    private val shown = MutableStateFlow(Period.of(Span.MONTH, Now.date()))

    val dashboard: StateFlow<Dashboard?> = shown.flatMapLatest { p ->
        combine(today, days, dao.slices(p.start.toEpochDay(), p.end.toEpochDay())) { today, days, slices -> buildDashboard(p, today, days, slices) }
    }.keep(null)

    val shownIncome: StateFlow<Long> = combine(shown, dao.incomes()) { p, all -> all.filter { LocalDate.ofEpochDay(it.day) in p }.sumOf { it.amount } }.keep(0)

    fun showPeriod(period: Period) { shown.value = period }
    fun step(by: Long) = shown.update { it.shift(by) }

    /** Keeps you in the same part of the calendar: 2025 opens on December 2025, not on today. */
    fun setSpan(span: Span) = shown.update { p ->
        val today = Now.date()
        Period.of(span, if (today in p) today else p.end.minusDays(1))
    }

    suspend fun makeReport(context: Context): java.io.File? {
        val d = dashboard.value ?: return null
        val file = app.backup.shared(Report.fileName(d))
        file.outputStream().use { Report.write(context, d, it) }
        return file
    }

    fun shareReport(context: Context) = attempt("The report couldn't be made. Free some space on the phone and try again.") {
        val file = makeReport(context) ?: return@attempt
        if (!app.backup.share(context, file, "application/pdf")) say("No app on this phone can take a PDF. Use Save report instead.")
    }

    fun reportName() = dashboard.value?.let(Report::fileName) ?: "Daybook report.pdf"

    fun saveReport(context: Context, target: Uri) = attempt("The report couldn't be saved there. Choose another folder.") {
        val d = dashboard.value ?: return@attempt
        context.contentResolver.openOutputStream(target, "wt")!!.use { Report.write(context, d, it) }
        say("Report saved")
    }

    // People

    fun sortPeople(by: PeopleSort) = change { it.copy(peopleSort = by) }

    /** Dragging a person makes the order your own, whichever one was showing. */
    fun arrangePeople(names: List<String>) = change { it.copy(peopleOrder = names, peopleSort = PeopleSort.MINE) }

    private val everySlice: Flow<List<Slice>> = dao.slices(Long.MIN_VALUE, Long.MAX_VALUE)
    val people: StateFlow<List<Person>?> = combine(everySlice, tabs.filterNotNull(), settings.map { it.peopleSort to it.peopleOrder }.distinctUntilChanged()) { s, t, (sort, order) -> peopleList(s, t, sort, order) }.keep(null)

    val family: StateFlow<FamilyView?> = combine(everySlice, today.flatMapLatest { d ->
        combine(dao.slices(d.withDayOfYear(1).toEpochDay(), d.toEpochDay() + 1), dao.slices(d.withDayOfMonth(1).toEpochDay(), d.toEpochDay() + 1)) { y, m -> y to m }
    }) { all, (year, month) ->
        fun List<Slice>.mine() = filter { it.type == Types.FAMILY.key }
        val mine = all.mine()
        val total = mine.sumOf { it.total }
        FamilyView(
            total, year.mine().sumOf { it.total }, month.mine().sumOf { it.total },
            types(mine, total).firstOrNull()?.parts.orEmpty(), people(mine),
        )
    }.keep(null)

    // Plan

    val loans: StateFlow<List<Loan>?> = tabs.filterNotNull().map { loans(it) }.keep(null)
    val goals: StateFlow<List<Goal>?> = pots.filterNotNull().map { (p, e) -> goals(p, e) }.keep(null)
    val investments: StateFlow<List<Investment>?> = pots.filterNotNull().map { (p, e) -> investments(p, e) }.keep(null)
    val budgets: StateFlow<Budgets?> = today.flatMapLatest { d ->
        val month = Period.of(Span.MONTH, d)
        combine(dao.budgets(), dao.slices(month.start.toEpochDay(), month.end.toEpochDay())) { limits, slices -> budgets(limits, slices, d) }
    }.keep(null)
    val todos: StateFlow<List<Todo>?> = dao.todos().keep(null)

    // Entry

    /** Places and items to suggest, each for the type it was written under, without those you crossed out. */
    val placeNames: StateFlow<List<Suggestion>> = combine(dao.places(), settings.map { it.unsuggestedPlaces }.distinctUntilChanged()) { list, out -> out.toHashSet().let { gone -> list.filter { it.mark() !in gone } } }.keep(emptyList())

    /** How a crossed out place is remembered: capitals make no difference, and the same words under another type are another matter. */
    private fun Suggestion.mark() = type + "\t" + text.trim().lowercase().replace('\n', ' ')

    /** Stops suggesting [text] for [type], or for every type when none has been chosen yet; or starts again. Records keep it. */
    fun suggestPlace(text: String, type: ExpenseType?, on: Boolean) = viewModelScope.launch {
        val marks = (if (type != null) listOf(Suggestion(type.key, text)) else dao.places().first().filter { it.text.equals(text, true) }).map { it.mark() }.toSet()
        change { s -> s.copy(unsuggestedPlaces = s.unsuggestedPlaces.filterNot { it in marks } + if (on) emptyList() else marks.toList()) }
    }
    /** Names to suggest, the latest first, without those you crossed out. */
    val peopleNames: StateFlow<List<String>> = combine(dao.people(), settings.map { it.unsuggested }.distinctUntilChanged()) { list, out ->
        val gone = out.mapTo(HashSet()) { it.lowercase() }
        list.flatMap { splitPeople(it.text) }.distinctBy { it.lowercase() }.filter { it.lowercase() !in gone }
    }.keep(emptyList())

    /** Stops suggesting [name], or starts again. The records that have it are not touched. */
    fun suggestPerson(name: String, on: Boolean) = change { s -> s.copy(unsuggested = s.unsuggested.filterNot { it.equals(name, true) } + if (on) emptyList() else listOf(name)) }

    /** Someone you crossed out and have now written in again is suggested again. Saving an old record that already had them changes nothing. */
    private fun writtenAgain(now: String, before: String?) {
        val fresh = splitPeople(now).map { it.lowercase() } - splitPeople(before.orEmpty()).map { it.lowercase() }.toSet()
        if (settings.value.unsuggested.any { it.lowercase() in fresh }) app.settings.set { s -> s.copy(unsuggested = s.unsuggested.filter { it.lowercase() !in fresh }) }
    }

    /** Every type you can pick: in the order set in Settings, or the ones you use most lately followed by the usual ones. */
    val arrangedTypes: StateFlow<List<ExpenseType>> = combine(dao.typeUses(Now.date().minusDays(60).toEpochDay()), settings.map { it.typeOrder }.distinctUntilChanged(), dao.customTypes()) { uses, order, own ->
        Types.custom = own.map { it.toType() }
        if (order.isNotEmpty()) Types.inOrder(order) else (uses.map { Types.of(it.type) }.filter { !it.hidden && it != Types.TOUR } + Types.pickable).distinctBy { it.key }
    }.keep(Types.pickable)

    /** The first of those, for the first screen of an entry. */
    val quickTypes: StateFlow<List<ExpenseType>> = arrangedTypes.map { it.take(QUICK) }.keep(Types.builtIn.take(QUICK))

    /** Null goes back to the most used first. */
    fun arrangeTypes(keys: List<String>?) = change { it.copy(typeOrder = keys.orEmpty()) }

    suspend fun expense(id: String): Expense? = dao.get(id)
    suspend fun shares(id: String): List<TabEntry> = dao.shares(id)
    suspend fun income(id: String): Income? = dao.income(id)

    /** [shares] are the other people's parts of a split bill. */
    fun save(expense: Expense, shares: List<TabEntry>, isNew: Boolean) = viewModelScope.launch {
        val before = dao.get(expense.id)
        writtenAgain(expense.person, before?.person)
        val place = Suggestion(expense.type, expense.place).mark()
        if (place in settings.value.unsuggestedPlaces && place != before?.let { Suggestion(it.type, it.place).mark() }) app.settings.set { it.copy(unsuggestedPlaces = it.unsuggestedPlaces - place) }
        dao.save(expense, shares)
        app.settings.set { it.copy(method = expense.method.ifBlank { it.method }) }
        say((if (isNew) "Saved " else "Updated ") + Money.full(expense.amount, currency) + " for " + expense.title())
        Photos.tidy(app)
    }

    fun delete(expense: Expense) = viewModelScope.launch {
        val shares = dao.shares(expense.id)
        dao.delete(expense.id)
        undoable("Deleted " + Money.full(expense.amount, currency) + " for " + expense.title()) { dao.save(expense, shares) }
    }

    fun save(income: Income, isNew: Boolean) = viewModelScope.launch {
        dao.save(income)
        say((if (isNew) "Added " else "Updated ") + Money.full(income.amount, currency) + " from " + income.title())
    }

    fun delete(income: Income) = viewModelScope.launch {
        dao.deleteIncome(income.id)
        undoable("Deleted " + Money.full(income.amount, currency) + " of income") { dao.save(income) }
    }

    private suspend fun undoable(text: String, undo: suspend () -> Unit) =
        outbox.send(Message(text, "Undo") { viewModelScope.launch { undo() } })

    // Loans and settling up

    fun save(entry: TabEntry, text: String) = viewModelScope.launch {
        writtenAgain(entry.person, dao.loanWithPayments(entry.id).firstOrNull { it.id == entry.id }?.person)
        dao.save(entry)
        say(text)
    }

    /** Deletes a loan with its repayments, or a single repayment. */
    fun delete(entry: TabEntry) = viewModelScope.launch {
        val all = dao.loanWithPayments(entry.id)
        dao.deleteTab(entry.id)
        undoable(if (entry.kind == "loan") "Loan deleted" else "Payment deleted") { dao.saveTabs(all) }
    }

    // Goals and investments

    fun save(pot: Pot, first: PotEntry?, text: String) = viewModelScope.launch { dao.save(pot, listOfNotNull(first)); say(text) }

    fun add(pot: Pot, entry: PotEntry, text: String) = viewModelScope.launch {
        // Money going in or out of an investment moves what it is worth by the same amount.
        val worth = pot.value?.let { v -> when (entry.kind) { "in" -> v + entry.amount; "out" -> (v - entry.amount).coerceAtLeast(0); else -> v } }
        dao.save(pot.copy(value = worth), listOf(entry))
        say(text)
    }

    fun delete(pot: Pot, entries: List<PotEntry>) = viewModelScope.launch {
        dao.deletePot(pot.id)
        undoable("Deleted ${pot.name}") { dao.save(pot, entries) }
    }

    fun delete(entry: PotEntry) = viewModelScope.launch {
        dao.deletePotEntry(entry.id)
        undoable("Entry deleted") { dao.save(entry) }
    }

    // Tours

    private val tourData = combine(dao.tours(), dao.tourMembers(), dao.tourExpenses()) { t, m, e -> tours(t, m, e) }
    val tours: StateFlow<List<TourView>?> = tourData.keep(null)

    suspend fun tourExpense(id: String): TourExpense? = dao.tourExpense(id)

    /** Rewrites what this tour contributes to your own expenses and to who owes whom. */
    private suspend fun mirror(tourId: String) {
        val tour = dao.tour(tourId) ?: return
        val (spent, shares) = TourView(tour, dao.membersOf(tourId), dao.expensesOf(tourId)).mirror()
        dao.mirror(tourId, spent, shares)
    }

    fun save(tour: Tour, members: List<TourMember>) = viewModelScope.launch {
        writtenAgain(members.joinToString { it.name }, dao.membersOf(tour.id).joinToString { it.name })
        dao.save(tour, members)
        mirror(tour.id)
    }

    fun save(expense: TourExpense, text: String) = viewModelScope.launch { dao.save(expense); mirror(expense.tourId); say(text) }

    fun delete(expense: TourExpense) = viewModelScope.launch {
        dao.deleteTourExpense(expense.id)
        mirror(expense.tourId)
        undoable(if (expense.kind == "payment") "Payment deleted" else "Deleted " + Money.full(expense.amount, currency)) { dao.save(expense); mirror(expense.tourId) }
    }

    fun delete(view: TourView) = viewModelScope.launch {
        dao.deleteTour(view.tour.id)
        undoable("Deleted ${view.tour.name}") { dao.save(view.tour, view.members); dao.saveTourExpenses(view.expenses); mirror(view.tour.id) }
    }

    fun shareText(context: Context, text: String) {
        context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), null))
    }

    // Budgets, own types and to-dos

    fun setBudget(type: String, amount: Long?) = viewModelScope.launch { if (amount == null) dao.deleteBudget(type) else dao.save(Budget(type, amount)) }

    fun save(type: CustomType) = viewModelScope.launch {
        val old = dao.customTypes().first().firstOrNull { it.key == type.key }
        dao.save(type.copy(created = old?.created ?: type.created))
    }

    /** Your own choices inside [type], such as "Boat" in Transport. */
    fun ownKinds(type: String): Flow<List<String>> = dao.ownKinds(type)

    suspend fun todo(id: String): Todo? = dao.todo(id)
    fun save(todo: Todo) = viewModelScope.launch { dao.save(todo) }

    fun tick(todo: Todo) = viewModelScope.launch {
        if (todo.done != null) dao.save(todo.copy(done = null))
        else {
            val saved = complete(todo, System.currentTimeMillis(), Now.date(), ::newId)
            saved.forEach { dao.save(it) }
            saved.getOrNull(1)?.day?.let { say("Done. Next one is ${dueName(LocalDate.ofEpochDay(it), Now.date())}") }
        }
    }

    /** Makes the picture of an invitation and hands it to [where]. */
    fun shareCard(context: Context, event: Todo, style: CardStyle, where: Invite.Where) = attempt("The card couldn't be made. Free some space on the phone and try again.") {
        val own = Invite.photo(context, settings.value.cards[event.id])
        if (!Invite.share(context, event, settings.value.name, style, where, own)) {
            say("${where.label} isn't on this phone, so choose another app.")
            Invite.share(context, event, settings.value.name, style, Invite.Where.MORE, own)
        }
    }

    fun saveCard(context: Context, event: Todo, style: CardStyle, target: Uri) = attempt("The card couldn't be saved there. Choose another folder.") {
        Invite.write(context, event, settings.value.name, style, context.contentResolver.openOutputStream(target, "wt")!!, Invite.photo(context, settings.value.cards[event.id]))
        say("Card saved")
    }

    /** Puts a picture of yours behind the card of [event], keeping the colour already chosen for it. */
    fun useOnCard(context: Context, event: Todo, picture: Uri, style: CardStyle) = viewModelScope.launch {
        val name = Photos.keep(context, picture, Photos.CARD_SIDE) ?: return@launch say("That picture couldn't be read. Try another one.")
        change { s -> s.copy(cards = s.cards + (event.id to (s.cards[event.id] ?: CardBack(name, style.name)).copy(photo = name, at = .5f))) }
    }

    /** Null takes the picture off again. */
    fun setCard(event: Todo, back: CardBack?) = change { it.copy(cards = if (back == null) it.cards - event.id else it.cards + (event.id to back)) }

    fun delete(todo: Todo) = viewModelScope.launch {
        dao.deleteTodo(todo.id)
        undoable("Deleted ${todo.title}") { dao.save(todo) }
    }

    // Settings and backup

    fun change(change: (SettingsState) -> SettingsState) = app.settings.set(change)

    /** Makes the balance match what you really have, by setting what you started with. */
    fun correctBalance(actual: Long) {
        val w = worth.value ?: return
        app.settings.set { it.copy(opening = actual - (w.balance - w.opening), openingSet = true) }
    }

    /** Every record on the phone: how many, and the day of the first expense. */
    val stored: StateFlow<Pair<Int, LocalDate?>?> = combine(days, dao.flows(), dao.todos()) { d, _, _ -> app.backup.count() to d.firstOrNull()?.let { LocalDate.ofEpochDay(it.day) } }.keep(null)

    fun backupName() = app.backup.fileName()
    fun sheetName() = app.backup.sheetName()

    fun emailBackup(activity: Context) = attempt("The backup file couldn't be made. Free some space on the phone and try again.") {
        val made = app.backup.make() ?: return@attempt say("There is nothing to back up yet. Add an expense first.")
        when (app.backup.email(activity, made)) {
            Backup.Opened.EMAIL -> {
                backedUp(made.count)
                if (made.photosLeftOut) say("Receipt photos were too large to email. Use Save a copy to keep them too.")
            }
            Backup.Opened.SHARE -> say("No email app is set up on this phone, so you can send the file with another app.")
            Backup.Opened.NOTHING -> say("No email app found on this phone. Use Save a copy to this phone instead.")
        }
    }

    private fun backedUp(count: Int) = app.settings.set { it.copy(lastBackup = System.currentTimeMillis(), lastBackupCount = count) }

    fun saveCopy(target: Uri) = attempt("The copy couldn't be saved there. Choose another folder.") {
        val count = app.backup.saveTo(target)
        backedUp(count)
        say("Saved a copy of ${records(count)}")
    }

    fun saveSheet(target: Uri) = attempt("The spreadsheet couldn't be saved there. Choose another folder.") { say("Saved ${expenses(app.backup.saveSheet(target))} to a spreadsheet") }

    fun restore(source: Uri) = viewModelScope.launch {
        try {
            val r = app.backup.restore(source)
            say(
                buildString {
                    append(if (r.added == 0) "Everything in that file is already on this phone" else "Restored ${records(r.added)}")
                    if (r.added > 0 && r.alreadyHere > 0) append(". ${r.alreadyHere} were already here")
                    if (r.unreadable > 0) append(". ${r.unreadable} rows had no readable date or amount")
                },
            )
        } catch (_: Backup.NotABackup) {
            say("That file isn't a Daybook backup. Choose the file attached to your backup email.")
        } catch (_: Exception) {
            say("That file couldn't be opened. Save the email attachment to the phone and choose it again.")
        }
    }

    private fun attempt(failure: String, work: suspend () -> Unit) = viewModelScope.launch { try { work() } catch (_: Exception) { say(failure) } }

    companion object {
        const val PAGE = 200
        const val QUICK = 8
        /** One full turn of the coin, and a moment to see it. */
        private const val TURN = 1_100L
        private fun number(n: Int) = String.format(java.util.Locale.US, "%,d", n)
        fun expenses(n: Int) = if (n == 1) "1 expense" else "${number(n)} expenses"
        fun records(n: Int) = if (n == 1) "1 record" else "${number(n)} records"
    }
}
