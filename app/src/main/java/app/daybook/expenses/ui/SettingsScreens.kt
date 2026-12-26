package app.daybook.expenses.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.expenses.R
import app.daybook.expenses.data.CustomType
import app.daybook.expenses.data.Look
import app.daybook.expenses.data.Tone
import app.daybook.expenses.data.Types
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.DAY_MONTH_YEAR
import app.daybook.expenses.logic.TIME
import app.daybook.expenses.phone.Lock
import app.daybook.expenses.phone.TodayWidget
import app.daybook.expenses.phone.TodoWidget
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun SettingsScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val ask = rememberNotificationAsk(vm)
    var choosing by rememberSaveable { mutableStateOf(false) }
    Page("Settings", nav::back, heroHeight = 300.dp, refreshes = false, lead = { Spacer(Modifier.height(22.dp)) }) {
        Form {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text("Look", Modifier.padding(bottom = 10.dp), color = p.ink, style = Type.strong)
                Segments(Look.entries, s.look, { it.label }) { l -> vm.change { it.copy(look = l) } }
                Row(Modifier.padding(top = 18.dp, bottom = 12.dp)) {
                    Text("Colour", Modifier.weight(1f), color = p.ink, style = Type.strong)
                    Text(Tone.entries.firstOrNull { it.color == s.theme }?.label ?: "Your own", color = p.ink2, style = Type.body)
                }
                Swatches(s.theme, onPick = { c -> vm.change { it.copy(theme = c) } }) { nav.sheet = { ColorSheet(s.theme) { c -> vm.change { it.copy(theme = c) }; nav.sheet = null } } }
            }
            FormRule()
            LinkRow(R.drawable.ic_coins, "Currency", value = s.currency.symbol.trim(), color = 0xFFD99100) {
                nav.sheet = { SheetTitle("Currency"); Scrolling { Column { CurrencyList(s.currency) { c -> nav.sheet = null; vm.change { it.copy(currency = c) } } } } }
            }
            FormRule()
            LinkRow(R.drawable.ic_other, "Expense types", "Set their order, add your own", color = 0xFF6C4FE0) { nav.go("types") }
        }
        FormLabel("Keep it safe")
        Form {
            LinkRow(R.drawable.ic_envelope_on, "Backup and restore", color = 0xFF2F7BE5, detail = if (s.lastBackup == 0L) "Not backed up yet" else "Last made ${Instant.ofEpochMilli(s.lastBackup).atZone(ZoneId.systemDefault()).format(DAY_MONTH_YEAR)}") { nav.go("backup") }
            FormRule()
            SwitchRow("App lock", "Open with your fingerprint, face or phone PIN", s.lock, R.drawable.ic_lock_on, 0xFF1F9D55) { on ->
                if (on && !Lock.available(context)) vm.tell("Set a screen lock on your phone first, then turn this on.") else vm.change { it.copy(lock = on) }
            }
        }
        FormLabel("Reminders")
        Form {
            SwitchRow("Daily reminder", "To record what you spent, and loans that are due", s.dailyAt >= 0, R.drawable.ic_bell_on, 0xFFE5383B) { on -> vm.change { it.copy(dailyAt = if (on) 21 * 60 else -1) }; if (on) ask() }
            if (s.dailyAt >= 0) { FormRule(); PickRow("Every day at", LocalTime.of(s.dailyAt / 60, s.dailyAt % 60).format(TIME), R.drawable.ic_clock) { choosing = true } }
            FormRule()
            SwitchRow("Backup reminder", "When your last backup is over 30 days old", s.backupReminder, R.drawable.ic_repeat_on, 0xFF0B8F9C) { on -> vm.change { it.copy(backupReminder = on) }; if (on) ask() }
        }
        val widgets = remember { AppWidgetManager.getInstance(context) }
        if (widgets?.isRequestPinAppWidgetSupported == true) {
            FormLabel("On your home screen")
            Form {
                LinkRow(R.drawable.ic_pushpin_on, "Add the reminders widget", "Pinned reminders and what is due today", color = 0xFFE0821A) { widgets.requestPinAppWidget(ComponentName(context, TodoWidget::class.java), null, null) }
                FormRule()
                LinkRow(R.drawable.ic_money, "Add the spending widget", "Today's total and an Add button", color = 0xFFD6334C) { widgets.requestPinAppWidget(ComponentName(context, TodayWidget::class.java), null, null) }
            }
        }
        FormLabel("About")
        Card(Modifier.padding(horizontal = Edge)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.requiredSize(84.dp))
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(84.dp))
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text("Daybook", color = p.ink, style = Type.heading)
                    Text("Version ${version(context)}", color = p.ink2, style = Type.small)
                    Text("Developed by Adnan", Modifier.padding(top = 2.dp), color = p.ink, style = Type.medium)
                }
            }
            Text("Everything you record stays on this phone. Daybook has no internet access.", Modifier.padding(top = 14.dp), color = p.ink2, style = Type.small)
        }
    }
    if (choosing) TimeDialog(LocalTime.of(s.dailyAt.coerceAtLeast(0) / 60, s.dailyAt.coerceAtLeast(0) % 60), { choosing = false }) { t -> choosing = false; vm.change { it.copy(dailyAt = t.hour * 60 + t.minute) } }
}

private fun version(context: android.content.Context) = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

@Composable
private fun CurrencyList(current: Currency, onPick: (Currency) -> Unit) {
    val p = LocalPalette.current
    Currency.entries.forEach { c ->
        Row(Modifier.fillMaxWidth().press(sink = .985f) { onPick(c) }.padding(horizontal = 22.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(c.symbol.trim(), Modifier.width(52.dp), color = p.accent, style = Type.heading)
            Text(c.label, Modifier.weight(1f), color = p.ink, style = Type.medium)
            if (c == current) Glyph(R.drawable.ic_check, p.accent, 18.dp, "Chosen")
        }
    }
}

@Composable
fun TypesScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val own = Types.custom
    val shown by vm.arrangedTypes.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    fun row(key: String) = own.first { it.key == key }.let { t -> CustomType(t.key, t.label, Types.customIcons.entries.firstOrNull { it.value == t.icon }?.key ?: "star", t.color, t.hidden) }
    Page("Expense types", nav::back, heroHeight = 280.dp, refreshes = false, actions = { RoundButton(R.drawable.ic_plus, "New type") { nav.sheet = { OwnTypeSheet(vm, null) } } }, lead = { Spacer(Modifier.height(20.dp)) }) {
        val mine = s.typeOrder.isNotEmpty()
        Card(Modifier.padding(horizontal = Edge), padding = PaddingValues(horizontal = 8.dp, vertical = 14.dp)) {
            Column(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 16.dp)) {
                Text("Order", Modifier.padding(bottom = 10.dp).semantics { heading() }, color = p.ink, style = Type.strong)
                Segments(listOf(false, true), mine, { if (it) "My order" else "Most used first" }) { vm.arrangeTypes(if (it) shown.map { t -> t.key } else null) }
                Text(
                    "Touch and hold a type, then drag it. The first ${DaybookViewModel.QUICK}, above the line, show when you add an expense.",
                    Modifier.padding(top = 12.dp), color = p.ink2, style = Type.small,
                )
            }
            Box(Modifier.drawBehind { if (shown.size > DaybookViewModel.QUICK) drawRect(p.rule, Offset(8.dp.toPx(), TypeRow.toPx() * 2 - 9.dp.toPx()), Size(size.width - 16.dp.toPx(), 1.dp.toPx())) }) {
                TypeGrid(shown, null, null, onArrange = vm::arrangeTypes) { }
            }
        }
        if (own.isNotEmpty()) Heading("Your own types") else Spacer(Modifier.height(14.dp))
        if (own.isEmpty()) {
            if (s.typesNote) Empty("No types of your own", "The app comes with ${Types.pickable.size} types. Add your own for anything else you spend on.", "New type", onClose = { vm.change { it.copy(typesNote = false) } }) { nav.sheet = { OwnTypeSheet(vm, null) } }
        } else ListCard {
            own.forEachIndexed { i, t ->
                if (i > 0) Rule()
                Line(
                    t.label, if (t.hidden) "Hidden from new expenses" else "", leading = { Tile(t.icon, t.color) }, trailing = { Glyph(R.drawable.ic_caret_right, p.ink3, 16.dp) },
                    onClick = {
                        nav.sheet = {
                            Options(t.label, listOf("Edit name, icon and colour", if (t.hidden) "Show in new expenses" else "Hide from new expenses"), listOf(R.drawable.ic_pencil, R.drawable.ic_eye)) { n ->
                                if (n == 0) nav.sheet = { OwnTypeSheet(vm, row(t.key)) } else vm.save(row(t.key).copy(hidden = !t.hidden))
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun BackupScreen(vm: DaybookViewModel) {
    val p = LocalPalette.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val stored by vm.stored.collectAsStateWithLifecycle()
    var email by rememberSaveable { mutableStateOf(settings.email) }
    var badEmail by rememberSaveable { mutableStateOf(false) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::restore) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { it?.let(vm::saveCopy) }
    val sheet = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(vm::saveSheet) }
    val count = stored?.first ?: 0
    val since = stored?.second

    fun send() {
        focus.clearFocus()
        val address = email.trim()
        badEmail = address.isEmpty() || !android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches()
        if (!badEmail) vm.emailBackup(context)
    }

    Page(
        "Backup", nav::back, refreshes = false,
        lead = {
            HeroText("Kept on this phone", top = true)
            Text(if (stored == null) "" else DaybookViewModel.records(count), Modifier.padding(horizontal = Edge), color = Color.White, style = Type.hero.copy(fontSize = Type.large.fontSize, lineHeight = Type.hero.lineHeight), maxLines = 1)
            HeroText(if (stored == null) "" else if (since == null) "Nothing recorded yet" else "Since ${since.format(DAY_MONTH_YEAR)}", bottom = true)
        },
    ) {
        Form {
            Field(
                "Your email", email, { v -> email = v; badEmail = false; vm.change { it.copy(email = v.trim()) } }, hint = "name@example.com",
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done, autoCorrectEnabled = false), actions = KeyboardActions(onDone = { focus.clearFocus() }),
                error = if (badEmail) "Enter the email address to send backups to" else null,
            )
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp)) {
                MainButton("Email a backup", Modifier.fillMaxWidth(), R.drawable.ic_envelope, ::send)
                Text("Your email app opens with everything attached as one file: expenses, income, loans, tours, goals, to-dos and receipts. Press Send there to finish.", Modifier.padding(top = 12.dp), color = p.ink2, style = Type.small)
                if (settings.lastBackup > 0) {
                    val at = Instant.ofEpochMilli(settings.lastBackup).atZone(ZoneId.systemDefault())
                    val newer = count - settings.lastBackupCount
                    Text("Last backup made ${at.format(DAY_MONTH_YEAR)}, ${at.format(TIME)}." + if (newer > 0) " ${DaybookViewModel.records(newer)} added since." else "", Modifier.padding(top = 8.dp), color = p.ink, style = Type.smallMedium)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Form {
            LinkRow(R.drawable.ic_repeat_on, "Restore from a backup file", "Adds what is missing. Nothing is repeated or overwritten.", color = 0xFF0B8F9C) {
                open.launch(arrayOf("application/zip", "application/x-zip-compressed", "text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
            }
            FormRule()
            LinkRow(R.drawable.ic_save_on, "Save a copy to this phone", "The same backup file, in a folder you choose", color = 0xFF2F7BE5) { create.launch(vm.backupName()) }
            FormRule()
            LinkRow(R.drawable.ic_sheet_on, "Save expenses as a spreadsheet", "Opens in Excel or Google Sheets", color = 0xFF1F9D55) { sheet.launch(vm.sheetName()) }
        }
    }
}

/** What shows until the phone confirms it is you. */
@Composable
fun LockedScreen(onUnlock: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.fillMaxSize().background(p.page).drawBehind { heroLight(p, size.height) }, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Glyph(R.drawable.ic_lock, Color.White, 44.dp)
            Text("Daybook is locked", Modifier.padding(top = 14.dp, bottom = 24.dp), color = Color.White, style = Type.title)
            Text("Unlock", Modifier.press(onClick = onUnlock).clip(Pill).background(Color.White.copy(alpha = .2f)).padding(horizontal = 30.dp, vertical = 14.dp), color = Color.White, style = Type.heading)
        }
    }
}
