package app.daybook.expenses.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.expenses.R
import app.daybook.expenses.data.Method
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.Dashboard
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.Named
import app.daybook.expenses.logic.Period
import app.daybook.expenses.logic.Span
import app.daybook.expenses.logic.TypeShare
import app.daybook.expenses.phone.slicesOf
import kotlin.math.abs

@Composable
fun InsightsScreen(vm: DaybookViewModel) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val state by vm.dashboard.collectAsStateWithLifecycle()
    val income by vm.shownIncome.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { it?.let { uri -> vm.saveReport(context, uri) } }
    fun custom() { nav.sheet = { RangeSheet(state?.period?.takeIf { it.span == Span.CUSTOM }) { vm.showPeriod(it) } } }
    fun show(filter: Filter) { vm.setFilter { filter }; nav.tab("history") }

    Page(
        "Insights", heroHeight = 510.dp,
        actions = {
            RoundButton(R.drawable.ic_pdf, "Make a PDF report") {
                nav.sheet = {
                    Options("PDF report of ${state?.period?.label().orEmpty()}", listOf("Share report", "Save report to this phone"), listOf(R.drawable.ic_share, R.drawable.ic_save)) { i ->
                        if (i == 0) vm.shareReport(context) else save.launch(vm.reportName())
                    }
                }
            }
        },
        lead = {
            val d = state ?: return@Page
            Segments(Span.entries, d.period.span, { it.label }, Modifier.padding(start = Edge, end = Edge, top = 16.dp), overHero = true) { if (it == Span.CUSTOM) custom() else vm.setSpan(it) }
            Row(Modifier.fillMaxWidth().padding(start = Edge, end = Edge, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    d.period.label(), Modifier.weight(1f).press(label = "Choose dates") { nav.sheet = { PeriodSheet(d.period, false) { it?.let(vm::showPeriod) } } }, color = Color.White, style = Type.heading, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                CompositionLocalProvider(LocalOverHero provides true) {
                    RoundButton(R.drawable.ic_caret_left, "Earlier") { vm.step(-1) }
                    Spacer(Modifier.width(8.dp))
                    RoundButton(R.drawable.ic_caret_right, "Later", enabled = d.hasNext) { vm.step(1) }
                }
            }
            Sum(d.total, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White, rounded = true)
            Text(
                if (d.count == 0) "Nothing recorded" else "${DaybookViewModel.expenses(d.count)}, ${Money.rounded(d.perDay, currency)} a day on average",
                Modifier.padding(start = Edge, end = Edge, bottom = 18.dp), color = Color.White.copy(alpha = .86f), style = Type.body, maxLines = 2,
            )
        },
    ) {
        val d = state ?: return@Page
        if (d.empty) return@Page Empty("No figures yet", "Your totals, charts and comparisons appear here after your first expense.", "Add expense") { nav.go("expense/new") }
        if (d.columns.any { it.total > 0 || (it.before ?: 0) > 0 }) Timeline(d, currency)
        if (d.types.isNotEmpty()) Pie(d, currency, ::show)
        Heading("At a glance")
        Glances(d, currency) { vm.showPeriod(it) }
        if (income > 0) IncomeAgainst(income, d.total, currency)
        if (d.comparisons.isNotEmpty()) Comparisons(d, currency)
        Ranking("People", d.people, currency, { Face(it.name, 36.dp) }) { nav.person(it) }
        if (d.methods.size > 1 || d.methods.any { it.name != "Not set" }) {
            Ranking("Paid with", d.methods, currency, { n -> Method.entries.firstOrNull { it.label == n.name }.let { Tile(it?.icon ?: R.drawable.ic_other, it?.color ?: 0xFF747A8C, 36.dp) } }) { name ->
                Method.entries.firstOrNull { it.label == name }?.let { show(Filter(method = it, period = d.period)) }
            }
        }
        Ranking("Places", d.places, currency, { Tile(R.drawable.ic_pin, 0xFF12A5C6, 36.dp) }) { show(Filter(place = it, period = d.period)) }
    }
}

@Composable
private fun Timeline(d: Dashboard, currency: Currency) {
    val p = LocalPalette.current
    var picked by remember(d.period) { mutableIntStateOf(-1) }
    val column = d.columns.getOrNull(picked)
    Card(Modifier.padding(horizontal = Edge)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(column?.name ?: "Spending over time", color = p.ink, style = Type.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val before = column?.before?.takeIf { it > 0 }
                Text(if (column == null) "Touch a bar to read it" else if (before != null) "${Money.rounded(before, currency)} the year before" else " ", color = p.ink2, style = Type.small)
            }
            if (column != null) Sum(column.total, currency, style = Type.title, rounded = true)
        }
        Spacer(Modifier.height(14.dp))
        Bars(d.columns, picked, currency, "Spending in ${d.period.label()}, ${Money.rounded(d.total, currency)} in all") { picked = it }
        if (d.columns.any { (it.before ?: 0) > 0 }) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Key(p.ink3.copy(alpha = .55f), (d.period.start.year - 1).toString())
            Key(p.actionTop, d.period.start.year.toString())
        }
    }
}

@Composable
private fun Key(color: Color, label: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(9.dp).clip(CircleShape).background(color))
    Text(label, color = LocalPalette.current.ink2, style = Type.small)
}

/** The pie, and under it every type with what it is made of. */
@Composable
private fun Pie(d: Dashboard, currency: Currency, onShow: (Filter) -> Unit) {
    val p = LocalPalette.current
    var picked by remember(d.period) { mutableIntStateOf(-1) }
    val parts = remember(d) { slicesOf(d).map { (name, color, total) -> Slice(name, Color(color), total) } }
    Heading("Where it went")
    Card(Modifier.padding(horizontal = Edge), padding = PaddingValues(top = 20.dp, bottom = 8.dp)) {
        Donut(parts, picked, currency, "Total spent", Modifier.align(Alignment.CenterHorizontally)) { picked = it }
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            parts.withIndex().chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    pair.forEach { (i, s) ->
                        Row(Modifier.weight(1f).press { picked = if (picked == i) -1 else i }, verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(s.color))
                            Text(s.label, Modifier.weight(1f).padding(horizontal = 8.dp), color = p.ink, style = Type.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${Math.round(s.value * 100.0 / d.total)}%", color = p.ink2, style = Type.smallMedium)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        d.types.forEach { t -> Rule(18.dp); TypeRow(t, d, currency) { onShow(Filter(type = t.type, period = d.period)) } }
    }
}

@Composable
private fun TypeRow(t: TypeShare, d: Dashboard, currency: Currency, onShow: () -> Unit) {
    val p = LocalPalette.current
    var open by rememberSaveable(t.type.key, d.period.label()) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().press(sink = .985f, label = if (open) "Hide details" else "Show details") { open = !open }.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Tile(t.type.icon, t.type.color, 38.dp)
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(t.type.label, Modifier.weight(1f, fill = false), color = p.ink, style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.padding(start = 5.dp).rotate(if (open) 180f else 0f)) { Glyph(R.drawable.ic_caret_down, p.ink3, 13.dp) }
                    }
                    Text("${t.share}%", Modifier.padding(horizontal = 12.dp), color = p.ink2, style = Type.small)
                    Text(Money.rounded(t.total, currency), color = p.ink, style = Type.strong)
                }
                Meter(t.total.toFloat() / d.types.first().total, Modifier.padding(top = 8.dp), Color(t.type.color), 6.dp)
            }
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 67.dp, end = 16.dp, bottom = 10.dp)) {
                t.parts.take(6).forEach { NamedLine(it, currency, Modifier.padding(vertical = 4.dp)) }
                Text(if (t.count == 1) "Show this expense" else "Show these ${t.count} expenses", Modifier.press(onClick = onShow).padding(vertical = 10.dp), color = p.accent, style = Type.medium)
            }
        }
    }
}

@Composable
fun NamedLine(n: Named, currency: Currency, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(n.name, Modifier.weight(1f, fill = false), color = p.ink, style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (n.count == 1) "once" else "${n.count} times", Modifier.padding(start = 8.dp), color = p.ink2, style = Type.small, maxLines = 1)
        }
        Text(Money.rounded(n.total, currency), color = p.ink, style = Type.medium)
    }
}

@Composable
private fun Glances(d: Dashboard, currency: Currency, onPick: (Period) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.padding(horizontal = Edge), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        d.glance.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { g ->
                    val on = g.period == d.period
                    Card(Modifier.weight(1f).selectable(on, role = Role.Button) { onPick(g.period) }, padding = PaddingValues(15.dp)) {
                        Text(g.label, color = if (on) p.accent else p.ink2, style = Type.smallMedium)
                        Sum(g.total, currency, Modifier.padding(top = 4.dp), Type.title, rounded = true)
                        Text(g.period.shortLabel(), color = p.ink2, style = Type.small)
                    }
                }
            }
        }
    }
}

@Composable
private fun IncomeAgainst(income: Long, spent: Long, currency: Currency) {
    val p = LocalPalette.current
    Heading("Income and spending")
    Card(Modifier.padding(horizontal = Edge)) {
        val most = maxOf(income, spent).coerceAtLeast(1)
        listOf(Triple("Income", income, p.good), Triple("Spent", spent, p.bad)).forEachIndexed { i, (name, sum, color) ->
            Row(Modifier.padding(top = if (i > 0) 14.dp else 0.dp, bottom = 7.dp)) {
                Text(name, Modifier.weight(1f), color = p.ink, style = Type.medium)
                Text(Money.rounded(sum, currency), color = p.ink, style = Type.strong)
            }
            Meter(sum.toFloat() / most, color = color)
        }
        val left = income - spent
        Text(if (left >= 0) "You kept ${Money.rounded(left, currency)}, ${left * 100 / income}% of your income" else "You spent ${Money.rounded(-left, currency)} more than you received", Modifier.padding(top = 14.dp), color = p.ink2, style = Type.small)
    }
}

@Composable
private fun Comparisons(d: Dashboard, currency: Currency) {
    val p = LocalPalette.current
    Heading("Compared with")
    ListCard {
        d.comparisons.forEachIndexed { i, c ->
            if (i > 0) Rule(18.dp)
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(c.label, color = p.ink, style = Type.medium)
                    val change = c.change ?: return@Column
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (change != 0) Glyph(if (change > 0) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down, if (change > 0) p.bad else p.good, 13.dp)
                        Text(
                            when {
                                change == 0 -> "The same as ${d.period.shortLabel()}"
                                change > 0 -> "You spent ${change}% more in ${d.period.shortLabel()}"
                                else -> "You spent ${abs(change)}% less in ${d.period.shortLabel()}"
                            }, color = p.ink2, style = Type.small,
                        )
                    }
                }
                Text(Money.rounded(c.total, currency), color = p.ink, style = Type.strong)
            }
        }
    }
}

@Composable
private fun Ranking(title: String, rows: List<Named>, currency: Currency, leading: @Composable (Named) -> Unit, onShow: (String) -> Unit) {
    if (rows.isEmpty()) return
    Heading(title)
    ListCard {
        rows.take(5).forEachIndexed { i, n ->
            if (i > 0) Rule(66.dp)
            Row(Modifier.fillMaxWidth().press(sink = .985f) { onShow(n.name) }.heightIn(min = 54.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                leading(n)
                Spacer(Modifier.width(14.dp))
                NamedLine(n, currency)
            }
        }
    }
}
