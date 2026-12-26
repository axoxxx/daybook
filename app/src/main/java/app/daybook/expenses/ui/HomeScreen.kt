package app.daybook.expenses.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.expenses.R
import app.daybook.expenses.data.Expense
import app.daybook.expenses.data.Method
import app.daybook.expenses.data.Types
import app.daybook.expenses.data.icon
import app.daybook.expenses.data.title
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.DAY_MONTH
import app.daybook.expenses.logic.MONTH
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.Now
import app.daybook.expenses.logic.TIME
import app.daybook.expenses.logic.WEEKDAY
import app.daybook.expenses.logic.dayName
import app.daybook.expenses.logic.named
import java.time.LocalDate

private fun greeting() = when (Now.dateTime().hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

/** The route a record opens. A tour's own records open the tour, since that is where they are kept. */
fun Expense.route() = if (type == Types.TOUR.key && id.startsWith("tour-")) "tour/" + id.removePrefix("tour-").substringBeforeLast("-").trimEnd('-') else "expense/$id"

@Composable
fun HomeScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val home by vm.home.collectAsStateWithLifecycle()
    val worth by vm.worth.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val todos by vm.todos.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val today by vm.today.collectAsStateWithLifecycle()
    val dueTodos = todos.orEmpty().filter { it.done == null && it.day != null && it.day <= today.toEpochDay() }

    Page(
        greeting(), heroHeight = 470.dp,
        actions = {
            RoundButton(R.drawable.ic_todo, if (dueTodos.isEmpty()) "To-dos" else "To-dos, ${dueTodos.size} due", badge = dueTodos.isNotEmpty()) { nav.go("todos") }
            RoundButton(R.drawable.ic_gear, "Settings") { nav.go("settings") }
        },
        lead = {
            Text("${today.format(WEEKDAY)}, ${today.format(DAY_MONTH)}", Modifier.padding(horizontal = Edge), color = Color.White.copy(alpha = .78f), style = Type.body)
            val h = home ?: return@Page
            val w = worth ?: return@Page
            Column(Modifier.fillMaxWidth().press(sink = .985f, label = "See where your money is") { nav.go("balance") }.padding(start = Edge, end = Edge, top = 22.dp)) {
                Text(if (w.known) "Balance" else "Spent in ${today.format(MONTH)}", color = Color.White.copy(alpha = .82f), style = Type.body)
                Sum(if (w.known) w.balance else h.monthTotal, currency, style = Type.hero, color = Color.White)
            }
            Row(Modifier.fillMaxWidth().padding(start = Edge, end = Edge, top = 14.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroFigure(R.drawable.ic_arrow_in, "Income", h.monthIncome, currency, Modifier.weight(1f)) { nav.go(if (h.monthIncome == 0L) "income/new" else "incomes") }
                HeroFigure(R.drawable.ic_arrow_out, "Spent", h.monthTotal, currency, Modifier.weight(1f)) { nav.tab("insights") }
            }
        },
    ) {
        val h = home ?: return@Page
        if (h.empty) {
            Empty("Welcome to Daybook", "Add what you spend as you spend it. The date and time fill themselves in, and everything stays on this phone.", "Add your first expense") { nav.go("expense/new") }
            Heading("Your money")
            Tiles(vm)
            return@Page
        }
        Card(Modifier.padding(horizontal = Edge)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("Today", color = p.ink2, style = Type.small)
                    Sum(h.todayTotal, currency, style = Type.figure)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Last 7 days", color = p.ink2, style = Type.small)
                    Sum(h.week.sumOf { it.total }, currency, rounded = true)
                }
            }
            Week(h.week, currency, Modifier.padding(top = 18.dp))
        }
        budgets?.overall?.let { b ->
            Card(Modifier.padding(start = Edge, end = Edge, top = 12.dp), onClick = { nav.go("budgets") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(b.progress, color = if (b.left < 0) p.bad else p.actionTop) { Text("${b.percent}%", color = p.ink, style = Type.smallMedium) }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (b.left >= 0) "Left in your ${today.format(MONTH)} budget" else "Over your ${today.format(MONTH)} budget", color = p.ink2, style = Type.small)
                        Sum(kotlin.math.abs(b.left), currency, style = Type.figure.copy(fontSize = Type.title.fontSize), rounded = true, color = if (b.left < 0) p.bad else p.ink)
                        if (b.left > 0) Text("${Money.rounded(budgets?.perDay ?: 0, currency)} a day for ${budgets?.daysLeft} days", color = p.ink2, style = Type.small)
                    }
                    Glyph(R.drawable.ic_caret_right, p.ink3, 16.dp)
                }
            }
        }
        if (dueTodos.isNotEmpty()) {
            Heading("To do today", "All to-dos") { nav.go("todos") }
            ListCard { dueTodos.take(3).forEachIndexed { i, t -> if (i > 0) Rule(60.dp); TodoLine(t, today, vm) } }
        }
        Heading("Your money")
        Tiles(vm)
        if (h.recent.isNotEmpty()) {
            Heading("Latest", "See all") { nav.tab("history") }
            ListCard {
                h.recent.forEachIndexed { i, e ->
                    if (i > 0) Rule()
                    ExpenseLine(e, currency, "${dayName(e.dateTime.toLocalDate(), today).substringBefore(',')}, ${e.dateTime.format(TIME)}") { nav.go(e.route()) }
                }
            }
        }
    }
}

@Composable
private fun HeroFigure(@DrawableRes icon: Int, label: String, amount: Long, currency: Currency, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier.press(onClick = onClick).clip(shape).background(Color.White.copy(alpha = .15f)).drawBehind { polish(22.dp.toPx(), p, .5f) }.padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = .2f)), contentAlignment = Alignment.Center) { Glyph(icon, Color.White, 17.dp) }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, color = Color.White.copy(alpha = .82f), style = Type.small)
            if (amount == 0L && label == "Income") Text("Add income", color = Color.White, style = Type.strong) else Sum(amount, currency, color = Color.White, rounded = true)
        }
    }
}

/** The rest of your money, two by two, each with the one figure that matters. */
@Composable
private fun Tiles(vm: DaybookViewModel) {
    val nav = LocalNav.current
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val today by vm.today.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val loans by vm.loans.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val investments by vm.investments.collectAsStateWithLifecycle()
    val family by vm.family.collectAsStateWithLifecycle()
    val todos by vm.todos.collectAsStateWithLifecycle()
    fun short(n: Long) = Money.rounded(n, currency)

    val lent = loans.orEmpty().filter { it.lent }.sumOf { it.left }
    val borrowed = loans.orEmpty().filter { !it.lent }.sumOf { it.left }
    val open = todos.orEmpty().count { it.done == null }
    val tiles = listOf(
        Tile("budgets", "Budgets", R.drawable.ic_budget_on, 0xFFD6334C, budgets?.overall?.let { "${it.percent}% used" } ?: "Set a limit", budgets?.byType?.count { it.left < 0 }?.takeIf { it > 0 }?.let { if (it == 1) "1 type over" else "$it types over" } ?: "This month"),
        Tile(
            "loans", "Loans", R.drawable.ic_handcoins, 0xFF3B6FD8, if (lent == 0L && borrowed == 0L) "None open" else if (lent > 0) short(lent) else short(borrowed),
            if (lent == 0L && borrowed == 0L) "Given and taken" else if (lent > 0 && borrowed > 0) "to get, ${short(borrowed)} to pay" else if (lent > 0) "to get back" else "to pay back",
        ),
        Tile("goals", "Savings goals", R.drawable.ic_piggy_on, 0xFF1F8F6B, goals.orEmpty().sumOf { it.saved }.let { if (goals.isNullOrEmpty()) "Start one" else short(it) }, if (goals.isNullOrEmpty()) "Save for something" else "saved in ${goals!!.size}"),
        Tile("investments", "Investments", R.drawable.ic_trend, 0xFF7A4FD0, investments.orEmpty().sumOf { it.value }.let { if (investments.isNullOrEmpty()) "Add one" else short(it) }, if (investments.isNullOrEmpty()) "Track what they earn" else investments!!.sumOf { it.gain }.let { if (it >= 0) "up ${short(it)}" else "down ${short(-it)}" }),
        Tile("family", "Family", R.drawable.ic_family, 0xFF3B5BDB, if ((family?.total ?: 0) == 0L) "Contributions" else short(family!!.thisYear), if ((family?.total ?: 0) == 0L) "By purpose and person" else "given in ${today.year}"),
        Tile("todos", "To-dos", R.drawable.ic_todo_on, 0xFFE0821A, if (open == 0) "All clear" else "$open open", if (open == 0) "Add one with a reminder" else "to do and events"),
    )
    Column(Modifier.padding(horizontal = Edge), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { pair.forEach { t -> TileCard(t, Modifier.weight(1f)) { nav.go(t.route) } } }
        }
    }
}

private class Tile(val route: String, val name: String, @param:DrawableRes val icon: Int, val color: Long, val figure: String, val detail: String)

@Composable
private fun TileCard(t: Tile, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Card(modifier, padding = PaddingValues(15.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tile(t.icon, t.color, 36.dp)
            Text(t.name, Modifier.padding(start = 10.dp), color = p.ink2, style = Type.smallMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(12.dp))
        Text(t.figure, color = p.ink, style = Type.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(t.detail, color = p.ink2, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** How a record reads in any list. */
@Composable
fun ExpenseLine(e: Expense, currency: Currency, whenText: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    val type = Types.of(e.type)
    val title = e.title()
    val detail = listOfNotNull(
        type.label.takeIf { it !in title && type != Types.MEAL && type != Types.TRANSPORT }, whenText,
        e.person.takeIf { it.isNotBlank() && type != Types.TOUR }?.let { if (type.forPerson) "for ${named(it)}" else "with ${named(it)}" },
    ).joinToString(", ")
    Line(
        title, detail, leading = { Tile(e.icon(), type.color) }, more = e.note, onClick = onClick,
        trailing = {
            Column(Modifier.width(96.dp), horizontalAlignment = Alignment.End) {
                Sum(e.amount, currency, align = TextAlign.End)
                val under = if (e.bill > 0) "of ${Money.rounded(e.bill, currency)}" else Method.of(e.method)?.label.orEmpty()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (e.photo != null) Glyph(R.drawable.ic_image, p.ink3, 14.dp, "Has a receipt")
                    if (under.isNotEmpty()) Text(under, color = p.ink2, style = Type.small, maxLines = 1)
                }
            }
        },
    )
}
