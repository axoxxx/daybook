package app.daybook.expenses.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.expenses.R
import app.daybook.expenses.data.Tour
import app.daybook.expenses.data.TourCost
import app.daybook.expenses.data.TourExpense
import app.daybook.expenses.data.TourMember
import app.daybook.expenses.data.newId
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.Now
import app.daybook.expenses.logic.TIME
import app.daybook.expenses.logic.TourView
import app.daybook.expenses.logic.Transfer
import app.daybook.expenses.logic.dayName
import app.daybook.expenses.logic.readParts
import app.daybook.expenses.logic.shareOut
import app.daybook.expenses.logic.shortRange
import app.daybook.expenses.logic.writeParts
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

private val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
private val sentences = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)

private fun Tour.dates() = shortRange(LocalDate.ofEpochDay(start), LocalDate.ofEpochDay(end ?: start).plusDays(1)).let { if (end == null) "From $it" else it }

@Composable
fun ToursScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val tours by vm.tours.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val all = tours ?: return Waiting()
    Page(
        "Tours", heroHeight = 400.dp, actions = { RoundButton(R.drawable.ic_plus, "New tour") { nav.go("tour/new") } },
        lead = {
            HeroText("Your share of every tour", top = true)
            Sum(all.sumOf { v -> v.sums.firstOrNull { it.member.me }?.cost ?: 0 }, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White, rounded = true)
            HeroText(if (all.size == 1) "1 tour" else "${all.size} tours", bottom = true)
        },
    ) {
        if (all.isEmpty()) return@Page Empty("No tours yet", "Add everyone going, record what each person pays, and Daybook works out who pays whom at the end.", "Plan a tour") { nav.go("tour/new") }
        Column(Modifier.padding(horizontal = Edge), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            all.forEach { v ->
                Card(onClick = { nav.go("tour/${v.tour.id}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tile(R.drawable.ic_tour, 0xFF0C8599, 46.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(v.tour.name, color = p.ink, style = Type.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(v.tour.dates(), color = p.ink2, style = Type.small)
                        }
                        Faces(v.members.map { it.name })
                    }
                    Row(Modifier.padding(top = 16.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Whole tour", color = p.ink2, style = Type.small)
                            Sum(v.total, currency, style = Type.title, rounded = true)
                        }
                        val me = v.sums.firstOrNull { it.member.me }
                        if (me != null) Column(Modifier.weight(1f)) {
                            Text(if (me.net > 0) "You get back" else if (me.net < 0) "You still pay" else "Your part", color = p.ink2, style = Type.small)
                            if (me.net == 0L) Text(if (v.total == 0L) "Not started" else "Settled", color = p.ink, style = Type.title)
                            else Sum(abs(me.net), currency, style = Type.title, color = if (me.net > 0) p.good else p.bad, rounded = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Faces(names: List<String>) {
    val p = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy((-9).dp)) {
        names.take(3).forEach { Box(Modifier.clip(CircleShape).background(if (p.dark) p.page else Color.White).padding(2.dp)) { Face(it, 28.dp) } }
        if (names.size > 3) Box(Modifier.clip(CircleShape).background(if (p.dark) p.page else Color.White).padding(2.dp)) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(p.fill), contentAlignment = Alignment.Center) { Text("+${names.size - 3}", color = p.ink2, style = Type.tick) }
        }
    }
}

@Composable
fun TourScreen(vm: DaybookViewModel, id: String) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val tours by vm.tours.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val v = (tours ?: return Waiting()).firstOrNull { it.tour.id == id } ?: return Waiting()
    var view by rememberSaveable { mutableStateOf("") }
    var picked by remember { mutableStateOf(-1) }
    val byId = v.members.associateBy { it.id }

    Page(
        v.tour.name, nav::back, heroHeight = 440.dp,
        actions = {
            RoundButton(R.drawable.ic_share, "Share the summary") { vm.shareText(context, v.summary(currency, vm.settings.value.name)) }
            RoundButton(R.drawable.ic_pencil, "Edit the tour") { nav.go("tour/$id/edit") }
        },
        lead = {
            HeroText("${v.tour.dates()}, ${v.members.size} people", top = true)
            Sum(v.total, currency, Modifier.padding(horizontal = Edge), Type.hero, Color.White, rounded = true)
            HeroText("${Money.rounded(v.common, currency)} common, ${Money.rounded(v.personal, currency)} personal", bottom = true)
        },
    ) {
        Row(Modifier.padding(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AddTile("Common cost", if (v.equal) "Shared equally" else "Shared by proportion", R.drawable.ic_family, Modifier.weight(1f)) { nav.go("tourcost/$id/new/common") }
            AddTile("Personal cost", "For one person", R.drawable.ic_user_on, Modifier.weight(1f)) { nav.go("tourcost/$id/new/personal") }
        }
        if (v.expenses.isEmpty()) return@Page

        Heading("Who pays whom")
        if (v.transfers.isEmpty()) Card(Modifier.padding(horizontal = Edge)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Glyph(R.drawable.ic_check_on, p.good, 26.dp); Text("Everyone is even", Modifier.padding(start = 12.dp), color = p.ink, style = Type.strong) }
        } else ListCard {
            v.transfers.forEachIndexed { i, t ->
                if (i > 0) Rule(18.dp)
                Row(Modifier.fillMaxWidth().press(sink = .985f, label = "Mark as paid") { nav.sheet = { PaidSheet(vm, v, t, currency) } }.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Face(t.from.name, 34.dp)
                    Glyph(R.drawable.ic_arrow_right, p.ink3, 16.dp)
                    Spacer(Modifier.width(2.dp))
                    Face(t.to.name, 34.dp)
                    Text(if (t.from.me) "You pay ${t.to.name}" else "${t.from.name} pays ${if (t.to.me) "you" else t.to.name}", Modifier.weight(1f).padding(horizontal = 12.dp), color = p.ink, style = Type.medium, maxLines = 2)
                    Sum(t.amount, currency)
                }
            }
        }

        Heading("Each person")
        ListCard {
            v.sums.forEachIndexed { i, s ->
                if (i > 0) Rule(66.dp)
                Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Face(s.member.name, 38.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(if (s.member.me) "${s.member.name} (you)" else s.member.name, color = p.ink, style = Type.strong)
                        Text("Costs ${Money.rounded(s.common, currency)} common" + if (s.personal > 0) ", ${Money.rounded(s.personal, currency)} personal" else "", color = p.ink2, style = Type.small)
                        Text("Paid ${Money.rounded(s.paid, currency)}", color = p.ink2, style = Type.small)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Sum(s.cost, currency, rounded = true)
                        Text(if (s.net > 0) "gets ${Money.rounded(s.net, currency)}" else if (s.net < 0) "owes ${Money.rounded(-s.net, currency)}" else "even", color = if (s.net > 0) p.good else if (s.net < 0) p.bad else p.ink2, style = Type.smallMedium)
                    }
                }
            }
        }

        if (v.byCost.size > 1) {
            Heading("What it went on")
            Card(Modifier.padding(horizontal = Edge)) {
                Donut(v.byCost.map { (c, n) -> Slice(c.label, Color(c.color), n) }, picked, currency, "Whole tour", Modifier.align(Alignment.CenterHorizontally), 196.dp) { picked = it }
                Spacer(Modifier.height(8.dp))
                v.byCost.forEach { (c, n) ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tile(c.icon, c.color, 32.dp)
                        Text(c.label, Modifier.weight(1f).padding(horizontal = 12.dp), color = p.ink, style = Type.medium)
                        Text("${(n * 100.0 / v.total).roundToInt()}%", Modifier.padding(end = 12.dp), color = p.ink2, style = Type.small)
                        Text(Money.rounded(n, currency), color = p.ink, style = Type.strong)
                    }
                }
            }
        }

        Heading("Every cost")
        val people = listOf("" to "All", "common" to "Common") + v.members.map { it.id to it.name }
        ChipRow(people, { it.second }, { it.first == view }, Modifier.padding(bottom = 10.dp)) { view = it.first }
        val rows = v.expenses.filter { e ->
            when (view) { "" -> true; "common" -> e.kind == "common"; else -> if (e.kind == "personal") e.target == view else if (e.kind == "payment") e.payer == view || e.target == view else (v.sharesOf(e)[view] ?: 0) > 0 }
        }
        if (rows.isEmpty()) Card(Modifier.padding(horizontal = Edge)) { Text("Nothing here yet", color = p.ink2, style = Type.body) }
        else ListCard {
            rows.forEachIndexed { i, e ->
                if (i > 0) Rule()
                val cost = TourCost.of(e.cost)
                val payer = byId[e.payer]?.name.orEmpty()
                val target = byId[e.target]?.name.orEmpty()
                val share = if (view.isNotEmpty() && view != "common" && e.kind == "common") v.sharesOf(e)[view] else null
                Line(
                    if (e.kind == "payment") "$payer paid $target" else e.title.ifBlank { cost.label }, "${dayName(e.dateTime.toLocalDate(), today)}, ${e.dateTime.format(TIME)}",
                    leading = { if (e.kind == "payment") Tile(R.drawable.ic_handshake, 0xFF6D6873) else Tile(cost.icon, cost.color) },
                    more = when (e.kind) { "payment" -> "Settling up"; "personal" -> if (payer == target) "Only for $target" else "Only for $target, paid by $payer"; else -> "Common, paid by $payer" },
                    trailing = { Column(horizontalAlignment = Alignment.End) { Sum(share ?: e.amount, currency); if (share != null) Text("of ${Money.rounded(e.amount, currency)}", color = p.ink2, style = Type.small) } },
                    onClick = { if (e.kind == "payment") nav.sheet = { Options("$payer paid $target ${Money.full(e.amount, currency)}", listOf("Delete this payment"), listOf(R.drawable.ic_trash)) { vm.delete(e) } } else nav.go("tourcost/${e.id}") },
                )
            }
        }
        if (v.tour.counted) Text("Your share is counted in your own spending, day by day.", Modifier.padding(horizontal = Edge + 6.dp, vertical = 14.dp), color = p.ink2, style = Type.small)
    }
}

@Composable
private fun AddTile(title: String, detail: String, icon: Int, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Card(modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tile(icon, p.actionEnd.argb, 38.dp)
            Spacer(Modifier.weight(1f))
            Glyph(R.drawable.ic_plus, p.accent, 19.dp)
        }
        Text(title, Modifier.padding(top = 12.dp), color = p.ink, style = Type.strong)
        Text(detail, color = p.ink2, style = Type.small)
    }
}

/** "You paid Rafi", "Nadia paid you". */
private fun Transfer.paid() = "${if (from.me) "You" else from.name} paid ${if (to.me) "you" else to.name}"

@Composable
private fun PaidSheet(vm: DaybookViewModel, v: TourView, t: Transfer, currency: Currency) {
    val nav = LocalNav.current
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(t.amount)) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    SheetTitle(t.paid(), "Records the money and updates who owes whom")
    SheetForm("Mark as paid", {
        val n = Money.parse(amount.text)
        if (n == null) { error = "Enter the amount"; return@SheetForm }
        val at = Now.dateTime()
        vm.save(TourExpense(tourId = v.tour.id, kind = "payment", amount = n, payer = t.from.id, target = t.to.id, day = at.toLocalDate().toEpochDay(), second = at.toLocalTime().toSecondOfDay()), "${t.paid()} ${Money.full(n, currency)}")
        nav.sheet = null
    }) { AmountRow("Amount", amount, currency, error) { amount = it; error = null } }
}

/** People on a tour while they are being edited: id, name, parts and whether it is you, kept as text so it survives anything. */
private fun List<TourMember>.pack() = joinToString("\n") { "${it.id}\t${it.parts}\t${it.me}\t${it.name}" }
private fun String.unpack(tourId: String) = lines().filter { it.isNotBlank() }.mapIndexed { i, l -> l.split('\t', limit = 4).let { TourMember(it[0], tourId, it[3], it[1].toInt(), it[2].toBoolean(), i) } }

@Composable
fun TourEntry(vm: DaybookViewModel, id: String?) {
    val tours by vm.tours.collectAsStateWithLifecycle()
    val v = (tours ?: return Waiting()).firstOrNull { it.tour.id == id }
    if (id != null && v == null) return Waiting()
    TourForm(vm, v)
}

@Composable
private fun TourForm(vm: DaybookViewModel, original: TourView?) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val people by vm.peopleNames.collectAsStateWithLifecycle()
    val tourId = rememberSaveable { original?.tour?.id ?: newId() }
    var name by rememberSaveable { mutableStateOf(original?.tour?.name.orEmpty()) }
    var start by rememberSaveable { mutableStateOf(original?.tour?.start ?: Now.date().toEpochDay()) }
    var end by rememberSaveable { mutableStateOf(original?.tour?.end) }
    var counted by rememberSaveable { mutableStateOf(original?.tour?.counted ?: true) }
    var packed by rememberSaveable { mutableStateOf((original?.members ?: listOf(TourMember(tourId = tourId, name = "Me", me = true))).pack()) }
    var equal by rememberSaveable { mutableStateOf(original?.equal ?: true) }
    var adding by rememberSaveable { mutableStateOf("") }
    var missingName by rememberSaveable { mutableStateOf(false) }
    val members = packed.unpack(tourId)
    val used = remember(original) { original?.expenses.orEmpty().flatMap { e -> listOfNotNull(e.payer, e.target) + readParts(e.parts).map { it.first } }.toSet() }
    val parts = members.sumOf { it.parts }.coerceAtLeast(1)
    fun add(text: String) {
        val fresh = text.split(',').map { it.trim() }.filter { n -> n.isNotEmpty() && members.none { it.name.equals(n, true) } }.distinctBy { it.lowercase() }
        packed = (members + fresh.map { TourMember(tourId = tourId, name = it) }).pack()
        adding = ""
    }
    fun change(id: String, by: (TourMember) -> TourMember) { packed = members.map { if (it.id == id) by(it) else it }.pack() }
    fun save() {
        if (name.isBlank()) { missingName = true; return }
        if (adding.isNotBlank()) add(adding)
        val all = packed.unpack(tourId).map { if (equal) it.copy(parts = 1) else it }
        if (all.size < 2) return vm.tell("Add at least one more person to share costs with.")
        if (all.any { it.name.isBlank() }) return vm.tell("Everyone needs a name.")
        vm.save((original?.tour ?: Tour(id = tourId, name = "", start = start)).copy(name = name.trim(), start = start, end = end?.coerceAtLeast(start), counted = counted), all)
        if (original == null) nav.swap("tour/$tourId") else nav.back()
    }
    Page(
        if (original == null) "New tour" else "Edit tour", nav::back, smallTitle = true, heroHeight = 230.dp, lead = { Spacer(Modifier.height(14.dp)) },
        actions = { if (original != null) RoundButton(R.drawable.ic_trash, "Delete this tour") { vm.delete(original); nav.tab("tours") } },
        footer = { MainButton(if (original == null) "Create tour" else "Save changes", Modifier.fillMaxWidth(), onClick = ::save) },
    ) {
        Form {
            Field("Where are you going?", name, { name = it; missingName = false }, hint = "Cox's Bazar", keyboard = words, error = if (missingName) "Give the tour a name" else null)
            FormRule()
            DateRow("First day", LocalDate.ofEpochDay(start), "", clearable = false) { it?.let { d -> start = d.toEpochDay() } }
            FormRule()
            DateRow("Last day", end?.let(LocalDate::ofEpochDay), "Not decided yet") { end = it?.toEpochDay() }
        }
        FormLabel("Who is going")
        Form {
            members.forEachIndexed { i, m ->
                if (i > 0) FormRule()
                Row(Modifier.padding(start = 16.dp, end = 8.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                    Face(m.name.ifBlank { "?" }, 36.dp)
                    Box(Modifier.weight(1f)) { Field(if (m.me) "You" else "Name", m.name, { n -> change(m.id) { it.copy(name = n.replace("\t", " ").replace("\n", " ").replace(",", "")) } }, hint = "Name", keyboard = words) }
                    if (!m.me && m.id !in used) RoundButton(R.drawable.ic_close, "Remove ${m.name}") { packed = members.filter { it.id != m.id }.pack() }
                }
            }
            FormRule()
            Row(Modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    Field("Add people", adding, { adding = it }, hint = "Name, or several with commas", suggestions = suggest(people.filter { n -> members.none { it.name.equals(n, true) } }, adding), onSuggestion = ::add, keyboard = words, onForget = { name, forget -> vm.suggestPerson(name, !forget) })
                }
                if (adding.isNotBlank()) RoundButton(R.drawable.ic_plus, "Add these people") { add(adding) }
            }
        }
        FormLabel("Sharing common costs")
        Segments(listOf(true, false), equal, { if (it) "Equally" else "Set proportions" }, Modifier.padding(horizontal = Edge)) { equal = it }
        Text(
            if (equal) "Everyone pays the same part of each common cost." else "Give more parts to anyone who should pay more. You can still change it for a single cost.",
            Modifier.padding(horizontal = Edge + 6.dp, vertical = 9.dp), color = p.ink2, style = Type.small,
        )
        if (!equal) Form { members.forEachIndexed { i, m -> if (i > 0) FormRule(); PartsRow(m.name, m.parts, parts) { n -> change(m.id) { it.copy(parts = n) } } } }
        Spacer(Modifier.height(14.dp))
        Form { SwitchRow("Count my share in my spending", "Adds your part to your own expenses, so there is nothing to enter twice", counted, R.drawable.ic_nav_insights) { counted = it } }
    }
}

/** A weight set by tapping, with the percentage it works out to. */
@Composable
private fun PartsRow(name: String, parts: Int, all: Int, amount: String = "", least: Int = 0, onChange: (Int) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Face(name.ifBlank { "?" }, 34.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(name, color = p.ink, style = Type.medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${if (all == 0) 0 else (parts * 100.0 / all).roundToInt()}%" + if (amount.isEmpty()) "" else ", $amount", color = p.ink2, style = Type.small)
        }
        RoundButton(R.drawable.ic_minus, "Fewer parts for $name", enabled = parts > least) { onChange(parts - 1) }
        Text(parts.toString(), Modifier.width(38.dp), color = p.ink, style = Type.heading, textAlign = TextAlign.Center)
        RoundButton(R.drawable.ic_plus, "More parts for $name", enabled = parts < 99) { onChange(parts + 1) }
    }
}

@Composable
fun TourCostEntry(vm: DaybookViewModel, tourId: String?, personal: Boolean, id: String?) {
    val nav = LocalNav.current
    val tours by vm.tours.collectAsStateWithLifecycle()
    var loaded by remember { mutableStateOf<TourExpense?>(null) }
    LaunchedEffect(id) { if (id != null) { val e = vm.tourExpense(id); if (e == null) nav.back() else loaded = e } }
    if (id != null && loaded == null) return Waiting()
    val v = (tours ?: return Waiting()).firstOrNull { it.tour.id == (loaded?.tourId ?: tourId) } ?: return Waiting()
    TourCostForm(vm, v, loaded, personal)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TourCostForm(vm: DaybookViewModel, v: TourView, original: TourExpense?, startPersonal: Boolean) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val me = v.me?.id ?: v.members.first().id
    var personal by rememberSaveable { mutableStateOf(original?.let { it.kind == "personal" } ?: startPersonal) }
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(original?.amount)) }
    var title by rememberSaveable { mutableStateOf(original?.title.orEmpty()) }
    var cost by rememberSaveable { mutableStateOf(original?.cost ?: TourCost.FOOD.key) }
    var payer by rememberSaveable { mutableStateOf(original?.payer ?: me) }
    var target by rememberSaveable { mutableStateOf(original?.target ?: me) }
    var own by rememberSaveable { mutableStateOf(!original?.parts.isNullOrEmpty()) }
    var parts by rememberSaveable { mutableStateOf(original?.parts?.ifEmpty { null } ?: writeParts(v.members.map { it.id to it.parts })) }
    var chosen by rememberSaveable { mutableStateOf(original?.dateTime?.toString().orEmpty()) }
    var missing by rememberSaveable { mutableStateOf(false) }
    val weights = readParts(parts).toMap()
    val total = Money.parse(amount.text)
    val shares = shareOut(total ?: 0, v.members.map { it.id to if (own) (weights[it.id] ?: 0) else it.parts })
    fun name(id: String) = v.members.firstOrNull { it.id == id }?.name.orEmpty()
    fun who(id: String, first: Boolean = false) = if (v.members.any { it.id == id && it.me }) (if (first) "You" else "you") else name(id)

    fun save() {
        if (total == null) { missing = true; return }
        if (!personal && own && weights.values.sum() == 0) return vm.tell("Give at least one person a part of this cost.")
        val at = chosen.ifEmpty { null }?.let(LocalDateTime::parse) ?: Now.dateTime()
        vm.save(
            (original ?: TourExpense(tourId = v.tour.id, kind = "common", amount = total, payer = payer, day = 0, second = 0)).copy(
                kind = if (personal) "personal" else "common", title = title.trim(), cost = cost, amount = total, payer = payer, target = if (personal) target else null,
                parts = if (!personal && own) parts else "", day = at.toLocalDate().toEpochDay(), second = at.toLocalTime().toSecondOfDay(),
            ), (if (original == null) "Added " else "Updated ") + Money.full(total, currency) + " to ${v.tour.name}",
        )
        nav.back()
    }
    Page(
        if (original == null) "New tour cost" else "Edit tour cost", nav::back, smallTitle = true, heroHeight = 370.dp,
        actions = { if (original != null) RoundButton(R.drawable.ic_trash, "Delete this cost") { vm.delete(original); nav.back() } },
        footer = { MainButton(if (original == null) "Save cost" else "Save changes", Modifier.fillMaxWidth(), onClick = ::save) },
        lead = {
            Segments(listOf(false, true), personal, { if (it) "Personal" else "Common" }, Modifier.padding(horizontal = Edge), overHero = true) { personal = it }
            HeroText(v.tour.name, top = true)
            AmountInput(amount, currency, Modifier.padding(horizontal = Edge)) { amount = it; missing = false }
            Text(if (missing) "Enter the amount" else "", Modifier.padding(start = Edge, end = Edge, bottom = 10.dp), color = Color.White, style = Type.smallMedium)
        },
    ) {
        FlowRow(Modifier.padding(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TourCost.entries.forEach { c -> Chip(c.label, cost == c.key, icon = c.icon) { cost = c.key } }
        }
        FormLabel("Paid by")
        ChipRow(v.members, { it.name }, { it.id == payer }) { payer = it.id }
        if (personal) {
            FormLabel("Whose cost is it?")
            ChipRow(v.members, { it.name }, { it.id == target }) { target = it.id }
            Text(if (payer == target) "Counts only for ${who(target)}, and nobody owes anything for it." else "${who(target, true)} will owe ${who(payer)} for this.", Modifier.padding(horizontal = Edge + 6.dp, vertical = 9.dp), color = p.ink2, style = Type.small)
        } else {
            FormLabel("Shared by")
            Segments(listOf(false, true), own, { if (it) "Own proportions" else if (v.equal) "Everyone equally" else "Tour proportions" }, Modifier.padding(horizontal = Edge)) { own = it }
            Spacer(Modifier.height(10.dp))
            Form {
                v.members.forEachIndexed { i, m ->
                    if (i > 0) FormRule()
                    val share = if (total == null) "" else Money.full(shares[m.id] ?: 0, currency)
                    if (own) PartsRow(m.name, weights[m.id] ?: 0, weights.values.sum(), share) { n -> parts = writeParts(v.members.map { it.id to if (it.id == m.id) n else (weights[it.id] ?: 0) }) }
                    else Row(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Face(m.name, 34.dp)
                        Text(m.name, Modifier.weight(1f).padding(horizontal = 12.dp), color = p.ink, style = Type.medium)
                        Text(share.ifEmpty { "${(m.parts * 100.0 / v.members.sumOf { it.parts }).roundToInt()}%" }, color = p.ink2, style = Type.medium)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Form {
            Field("What it was", title, { title = it }, hint = "Hotel, boat ride, dinner on the beach", keyboard = sentences)
            FormRule()
            MomentRow(chosen.ifEmpty { null }?.let(LocalDateTime::parse)) { chosen = it.toString() }
        }
    }
}
