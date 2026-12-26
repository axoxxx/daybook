package app.daybook.expenses.ui

import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.expenses.R
import app.daybook.expenses.data.Method
import app.daybook.expenses.data.Types
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.TIME
import app.daybook.expenses.logic.dayName
import java.time.LocalDate

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val state by vm.history.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val list = rememberLazyListState()
    val behind = rememberBackdrop()
    val pull = rememberPull()
    var searching by rememberSaveable { mutableStateOf(false) }
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 120 } }
    LaunchedEffect(filter) { list.scrollToItem(0) }

    val history = state
    val nearEnd by remember { derivedStateOf { list.layoutInfo.run { (visibleItemsInfo.lastOrNull()?.index ?: 0) >= totalItemsCount - 40 } } }
    LaunchedEffect(nearEnd, history?.rows?.size) { if (nearEnd && history?.hasMore == true) vm.showMore() }

    Box(Modifier.fillMaxSize().background(p.page).pulls(pull)) {
        LazyColumn(Modifier.fillMaxSize().imePadding().backdropSource(behind).background(p.page), list, contentPadding = PaddingValues(bottom = TabBarRoom)) {
            item(key = "top") {
                Column(Modifier.fillMaxWidth().drawBehind { heroLight(p, size.height + 100.dp.toPx()) }.statusBarsPadding().pulledDown(pull).padding(top = 60.dp)) {
                    Text("History", Modifier.padding(horizontal = Edge).semantics { heading() }, color = Color.White, style = Type.large)
                    if (history != null) {
                        Text(filter.name(), Modifier.padding(start = Edge, end = Edge, top = 14.dp), color = Color.White.copy(alpha = .84f), style = Type.body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Sum(history.total, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White)
                        Text(if (history.count == 0) "No expenses found" else DaybookViewModel.expenses(history.count), Modifier.padding(horizontal = Edge), color = Color.White.copy(alpha = .84f), style = Type.body)
                        Search(filter.query, searching, { searching = it }) { q -> vm.setFilter { it.copy(query = q) } }
                    }
                }
            }
            if (history == null) return@LazyColumn
            if (!history.empty) item(key = "filters") {
                Filters(filter, { nav.sheet = { PeriodSheet(filter.period, true) { period -> vm.setFilter { it.copy(period = period) } } } }, vm)
            }
            if (history.rows.isEmpty()) item(key = "none") {
                Box(Modifier.padding(top = 20.dp)) {
                    if (history.empty) Empty("Nothing recorded yet", "Every expense you add is kept here, for as long as you like.", "Add expense") { nav.go("expense/new") }
                    else Card(Modifier.padding(horizontal = Edge)) {
                        Text("No expenses match", color = p.ink, style = Type.title)
                        Text("Try another word, type or date.", Modifier.padding(top = 4.dp, bottom = 16.dp), color = p.ink2, style = Type.body)
                        SoftButton("Show all expenses") { vm.setFilter { Filter() } }
                    }
                }
            }
            history.rows.forEach { row ->
                when (row) {
                    is HistoryRow.Day -> item(key = "d${row.date.toEpochDay()}", contentType = "day") { DayHead(row, history.today, currency) }
                    is HistoryRow.Item -> item(key = row.expense.id, contentType = "expense") {
                        Box(Modifier.animateItem().padding(horizontal = Edge).slab(row.first, row.last, p)) {
                            Column {
                                if (!row.first) Rule()
                                ExpenseLine(row.expense, currency, row.expense.dateTime.format(TIME)) { nav.go(row.expense.route()) }
                            }
                        }
                    }
                }
            }
        }
        TopBar("History", scrolled, false, behind, null) {
            RoundButton(R.drawable.ic_arrow_in, "Income records") { nav.go("incomes") }
        }
        if (pull != null) Coin(pull)
    }
}

private fun Filter.name(): String = listOfNotNull(
    type?.label, method?.let { "paid with ${it.label}" }, person?.let { "with $it" }, place?.let { "at $it" }, period?.label(),
    query.trim().takeIf { it.isNotEmpty() }?.let { "matching \u201C$it\u201D" },
).joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { "Everything you have spent" }

/** One row of a card that is spread over several list items: round only where the card begins and ends. */
private fun Modifier.slab(first: Boolean, last: Boolean, p: Palette): Modifier {
    val r = 26.dp
    return clip(RoundedCornerShape(if (first) r else 0.dp, if (first) r else 0.dp, if (last) r else 0.dp, if (last) r else 0.dp)).background(p.card).drawWithContent {
        drawContent()
        val radius = r.toPx()
        // The outline of the whole card, of which this row shows its own slice.
        drawRoundRect(
            p.cardEdge, Offset(.5f, if (first) .5f else -radius * 2), Size(size.width - 1f, size.height + (if (first) 0f else radius * 2) + (if (last) -1f else radius * 2)),
            CornerRadius(radius), androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
        )
    }.padding(top = if (first) 4.dp else 0.dp, bottom = if (last) 4.dp else 0.dp)
}

@Composable
private fun Search(query: String, open: Boolean, onOpen: (Boolean) -> Unit, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    val focus = remember { FocusRequester() }
    Row(
        Modifier.padding(start = Edge, end = Edge, top = 16.dp, bottom = 18.dp).fillMaxWidth().height(48.dp).clip(Pill).background(Color.White.copy(alpha = .17f)).drawBehind { polish(size.height / 2, p, .5f) }.padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(R.drawable.ic_search, Color.White, 20.dp)
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            query, onChange, Modifier.weight(1f).focusRequester(focus), textStyle = Type.body.copy(color = Color.White), cursorBrush = SolidColor(Color.White), singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            decorationBox = { inner -> Box { if (query.isEmpty()) Text("Search place, person, note or amount", color = Color.White.copy(alpha = .75f), style = Type.body, maxLines = 1, overflow = TextOverflow.Ellipsis); inner() } },
        )
        if (query.isNotEmpty()) Box(Modifier.width(38.dp).height(38.dp).press { onChange("") }, contentAlignment = Alignment.Center) { Glyph(R.drawable.ic_close, Color.White, 16.dp, "Clear search") }
    }
}

@Composable
private fun Filters(filter: Filter, onPeriod: () -> Unit, vm: DaybookViewModel) {
    val nav = LocalNav.current
    LazyRow(Modifier.padding(top = 6.dp, bottom = 4.dp), contentPadding = PaddingValues(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Chip(filter.period?.label() ?: "All dates", filter.period != null, icon = R.drawable.ic_calendar, trailing = R.drawable.ic_caret_down, onClick = onPeriod) }
        item {
            Chip(filter.type?.label ?: "All types", filter.type != null, icon = filter.type?.icon, trailing = R.drawable.ic_caret_down) {
                nav.sheet = { TypeSheet(vm, filter.type, all = true, title = "Show one type") { t -> vm.setFilter { it.copy(type = t) } } }
            }
        }
        (filter.person?.let { "With $it" } ?: filter.place?.let { "At $it" })?.let { name ->
            item { Chip(name, true, trailing = R.drawable.ic_close) { vm.setFilter { it.copy(person = null, place = null) } } }
        }
        items(Method.entries) { m -> Chip(m.label, filter.method == m, icon = m.icon) { vm.setFilter { it.copy(method = if (it.method == m) null else m) } } }
    }
}

@Composable
private fun DayHead(row: HistoryRow.Day, today: LocalDate, currency: Currency) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(start = Edge + 6.dp, end = Edge + 16.dp, top = 18.dp, bottom = 8.dp).semantics { heading() }, verticalAlignment = Alignment.CenterVertically) {
        Text(dayName(row.date, today), Modifier.weight(1f), color = p.ink2, style = Type.smallMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Sum(row.total, currency, style = Type.smallMedium, color = p.ink2, align = TextAlign.End)
    }
}

/** All income, newest first, by month. */
@Composable
fun IncomesScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val incomes by vm.incomes.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val all = incomes ?: return Box(Modifier.fillMaxSize().background(p.page))
    Page(
        "Income", nav::back, actions = { RoundButton(R.drawable.ic_plus, "Add income") { nav.go("income/new") } },
        lead = {
            Text("Received in ${today.year}", Modifier.padding(start = Edge, end = Edge, top = 14.dp), color = Color.White.copy(alpha = .84f), style = Type.body)
            Sum(all.filter { LocalDate.ofEpochDay(it.day).year == today.year }.sumOf { it.amount }, currency, Modifier.padding(start = Edge, end = Edge, bottom = 20.dp), Type.hero, Color.White)
        },
    ) {
        if (all.isEmpty()) return@Page Empty("No income yet", "Record salary, business or any other income to see your balance.", "Add income") { nav.go("income/new") }
        all.groupBy { LocalDate.ofEpochDay(it.day).withDayOfMonth(1) }.forEach { (month, rows) ->
            Row(Modifier.fillMaxWidth().padding(start = Edge + 6.dp, end = Edge + 16.dp, top = 18.dp, bottom = 8.dp)) {
                Text(month.format(app.daybook.expenses.logic.MONTH_YEAR), Modifier.weight(1f), color = p.ink2, style = Type.smallMedium)
                Text(Money.rounded(rows.sumOf { it.amount }, currency), color = p.ink2, style = Type.smallMedium)
            }
            ListCard { rows.forEachIndexed { i, r -> if (i > 0) Rule(); IncomeLine(r, today, currency) { nav.go("income/${r.id}") } } }
        }
    }
}
