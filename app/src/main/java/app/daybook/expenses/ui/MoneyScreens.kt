package app.daybook.expenses.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.expenses.R
import app.daybook.expenses.data.Asset
import app.daybook.expenses.data.Pot
import app.daybook.expenses.data.PotEntry
import app.daybook.expenses.data.TabEntry
import app.daybook.expenses.logic.BudgetUse
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.DAY_MONTH_YEAR
import app.daybook.expenses.logic.Goal
import app.daybook.expenses.logic.Investment
import app.daybook.expenses.logic.Loan
import app.daybook.expenses.logic.MONTH
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.Now
import app.daybook.expenses.logic.dayName
import app.daybook.expenses.logic.dueName
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs

private val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
private val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)

@Composable
fun Waiting() = Box(Modifier.fillMaxSize().background(LocalPalette.current.page))

@Composable
fun HeroText(text: String, top: Boolean = false, bottom: Boolean = false) =
    Text(text, Modifier.padding(start = Edge, end = Edge, top = if (top) 14.dp else 0.dp, bottom = if (bottom) 20.dp else 0.dp), color = Color.White.copy(alpha = .84f), style = Type.body)

/** A form on a sheet: rows on a quiet card, then one button. */
@Composable
fun SheetForm(button: String, onDone: () -> Unit, rows: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.padding(horizontal = 16.dp).clip(CardShape).background(p.fill.copy(alpha = p.fill.alpha * .6f)), content = rows)
    MainButton(button, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp), onClick = onDone)
}

// Balance

@Composable
fun BalanceScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val worth by vm.worth.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val w = worth ?: return Waiting()
    Page(
        "Balance", nav::back,
        lead = {
            HeroText("What you should have now", top = true)
            Sum(w.balance, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White)
            HeroText("Cash, card, bKash, Nagad and bank together", bottom = true)
        },
    ) {
        Card(Modifier.padding(horizontal = Edge)) {
            Text(if (w.known) "Not what you really have?" else "Start with what you have", color = p.ink, style = Type.heading)
            Text("Count your money once and Daybook keeps track from there.", Modifier.padding(top = 3.dp, bottom = 14.dp), color = p.ink2, style = Type.small)
            SoftButton("Set my real balance", icon = R.drawable.ic_scales) { nav.sheet = { CorrectSheet(vm, w.balance, currency) } }
        }
        Heading("How it adds up")
        ListCard {
            val rows = listOf(
                Triple("Started with", w.opening, null), Triple("Income", w.income, "incomes"), Triple("Spent", -w.spent, "insights"),
                Triple("Out with other people", -w.owedNet, "people"), Triple("Set aside for goals", -w.goals, "goals"), Triple("Put into investments", -w.invested, "investments"),
            ).filter { it.second != 0L || it.first == "Income" || it.first == "Spent" }
            rows.forEachIndexed { i, (name, amount, route) ->
                if (i > 0) Rule(18.dp)
                Row(
                    Modifier.fillMaxWidth().then(if (route != null) Modifier.press(sink = .985f) { if (route in TABS) nav.tab(route) else nav.go(route) } else Modifier).padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (name == "Out with other people") { if (amount > 0) "Owed to other people" else "Owed by other people" } else name, Modifier.weight(1f), color = p.ink, style = Type.medium)
                    Sum(amount, currency, color = if (amount > 0) p.good else p.ink, sign = if (amount > 0) "+" else if (amount < 0) "\u2212" else "")
                }
            }
            Rule(18.dp)
            Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text("Balance", Modifier.weight(1f), color = p.ink, style = Type.strong)
                Sum(w.balance, currency)
            }
        }
        Heading("Everything you have")
        Card(Modifier.padding(horizontal = Edge)) {
            Sum(w.everything, currency, style = Type.figure)
            Text("Your balance, savings and investments, plus what people owe you, minus what you owe.", Modifier.padding(top = 4.dp), color = p.ink2, style = Type.small)
            Spacer(Modifier.height(10.dp))
            listOf("Balance" to w.balance, "Savings goals" to w.goals, "Investments today" to w.investmentsNow, "Owed to you" to w.owedToMe, "You owe" to -w.iOwe).filter { it.second != 0L }.forEach { (name, amount) ->
                Row(Modifier.padding(vertical = 6.dp)) { Text(name, Modifier.weight(1f), color = p.ink2, style = Type.body); Sum(amount, currency, style = Type.medium) }
            }
        }
    }
}

@Composable
private fun CorrectSheet(vm: DaybookViewModel, balance: Long, currency: Currency) {
    val nav = LocalNav.current
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(balance.takeIf { it > 0 })) }
    SheetTitle("What do you have now?", "Add up your cash, cards, bKash, Nagad and bank")
    SheetForm("Set balance", { vm.correctBalance(Money.parse(amount.text) ?: 0); nav.sheet = null }) { AmountRow("Your money right now", amount, currency) { amount = it } }
}

// Budgets

@Composable
fun BudgetsScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val b = budgets ?: return Waiting()
    fun edit(use: BudgetUse?, type: String, name: String) { nav.sheet = { BudgetSheet(vm, type, name, use?.limit, currency) } }
    Page(
        "Budgets", nav::back, heroHeight = 400.dp,
        lead = {
            val all = b.overall
            HeroText(if (all == null) "Spent in ${today.format(MONTH)}" else if (all.left >= 0) "Left in ${today.format(MONTH)}" else "Over in ${today.format(MONTH)}", top = true)
            Sum(all?.let { abs(it.left) } ?: b.spent, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White, rounded = true)
            HeroText(if (all == null) "Set a monthly limit to see what is left" else if (all.left > 0) "${Money.rounded(b.perDay ?: 0, currency)} a day for the next ${b.daysLeft} days" else "The limit was ${Money.rounded(all.limit, currency)}", bottom = true)
        },
    ) {
        val all = b.overall
        if (all == null) Empty("No monthly limit", "Choose the most you want to spend in a month. Daybook shows what is left and how much that is a day.", "Set a monthly limit") { edit(null, "", "Everything") }
        else Card(Modifier.padding(horizontal = Edge), onClick = { edit(all, "", "Everything") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ring(all.progress, size = 92.dp, band = 11.dp, color = if (all.left < 0) p.bad else p.actionTop) { Text("${all.percent}%", color = p.ink, style = Type.heading) }
                Column(Modifier.weight(1f).padding(start = 20.dp)) {
                    Text("Monthly limit", color = p.ink2, style = Type.small)
                    Sum(all.limit, currency, style = Type.title, rounded = true)
                    Text("${Money.rounded(all.spent, currency)} spent", Modifier.padding(top = 4.dp), color = p.ink2, style = Type.small)
                }
                Glyph(R.drawable.ic_pencil, p.ink3, 18.dp, "Change the limit")
            }
        }
        Heading("By type", "Add") { nav.sheet = { TypeSheet(vm, null, all = false, title = "Limit which type?") { t -> t?.let { edit(b.byType.firstOrNull { u -> u.type == it }, it.key, it.label) } } } }
        if (b.byType.isEmpty()) Card(Modifier.padding(horizontal = Edge)) { Text("Add a limit for one type, such as meals or transport, to keep an eye on it.", color = p.ink2, style = Type.body) }
        Column(Modifier.padding(horizontal = Edge), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            b.byType.forEach { u ->
                val type = u.type ?: return@forEach
                Card(onClick = { edit(u, type.key, type.label) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tile(type.icon, type.color, 40.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                            Text(type.label, color = p.ink, style = Type.strong)
                            Text("${Money.rounded(u.spent, currency)} of ${Money.rounded(u.limit, currency)}", color = p.ink2, style = Type.small)
                        }
                        Text("${u.percent}%", color = if (u.left < 0) p.bad else p.ink, style = Type.strong)
                    }
                    Meter(u.progress, Modifier.padding(top = 12.dp), if (u.left < 0) p.bad else Color(type.color))
                    Text(if (u.left < 0) "Over by ${Money.rounded(-u.left, currency)}" else "${Money.rounded(u.left, currency)} left", Modifier.padding(top = 8.dp), color = if (u.left < 0) p.bad else p.ink2, style = Type.smallMedium)
                }
            }
        }
    }
}

@Composable
private fun BudgetSheet(vm: DaybookViewModel, type: String, name: String, limit: Long?, currency: Currency) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(limit)) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    SheetTitle(if (type.isEmpty()) "Monthly limit" else "Monthly limit for ${name.lowercase()}", "It starts again on the 1st of every month")
    SheetForm("Save limit", { val v = Money.parse(amount.text); if (v == null) error = "Enter the limit" else { vm.setBudget(type, v); nav.sheet = null } }) { AmountRow("Limit", amount, currency, error) { amount = it; error = null } }
    if (limit != null) Text("Remove this limit", Modifier.fillMaxWidth().press { vm.setBudget(type, null); nav.sheet = null }.padding(18.dp), color = p.bad, style = Type.medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

// Loans

@Composable
fun LoansScreen(vm: DaybookViewModel) {
    val nav = LocalNav.current
    val loans by vm.loans.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    var lent by rememberSaveable { mutableStateOf(true) }
    val all = loans ?: return Waiting()
    val shown = all.filter { it.lent == lent }
    Page(
        "Loans", nav::back, heroHeight = 470.dp, actions = { RoundButton(R.drawable.ic_plus, "Add a loan") { nav.go("loan/new/${if (lent) "lent" else "borrowed"}") } },
        lead = {
            Segments(listOf(true, false), lent, { if (it) "I lent" else "I borrowed" }, Modifier.padding(start = Edge, end = Edge, top = 16.dp), overHero = true) { lent = it }
            HeroText(if (lent) "Still to come back to you" else "Still to pay back", top = true)
            Sum(shown.sumOf { it.left }, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White, rounded = true)
            HeroText("${Money.rounded(shown.sumOf { it.repaid }, currency)} repaid of ${Money.rounded(shown.sumOf { it.amount }, currency)}", bottom = true)
        },
    ) {
        if (shown.isEmpty()) return@Page Empty(
            if (lent) "No loans given" else "No loans taken", if (lent) "Record money you lend, with a date to get it back, and tick off repayments as they come." else "Record money you borrow from a person or a bank, and what you pay back.",
            if (lent) "Record money I lent" else "Record money I borrowed",
        ) { nav.go("loan/new/${if (lent) "lent" else "borrowed"}") }
        val (open, done) = shown.partition { !it.settled }
        if (open.isNotEmpty()) ListCard { open.forEachIndexed { i, l -> if (i > 0) Rule(); LoanLine(l, today, currency) { nav.go("loan/${l.entry.id}") } } }
        if (done.isNotEmpty()) { Heading("Settled"); ListCard { done.forEachIndexed { i, l -> if (i > 0) Rule(); LoanLine(l, today, currency) { nav.go("loan/${l.entry.id}") } } } }
    }
}

private fun Loan.dueText(today: LocalDate): String {
    if (settled) return "Settled"
    val due = entry.due?.let(LocalDate::ofEpochDay) ?: return "No date set"
    return if (due < today) "Was due ${dueName(due, today)}" else "Due ${dueName(due, today)}"
}

@Composable
fun LoanLine(l: Loan, today: LocalDate, currency: Currency, onClick: () -> Unit) {
    val p = LocalPalette.current
    val late = !l.settled && l.entry.due != null && l.entry.due < today.toEpochDay()
    Column(Modifier.press(sink = .985f, onClick = onClick)) {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Face(l.entry.person)
            Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                Text(l.entry.person, color = p.ink, style = Type.strong)
                Text(l.dueText(today), color = if (late) p.bad else p.ink2, style = if (late) Type.smallMedium else Type.small)
            }
            Column(horizontalAlignment = Alignment.End) {
                Sum(if (l.settled) l.amount else l.left, currency, color = if (l.settled) p.ink2 else if (l.lent) p.good else p.bad)
                Text(if (l.settled) "repaid" else "of ${Money.rounded(l.amount, currency)}", color = p.ink2, style = Type.small)
            }
        }
        Meter(l.progress, Modifier.padding(start = 71.dp, end = 16.dp, top = 9.dp, bottom = 13.dp), p.good, 5.dp)
    }
}

@Composable
fun LoanEntry(vm: DaybookViewModel, lent: Boolean, person: String) {
    val nav = LocalNav.current
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val people by vm.peopleNames.collectAsStateWithLifecycle()
    var mine by rememberSaveable { mutableStateOf(lent) }
    var who by rememberSaveable { mutableStateOf(person) }
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(null)) }
    var note by rememberSaveable { mutableStateOf("") }
    var due by rememberSaveable { mutableStateOf<Long?>(null) }
    var chosen by rememberSaveable { mutableStateOf("") }
    var missingAmount by rememberSaveable { mutableStateOf(false) }
    var missingName by rememberSaveable { mutableStateOf(false) }
    fun save() {
        val value = Money.parse(amount.text)
        missingAmount = value == null
        missingName = who.isBlank()
        if (value == null || who.isBlank()) return
        val at = chosen.ifEmpty { null }?.let(LocalDateTime::parse) ?: Now.dateTime()
        val name = who.trim().trimEnd(',').trim()
        vm.save(
            TabEntry(person = name, kind = "loan", owed = if (mine) value else -value, day = at.toLocalDate().toEpochDay(), second = at.toLocalTime().toSecondOfDay(), due = due, note = note.trim()),
            if (mine) "Recorded ${Money.full(value, currency)} lent to $name" else "Recorded ${Money.full(value, currency)} borrowed from $name",
        )
        nav.back()
    }
    Page(
        "New loan", nav::back, smallTitle = true, heroHeight = 370.dp, footer = { MainButton("Save loan", Modifier.fillMaxWidth(), onClick = ::save) },
        lead = {
            Segments(listOf(true, false), mine, { if (it) "I lent" else "I borrowed" }, Modifier.padding(horizontal = Edge), overHero = true) { mine = it }
            HeroText("Amount", top = true)
            AmountInput(amount, currency, Modifier.padding(horizontal = Edge)) { amount = it; missingAmount = false }
            Text(if (missingAmount) "Enter the amount of the loan" else "", Modifier.padding(start = Edge, end = Edge, bottom = 10.dp), color = Color.White, style = Type.smallMedium)
        },
    ) {
        Form {
            Field(if (mine) "Lent to" else "Borrowed from", who, { who = it; missingName = false }, hint = if (mine) "Name" else "Person or bank", suggestions = suggest(people, who), keyboard = words, onForget = { name, forget -> vm.suggestPerson(name, !forget) }, error = if (missingName) "Write the name" else null)
            FormRule()
            DateRow(if (mine) "Get it back by" else "Pay it back by", due?.let(LocalDate::ofEpochDay), "No date set") { due = it?.toEpochDay() }
            FormRule()
            Field("Note", note, { note = it }, hint = "What it was for, interest, instalments", lines = 4, keyboard = sentences)
            FormRule()
            MomentRow(chosen.ifEmpty { null }?.let(LocalDateTime::parse)) { chosen = it.toString() }
        }
    }
}

@Composable
fun LoanScreen(vm: DaybookViewModel, id: String) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val loans by vm.loans.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val l = (loans ?: return Waiting()).firstOrNull { it.entry.id == id } ?: return Waiting()
    val name = l.entry.person
    Page(
        if (l.lent) "Lent to $name" else "Borrowed from $name", nav::back, heroHeight = 400.dp, actions = { RoundButton(R.drawable.ic_trash, "Delete this loan") { vm.delete(l.entry); nav.back() } },
        lead = {
            HeroText(if (l.settled) "Repaid in full" else if (l.lent) "Still to come back" else "Still to pay", top = true)
            Sum(if (l.settled) l.amount else l.left, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White)
            HeroText(l.dueText(today), bottom = true)
        },
    ) {
        Card(Modifier.padding(horizontal = Edge)) {
            Row {
                Text("${Money.full(l.repaid, currency)} repaid", Modifier.weight(1f), color = p.ink, style = Type.strong)
                Text("of ${Money.full(l.amount, currency)}", color = p.ink2, style = Type.body)
            }
            Meter(l.progress, Modifier.padding(top = 12.dp), p.good, 9.dp)
            if (!l.settled) MainButton(if (l.lent) "$name paid me back" else "I paid $name back", Modifier.fillMaxWidth().padding(top = 18.dp), R.drawable.ic_handshake) { nav.sheet = { RepaySheet(vm, l, currency) } }
        }
        Spacer(Modifier.height(14.dp))
        Form {
            DateRow(if (l.lent) "Get it back by" else "Pay it back by", l.entry.due?.let(LocalDate::ofEpochDay), "No date set") { vm.save(l.entry.copy(due = it?.toEpochDay()), if (it == null) "Date removed" else "Date changed") }
            FormRule()
            Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Text(if (l.lent) "Lent on" else "Borrowed on", color = p.ink2, style = Type.small)
                Text(l.entry.dateTime.toLocalDate().format(DAY_MONTH_YEAR), Modifier.padding(top = 2.dp), color = p.ink, style = Type.body)
                if (l.entry.note.isNotBlank()) Text(l.entry.note, Modifier.padding(top = 8.dp), color = p.ink2, style = Type.body)
            }
        }
        if (l.payments.isNotEmpty()) {
            Heading("Repayments")
            ListCard {
                l.payments.forEachIndexed { i, e ->
                    if (i > 0) Rule(18.dp)
                    Line(dayName(e.dateTime.toLocalDate(), today), e.note, trailing = { Sum(abs(e.owed), currency) }, onClick = {
                        nav.sheet = { Options("Repayment of ${Money.full(abs(e.owed), currency)}", listOf("Delete this repayment"), listOf(R.drawable.ic_trash)) { vm.delete(e) } }
                    })
                }
            }
        }
    }
}

@Composable
private fun RepaySheet(vm: DaybookViewModel, l: Loan, currency: Currency) {
    val nav = LocalNav.current
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(l.left)) }
    var note by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf(Now.date().toEpochDay()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    SheetTitle(if (l.lent) "${l.entry.person} paid me back" else "I paid ${l.entry.person} back", "${Money.full(l.left, currency)} is left")
    SheetForm("Save repayment", {
        val v = Money.parse(amount.text)
        when {
            v == null -> error = "Enter the amount"
            v > l.left -> error = "That is more than the ${Money.full(l.left, currency)} left"
            else -> {
                vm.save(
                    TabEntry(person = l.entry.person, kind = "settle", owed = if (l.lent) -v else v, day = day, second = Now.dateTime().toLocalTime().toSecondOfDay(), note = note.trim(), loanId = l.entry.id),
                    if (v == l.left) "Loan settled" else "Repayment of ${Money.full(v, currency)} saved",
                )
                nav.sheet = null
            }
        }
    }) {
        AmountRow("Amount", amount, currency, error) { amount = it; error = null }
        FormRule()
        DateRow("Paid on", LocalDate.ofEpochDay(day), "", future = false, clearable = false) { it?.let { d -> day = d.toEpochDay() } }
        FormRule()
        Field("Note", note, { note = it }, hint = "Optional", keyboard = sentences)
    }
}

// Goals

@Composable
fun GoalsScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val goals by vm.goals.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val all = goals ?: return Waiting()
    Page(
        "Savings goals", nav::back, actions = { RoundButton(R.drawable.ic_plus, "Add a goal") { nav.go("goal/new") } },
        lead = {
            HeroText("Saved so far", top = true)
            Sum(all.sumOf { it.saved }, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White, rounded = true)
            HeroText("of ${Money.rounded(all.sumOf { it.pot.target }, currency)} in all", bottom = true)
        },
    ) {
        if (all.isEmpty()) return@Page Empty("No goals yet", "Save for something: a phone, a trip, an emergency fund. Put money aside bit by bit and watch the ring close.", "Start a goal") { nav.go("goal/new") }
        Column(Modifier.padding(horizontal = Edge), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            all.forEach { g ->
                Card(onClick = { nav.go("goal/${g.pot.id}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Ring(g.progress, size = 72.dp, band = 9.dp, color = if (g.reached) p.good else p.actionTop) { Text("${(g.progress * 100).toInt()}%", color = p.ink, style = Type.smallMedium) }
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text(g.pot.name, color = p.ink, style = Type.heading)
                            Text("${Money.rounded(g.saved, currency)} of ${Money.rounded(g.pot.target, currency)}", color = p.ink2, style = Type.small)
                            Text(g.advice(today, currency), Modifier.padding(top = 3.dp), color = if (g.reached) p.good else p.ink2, style = Type.smallMedium)
                        }
                    }
                }
            }
        }
    }
}

private fun Goal.advice(today: LocalDate, currency: Currency): String {
    val due = pot.due?.let(LocalDate::ofEpochDay)
    val monthly = monthly(today)
    return when {
        reached -> "Reached"
        monthly != null && due != null -> "${Money.rounded(monthly, currency)} a month to be ready ${dueName(due, today)}"
        due != null -> "Was due ${dueName(due, today)}"
        else -> "${Money.rounded(left, currency)} to go"
    }
}

@Composable
fun GoalEntry(vm: DaybookViewModel) {
    val nav = LocalNav.current
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    var name by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(null)) }
    var first by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(null)) }
    var due by rememberSaveable { mutableStateOf<Long?>(null) }
    var missingAmount by rememberSaveable { mutableStateOf(false) }
    var missingName by rememberSaveable { mutableStateOf(false) }
    fun save() {
        val value = Money.parse(target.text)
        missingAmount = value == null
        missingName = name.isBlank()
        if (value == null || name.isBlank()) return
        val pot = Pot(kind = "goal", name = name.trim(), target = value, due = due)
        val now = Now.dateTime()
        vm.save(pot, Money.parse(first.text)?.let { PotEntry(potId = pot.id, kind = "in", amount = it, day = now.toLocalDate().toEpochDay(), second = now.toLocalTime().toSecondOfDay()) }, "Goal started: ${pot.name}")
        nav.back()
    }
    Page(
        "New goal", nav::back, smallTitle = true, heroHeight = 330.dp, footer = { MainButton("Start goal", Modifier.fillMaxWidth(), onClick = ::save) },
        lead = {
            HeroText("How much do you need?")
            AmountInput(target, currency, Modifier.padding(horizontal = Edge)) { target = it; missingAmount = false }
            Text(if (missingAmount) "Enter the amount you are saving for" else "", Modifier.padding(start = Edge, end = Edge, bottom = 10.dp), color = Color.White, style = Type.smallMedium)
        },
    ) {
        Form {
            Field("What are you saving for?", name, { name = it; missingName = false }, hint = "New phone, a trip, emergency fund", keyboard = sentences, error = if (missingName) "Give the goal a name" else null)
            FormRule()
            DateRow("By when", due?.let(LocalDate::ofEpochDay), "No date set", past = false) { due = it?.toEpochDay() }
            FormRule()
            AmountRow("Already saved", first, currency) { first = it }
        }
    }
}

@Composable
fun GoalScreen(vm: DaybookViewModel, id: String) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val goals by vm.goals.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val g = (goals ?: return Waiting()).firstOrNull { it.pot.id == id } ?: return Waiting()
    Page(
        g.pot.name, nav::back, heroHeight = 400.dp, actions = { RoundButton(R.drawable.ic_trash, "Delete this goal") { vm.delete(g.pot, g.entries); nav.back() } },
        lead = {
            HeroText("Saved", top = true)
            Sum(g.saved, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White)
            HeroText(g.advice(today, currency), bottom = true)
        },
    ) {
        Card(Modifier.padding(horizontal = Edge)) {
            Ring(g.progress, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 6.dp), 158.dp, 16.dp, if (g.reached) p.good else p.actionTop) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(g.progress * 100).toInt()}%", color = p.ink, style = Type.figure)
                    Text("of ${Money.rounded(g.pot.target, currency)}", color = p.ink2, style = Type.small)
                }
            }
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MainButton("Add money", Modifier.weight(1f)) { nav.sheet = { PotSheet(vm, g.pot, "in", "Put money aside", "Saved for ${g.pot.name}", null, currency) } }
                if (g.saved > 0) SoftButton("Take out", Modifier.weight(1f).height(54.dp)) { nav.sheet = { PotSheet(vm, g.pot, "out", "Take money out", "Taken from ${g.pot.name}", g.saved, currency) } }
            }
        }
        Spacer(Modifier.height(14.dp))
        Form { DateRow("By when", g.pot.due?.let(LocalDate::ofEpochDay), "No date set", past = false) { vm.save(g.pot.copy(due = it?.toEpochDay()), null, "Date changed") } }
        PotEntries(vm, g.entries, today, currency)
    }
}

@Composable
private fun PotEntries(vm: DaybookViewModel, entries: List<PotEntry>, today: LocalDate, currency: Currency) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    if (entries.isEmpty()) return
    Heading("Entries")
    ListCard {
        entries.forEachIndexed { i, e ->
            if (i > 0) Rule(18.dp)
            Line(
                when (e.kind) { "in" -> "Put in"; "profit" -> "Profit received"; else -> "Taken out" }, dayName(LocalDate.ofEpochDay(e.day), today), more = e.note,
                trailing = { Sum(e.amount, currency, color = if (e.kind == "out") p.ink else p.good, sign = if (e.kind == "out") "\u2212" else "+") },
                onClick = { nav.sheet = { Options(Money.full(e.amount, currency), listOf("Delete this entry"), listOf(R.drawable.ic_trash)) { vm.delete(e) } } },
            )
        }
    }
}

/** Money in, out or earned, for a goal or an investment. */
@Composable
private fun PotSheet(vm: DaybookViewModel, pot: Pot, kind: String, title: String, done: String, most: Long?, currency: Currency) {
    val nav = LocalNav.current
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(null)) }
    var note by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf(Now.date().toEpochDay()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    SheetTitle(title, pot.name)
    SheetForm("Save", {
        val v = Money.parse(amount.text)
        when {
            v == null -> error = "Enter the amount"
            most != null && v > most -> error = "Only ${Money.full(most, currency)} is there"
            else -> { vm.add(pot, PotEntry(potId = pot.id, kind = kind, amount = v, day = day, second = Now.dateTime().toLocalTime().toSecondOfDay(), note = note.trim()), "$done: ${Money.full(v, currency)}"); nav.sheet = null }
        }
    }) {
        AmountRow("Amount", amount, currency, error) { amount = it; error = null }
        FormRule()
        DateRow("Date", LocalDate.ofEpochDay(day), "", future = false, clearable = false) { it?.let { d -> day = d.toEpochDay() } }
        FormRule()
        Field("Note", note, { note = it }, hint = "Optional", keyboard = sentences)
    }
}

// Investments

@Composable
fun InvestmentsScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val investments by vm.investments.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val all = investments ?: return Waiting()
    val gain = all.sumOf { it.gain }
    var picked by rememberSaveable { mutableStateOf(-1) }
    Page(
        "Investments", nav::back, actions = { RoundButton(R.drawable.ic_plus, "Add an investment") { nav.go("investment/new") } },
        lead = {
            HeroText("Worth now", top = true)
            Sum(all.sumOf { it.value }, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White, rounded = true)
            HeroText(if (gain >= 0) "Up ${Money.rounded(gain, currency)} so far" else "Down ${Money.rounded(-gain, currency)} so far", bottom = true)
        },
    ) {
        if (all.isEmpty()) return@Page Empty("No investments yet", "Keep savings certificates, deposits, stocks, gold or a business in one place, with what you put in and what they are worth.", "Add an investment") { nav.go("investment/new") }
        val parts = all.filter { it.value > 0 }.groupBy { Asset.of(it.pot.category) }.map { (a, r) -> a to r.sumOf { it.value } }.sortedByDescending { it.second }
        if (parts.size > 1) Card(Modifier.padding(start = Edge, end = Edge, bottom = 12.dp)) {
            Text("Where it sits", color = p.ink, style = Type.heading)
            Donut(parts.map { (a, v) -> Slice(a.label, Color(assetColor(a)), v) }, picked, currency, "In all", Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp), 190.dp) { picked = it }
        }
        ListCard {
            all.forEachIndexed { i, v ->
                if (i > 0) Rule()
                val a = Asset.of(v.pot.category)
                Line(
                    v.pot.name, "${a.label}, ${Money.rounded(v.putIn, currency)} put in", leading = { Tile(a.icon, assetColor(a)) }, onClick = { nav.go("investment/${v.pot.id}") },
                    trailing = { Column(horizontalAlignment = Alignment.End) { Sum(v.value, currency, rounded = true); GainText(v, currency, false) } },
                )
            }
        }
    }
}

private fun assetColor(a: Asset) = listOf(0xFF7A4FD0, 0xFF3B6FD8, 0xFF1F8F6B, 0xFF12A5C6, 0xFFD99100, 0xFFF0702C, 0xFF8A5A3C, 0xFF6D6873)[a.ordinal]

@Composable
private fun GainText(v: Investment, currency: Currency, long: Boolean) {
    val p = LocalPalette.current
    val text = if (v.gain == 0L) "No change" else (if (v.gain > 0) "Up " else "Down ") + (if (long) Money.full(abs(v.gain), currency) + ", " else "") + "${abs(v.gainPercent)}%"
    Text(text, color = if (v.gain > 0) p.good else if (v.gain < 0) p.bad else p.ink2, style = Type.smallMedium)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InvestmentEntry(vm: DaybookViewModel) {
    val nav = LocalNav.current
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    var category by rememberSaveable { mutableStateOf(Asset.SAVINGS.key) }
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(null)) }
    var worth by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(null)) }
    var note by rememberSaveable { mutableStateOf("") }
    var due by rememberSaveable { mutableStateOf<Long?>(null) }
    var day by rememberSaveable { mutableStateOf(Now.date().toEpochDay()) }
    var missing by rememberSaveable { mutableStateOf(false) }
    fun save() {
        val value = Money.parse(amount.text)
        missing = value == null
        if (value == null) return
        val now = Money.parse(worth.text)
        val pot = Pot(kind = "investment", name = name.trim().ifEmpty { Asset.of(category).label }, category = category, due = due, value = now, valueDay = now?.let { Now.date().toEpochDay() }, note = note.trim())
        vm.save(pot, PotEntry(potId = pot.id, kind = "in", amount = value, day = day, second = Now.dateTime().toLocalTime().toSecondOfDay()), "Saved ${pot.name}")
        nav.back()
    }
    Page(
        "New investment", nav::back, smallTitle = true, heroHeight = 330.dp, footer = { MainButton("Save investment", Modifier.fillMaxWidth(), onClick = ::save) },
        lead = {
            HeroText("How much did you put in?")
            AmountInput(amount, currency, Modifier.padding(horizontal = Edge)) { amount = it; missing = false }
            Text(if (missing) "Enter the amount you invested" else "", Modifier.padding(start = Edge, end = Edge, bottom = 10.dp), color = Color.White, style = Type.smallMedium)
        },
    ) {
        FlowRow(Modifier.padding(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Asset.entries.forEach { a -> Chip(a.label, category == a.key, icon = a.icon) { category = a.key } }
        }
        Spacer(Modifier.height(14.dp))
        Form {
            Field("Name", name, { name = it }, hint = Asset.of(category).label, keyboard = sentences)
            FormRule()
            DateRow("Invested on", LocalDate.ofEpochDay(day), "", future = false, clearable = false) { it?.let { d -> day = d.toEpochDay() } }
            FormRule()
            AmountRow("Worth today, if you know", worth, currency) { worth = it }
            FormRule()
            DateRow("Matures on", due?.let(LocalDate::ofEpochDay), "No date set") { due = it?.toEpochDay() }
            FormRule()
            Field("Note", note, { note = it }, hint = "Account, rate or certificate number", lines = 4, keyboard = sentences)
        }
    }
}

@Composable
fun InvestmentScreen(vm: DaybookViewModel, id: String) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val investments by vm.investments.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val v = (investments ?: return Waiting()).firstOrNull { it.pot.id == id } ?: return Waiting()
    Page(
        v.pot.name, nav::back, heroHeight = 400.dp, actions = { RoundButton(R.drawable.ic_trash, "Delete this investment") { vm.delete(v.pot, v.entries); nav.back() } },
        lead = {
            HeroText("Worth now", top = true)
            Sum(v.value, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White)
            HeroText(v.pot.valueDay?.let { "Updated ${dueName(LocalDate.ofEpochDay(it), today)}" } ?: "Counted as what you put in, until you update it", bottom = true)
        },
    ) {
        Card(Modifier.padding(horizontal = Edge)) {
            GainText(v, currency, true)
            listOf("Put in" to v.putIn, "Profit received" to v.profit, "Taken out" to v.takenOut).filter { it.second > 0 }.forEach { (n, a) ->
                Row(Modifier.padding(top = 10.dp)) { Text(n, Modifier.weight(1f), color = p.ink2, style = Type.body); Sum(a, currency, style = Type.strong) }
            }
            MainButton("Update what it is worth", Modifier.fillMaxWidth().padding(top = 18.dp), R.drawable.ic_trend) { nav.sheet = { WorthSheet(vm, v, currency) } }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton("Add", Modifier.weight(1f)) { nav.sheet = { PotSheet(vm, v.pot, "in", "Put more in", "Added to ${v.pot.name}", null, currency) } }
                SoftButton("Profit", Modifier.weight(1f)) { nav.sheet = { PotSheet(vm, v.pot, "profit", "Profit or dividend received", "Profit from ${v.pot.name}", null, currency) } }
                SoftButton("Take out", Modifier.weight(1f)) { nav.sheet = { PotSheet(vm, v.pot, "out", "Take money out", "Taken from ${v.pot.name}", v.value.takeIf { it > 0 }, currency) } }
            }
        }
        Spacer(Modifier.height(14.dp))
        Form {
            DateRow("Matures on", v.pot.due?.let(LocalDate::ofEpochDay), "No date set") { vm.save(v.pot.copy(due = it?.toEpochDay()), null, "Date changed") }
            if (v.pot.note.isNotBlank()) { FormRule(); Text(v.pot.note, Modifier.padding(18.dp), color = p.ink2, style = Type.body) }
        }
        PotEntries(vm, v.entries, today, currency)
    }
}

@Composable
private fun WorthSheet(vm: DaybookViewModel, v: Investment, currency: Currency) {
    val nav = LocalNav.current
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(v.value.takeIf { it > 0 })) }
    SheetTitle("What is it worth today?", v.pot.name)
    SheetForm("Save", { vm.save(v.pot.copy(value = Money.parse(amount.text) ?: 0, valueDay = Now.date().toEpochDay()), null, "Updated ${v.pot.name}"); nav.sheet = null }) { AmountRow("Worth today", amount, currency) { amount = it } }
}
