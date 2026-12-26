package app.daybook.expenses.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.expenses.R
import app.daybook.expenses.data.TabEntry
import app.daybook.expenses.data.Types
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.Now
import app.daybook.expenses.logic.PeopleSort
import app.daybook.expenses.logic.Person
import app.daybook.expenses.logic.dayName
import kotlin.math.abs

@Composable
fun PeopleScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val people by vm.people.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val sort = settings.peopleSort
    val currency = settings.currency
    val all = people ?: return Box(Modifier.fillMaxSize().background(p.page))
    val owed = all.filter { it.owed > 0 }.sumOf { it.owed }
    val owe = all.filter { it.owed < 0 }.sumOf { -it.owed }

    Page(
        "People", heroHeight = 400.dp,
        actions = {
            RoundButton(R.drawable.ic_sort, "Sort people") {
                nav.sheet = { Options("Sort people", PeopleSort.entries.map { it.label }, current = sort.ordinal) { vm.sortPeople(PeopleSort.entries[it]) } }
            }
        },
        lead = {
            Row(Modifier.fillMaxWidth().padding(start = Edge, end = Edge, top = 18.dp, bottom = if (all.size > 1) 14.dp else 22.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("You are owed", color = Color.White.copy(alpha = .84f), style = Type.body)
                    Sum(owed, currency, style = Type.figure, color = Color.White, rounded = true)
                }
                Column(Modifier.weight(1f)) {
                    Text("You owe", color = Color.White.copy(alpha = .84f), style = Type.body)
                    Sum(owe, currency, style = Type.figure, color = Color.White, rounded = true)
                }
            }
            if (all.size > 1) Text("Touch and hold a person to move them", Modifier.padding(start = Edge, end = Edge, bottom = 14.dp), color = Color.White.copy(alpha = .84f), style = Type.small)
        },
    ) {
        if (all.isEmpty()) return@Page Empty("Nobody here yet", "Write who you were with when you add an expense, and see what you spend with each person.", "Add expense") { nav.go("expense/new") }
        // Follows the finger while a tile is being moved; the order is kept once it is let go.
        var shown by remember(all) { mutableStateOf(all) }
        val shelf = rememberShelf(shown.map { it.name }, onDrop = { if (shown.map { it.name } != all.map { it.name }) vm.arrangePeople(shown.map { it.name }) }) { from, to -> shown = shown.moved(from, to) }
        Grid(2, Modifier.padding(horizontal = Edge), gap = 10.dp) {
            shown.forEach { key(it.name) { PersonTile(it, currency, Modifier.movable(shelf, it.name, CardShape)) { nav.person(it.name) } } }
        }
    }
}

@Composable
private fun PersonTile(person: Person, currency: Currency, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Card(modifier, padding = PaddingValues(16.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Face(person.name, 44.dp)
            Column(Modifier.padding(start = 11.dp)) {
                Text(person.name, color = p.ink, style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (person.count == 1) "1 expense" else "${person.count} expenses", color = p.ink2, style = Type.small, maxLines = 1)
            }
        }
        Spacer(Modifier.height(14.dp))
        Sum(person.spent, currency, style = Type.title, rounded = true)
        Text(owedText(person.owed, currency) ?: "All settled", color = if (person.owed > 0) p.good else if (person.owed < 0) p.bad else p.ink2, style = Type.smallMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun owedText(owed: Long, currency: Currency) = when {
    owed > 0 -> "Owes you ${Money.rounded(owed, currency)}"
    owed < 0 -> "You owe ${Money.rounded(-owed, currency)}"
    else -> null
}

@Composable
fun PersonScreen(vm: DaybookViewModel, name: String) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val people by vm.people.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val all = people ?: return Box(Modifier.fillMaxSize().background(p.page))
    val person = all.firstOrNull { it.name.equals(name, true) } ?: Person(name, 0, 0, emptyList(), 0, emptyList(), emptyList())
    var picked by remember { mutableStateOf(-1) }

    Page(
        person.name, nav::back, heroHeight = 380.dp,
        lead = {
            Text("Spent together", Modifier.padding(start = Edge, end = Edge, top = 14.dp), color = Color.White.copy(alpha = .84f), style = Type.body)
            Sum(person.spent, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White)
            Text(DaybookViewModel.expenses(person.count), Modifier.padding(start = Edge, end = Edge, bottom = 20.dp), color = Color.White.copy(alpha = .84f), style = Type.body)
        },
    ) {
        Card(Modifier.padding(horizontal = Edge)) {
            val net = person.owed
            Text(if (net > 0) "${person.name} owes you" else if (net < 0) "You owe ${person.name}" else "Between you", color = p.ink2, style = Type.small)
            if (net == 0L) Text("All settled", color = p.ink, style = Type.figure) else Sum(abs(net), currency, style = Type.figure, color = if (net > 0) p.good else p.bad)
            if (person.shared != 0L && person.loans.any { !it.settled }) Text("Shared bills ${Money.full(abs(person.shared), currency)}, the rest in loans", color = p.ink2, style = Type.small)
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (person.shared != 0L) SoftButton("Settle up", Modifier.weight(1f), R.drawable.ic_handshake) { nav.sheet = { SettleSheet(vm, person, currency) } }
                SoftButton("Add a loan", Modifier.weight(1f), R.drawable.ic_handcoins) {
                    nav.sheet = {
                        Options("Loan with ${person.name}", listOf("I lent money to ${person.name}", "I borrowed from ${person.name}"), listOf(R.drawable.ic_arrow_out, R.drawable.ic_arrow_in)) {
                            nav.go("loan/new/${if (it == 0) "lent" else "borrowed"}/${android.net.Uri.encode(person.name)}")
                        }
                    }
                }
            }
        }
        Card(Modifier.padding(start = Edge, end = Edge, top = 12.dp), padding = PaddingValues(0.dp)) {
            LinkRow(R.drawable.ic_calendar, "Plan something with ${person.name}", "Set a date and send an invitation card") { nav.go("event/new/${today.toEpochDay()}/${android.net.Uri.encode(person.name)}") }
        }
        if (person.types.isNotEmpty()) {
            Heading("What you spent on")
            Card(Modifier.padding(horizontal = Edge)) {
                Donut(person.types.map { Slice(it.type.label, Color(it.type.color), it.total) }, picked, currency, "Together", Modifier.align(Alignment.CenterHorizontally), 190.dp) { picked = it }
                Spacer(Modifier.height(12.dp))
                person.types.forEach { t ->
                    Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tile(t.type.icon, t.type.color, 32.dp)
                        Text(t.type.label, Modifier.weight(1f).padding(horizontal = 12.dp), color = p.ink, style = Type.medium)
                        Text("${t.share}%", Modifier.padding(end = 12.dp), color = p.ink2, style = Type.small)
                        Text(Money.rounded(t.total, currency), color = p.ink, style = Type.strong)
                    }
                }
                SoftButton("See every expense", Modifier.fillMaxWidth().padding(top = 12.dp)) { vm.setFilter { Filter(person = person.name) }; nav.tab("history") }
            }
        }
        if (person.loans.isNotEmpty()) {
            Heading("Loans")
            ListCard { person.loans.forEachIndexed { i, l -> if (i > 0) Rule(); LoanLine(l, today, currency) { nav.go("loan/${l.entry.id}") } } }
        }
        val shared = person.entries.filter { it.kind != "loan" && it.loanId == null }
        if (shared.isNotEmpty()) {
            Heading("Shared bills")
            ListCard {
                shared.forEachIndexed { i, e ->
                    if (i > 0) Rule(18.dp)
                    Line(
                        if (e.kind == "settle") (if (e.owed < 0) "${person.name} paid you" else "You paid ${person.name}") else e.note.ifBlank { "Shared bill" }, dayName(e.dateTime.toLocalDate(), today),
                        onClick = {
                            if (e.kind == "settle") nav.sheet = { Options("Payment of ${Money.full(abs(e.owed), currency)}", listOf("Delete this payment"), listOf(R.drawable.ic_trash)) { vm.delete(e) } }
                            else e.expenseId?.let { id -> nav.go(if (id.startsWith("tour-")) "tour/" + id.removePrefix("tour-") else "expense/$id") }
                        },
                        trailing = { Sum(e.owed, currency, color = if (e.owed > 0) p.good else p.bad, sign = if (e.owed > 0) "+" else "\u2212", align = TextAlign.End) },
                    )
                }
            }
        }
    }
}

/** Records money changing hands for shared bills. */
@Composable
private fun SettleSheet(vm: DaybookViewModel, person: Person, currency: Currency) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val theyPay = person.shared > 0
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(abs(person.shared))) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    SheetTitle(if (theyPay) "${person.name} pays you" else "You pay ${person.name}", "Settles your shared bills, in full or in part")
    Column(Modifier.padding(horizontal = 16.dp).clip(CardShape).background(p.fill.copy(alpha = p.fill.alpha * .6f))) { AmountRow("Amount", amount, currency, error) { amount = it; error = null } }
    MainButton("Save payment", Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
        val value = Money.parse(amount.text)
        if (value == null) { error = "Enter the amount"; return@MainButton }
        val at = Now.dateTime()
        vm.save(
            TabEntry(person = person.name, kind = "settle", owed = if (theyPay) -value else value, day = at.toLocalDate().toEpochDay(), second = at.toLocalTime().toSecondOfDay()),
            if (theyPay) "Recorded ${Money.full(value, currency)} from ${person.name}" else "Recorded ${Money.full(value, currency)} to ${person.name}",
        )
        nav.sheet = null
    }
}

/** What you have given your family, by purpose and by person. */
@Composable
fun FamilyScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val family by vm.family.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val f = family ?: return Box(Modifier.fillMaxSize().background(p.page))
    var picked by remember { mutableStateOf(-1) }
    val shades = listOf(0xFF3B5BDB, 0xFFE0508F, 0xFF1F9D55, 0xFFF0702C, 0xFF9C36B5, 0xFF12A5C6)
    Page(
        "Family", nav::back, actions = { RoundButton(R.drawable.ic_plus, "Add a family contribution") { nav.go("expense/new/family") } },
        lead = {
            Text("Given in ${today.year}", Modifier.padding(start = Edge, end = Edge, top = 14.dp), color = Color.White.copy(alpha = .84f), style = Type.body)
            Sum(f.thisYear, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White)
            Text("${Money.rounded(f.thisMonth, currency)} this month, ${Money.rounded(f.total, currency)} since you started", Modifier.padding(start = Edge, end = Edge, bottom = 20.dp), color = Color.White.copy(alpha = .84f), style = Type.body)
        },
    ) {
        if (f.total == 0L) return@Page Empty("No contributions yet", "Record what you give for household costs, medical care, education, festivals or anything else, and see it by purpose and by person.", "Add contribution") { nav.go("expense/new/family") }
        Card(Modifier.padding(horizontal = Edge)) {
            Text("By purpose, all time", color = p.ink, style = Type.heading)
            val parts = f.purposes.take(6).mapIndexed { i, n -> Slice(n.name, Color(shades[i]), n.total) }
            Donut(parts, picked, currency, "Given", Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp), 196.dp) { picked = it }
            f.purposes.forEachIndexed { i, n ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tile(Types.FAMILY.kinds.firstOrNull { it.label == n.name }?.icon ?: Types.FAMILY.icon, shades[i % shades.size], 32.dp)
                    Spacer(Modifier.width(12.dp))
                    NamedLine(n, currency)
                }
            }
        }
        if (f.members.isNotEmpty()) {
            Heading("By person")
            ListCard {
                f.members.forEachIndexed { i, n ->
                    if (i > 0) Rule(66.dp)
                    Line(n.name, if (n.count == 1) "1 contribution" else "${n.count} contributions", leading = { Face(n.name, 38.dp) }, trailing = { Sum(n.total, currency, rounded = true) }) { nav.person(n.name) }
                }
            }
        }
        SoftButton("See every contribution", Modifier.fillMaxWidth().padding(start = Edge, end = Edge, top = 16.dp)) { vm.setFilter { Filter(type = Types.FAMILY) }; nav.tab("history") }
    }
}
