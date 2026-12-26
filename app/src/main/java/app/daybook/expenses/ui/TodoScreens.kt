package app.daybook.expenses.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.expenses.R
import app.daybook.expenses.data.Todo
import app.daybook.expenses.logic.DAY_MONTH_YEAR
import app.daybook.expenses.logic.MONTH_YEAR
import app.daybook.expenses.logic.Now
import app.daybook.expenses.logic.TIME
import app.daybook.expenses.logic.addPeople
import app.daybook.expenses.logic.dayName
import app.daybook.expenses.logic.dueName
import app.daybook.expenses.logic.named
import app.daybook.expenses.phone.Reminders
import java.time.LocalDate
import java.time.LocalTime

private val REPEATS = listOf("" to "Never", "daily" to "Daily", "weekly" to "Weekly", "monthly" to "Monthly", "yearly" to "Yearly")
fun clock(minute: Int): String = LocalTime.of(minute / 60, minute % 60).format(TIME)

/** Asks for notifications the first time a reminder needs them, and says so if they stay off. */
@Composable
fun rememberNotificationAsk(vm: DaybookViewModel): () -> Unit {
    val context = LocalContext.current
    fun off() = vm.tell("Notifications are off for Daybook. Turn them on in your phone's settings to get reminders.")
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (!it) off() }
    return { if (!Reminders.allowed(context)) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else off() } }
}

@Composable
fun TodosScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val todos by vm.todos.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    // The day you tapped on the calendar, or null for everything that is open.
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    var month by rememberSaveable { mutableStateOf(today.withDayOfMonth(1).toEpochDay()) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    val all = todos ?: return Waiting()
    val open = all.filter { it.done == null }

    Page(
        "To-dos and events", nav::back, heroHeight = 350.dp,
        lead = {
            val late = open.count { it.day != null && it.day < today.toEpochDay() }
            val now = open.count { it.day == today.toEpochDay() }
            HeroText(
                when { open.isEmpty() -> "Nothing left to do"; late > 0 -> "$now for today, $late from earlier"; else -> "$now for today, ${open.size} open in all" }, top = true, bottom = true,
            )
        },
    ) {
        Row(Modifier.padding(start = Edge, end = Edge, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroButton("To-do", Modifier.weight(1f), R.drawable.ic_plus) { nav.go("todo/new/${picked ?: today.toEpochDay()}") }
            HeroButton("Event", Modifier.weight(1f), R.drawable.ic_plus) { nav.go("event/new/${picked ?: today.toEpochDay()}") }
        }
        MonthCard(LocalDate.ofEpochDay(month), today, picked, all, { month = it.toEpochDay() }) { picked = if (picked == it) null else it }
        val day = picked
        if (day != null) {
            Heading(dayName(LocalDate.ofEpochDay(day), today), "Show all") { picked = null }
            val rows = all.filter { it.day == day }.sortedBy { it.done != null }
            if (rows.isEmpty()) Empty("Nothing on this day", "Add something to do and choose when to be reminded.", "Add a to-do") { nav.go("todo/new/$day") } else TodoList(rows, today, vm)
            return@Page
        }
        if (all.isEmpty()) { Spacer(Modifier.height(14.dp)); return@Page Empty("No to-dos yet", "Pay a bill, renew a subscription, call someone back. Give it a date and a time and your phone reminds you.", "Add a to-do") { nav.go("todo/new/${today.toEpochDay()}") } }
        val groups = listOf(
            "Earlier" to open.filter { it.day != null && it.day < today.toEpochDay() }, "Today" to open.filter { it.day == today.toEpochDay() },
            "Next 7 days" to open.filter { it.day != null && it.day - today.toEpochDay() in 1..7 }, "Later" to open.filter { it.day != null && it.day > today.toEpochDay() + 7 }, "No date" to open.filter { it.day == null },
        )
        groups.filter { it.second.isNotEmpty() }.forEach { (name, rows) -> Heading(name); TodoList(rows, today, vm) }
        val done = all.filter { it.done != null }.sortedByDescending { it.done }
        if (done.isNotEmpty()) { Heading("Done", if (showDone) "Hide" else "Show ${done.size}") { showDone = !showDone }; if (showDone) TodoList(done.take(100), today, vm) }
    }
}

@Composable
private fun TodoList(rows: List<Todo>, today: LocalDate, vm: DaybookViewModel) = ListCard { rows.forEachIndexed { i, t -> if (i > 0) Rule(60.dp); TodoLine(t, today, vm) } }

@Composable
fun TodoLine(t: Todo, today: LocalDate, vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val done = t.done != null
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(58.dp).press(sink = .85f, label = if (done) "Mark as not done" else "Mark as done") { vm.tick(t) }, contentAlignment = Alignment.Center) {
            Glyph(if (done) R.drawable.ic_check_on else R.drawable.ic_circle, if (done) p.good else p.ink3, 27.dp, if (done) "Done" else "Not done")
        }
        Column(Modifier.weight(1f).press(sink = .985f) { nav.go((if (t.event) "event/" else "todo/") + t.id) }.padding(end = 16.dp, top = 9.dp, bottom = 9.dp)) {
            Text(t.title, color = if (done) p.ink2 else p.ink, style = Type.strong, textDecoration = if (done) TextDecoration.LineThrough else null, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val day = t.day?.let(LocalDate::ofEpochDay)
            val detail = listOfNotNull(day?.let { dueName(it, today).replaceFirstChar { c -> c.uppercase() } }, t.minute?.let { "at ${clock(it)}" }, t.person.takeIf { it.isNotBlank() }?.let { "with ${named(it)}" }, t.place.takeIf { it.isNotBlank() }, t.repeat.takeIf { it.isNotEmpty() }?.let { "repeats $it" }).joinToString(", ")
            if (detail.isNotEmpty()) Text(detail, color = if (!done && day != null && day < today) p.bad else p.ink2, style = Type.small)
            if (t.note.isNotBlank()) Text(t.note, color = p.ink2, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (!done) {
            val ask = rememberNotificationAsk(vm)
            if (t.event) SmallButton(R.drawable.ic_share, "Share the card", p.ink2) { nav.go("event/${t.id}/card") }
            SmallButton(if (t.pinned) R.drawable.ic_pushpin_on else R.drawable.ic_pushpin, if (t.pinned) "Unpin ${t.title}" else "Pin ${t.title}", if (t.pinned) p.accent else p.ink2) {
                vm.save(t.copy(pinned = !t.pinned))
                if (!t.pinned) { ask(); vm.tell("Pinned to your lock screen and notifications until it is done") }
            }
            Spacer(Modifier.width(6.dp))
        }
    }
}

@Composable
private fun SmallButton(icon: Int, description: String, color: Color, onClick: () -> Unit) = Box(Modifier.size(42.dp, 48.dp).press(sink = .86f, onClick = onClick), contentAlignment = Alignment.Center) { Glyph(icon, color, 20.dp, description) }

@Composable
private fun PinRow(on: Boolean, onChange: (Boolean) -> Unit) = Form { SwitchRow("Pin to lock screen and notifications", "Stays there until you tap Done or Unpin", on, R.drawable.ic_pushpin, onChange = onChange) }

/** A month at a glance, with a dot under every day that has something open. */
@Composable
private fun MonthCard(month: LocalDate, today: LocalDate, picked: Long?, todos: List<Todo>, onMonth: (LocalDate) -> Unit, onDay: (Long) -> Unit) {
    val p = LocalPalette.current
    val open = todos.filter { it.done == null }.mapNotNull { it.day }.toSet()
    val finished = todos.filter { it.done != null }.mapNotNull { it.day }.toSet()
    Card(Modifier.padding(horizontal = Edge)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(month.format(MONTH_YEAR), Modifier.weight(1f), color = p.ink, style = Type.heading)
            RoundButton(R.drawable.ic_caret_left, "Earlier month") { onMonth(month.minusMonths(1)) }
            Spacer(Modifier.width(6.dp))
            RoundButton(R.drawable.ic_caret_right, "Later month") { onMonth(month.plusMonths(1)) }
        }
        Row(Modifier.padding(top = 10.dp, bottom = 2.dp)) { listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { Text(it, Modifier.weight(1f), color = p.ink2, style = Type.tick, textAlign = TextAlign.Center) } }
        val lead = month.dayOfWeek.value % 7
        val cells = List<LocalDate?>(lead) { null } + (0 until month.lengthOfMonth()).map { month.plusDays(it.toLong()) }
        cells.chunked(7).forEach { week ->
            Row {
                week.forEach { d ->
                    if (d == null) return@forEach Spacer(Modifier.weight(1f))
                    val key = d.toEpochDay()
                    val on = key == picked
                    Column(
                        Modifier.weight(1f).press(sink = .88f) { onDay(key) }.semantics(mergeDescendants = true) { contentDescription = d.format(DAY_MONTH_YEAR) + if (key in open) ", has to-dos" else "" }.padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(35.dp).clip(CircleShape).background(if (on) p.actionEnd else if (d == today) p.tint else Color.Transparent), contentAlignment = Alignment.Center) {
                            Text(d.dayOfMonth.toString(), color = if (on) Color.White else if (d == today) p.accent else p.ink, style = if (d == today || on) Type.strong else Type.body)
                        }
                        Box(Modifier.padding(top = 1.dp).size(5.dp).clip(CircleShape).background(if (key in open) p.accent else if (key in finished) p.ink3.copy(alpha = .6f) else Color.Transparent))
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun TodoEntry(vm: DaybookViewModel, id: String?, day: Long?, event: Boolean, person: String) {
    var loaded by remember { mutableStateOf<Todo?>(null) }
    val nav = LocalNav.current
    LaunchedEffect(id) { if (id != null) { val t = vm.todo(id); if (t == null) nav.back() else loaded = t } }
    if (id == null || loaded != null) { if (loaded?.event ?: event) EventForm(vm, loaded, day, person) else TodoForm(vm, loaded, day) } else Waiting()
}

@Composable
private fun TodoForm(vm: DaybookViewModel, original: Todo?, start: Long?) {
    val nav = LocalNav.current
    val ask = rememberNotificationAsk(vm)
    var title by rememberSaveable { mutableStateOf(original?.title.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var day by rememberSaveable { mutableStateOf(if (original != null) original.day else start) }
    var minute by rememberSaveable { mutableStateOf(original?.minute) }
    var repeat by rememberSaveable { mutableStateOf(original?.repeat.orEmpty()) }
    var pinned by rememberSaveable { mutableStateOf(original?.pinned ?: false) }
    var missing by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val today = Now.date()

    fun save() {
        if (title.isBlank()) { missing = true; return }
        val saved = (original ?: Todo(title = "")).copy(title = title.trim(), note = note.trim(), day = day, minute = if (day == null) null else minute, repeat = if (day == null) "" else repeat, pinned = pinned)
        vm.save(saved)
        val at = Reminders.at(saved)
        if (at != null && saved.done == null) vm.tell(if (at > Now.dateTime()) "Reminder set for ${dueName(at.toLocalDate(), today)} at ${at.format(TIME)}" else "Saved. That time has already passed, so there is no reminder.")
        nav.back()
    }

    Page(
        if (original == null) "New to-do" else "Edit to-do", nav::back, smallTitle = true, heroHeight = 230.dp,
        actions = { if (original != null) RoundButton(R.drawable.ic_trash, "Delete this to-do") { vm.delete(original); nav.back() } },
        footer = { MainButton(if (original == null) "Save to-do" else "Save changes", Modifier.fillMaxWidth(), onClick = ::save) },
        lead = { Spacer(Modifier.height(14.dp)) },
    ) {
        Form {
            Field("What needs doing?", title, { title = it; missing = false }, hint = "Pay the internet bill", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), error = if (missing) "Write what needs doing" else null)
            FormRule()
            Field("Note", note, { note = it }, hint = "Optional", lines = 5, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        }
        FormLabel("When")
        ChipRow(
            listOf("Today" to today, "Tomorrow" to today.plusDays(1), "In a week" to today.plusDays(7), "In a month" to today.plusMonths(1), "No date" to null),
            { it.first }, { it.second?.toEpochDay() == day },
        ) { day = it.second?.toEpochDay() }
        Spacer(Modifier.height(12.dp))
        Form {
            DateRow("Date", day?.let(LocalDate::ofEpochDay), "No date set") { day = it?.toEpochDay() }
            if (day != null) {
                FormRule()
                SwitchRow("Remind me", minute?.let { "At ${clock(it)} on the day" } ?: "A notification on your phone", minute != null, R.drawable.ic_bell) { on -> minute = if (on) 9 * 60 else null; if (on) ask() }
                minute?.let { FormRule(); PickRow("Time", clock(it), R.drawable.ic_clock) { choosing = true } }
            }
        }
        Spacer(Modifier.height(12.dp))
        PinRow(pinned) { pinned = it; if (it) ask() }
        if (day != null) {
            FormLabel("Repeat")
            ChipRow(REPEATS, { it.second }, { it.first == repeat }) { repeat = it.first }
        }
    }
    if (choosing) TimeDialog(LocalTime.of((minute ?: 540) / 60, (minute ?: 540) % 60), { choosing = false }) { minute = it.hour * 60 + it.minute; choosing = false }
}

private val BEFORE = listOf(null to "None", 0 to "At the time", 15 to "15 minutes before", 60 to "1 hour before", 180 to "3 hours before", 1440 to "1 day before")

/** A meeting or event with someone, which can then be sent as a card. */
@Composable
private fun EventForm(vm: DaybookViewModel, original: Todo?, start: Long?, with: String) {
    val nav = LocalNav.current
    val ask = rememberNotificationAsk(vm)
    val people by vm.peopleNames.collectAsStateWithLifecycle()
    val today = Now.date()
    val soon = ((Now.dateTime().hour + 1).coerceAtMost(22)) * 60
    var title by rememberSaveable { mutableStateOf(original?.title.orEmpty()) }
    var person by rememberSaveable { mutableStateOf(original?.person ?: with) }
    var naming by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    var place by rememberSaveable { mutableStateOf(original?.place.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var day by rememberSaveable { mutableStateOf(original?.day ?: start?.coerceAtLeast(today.toEpochDay()) ?: today.toEpochDay()) }
    var from by rememberSaveable { mutableStateOf(original?.minute ?: soon) }
    var until by rememberSaveable { mutableStateOf(if (original != null) original.until else null) }
    var before by rememberSaveable { mutableStateOf(if (original != null) original.before else 60) }
    var pinned by rememberSaveable { mutableStateOf(original?.pinned ?: false) }
    var missing by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf("") }

    fun save() {
        if (title.isBlank()) { missing = true; return }
        val saved = (original ?: Todo(title = "")).copy(
            title = title.trim(), person = addPeople(person, naming), place = place.trim(), note = note.trim(), day = day, minute = from, until = until?.takeIf { it > from }, before = before, event = true, pinned = pinned,
        )
        vm.save(saved)
        if (before != null) ask()
        if (original == null) nav.swap("event/${saved.id}/card") else nav.back()
    }

    Page(
        if (original == null) "New event" else "Edit event", nav::back, smallTitle = true, heroHeight = 230.dp, lead = { Spacer(Modifier.height(14.dp)) },
        actions = {
            if (original != null) {
                RoundButton(R.drawable.ic_share, "Share the card") { nav.go("event/${original.id}/card") }
                RoundButton(R.drawable.ic_trash, "Delete this event") { vm.delete(original); nav.back() }
            }
        },
        footer = { MainButton(if (original == null) "Save and make the card" else "Save changes", Modifier.fillMaxWidth(), onClick = ::save) },
    ) {
        Form {
            Field("What is it?", title, { title = it; missing = false }, hint = "Lunch, project meeting, birthday", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), error = if (missing) "Give the event a name" else null)
            FormRule()
            NamesField("Who with", person, naming, people, { name, forget -> vm.suggestPerson(name, !forget) }, { focus.moveFocus(FocusDirection.Down) }) { all, rest -> person = all; naming = rest }
            FormRule()
            Field("Where", place, { place = it }, hint = "Place, address or online link", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        }
        FormLabel("When")
        Form {
            DateRow("Date", LocalDate.ofEpochDay(day), "", past = false, clearable = false) { it?.let { d -> day = d.toEpochDay() } }
            FormRule()
            PickRow("Starts", clock(from), R.drawable.ic_clock) { choosing = "from" }
            FormRule()
            PickRow("Ends", until?.let(::clock) ?: "Not set", R.drawable.ic_clock) { choosing = "until" }
        }
        FormLabel("Remind me")
        ChipRow(BEFORE, { it.second }, { it.first == before }) { before = it.first }
        Spacer(Modifier.height(14.dp))
        PinRow(pinned) { pinned = it; if (it) ask() }
        Spacer(Modifier.height(14.dp))
        Form { Field("Note on the card", note, { note = it }, hint = "Optional", lines = 3, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)) }
    }
    if (choosing.isNotEmpty()) TimeDialog((if (choosing == "from") from else until ?: (from + 60).coerceAtMost(1439)).let { LocalTime.of(it / 60, it % 60) }, { choosing = "" }) {
        val m = it.hour * 60 + it.minute
        if (choosing == "from") { until = until?.let { u -> (m + u - from).coerceAtMost(1439) }; from = m } else if (m > from) until = m else vm.tell("The end has to be after ${clock(from)}.")
        choosing = ""
    }
}
