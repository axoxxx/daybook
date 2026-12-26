package app.daybook.expenses.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.daybook.expenses.R
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.DAY_MONTH_YEAR
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.Now
import app.daybook.expenses.logic.Period
import app.daybook.expenses.logic.SHORT_MONTH
import app.daybook.expenses.logic.Span
import app.daybook.expenses.logic.TIME
import app.daybook.expenses.logic.dayName
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private const val DAY = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(start: LocalDate, past: Boolean = true, future: Boolean = true, confirm: String = "Set", onClose: () -> Unit, onPick: (LocalDate) -> Unit) {
    val today = Now.date()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = start.toEpochDay() * DAY, yearRange = (if (past) 1990 else today.year)..(if (future) today.year + 40 else today.year),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = (utcTimeMillis / DAY).let { (future || it <= today.toEpochDay()) && (past || it >= today.toEpochDay()) }
            override fun isSelectableYear(year: Int) = (future || year <= today.year) && (past || year >= today.year)
        },
    )
    DatePickerDialog(
        onClose, confirmButton = { TextButton({ state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / DAY)) } }) { Text(confirm) } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    ) { DatePicker(state, showModeToggle = false) }
}

/** The moment of a record. [chosen] is null while it follows the clock, and is then filled in on saving. */
@Composable
fun MomentRow(chosen: LocalDateTime?, onChange: (LocalDateTime) -> Unit) {
    var now by remember { mutableStateOf(Now.dateTime()) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); now = Now.dateTime() } }
    var step by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf("") }
    val shown = chosen ?: now
    PickRow("Date and time", "${dayName(shown.toLocalDate(), now.toLocalDate())}, ${shown.format(TIME)}") { step = "day" }
    if (step == "day") DateDialog(shown.toLocalDate(), future = false, confirm = "Next", onClose = { step = "" }) { day = it.toString(); step = "time" }
    if (step == "time") TimeDialog(shown.toLocalTime(), { step = "" }) { onChange(LocalDate.parse(day).atTime(it)); step = "" }
}

/** A date that may be left open. */
@Composable
fun DateRow(label: String, day: LocalDate?, none: String, past: Boolean = true, future: Boolean = true, clearable: Boolean = true, onChange: (LocalDate?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val nav = LocalNav.current
    PickRow(label, day?.format(DAY_MONTH_YEAR) ?: none, R.drawable.ic_calendar) {
        if (day == null || !clearable) open = true
        else nav.sheet = {
            Options(label, listOf("Choose another date", "Remove the date")) { i -> if (i == 0) open = true else onChange(null) }
        }
    }
    if (open) DateDialog(day ?: Now.date(), past, future, onClose = { open = false }) { open = false; onChange(it) }
}

/** A short list of things to do, on a sheet. */
@Composable
fun Options(title: String, all: List<String>, icons: List<Int> = emptyList(), current: Int = -1, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    SheetTitle(title)
    all.forEachIndexed { i, label ->
        Row(
            Modifier.fillMaxWidth().press { nav.sheet = null; onPick(i) }.heightIn(min = 54.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            icons.getOrNull(i)?.let { Glyph(it, p.accent); Spacer(Modifier.width(14.dp)) }
            Text(label, Modifier.weight(1f), color = if (i == current) p.accent else p.ink, style = Type.medium.copy(fontSize = 16.sp))
            if (i == current) Glyph(R.drawable.ic_check, p.accent, 20.dp, "Chosen")
        }
    }
}

@Composable
fun SheetTitle(text: String, detail: String = "") {
    val p = LocalPalette.current
    Column(Modifier.padding(start = 22.dp, end = 22.dp, bottom = 10.dp)) {
        Text(text, color = p.ink, style = Type.title)
        if (detail.isNotEmpty()) Text(detail, Modifier.padding(top = 2.dp), color = p.ink2, style = Type.small)
    }
}

/** A month, a year, all time, or any dates you like. */
@Composable
fun PeriodSheet(current: Period?, allowNone: Boolean, onPick: (Period?) -> Unit) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val today = Now.date()
    var year by rememberSaveable { mutableIntStateOf(current?.start?.year ?: today.year) }
    fun done(period: Period?) { nav.sheet = null; onPick(period) }
    Column(Modifier.padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(year.toString(), Modifier.weight(1f).padding(start = 2.dp), color = p.ink, style = Type.title)
            RoundButton(R.drawable.ic_caret_left, "Earlier year") { year-- }
            Spacer(Modifier.width(8.dp))
            RoundButton(R.drawable.ic_caret_right, "Later year", enabled = year < today.year) { year++ }
        }
        Spacer(Modifier.height(12.dp))
        (1..12).chunked(4).forEach { months ->
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                months.forEach { m ->
                    val period = Period.of(Span.MONTH, LocalDate.of(year, m, 1))
                    Cell(period.start.format(SHORT_MONTH), current == period, period.start <= today, Modifier.weight(1f)) { done(period) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val whole = Period.of(Span.YEAR, LocalDate.of(year, 1, 1))
            Cell("All of $year", current == whole, true, Modifier.weight(1f)) { done(whole) }
            if (allowNone) Cell("All dates", current == null, true, Modifier.weight(1f)) { done(null) }
            Cell("Custom", current?.span == Span.CUSTOM, true, Modifier.weight(1f)) { nav.sheet = { RangeSheet(current?.takeIf { it.span == Span.CUSTOM }) { onPick(it) } } }
        }
    }
}

/** Any two dates, with the usual spans one tap away. */
@Composable
fun RangeSheet(current: Period?, onPick: (Period) -> Unit) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val today = Now.date()
    var from by rememberSaveable { mutableStateOf((current?.start ?: today.minusDays(6)).toString()) }
    var to by rememberSaveable { mutableStateOf((current?.end?.minusDays(1) ?: today).toString()) }
    var choosing by rememberSaveable { mutableStateOf("") }
    fun done(a: LocalDate, b: LocalDate) { nav.sheet = null; onPick(Period.custom(minOf(a, b), maxOf(a, b).plusDays(1))) }
    SheetTitle("Custom dates")
    val quick = listOf(
        "Today" to today, "Last 7 days" to today.minusDays(6), "Last 14 days" to today.minusDays(13), "Last 30 days" to today.minusDays(29),
        "Last 90 days" to today.minusDays(89), "Last 180 days" to today.minusDays(179), "Last 365 days" to today.minusDays(364),
    )
    ChipRow(quick, { it.first }, { from == it.second.toString() && to == today.toString() }, edge = 20.dp) { from = it.second.toString(); to = today.toString() }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp).clip(CardShape).background(p.fill.copy(alpha = p.fill.alpha * .6f))) {
        PickRow("From", LocalDate.parse(from).format(DAY_MONTH_YEAR), R.drawable.ic_calendar) { choosing = "from" }
        FormRule()
        PickRow("To", LocalDate.parse(to).format(DAY_MONTH_YEAR), R.drawable.ic_calendar) { choosing = "to" }
    }
    MainButton("Show these dates", Modifier.fillMaxWidth().padding(horizontal = 20.dp)) { done(LocalDate.parse(from), LocalDate.parse(to)) }
    if (choosing.isNotEmpty()) DateDialog(LocalDate.parse(if (choosing == "from") from else to), onClose = { choosing = "" }) {
        if (choosing == "from") from = it.toString() else to = it.toString()
        choosing = ""
    }
}

@Composable
fun Cell(label: String, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier.heightIn(min = 46.dp).press(enabled, onClick = onClick).clip(Pill).background(if (selected) p.actionEnd else p.fill.copy(alpha = p.fill.alpha * if (enabled) 1f else .4f)),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (selected) Color.White else p.ink.copy(alpha = if (enabled) 1f else .35f), style = Type.medium.copy(fontSize = 14.5.sp), maxLines = 1) }
}

// Typing an amount

/** Holds what has been typed: digits and one point, with no commas. */
fun amountField(minor: Long?): TextFieldValue = minor?.let(Money::editable).orEmpty().let { TextFieldValue(it, TextRange(it.length)) }

fun cleanAmount(typed: TextFieldValue): TextFieldValue {
    val clean = Money.clean(typed.text)
    val shift = typed.text.length - clean.length
    return if (shift == 0 && clean == typed.text) typed else TextFieldValue(clean, TextRange((typed.selection.end - shift).coerceIn(0, clean.length)))
}

@Composable
fun AmountInput(
    value: TextFieldValue, currency: Currency, modifier: Modifier = Modifier, style: TextStyle = Type.hero, color: Color = Color.White, label: String = "Amount",
    focus: FocusRequester = remember { FocusRequester() }, onNext: () -> Unit = {}, onChange: (TextFieldValue) -> Unit,
) {
    val size = if (style != Type.hero) style.fontSize else when { value.text.length > 9 -> 34.sp; value.text.length > 7 -> 42.sp; else -> 54.sp }
    val shown = style.copy(fontSize = size, lineHeight = if (style == Type.hero) 64.sp else style.lineHeight, color = color)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(currency.symbol.trim(), style = shown.copy(color = color.copy(alpha = color.alpha * .7f)))
        Spacer(Modifier.width(if (style == Type.hero) 6.dp else 3.dp))
        BasicTextField(
            value, { onChange(cleanAmount(it)) }, Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = label }, textStyle = shown, cursorBrush = SolidColor(color),
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { onNext() }),
            visualTransformation = remember(currency) { Grouping(currency.lakh) },
            decorationBox = { inner -> Box { if (value.text.isEmpty()) Text("0", style = shown.copy(color = color.copy(alpha = .38f))); inner() } },
        )
    }
}

/** An amount as a form row, for a target or a second figure. */
@Composable
fun AmountRow(label: String, value: TextFieldValue, currency: Currency, error: String? = null, onChange: (TextFieldValue) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
        Text(label, color = if (error != null) p.bad else p.ink2, style = Type.small)
        AmountInput(value, currency, Modifier.padding(top = 2.dp), Type.heading.copy(fontSize = 18.sp), p.ink, label, onChange = onChange)
        if (error != null) Text(error, Modifier.padding(top = 4.dp), color = p.bad, style = Type.smallMedium)
    }
}

/** Shows 118420 as 1,18,420 while you type, leaving the text itself without commas. */
class Grouping(private val lakh: Boolean) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val whole = raw.substringBefore('.')
        val shown = Money.group(whole, lakh) + raw.drop(whole.length)
        // place[i] is where the cursor sits in the shown text after i typed characters.
        val place = IntArray(raw.length + 1)
        var typed = 0
        shown.forEachIndexed { i, c -> if (c != ',') { typed++; place[typed] = i + 1 } }
        return TransformedText(
            AnnotatedString(shown),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = place[offset.coerceIn(0, raw.length)]
                override fun transformedToOriginal(offset: Int) = shown.take(offset.coerceIn(0, shown.length)).count { it != ',' }
            },
        )
    }

    override fun equals(other: Any?) = other is Grouping && other.lakh == lakh
    override fun hashCode() = lakh.hashCode()
}

@Composable
fun Scrolling(content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    val scroller = remember { Scroller(scroll, 48.dp, 64.dp) }
    CompositionLocalProvider(LocalScroller provides scroller) { Column(Modifier.heightIn(max = 520.dp).onPlaced { scroller.node = it }.verticalScroll(scroll)) { content() } }
}
