package app.daybook.expenses.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.expenses.R
import app.daybook.expenses.data.CustomType
import app.daybook.expenses.data.Expense
import app.daybook.expenses.data.ExpenseType
import app.daybook.expenses.data.Income
import app.daybook.expenses.data.Kind
import app.daybook.expenses.data.Method
import app.daybook.expenses.data.Source
import app.daybook.expenses.data.TabEntry
import app.daybook.expenses.data.Types
import app.daybook.expenses.data.newId
import app.daybook.expenses.data.title
import app.daybook.expenses.data.toType
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.Now
import app.daybook.expenses.logic.TIME
import app.daybook.expenses.logic.addPeople
import app.daybook.expenses.logic.dayName
import app.daybook.expenses.logic.equalShare
import app.daybook.expenses.logic.splitPeople
import app.daybook.expenses.phone.Photos
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val written = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
private val names = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)

fun suggest(all: List<String>, typed: String): List<String> {
    val word = typed.trim()
    return all.asSequence().distinctBy { it.lowercase() }.filter { word.isEmpty() || (it.contains(word, true) && !it.equals(word, true)) }.take(8).toList()
}

/** The meal most people are paying for at this hour; one tap changes it. */
private fun mealAt(time: LocalTime) = when (time.hour) {
    in 5..10 -> "breakfast"
    in 11..15 -> "lunch"
    in 16..18 -> "snacks"
    else -> "dinner"
}

/** Adds an expense, or edits the one with [id]. [start] is the type a new one begins with. */
@Composable
fun ExpenseEntry(vm: DaybookViewModel, id: String?, start: String? = null) {
    val nav = LocalNav.current
    var loaded by remember { mutableStateOf<Pair<Expense, List<TabEntry>>?>(null) }
    LaunchedEffect(id) { if (id != null) { val e = vm.expense(id); if (e == null) nav.back() else loaded = e to vm.shares(id) } }
    if (id == null || loaded != null) ExpenseForm(vm, loaded?.first, loaded?.second.orEmpty(), start)
    else Box(Modifier.fillMaxSize().background(LocalPalette.current.page))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpenseForm(vm: DaybookViewModel, original: Expense?, shares: List<TabEntry>, start: String?) {
    val nav = LocalNav.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val currency = settings.currency
    val quick by vm.quickTypes.collectAsStateWithLifecycle()
    val allPlaces by vm.placeNames.collectAsStateWithLifecycle()
    val allPeople by vm.peopleNames.collectAsStateWithLifecycle()

    var typeKey by rememberSaveable { mutableStateOf(original?.type ?: start) }
    var kind by rememberSaveable { mutableStateOf(original?.kind) }
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(original?.let { if (it.bill > 0) it.bill else it.amount })) }
    var place by rememberSaveable { mutableStateOf(original?.place.orEmpty()) }
    var person by rememberSaveable { mutableStateOf(original?.person.orEmpty()) }
    var naming by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var method by rememberSaveable { mutableStateOf(original?.method ?: settings.method) }
    var photo by rememberSaveable { mutableStateOf(original?.photo) }
    var split by rememberSaveable { mutableStateOf((original?.bill ?: 0) > 0) }
    var paidBy by rememberSaveable { mutableStateOf(original?.payer.orEmpty()) }
    // Shares typed by hand, by name; "" is yours. Anyone missing pays an equal part.
    var typedShares by rememberSaveable {
        mutableStateOf(HashMap<String, String>().apply {
            if (original != null && original.bill > 0) {
                if (original.payer.isEmpty()) shares.forEach { put(it.person, Money.editable(it.owed)) } else put("", Money.editable(original.amount))
            }
        })
    }
    // Empty until you change it: a new expense takes the date and time at the moment you save it.
    var chosen by rememberSaveable { mutableStateOf(original?.dateTime?.toString().orEmpty()) }
    var missingType by rememberSaveable { mutableStateOf(false) }
    var missingAmount by rememberSaveable { mutableStateOf(false) }
    val amountFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val type = typeKey?.let(Types::of)
    val others = splitPeople(addPeople(person, naming))
    // You, once the person who paid has been crossed out.
    val payer = paidBy.takeIf { it in others }.orEmpty()
    val total = Money.parse(amount.text)

    LaunchedEffect(Unit) { if (original == null && amount.text.isEmpty()) { delay(320); amountFocus.requestFocus(); keyboard?.show() } }

    fun pick(t: ExpenseType) {
        missingType = false
        if (typeKey == t.key) return
        typeKey = t.key
        // Out of the way, so the choices inside the type can be seen. Read from the field itself, which is always current.
        if (Money.parse(amount.text) != null && (t.kinds.isNotEmpty() || t.custom)) { focus.clearFocus(); keyboard?.hide() }
        kind = if (t == Types.MEAL) mealAt((chosen.ifEmpty { null }?.let(LocalDateTime::parse) ?: Now.dateTime()).toLocalTime()) else null
    }

    val sharing = split && others.isNotEmpty()
    val equal = total?.let { equalShare(it, others.size) } ?: 0
    fun shareOf(name: String) = typedShares[name]?.let { Money.parse(it) ?: 0 } ?: equal
    val mine = when { total == null -> 0; !sharing -> total; payer.isEmpty() -> total - others.sumOf(::shareOf); else -> shareOf("") }

    fun save() {
        missingType = type == null
        missingAmount = total == null
        if (total == null) { amountFocus.requestFocus(); keyboard?.show(); return }
        if (type == null) { keyboard?.hide(); return }
        if (mine <= 0 || mine > total) { keyboard?.hide(); vm.tell(if (mine <= 0) "Your own share must be above zero. For money spent only on someone else, add a loan." else "Your share can't be more than the whole bill."); return }
        val at = chosen.ifEmpty { null }?.let(LocalDateTime::parse) ?: Now.dateTime()
        val base = original ?: Expense(day = 0, second = 0, type = type.key, amount = total)
        val saved = base.copy(
            day = at.toLocalDate().toEpochDay(), second = at.toLocalTime().toSecondOfDay(), type = type.key, kind = kind, amount = mine, place = place.trim(),
            person = others.joinToString(", "), note = note.trim(), method = method, photo = photo, bill = if (sharing) total else 0, payer = if (sharing) payer else "",
        )
        fun share(name: String, owed: Long) = TabEntry(person = name, kind = "share", owed = owed, day = saved.day, second = saved.second, note = saved.title(), expenseId = saved.id)
        val tabs = when { !sharing -> emptyList(); payer.isEmpty() -> others.map { share(it, shareOf(it)) }.filter { it.owed > 0 }; else -> listOf(share(payer, -mine)) }
        vm.save(saved, tabs, isNew = original == null)
        keyboard?.hide()
        nav.back()
    }

    Page(
        if (original == null) "New expense" else "Edit expense", nav::back, smallTitle = true, heroHeight = 370.dp,
        actions = { if (original != null) RoundButton(R.drawable.ic_trash, "Delete this expense") { vm.delete(original); nav.back() } },
        footer = { MainButton(if (original == null) "Save expense" else "Save changes", Modifier.fillMaxWidth(), onClick = ::save) },
        lead = {
            if (original == null) Segments(listOf("Expense", "Income"), "Expense", { it }, Modifier.padding(horizontal = Edge), overHero = true) { if (it == "Income") nav.swap("income/new") }
            Text(if (split) "Whole bill" else "Amount", Modifier.padding(start = Edge, end = Edge, top = 16.dp), color = Color.White.copy(alpha = .82f), style = Type.body)
            AmountInput(amount, currency, Modifier.padding(horizontal = Edge), focus = amountFocus, onNext = { focus.moveFocus(FocusDirection.Down) }) { amount = it; if (it.text.isNotEmpty()) missingAmount = false }
            Text(if (missingAmount) "Enter the amount you spent" else "", Modifier.padding(start = Edge, end = Edge, bottom = 10.dp), color = Color.White, style = Type.smallMedium)
        },
    ) {
        Card(Modifier.padding(horizontal = Edge), padding = PaddingValues(horizontal = 8.dp, vertical = 14.dp)) {
            val shown = if (type == null || quick.any { it.key == type.key }) quick else listOf(type) + quick.dropLast(1)
            TypeGrid(shown, type, last = null) { t -> t?.let(::pick) }
            Row(Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton("All types", Modifier.weight(1f), R.drawable.ic_all) { nav.sheet = { TypeSheet(vm, type, all = false, title = "What was it for?") { it?.let(::pick) } } }
                SoftButton("New type", Modifier.weight(1f), R.drawable.ic_plus) { nav.sheet = { OwnTypeSheet(vm, null) { key -> pick(Types.of(key)) } } }
            }
            if (missingType) Text("Choose what this expense was for", Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp), color = LocalPalette.current.bad, style = Type.smallMedium)
        }
        if (type != null && (type.kinds.isNotEmpty() || type.custom)) {
            val written by remember(type.key) { vm.ownKinds(type.key) }.collectAsStateWithLifecycle(emptyList())
            FormLabel(type.kindLabel.ifEmpty { "Which kind" })
            FlowRow(Modifier.padding(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val own = (written + listOfNotNull(kind)).filter { it.startsWith(Kind.OWN) }.distinct().mapNotNull(type::kind)
                val picked = type.kind(kind)?.key
                (type.kinds + own).distinctBy { it.key }.forEach { k -> Chip(k.label, picked == k.key, icon = k.icon) { kind = if (picked == k.key) null else k.key } }
                Chip("Add your own", false, icon = R.drawable.ic_plus) { nav.sheet = { OwnKindSheet(type) { kind = it } } }
            }
        }
        Spacer(Modifier.height(14.dp))
        Form {
            val down = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) })
            Field(
                type?.placeLabel ?: "Details", place, { place = it }, hint = type?.placeHint ?: "Place or item",
                suggestions = suggest(allPlaces.filter { type == null || it.type == type.key }.map { it.text }, place), keyboard = written, actions = down,
                onForget = { text, forget -> vm.suggestPlace(text, type, !forget) },
            )
            FormRule()
            NamesField(type?.personLabel ?: "Who you were with", person, naming, allPeople, { name, forget -> vm.suggestPerson(name, !forget) }, { focus.moveFocus(FocusDirection.Down) }) { all, rest -> person = all; naming = rest }
            FormRule()
            Field("Note", note, { note = it }, hint = "Anything worth remembering", lines = 4, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            FormRule()
            MomentRow(chosen.ifEmpty { null }?.let(LocalDateTime::parse)) { chosen = it.toString() }
        }
        FormLabel("Paid with")
        ChipRow(Method.entries, { it.label }, { it.key == method }, icon = { it.icon }) { method = if (method == it.key) "" else it.key }
        Spacer(Modifier.height(14.dp))
        Form {
            SwitchRow("Split this bill", if (split) "" else "Share the cost and keep track of who owes whom", split, R.drawable.ic_split) { split = it }
            if (split) SplitRows(others, payer, { paidBy = it }, total, mine, currency, ::shareOf, typedShares) { typedShares = HashMap(typedShares).apply { putAll(it) } }
        }
        Spacer(Modifier.height(14.dp))
        Receipt(photo, vm) { photo = it }
    }
}

@Composable
private fun SplitRows(others: List<String>, payer: String, onPayer: (String) -> Unit, total: Long?, mine: Long, currency: Currency, shareOf: (String) -> Long, typed: Map<String, String>, onShare: (Map<String, String>) -> Unit) {
    val p = LocalPalette.current
    if (others.isEmpty()) return Text("Write who you were with above, and the bill is shared between you.", Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp), color = p.ink2, style = Type.small)
    Text("Who paid", Modifier.padding(start = 18.dp, bottom = 8.dp), color = p.ink2, style = Type.small)
    ChipRow(listOf("") + others, { it.ifEmpty { "You" } }, { it == payer }, edge = 16.dp, onPick = onPayer)
    Spacer(Modifier.height(10.dp))
    val rows = if (payer.isEmpty()) others else listOf("")
    rows.forEach { name ->
        FormRule()
        ShareRow(name.ifEmpty { "Your share" }, name.ifEmpty { null }, typed[name] ?: Money.editable(shareOf(name)), currency, name in typed) { onShare(mapOf(name to it)) }
    }
    FormRule()
    Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (payer.isEmpty()) {
            Text("Your share", Modifier.weight(1f), color = p.ink, style = Type.strong)
            Sum(mine, currency, color = if (mine > 0) p.ink else p.bad)
        } else Text(if (total == null) "Enter the whole bill above" else "You will owe $payer ${Money.full(mine, currency)}", color = p.ink2, style = Type.small)
    }
}

@Composable
private fun ShareRow(name: String, face: String?, text: String, currency: Currency, typed: Boolean, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    var field by remember(typed) { mutableStateOf(TextFieldValue(text)) }
    if (!typed && field.text != text) field = TextFieldValue(text)
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        if (face != null) { Face(face, 32.dp); Spacer(Modifier.width(12.dp)) }
        Text(name, Modifier.weight(1f), color = p.ink, style = Type.medium)
        AmountInput(field, currency, Modifier.width(118.dp).clip(Pill).background(p.fill).padding(horizontal = 14.dp, vertical = 9.dp), Type.strong, p.ink, "Share of $name") { field = it; onChange(it.text) }
    }
}

@Composable
private fun Receipt(photo: String?, vm: DaybookViewModel, onChange: (String?) -> Unit) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    fun keep(uri: Uri) = scope.launch { val name = Photos.keep(context, uri); if (name == null) vm.tell("That picture couldn't be read. Try another one.") else onChange(name) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::keep) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) target?.let { keep(Uri.parse(it)) } }
    fun shoot() {
        val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "receipt.jpg")
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        target = uri.toString()
        try { camera.launch(uri) } catch (_: android.content.ActivityNotFoundException) { vm.tell("No camera app found. Choose a picture instead.") }
    }
    Form {
        if (photo == null) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text("Receipt", color = p.ink, style = Type.strong)
                Text("Optional. Kept on this phone with the expense.", color = p.ink2, style = Type.small)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SoftButton("Take photo", Modifier.weight(1f), R.drawable.ic_camera, ::shoot)
                    SoftButton("Choose", Modifier.weight(1f), R.drawable.ic_image) { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                }
            }
        } else Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(photo, Modifier.size(62.dp).clip(RoundedCornerShape(16.dp)).press { nav.sheet = { Thumb(photo, Modifier.fillMaxWidth().padding(horizontal = 14.dp).heightIn(max = 560.dp).clip(CardShape), 1600, ContentScale.Fit) } })
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text("Receipt", color = p.ink, style = Type.strong)
                Text("Tap the picture to see it large", color = p.ink2, style = Type.small)
            }
            RoundButton(R.drawable.ic_trash, "Remove the receipt") { onChange(null) }
        }
    }
}

@Composable
private fun Thumb(name: String, modifier: Modifier, longSide: Int = 300, scale: ContentScale = ContentScale.Crop) {
    val context = LocalContext.current
    val picture by produceState<Bitmap?>(null, name) { value = Photos.load(context, name, longSide) }
    picture?.let { Image(it.asImageBitmap(), "Receipt", modifier, contentScale = scale) } ?: Box(modifier.background(LocalPalette.current.fill))
}

/** From the top of one row of types to the next. */
val TypeRow = 104.dp

/** Types as a grid of coloured discs. The last place opens the full list, reported as null. */
@Composable
fun TypeGrid(types: List<ExpenseType>, current: ExpenseType?, last: String?, lastIcon: Int = R.drawable.ic_all, onArrange: ((List<String>) -> Unit)? = null, onPick: (ExpenseType?) -> Unit) {
    val p = LocalPalette.current
    val keys = types.map { it.key }
    var order by remember(keys) { mutableStateOf(keys) }
    val shelf = rememberShelf(order, onDrop = { if (order != keys) onArrange?.invoke(order) }) { from, to -> order = order.moved(from, to) }
    Grid(4, Modifier.fillMaxWidth(), line = 12.dp) {
        (order.mapNotNull { k -> types.firstOrNull { it.key == k } } + if (last != null) listOf(null) else emptyList()).forEach { t ->
                key(t?.key) {
                    val on = t != null && t.key == current?.key
                    Column(
                        Modifier.then(if (t != null && onArrange != null) Modifier.movable(shelf, t.key, RoundedCornerShape(20.dp)) else Modifier).press(sink = .92f) { onPick(t) }.semantics { selected = on }.padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(60.dp).then(if (on) Modifier.border(2.5.dp, p.accent, RoundedCornerShape(21.dp)) else Modifier), contentAlignment = Alignment.Center) {
                            if (t != null) Tile(t.icon, t.color, 50.dp, glow = true)
                            else Box(Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(p.fill), contentAlignment = Alignment.Center) { Glyph(lastIcon, p.ink2, 25.dp) }
                        }
                        BasicText(
                            t?.label ?: last.orEmpty(), Modifier.padding(top = 4.dp).height(28.dp), style = Type.tick.copy(color = if (on) p.accent else p.ink, textAlign = TextAlign.Center, fontSize = 11.5.sp),
                            maxLines = 2, autoSize = TextAutoSize.StepBased(9.sp, 11.5.sp, .5.sp),
                        )
                    }
                }
        }
    }
}

/** Every type, with your own ones and a way to make another. */
@Composable
fun TypeSheet(vm: DaybookViewModel, current: ExpenseType?, all: Boolean, title: String, onPick: (ExpenseType?) -> Unit) {
    val nav = LocalNav.current
    val types = Types.inOrder(vm.settings.collectAsStateWithLifecycle().value.typeOrder)
    SheetTitle(title)
    Scrolling {
        Column(Modifier.padding(horizontal = 12.dp)) {
            if (all) Chip("All types", current == null, Modifier.padding(start = 8.dp, bottom = 14.dp)) { nav.sheet = null; onPick(null) }
            TypeGrid(if (all) types + Types.TOUR else types, current, last = if (all) null else "New type", lastIcon = R.drawable.ic_plus) { t ->
                if (t != null) { nav.sheet = null; onPick(t) } else nav.sheet = { OwnTypeSheet(vm, null) { key -> onPick(Types.of(key)) } }
            }
        }
    }
}

/** Writes a choice of your own inside a type: "Boat" in Transport, "Vet" in Pet care. It is offered again next time. */
@Composable
private fun OwnKindSheet(type: ExpenseType, onDone: (String) -> Unit) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    var name by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    fun add() { val key = type.kindNamed(name); if (key == null) error = "Write a name first" else { nav.sheet = null; onDone(key) } }
    SheetTitle("Add your own", "A new choice inside ${type.label}")
    Column(Modifier.padding(horizontal = 16.dp).clip(CardShape).background(p.fill.copy(alpha = p.fill.alpha * .6f))) {
        Field("Name of the choice", name, { name = it.take(24); error = null }, hint = if (type == Types.TRANSPORT) "Boat, launch" else if (type == Types.MEAL) "Brunch, sehri, iftar" else "A short name", keyboard = written.copy(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { add() }), error = error)
    }
    MainButton("Add", Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), onClick = ::add)
}

/** Makes a type of your own, or edits [old]. [draft] is what was filled in before a trip to the colour mixer. */
@Composable
fun OwnTypeSheet(vm: DaybookViewModel, old: CustomType?, draft: CustomType? = old, onDone: (String) -> Unit = {}) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    var name by rememberSaveable { mutableStateOf(draft?.label.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(draft?.icon ?: Types.customIcons.keys.first()) }
    var color by rememberSaveable { mutableStateOf(draft?.color ?: Types.customColors.first()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    SheetTitle(if (old == null) "New type" else "Edit type")
    Scrolling {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Tile(Types.customIcons[icon] ?: R.drawable.ic_star, color, 58.dp, glow = true)
            Column(Modifier.padding(start = 12.dp).weight(1f).clip(CardShape).background(p.fill.copy(alpha = p.fill.alpha * .6f))) {
                Field("Name", name, { name = it.take(24); error = null }, hint = "Pet care, office, hobby", keyboard = written, error = error)
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Types.customIcons.keys.chunked(8).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { k ->
                        val on = k == icon
                        Box(Modifier.size(38.dp).press { icon = k }.semantics { selected = on }.clip(RoundedCornerShape(12.dp)).background(if (on) Color(color) else p.fill), contentAlignment = Alignment.Center) {
                            Glyph(Types.customIcons.getValue(k), if (on) Color.White else p.ink, 19.dp, k)
                        }
                    }
                }
            }
            val mixed = color !in Types.customColors
            (Types.customColors + null).chunked(6).forEachIndexed { i, row ->
                Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 6.dp else 0.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { c ->
                        val on = if (c == null) mixed else c == color
                        val fill = if (c == null) Brush.sweepGradient(RAINBOW) else SolidColor(Color(c))
                        Box(
                            Modifier.size(38.dp).press(label = if (c == null) "Any colour" else null) {
                                if (c != null) color = c
                                else nav.sheet = {
                                    fun back(to: Long) { nav.sheet = { OwnTypeSheet(vm, old, (old ?: CustomType("", "", icon, color)).copy(label = name, icon = icon, color = to), onDone) } }
                                    ColorSheet(color, tile = Types.customIcons[icon]) { back(it) }
                                }
                            }.semantics { selected = on; contentDescription = if (c == null) "Any colour" else "Colour" }.clip(CircleShape).background(fill),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (c == null) Box(Modifier.size(24.dp).clip(CircleShape).background(if (mixed) Color(color) else Color.White), contentAlignment = Alignment.Center) { Glyph(if (mixed) R.drawable.ic_check else R.drawable.ic_plus, if (mixed) Color.White else Color(0xFF26222A), 13.dp) }
                            else if (on) Glyph(R.drawable.ic_check, Color.White, 16.dp)
                        }
                    }
                }
            }
        }
    }
    MainButton(if (old == null) "Add type" else "Save type", Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val label = name.trim()
        val taken = (Types.builtIn + Types.custom).any { it.label.equals(label, true) && it.key != old?.key && !it.hidden }
        when {
            label.isEmpty() -> error = "Give the type a name"
            taken -> error = "You already have a type with this name"
            else -> {
                val made = old?.copy(label = label, icon = icon, color = color) ?: CustomType("own-" + newId(), label, icon, color)
                // Known at once, so the entry behind this sheet can show it before the database answers.
                Types.custom = Types.custom.filter { it.key != made.key } + made.toType()
                vm.save(made)
                nav.sheet = null
                onDone(made.key)
            }
        }
    }
}

/** Adds income, or edits the record with [id]. */
@Composable
fun IncomeEntry(vm: DaybookViewModel, id: String?) {
    val nav = LocalNav.current
    var loaded by remember { mutableStateOf<Income?>(null) }
    LaunchedEffect(id) { if (id != null) { val i = vm.income(id); if (i == null) nav.back() else loaded = i } }
    if (id == null || loaded != null) IncomeForm(vm, loaded) else Box(Modifier.fillMaxSize().background(LocalPalette.current.page))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncomeForm(vm: DaybookViewModel, original: Income?) {
    val nav = LocalNav.current
    val currency = vm.settings.collectAsStateWithLifecycle().value.currency
    val people by vm.peopleNames.collectAsStateWithLifecycle()
    var source by rememberSaveable { mutableStateOf(original?.source ?: Source.SALARY.key) }
    var amount by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(amountField(original?.amount)) }
    var origin by rememberSaveable { mutableStateOf(original?.origin.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var method by rememberSaveable { mutableStateOf(original?.method ?: Method.BANK.key) }
    var chosen by rememberSaveable { mutableStateOf(original?.dateTime?.toString().orEmpty()) }
    var missing by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { if (original == null && amount.text.isEmpty()) { delay(320); focus.requestFocus(); keyboard?.show() } }

    fun save() {
        val value = Money.parse(amount.text)
        if (value == null) { missing = true; focus.requestFocus(); return }
        val at = chosen.ifEmpty { null }?.let(LocalDateTime::parse) ?: Now.dateTime()
        vm.save(
            (original ?: Income(day = 0, second = 0, source = source, amount = value)).copy(
                day = at.toLocalDate().toEpochDay(), second = at.toLocalTime().toSecondOfDay(), source = source, amount = value, origin = origin.trim(), method = method, note = note.trim(),
            ), original == null,
        )
        keyboard?.hide()
        nav.back()
    }

    Page(
        if (original == null) "New income" else "Edit income", nav::back, smallTitle = true, heroHeight = 370.dp,
        actions = { if (original != null) RoundButton(R.drawable.ic_trash, "Delete this income") { vm.delete(original); nav.back() } },
        footer = { MainButton(if (original == null) "Save income" else "Save changes", Modifier.fillMaxWidth(), onClick = ::save) },
        lead = {
            if (original == null) Segments(listOf("Expense", "Income"), "Income", { it }, Modifier.padding(horizontal = Edge), overHero = true) { if (it == "Expense") nav.swap("expense/new") }
            Text("Amount", Modifier.padding(start = Edge, end = Edge, top = 16.dp), color = Color.White.copy(alpha = .82f), style = Type.body)
            AmountInput(amount, currency, Modifier.padding(horizontal = Edge), focus = focus) { amount = it; missing = false }
            Text(if (missing) "Enter the amount you received" else "", Modifier.padding(start = Edge, end = Edge, bottom = 10.dp), color = Color.White, style = Type.smallMedium)
        },
    ) {
        FlowRow(Modifier.padding(horizontal = Edge), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Source.entries.forEach { s -> Chip(s.label, source == s.key, icon = s.icon) { source = s.key } }
        }
        Spacer(Modifier.height(14.dp))
        Form {
            Field("Who it came from", origin, { origin = it }, hint = "Employer, client or person", suggestions = suggest(people, origin), keyboard = names, onForget = { name, forget -> vm.suggestPerson(name, !forget) })
            FormRule()
            Field("Note", note, { note = it }, hint = "Anything worth remembering", lines = 4)
            FormRule()
            MomentRow(chosen.ifEmpty { null }?.let(LocalDateTime::parse)) { chosen = it.toString() }
        }
        FormLabel("Received in")
        ChipRow(Method.entries, { it.label }, { it.key == method }, icon = { it.icon }) { method = it.key }
    }
}

@Composable
fun IncomeLine(i: Income, today: LocalDate, currency: Currency, onClick: () -> Unit) {
    val p = LocalPalette.current
    Line(
        i.title(), "${dayName(i.dateTime.toLocalDate(), today)}, ${i.dateTime.format(TIME)}", leading = { Tile(Source.of(i.source).icon, 0xFF1F8F6B) }, more = i.note, onClick = onClick,
        trailing = { Sum(i.amount, currency, color = p.good, sign = "+") },
    )
}

