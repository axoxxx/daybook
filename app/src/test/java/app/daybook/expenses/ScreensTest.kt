package app.daybook.expenses

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.daybook.expenses.backup.Csv
import app.daybook.expenses.data.*
import app.daybook.expenses.logic.*
import app.daybook.expenses.phone.CardStyle
import app.daybook.expenses.phone.Invite
import app.daybook.expenses.phone.Photos
import app.daybook.expenses.phone.ReminderReceiver
import app.daybook.expenses.phone.TodayWidget
import app.daybook.expenses.phone.TodoWidget
import app.daybook.expenses.ui.DaybookViewModel
import app.daybook.expenses.ui.contrast
import app.daybook.expenses.ui.paletteFor
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

private const val PHONE = "w392dp-h850dp-xxhdpi"

@OptIn(ExperimentalRoborazziApi::class, ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class ScreensTest {
    private val app get() = ApplicationProvider.getApplicationContext<DaybookApp>()
    private val dao get() = app.database.dao()
    private val today = LocalDate.of(2026, 12, 25)
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule val chain: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() { androidx.core.content.FileProvider::class.java.declaredFields.filter { java.util.Map::class.java.isAssignableFrom(it.type) }.forEach { it.isAccessible = true; (it.get(null) as MutableMap<*, *>).clear() }; Now.source = { LocalDateTime.of(2026, 12, 25, 13, 24, 10) } }
    }).around(rule)

    private fun seed() = runBlocking {
        val r = Random(5)
        val methods = listOf("cash", "cash", "bkash", "card", "nagad")
        (Sample.make(LocalDate.of(2025, 2, 3), today) + Sample.extras(today)).forEach { dao.save(it.copy(method = methods.random(r))) }
        for (m in 1..12) dao.save(Income("inc$m", LocalDate.of(2026, m, 1).toEpochDay(), 36000, "salary", 6500000, "Office", "bank"))
        dao.save(Income("incF", LocalDate.of(2026, 12, 12).toEpochDay(), 60000, "freelance", 1850000, "Logo design", "bkash")); app.settings.set { it.copy(opening = 62000000, openingSet = true) }
        dao.save(Expense("split", today.toEpochDay(), 47000, "meal", "lunch", 42000, "Kacchi Bhai", "Rafi, Nadia", bill = 126000, method = "bkash"), listOf(TabEntry("t1", "Rafi", "share", 42000, today.toEpochDay(), 47000, note = "Lunch at Kacchi Bhai", expenseId = "split"), TabEntry("t2", "Nadia", "share", 42000, today.toEpochDay(), 47000, note = "Lunch at Kacchi Bhai", expenseId = "split")))
        dao.save(TabEntry("l1", "Tanvir", "loan", 1500000, today.toEpochDay() - 60, 1, due = today.toEpochDay() + 6, note = "For his laptop")); dao.save(TabEntry("r1", "Tanvir", "settle", -500000, today.toEpochDay() - 20, 1, loanId = "l1"))
        dao.save(TabEntry("l2", "Brac Bank", "loan", -8000000, today.toEpochDay() - 200, 1, due = today.toEpochDay() + 300)); dao.save(TabEntry("r2", "Brac Bank", "settle", 3200000, today.toEpochDay() - 5, 1, loanId = "l2"))
        dao.save(Pot("g1", "goal", "New phone", target = 6000000, due = today.plusMonths(5).toEpochDay()), listOf(PotEntry("ge1", "g1", "in", 2200000, today.toEpochDay() - 30, 1), PotEntry("ge2", "g1", "in", 800000, today.toEpochDay() - 3, 1)))
        dao.save(Pot("g2", "goal", "Emergency fund", target = 10000000), listOf(PotEntry("ge3", "g2", "in", 1500000, today.toEpochDay() - 90, 1)))
        dao.save(Pot("i1", "investment", "5 year sanchayapatra", "savings", value = 21800000, valueDay = today.toEpochDay() - 2), listOf(PotEntry("ie1", "i1", "in", 20000000, today.toEpochDay() - 300, 1), PotEntry("ie2", "i1", "profit", 560000, today.toEpochDay() - 90, 1)))
        dao.save(Pot("i2", "investment", "DSE shares", "stocks", value = 4300000, valueDay = today.toEpochDay()), listOf(PotEntry("ie3", "i2", "in", 5000000, today.toEpochDay() - 200, 1)))
        listOf(Budget("", 9000000), Budget("meal", 1500000), Budget("transport", 700000), Budget("purchase", 400000)).forEach { dao.save(it) }
        dao.save(Todo("td1", "Pay the internet bill", day = today.toEpochDay(), minute = 1080, repeat = "monthly")); dao.save(Todo("td2", "Renew passport", "Take two photos", day = today.toEpochDay() - 1)); dao.save(Todo("td3", "Call the landlord", day = today.toEpochDay() + 3, minute = 600)); dao.save(Todo("td4", "Buy a birthday gift for Sumaiya"))
        dao.save(Todo("ev", "Project catch up", "Bring the budget sheet", today.toEpochDay() + 2, 13 * 60 + 30, event = true, person = "Rafi", place = "North End, Dhanmondi", until = 900, before = 60))
        val m = listOf(TourMember("m0", "tour1", "Me", 1, true, 0), TourMember("m1", "tour1", "Rafi", 1, false, 1), TourMember("m2", "tour1", "Nadia", 1, false, 2), TourMember("m3", "tour1", "Tanvir", 1, false, 3))
        val d = LocalDate.of(2026, 11, 12).toEpochDay()
        dao.save(Tour("tour1", "Cox's Bazar", d, d + 3), m)
        listOf(
            TourExpense("x1", "tour1", "common", "Sea view hotel", "stay", 2400000, "m0", day = d, second = 50000), TourExpense("x2", "tour1", "common", "Bus tickets", "transport", 960000, "m1", day = d, second = 30000), TourExpense("x3", "tour1", "common", "Seafood dinner", "food", 480000, "m2", day = d + 1, second = 72000),
            TourExpense("x4", "tour1", "personal", "Shell lamp", "shopping", 85000, "m0", "m2", day = d + 2, second = 60000), TourExpense("x5", "tour1", "personal", "Surf lesson", "tickets", 150000, "m3", "m3", day = d + 2, second = 40000), TourExpense("x6", "tour1", "payment", amount = 300000, payer = "m3", target = "m0", day = d + 5, second = 40000),
        ).forEach { dao.save(it) }
        val (spent, tabs) = TourView(dao.tour("tour1")!!, dao.membersOf("tour1"), dao.expensesOf("tour1")).mirror(); dao.mirror("tour1", spent, tabs)
    }

    private fun idle() { ShadowLooper.idleMainLooper(); rule.waitForIdle() }
    private fun shot(name: String) { idle(); rule.mainClock.advanceTimeBy(1200); idle(); captureScreenRoboImage("build/shots/$name.png") }
    private fun until(text: String, substring: Boolean = false) = try {
        rule.waitUntil(12_000) { ShadowLooper.idleMainLooper(); rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
    } catch (e: Throwable) { shot("FAILED-" + text.filter { it.isLetter() }); throw e }
    private fun done(what: String, check: () -> Boolean) = try { rule.waitUntil(12_000) { ShadowLooper.idleMainLooper(); check() } } catch (e: Throwable) { shot("FAILED-" + what); throw e }
    private fun tab(name: String) { rule.onNode((hasText(name) or hasContentDescription(name)) and SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab) and !hasAnyAncestor(hasScrollAction())).performClick(); rule.mainClock.advanceTimeBy(800); idle() }
    private fun click(text: String, substring: Boolean = false) { rule.onAllNodes(hasText(text, substring = substring) and hasClickAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); rule.mainClock.advanceTimeBy(900); idle() }
    private fun up(by: Float) { rule.onRoot().performTouchInput { swipeUp(startY = 1500f, endY = 1500f - by * 1.4f, durationMillis = 900) }; rule.mainClock.advanceTimeBy(1200); idle() }
    private fun press(description: String) { rule.onAllNodes(hasContentDescription(description, substring = description != "Back")).onFirst().performClick(); rule.mainClock.advanceTimeBy(900); idle() }
    private fun type(label: String, text: String) { rule.onAllNodes(hasSetTextAction() and (hasText(label) or hasContentDescription(label))).onFirst().let { try { it.performScrollTo() } catch (_: Throwable) { }; it.performTextInput(text) }; idle() }
    private fun amount(text: String, label: String = "Amount") { rule.onNode(hasSetTextAction() and hasContentDescription(label)).performTextReplacement(text); idle() }
    private fun box(m: SemanticsMatcher) = rule.onAllNodes(m).onFirst().fetchSemanticsNode().boundsInRoot
    /** A finger that rests on [from], waits, travels to [to] and lets go; [at] looks at the screen just before it does. */
    private fun drag(from: androidx.compose.ui.geometry.Offset, to: androidx.compose.ui.geometry.Offset, at: () -> Unit = {}) {
        rule.onRoot().performTouchInput { down(from) }; rule.mainClock.advanceTimeBy(700); idle()
        for (i in 1..12) { rule.onRoot().performTouchInput { moveTo(from + (to - from) * (i / 12f)) }; rule.mainClock.advanceTimeBy(48); idle() }
        rule.mainClock.advanceTimeBy(500); idle(); at(); rule.onRoot().performTouchInput { up() }; rule.mainClock.advanceTimeBy(900); idle()
    }
    private fun lefts(vararg text: String) = text.sortedBy { box(hasText(it)).left }
    private fun tops(vararg text: String) = text.sortedBy { box(hasText(it)).top }
    private fun all() = runBlocking { dao.everything() }
    private fun full(n: Long) = Money.full(n, Currency.BDT)

    @Test fun firstExpenseIncomeAndSplit() {
        until("Welcome to Daybook"); shot("01-welcome")
        press("Add expense"); until("New expense")
        click("Save expense"); until("Enter the amount you spent")
        amount("1260"); click("Meal"); until("Which meal"); shot("02-entry")
        rule.onNode(hasText("Lunch") and hasClickAction()).assertIsSelected()
        type("Where you ate", "Star Kabab"); type("Who you were with", "Rafi, Nadia")
        click("bKash")
        rule.onNodeWithContentDescription("Split this bill").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(); until("Who paid"); rule.onNodeWithText("Choose").performScrollTo(); shot("03-split")
        click("Save expense"); done("split") { all().size == 1 }
        val e = all().single()
        assertEquals(listOf("meal", "lunch", 42000L, 126000L, "bkash", ""), listOf(e.type, e.kind, e.amount, e.bill, e.method, e.payer))
        assertEquals(LocalDateTime.of(2026, 12, 25, 13, 24, 10), e.dateTime)
        assertEquals(listOf("Nadia" to 42000L, "Rafi" to 42000L), runBlocking { dao.shares(e.id) }.map { it.person to it.owed })

        // Editing keeps the split; now Rafi is the one who paid.
        tab("History"); until("Lunch at Star Kabab"); click("Lunch at Star Kabab"); until("Edit expense")
        rule.onNode(hasSetTextAction() and hasContentDescription("Amount")).assertTextContains("1,260", substring = true)
        rule.onAllNodes(hasText("Rafi") and hasClickAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(); until("You will owe Rafi ৳420"); click("Save changes")
        done("payer") { runBlocking { dao.shares(e.id) }.map { it.person to it.owed } == listOf("Rafi" to -42000L) }
        assertEquals(e.dateTime, all().single().dateTime)

        // Income, then a balance.
        press("Add expense"); until("New expense"); click("Income"); until("New income"); amount("65000"); type("Who it came from", "Office"); shot("04-income"); click("Save income")
        done("income") { runBlocking { dao.incomes().first() }.size == 1 }
        tab("Home"); until("Balance"); rule.onAllNodesWithContentDescription(full(6500000)).onFirst().assertExists() // 65,000 in, 420 spent but Rafi paid it
        // Delete and undo.
        tab("History"); click("Lunch at Star Kabab"); until("Edit expense"); press("Delete this expense"); done("delete") { all().isEmpty() }; until("Undo"); rule.onNodeWithText("Undo").performClick()
        done("undo") { all().size == 1 && runBlocking { dao.shares(e.id) }.size == 1 }
    }

    @Test fun theClockAlwaysShowsTheChosenTime() {
        Now.source = { LocalDateTime.of(2026, 12, 26, 1, 28, 10) }
        press("Add expense"); until("New expense"); amount("50"); click("Transport")
        rule.onAllNodesWithText("Change").onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); until("Next"); click("Next"); until("Choose the hour"); shot("50-clock-hour")
        fun says(hour: Int, minute: Int) { rule.onNodeWithContentDescription("Hour, $hour").assertExists(); rule.onNodeWithContentDescription("Minute, $minute").assertExists() }
        says(1, 28)
        rule.onNodeWithContentDescription("6 o\u2019clock").performTouchInput { down(center); up() }; idle(); until("Choose the minute"); says(6, 28); shot("51-clock-28")
        click("PM"); rule.onNodeWithContentDescription("0 minutes").performTouchInput { down(center); up() }; idle(); says(6, 0); shot("52-clock-00")
        rule.onNodeWithContentDescription("0 minutes").assertIsSelected(); rule.onNodeWithContentDescription("30 minutes").assertIsNotSelected()
        // Dragged round by the hand, one minute at a time: from 12 to a little past 3.
        rule.onNodeWithContentDescription("0 minutes").performTouchInput {
            down(center)
            val r = 100.dp.toPx(); val middle = center + androidx.compose.ui.geometry.Offset(0f, r)
            for (m in 1..17) { val a = m * Math.PI / 30; moveTo(middle + androidx.compose.ui.geometry.Offset((Math.sin(a) * r).toFloat(), (-Math.cos(a) * r).toFloat())) }
            up()
        }
        idle(); says(6, 17); shot("53-clock-17"); click("Set"); until("6:17 PM", true); click("Save expense"); done("clock") { all().size == 1 }
        assertEquals(LocalDateTime.of(2026, 12, 26, 18, 17), all().single().dateTime)
    }

    @Test fun namesAreAddedCrossedOutAndDragged() {
        seed(); press("Add expense"); until("New expense"); amount("90"); click("Transport")
        type("Who you were with", "Turzo Bhai,"); until("Add another person"); type("Who you were with", "Rafi, Nadia, Tan"); shot("54-names")
        press("Add this person"); type("Who you were with", "Sumaiya"); rule.onNode(hasSetTextAction() and hasContentDescription("Who you were with")).performImeAction(); idle()
        listOf("Turzo Bhai", "Rafi", "Nadia", "Tan", "Sumaiya").forEach { rule.onNodeWithContentDescription("Remove $it").assertExists() }
        press("Remove Tan"); rule.onNodeWithContentDescription("Remove Tan").assertDoesNotExist()
        rule.onNodeWithText("Note").performScrollTo(); idle()
        // Nadia goes before Turzo Bhai, two places to the left or a row up.
        val nadia = box(hasText("Nadia")); val turzo = box(hasText("Turzo Bhai")); shot("55-names-before")
        drag(nadia.center, androidx.compose.ui.geometry.Offset(turzo.left + 4f, turzo.center.y)) { shot("56-names-held") }; shot("57-names-after")
        type("Who you were with", "Karim"); click("Save expense"); done("names") { all().any { it.type == "transport" && it.amount == 9000L && it.kind == null } }
        assertEquals("Nadia, Turzo Bhai, Rafi, Sumaiya, Karim", all().first { it.type == "transport" && it.amount == 9000L && it.kind == null }.person)
        until("Nadia, Turzo Bhai, Rafi, Sumaiya and Karim", true)
    }

    @Test fun suggestedPlacesCanBeCrossedOut() {
        val d = today.toEpochDay()
        runBlocking { listOf("transport" to "Home to office", "transport" to "Uber to Mirpur", "medical" to "Home to office", "medical" to "Napa").forEachIndexed { i, (type, place) -> dao.save(Expense("p$i", d - i, 100, type, null, 1000, place)) } }
        fun offered(text: String) = rule.onAllNodesWithContentDescription("Stop suggesting $text").fetchSemanticsNodes().isNotEmpty()
        fun open(type: String, label: String) { press("Add expense"); until("New expense"); amount("90"); click(type); rule.onNode(hasSetTextAction() and hasText(label)).performScrollTo().performClick(); idle(); rule.mainClock.advanceTimeBy(600); idle() }
        open("Transport", "Route"); assertTrue(offered("Home to office") && offered("Uber to Mirpur") && !offered("Napa")); shot("61-places")
        rule.onNodeWithContentDescription("Stop suggesting Home to office").performClick(); idle(); until("Undo Home to office"); assertFalse(offered("Home to office")); shot("62-place-crossed")
        click("Undo Home to office"); done("undo") { offered("Home to office") && app.settings.now.unsuggestedPlaces.isEmpty() }
        rule.onNodeWithContentDescription("Stop suggesting Home to office").performClick(); done("again") { app.settings.now.unsuggestedPlaces == listOf("transport\thome to office") }
        // The other one can still be tapped, the record keeps its words, and another type keeps its own suggestion.
        rule.onAllNodes(hasText("Uber to Mirpur") and hasClickAction()).onFirst().performClick(); idle(); click("Save expense"); done("saved") { all().any { it.amount == 9000L && it.place == "Uber to Mirpur" } }
        assertEquals("Home to office", runBlocking { dao.get("p0")!!.place })
        open("Medical", "Details"); assertTrue(offered("Home to office") && offered("Napa")); press("Back")
        // Saving the old record changes nothing; writing it in a new one brings it back.
        tab("History"); until("Home to office"); rule.onAllNodes(hasText("Home to office") and hasClickAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); until("Edit expense"); click("Save changes"); done("resaved") { rule.onAllNodesWithText("Edit expense").fetchSemanticsNodes().isEmpty() }
        assertEquals(1, app.settings.now.unsuggestedPlaces.size)
        press("Add expense"); until("New expense"); amount("70"); click("Transport"); type("Route", "home to Office"); click("Save expense"); done("back") { app.settings.now.unsuggestedPlaces.isEmpty() }
    }

    @Test fun yourOwnPhotoOnACard() {
        val file = java.io.File(app.cacheDir, "pick.jpg"); android.graphics.Bitmap.createBitmap(1600, 900, android.graphics.Bitmap.Config.ARGB_8888).also { b -> android.graphics.Canvas(b).apply { drawColor(0xFF3377AA.toInt()); drawCircle(1200f, 300f, 200f, android.graphics.Paint().apply { color = 0xFFFFDD66.toInt() }) } }.let { b -> file.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) } }
        runBlocking { dao.save(Todo("ev", "Beach day", day = today.toEpochDay() + 2, minute = 600, event = true, person = "Rafi, Nadia", place = "Patenga")) }
        fun back() = app.settings.now.cards["ev"]
        press("To-dos"); until("Beach day", true); rule.onAllNodesWithContentDescription("Share the card").onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); until("Use your own photo"); Thread.sleep(500); shot("64-card-plain")
        click("Use your own photo"); val asked = shadowOf(rule.activity).nextStartedActivityForResult; assertNotNull(asked)
        shadowOf(rule.activity).receiveResult(asked.intent, android.app.Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
        done("kept") { back() != null }; until("Colour over the photo"); done("open") { rule.onAllNodesWithText("Part that shows").fetchSemanticsNodes().isNotEmpty() }; Thread.sleep(700); shot("65-card-photo")
        assertEquals(CardBack(back()!!.photo, "RED", null, .4f, .5f), back())
        rule.onNodeWithContentDescription("Colour over the photo", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(1f) }; done("strong") { back()!!.strength == .9f }; until("90%")
        rule.onNodeWithContentDescription("Part that shows", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(1f) }; until("Right"); assertEquals(1f, back()!!.at)
        rule.onNodeWithContentDescription("sea card").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); done("sea") { back()!!.style == "SEA" }; assertEquals("", app.settings.now.card)
        rule.onNodeWithContentDescription("Your own colour").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); until("Use this colour"); rule.onNode(hasSetTextAction() and hasText("Colour code")).performTextReplacement("#7A3FE0"); idle(); click("Use this colour"); done("mixed") { back()!!.color == 0xFF7A3FE0 }
        rule.onNodeWithContentDescription("Colour over the photo", substring = true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(.4f) }; done("thinner") { back()!!.strength < .4f }
        // The preview is the same picture that is sent, whatever the sliders did on the way.
        fun preview(): Int {
            val at = rule.onAllNodesWithContentDescription("Invitation", substring = true).onFirst().fetchSemanticsNode().boundsInRoot
            val file = java.io.File("build/shots/66-card-now.png"); captureScreenRoboImage(file.path); val b = android.graphics.BitmapFactory.decodeFile(file.path)
            return b.getPixel((at.left + at.width * .5f).toInt(), (at.top + at.height * .45f).toInt())
        }
        val own = runBlocking { Invite.photo(app, back()) }!!; val event = runBlocking { dao.todos().first() }.first { it.id == "ev" }
        val sentPicture = Invite.draw(app, event, "", CardStyle.RED, .5f, own); val expected = sentPicture.getPixel(270, (675 * .45f).toInt())
        done("preview") { val c = preview(); listOf(android.graphics.Color.red(c) - android.graphics.Color.red(expected), android.graphics.Color.green(c) - android.graphics.Color.green(expected), android.graphics.Color.blue(c) - android.graphics.Color.blue(expected)).all { kotlin.math.abs(it) < 12 } }; shot("66-card-mixed")
        rule.onNodeWithText("WhatsApp").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); var sent: Intent? = null; done("sent") { sent = sent?.takeIf { it.`package` == "com.whatsapp" } ?: shadowOf(rule.activity).nextStartedActivity; sent?.`package` == "com.whatsapp" }
        @Suppress("DEPRECATION") val shared = app.contentResolver.openInputStream(sent!!.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!)!!.use { android.graphics.BitmapFactory.decodeStream(it) }
        assertEquals(1080 to 1350, shared.width to shared.height); shared.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, java.io.File("build/shots/67-shared.png").outputStream())
        click("Remove"); done("off") { back() == null }; until("Use your own photo")
    }

    @Test fun suggestedNamesCanBeCrossedOut() {
        val d = today.toEpochDay()
        runBlocking { listOf("Uber", "Rafi", "Nadia, Turzo Bhai").forEachIndexed { i, who -> dao.save(Expense("s$i", d - i, 100, "transport", "car", 1000, person = who)) } }
        fun offered(name: String) = rule.onAllNodesWithContentDescription("Stop suggesting $name").fetchSemanticsNodes().isNotEmpty()
        fun field() = rule.onNode(hasSetTextAction() and hasContentDescription("Who you were with"))
        press("Add expense"); until("New expense"); amount("90"); click("Transport"); field().performScrollTo(); rule.onNodeWithText("Who you were with").performTouchInput { down(androidx.compose.ui.geometry.Offset(60f, 40f)); up() }; idle(); rule.mainClock.advanceTimeBy(600); idle(); field().assertIsFocused()
        assertTrue(listOf("Uber", "Rafi", "Nadia", "Turzo Bhai").all(::offered)); shot("58-suggested")
        rule.onNodeWithContentDescription("Stop suggesting Uber").performClick(); idle(); until("Undo Uber"); shot("59-crossed")
        assertFalse(offered("Uber")); assertTrue(offered("Rafi")); assertEquals(listOf("Uber"), app.settings.now.unsuggested)
        // The records keep the name, a slip can be taken back, and the name beside the cross still adds the person.
        assertEquals("Uber", runBlocking { dao.get("s0")!!.person }); click("Undo Uber"); done("undo") { offered("Uber") }; assertTrue(app.settings.now.unsuggested.isEmpty())
        rule.onNodeWithContentDescription("Stop suggesting Nadia").performClick(); idle(); until("Undo Nadia"); shot("60-crossed-middle"); click("Undo Nadia")
        rule.onNodeWithContentDescription("Stop suggesting Uber").performClick(); done("again") { !offered("Uber") }
        rule.onAllNodes(hasText("Rafi") and hasClickAction()).onFirst().performClick(); idle(); rule.onNodeWithContentDescription("Remove Rafi").assertExists()
        click("Save expense"); done("saved") { all().any { it.amount == 9000L } }; assertEquals("Rafi", all().first { it.amount == 9000L }.person)
        // Saving an old record that has the name leaves it out of the suggestions; writing it in somewhere new brings it back.
        tab("History"); until("with Uber", true); click("with Uber", true); until("Edit expense"); click("Save changes"); done("resaved") { rule.onAllNodesWithText("Edit expense").fetchSemanticsNodes().isEmpty() }
        assertEquals(listOf("Uber"), app.settings.now.unsuggested)
        press("Add expense"); until("New expense"); amount("70"); click("Transport"); type("Who you were with", "uber"); click("Save expense"); done("back") { app.settings.now.unsuggested.isEmpty() }
    }

    @Test fun crossingOutThePayerLeavesTheBillWithYou() {
        press("Add expense"); until("New expense"); amount("300"); click("Meal"); type("Who you were with", "Rafi, Nadia,")
        rule.onNodeWithContentDescription("Split this bill").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(); until("Who paid")
        rule.onAllNodes(hasText("Rafi") and hasClickAction()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(); until("You will owe Rafi", true)
        rule.onNodeWithContentDescription("Remove Rafi").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(); until("Your share")
        click("Save expense"); done("payer") { all().size == 1 }
        assertEquals(listOf("Nadia", "", 15000L, 30000L), all().single().let { listOf(it.person, it.payer, it.amount, it.bill) })
    }

    @Test fun peopleAndTypesInYourOwnOrder() {
        seed(); tab("People"); until("Rafi")
        val first = rule.onAllNodes(hasText("expenses", substring = true) and hasClickAction()).fetchSemanticsNodes().sortedWith(compareBy({ it.boundsInRoot.top }, { it.boundsInRoot.left })).take(4)
        fun name(n: androidx.compose.ui.semantics.SemanticsNode) = n.config[SemanticsProperties.Text].map { it.text }.first { it.length > 1 }
        val was = first.map(::name); shot("63-people")
        drag(first[0].boundsInRoot.center, first[3].boundsInRoot.center) { shot("64-person-held") }; shot("65-people-after")
        done("people") { app.settings.now.peopleSort == PeopleSort.MINE }
        assertEquals(listOf(was[1], was[2], was[3], was[0]), app.settings.now.peopleOrder.take(4))
        press("Sort people"); until("My order"); shot("66-people-sort"); click("Name"); done("name") { app.settings.now.peopleSort == PeopleSort.NAME }

    }

    @Test fun typesInYourOwnOrderFromSettings() {
        seed(); press("Settings"); until("Expense types"); click("Expense types"); until("Most used first"); shot("67-types")
        fun at(name: String) = box(hasText(name) and hasClickAction())
        drag(at("Medical").center, at("Transport").center) { shot("68-type-held") }; done("types") { app.settings.now.typeOrder.isNotEmpty() }; shot("69-types-mine")
        val mine = app.settings.now.typeOrder
        assertEquals(Types.pickable.map { it.key }.toSet(), mine.toSet()); assertTrue(mine.indexOf("medical") == mine.indexOf("transport") - 1 || mine.indexOf("medical") == mine.indexOf("transport") + 1)
        // The New expense page shows the first eight of it, and All types the whole.
        press("Back"); press("Back"); press("Add expense"); until("New expense"); shot("58-new-expense-order")
        val eight = mine.take(8).map { Types.of(it).label }
        assertEquals(eight, eight.map { it to at(it) }.sortedWith(compareBy({ (_, b) -> b.top }, { (_, b) -> b.left })).map { it.first })
        press("Back"); press("Settings"); click("Expense types"); click("Most used first"); done("usual") { app.settings.now.typeOrder.isEmpty() }
        click("My order"); done("mine") { app.settings.now.typeOrder.size == Types.pickable.size }
    }

    @Test fun pullingFromTheTopRefreshes() {
        seed(); until("Balance")
        fun pull(name: String) {
            rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(centerX, 900f)) }
            for (i in 1..10) { rule.onRoot().performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 22f)) }; rule.mainClock.advanceTimeBy(32) }; shot("$name-a")
            rule.onNodeWithContentDescription("Pull to refresh").assertExists()
            for (i in 1..16) { rule.onRoot().performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 30f)) }; rule.mainClock.advanceTimeBy(32) }; shot("$name-b")
            rule.onNodeWithContentDescription("Let go to refresh").assertExists()
            rule.mainClock.autoAdvance = false; rule.onRoot().performTouchInput { up() }; rule.mainClock.advanceTimeBy(420); ShadowLooper.runMainLooperToNextTask(); rule.mainClock.advanceTimeBy(48); captureScreenRoboImage("build/shots/$name-c.png")
            rule.onNodeWithContentDescription("Refreshing").assertExists(); rule.mainClock.autoAdvance = true
            rule.waitUntil(12_000) { ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS); rule.onAllNodesWithContentDescription("Refreshing").fetchSemanticsNodes().isEmpty() }
            shot("$name-d"); rule.onAllNodesWithContentDescription("Pull to refresh").assertCountEquals(0)
        }
        pull("70-home"); tab("History"); until("Everything you have spent"); pull("71-history")
        // A form has nothing to refresh.
        press("Add expense"); until("New expense"); rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(centerX, 1500f)); moveBy(androidx.compose.ui.geometry.Offset(0f, 300f)); moveBy(androidx.compose.ui.geometry.Offset(0f, 300f)) }; idle()
        rule.onAllNodesWithContentDescription("refresh", substring = true).assertCountEquals(0)
    }

    @Test fun homeAndHistory() {
        seed(); until("Balance"); shot("10-home")
        rule.onNodeWithText("Latest").performScrollTo(); shot("11-home-lower")
        click("See all"); until("Everything you have spent"); shot("12-history")
        click("All types"); until("Show one type"); shot("13-types-sheet"); click("Medical"); until("Medical"); done("medical") { rule.onAllNodesWithText("Medicine", substring = true).fetchSemanticsNodes().isNotEmpty() }
        click("All dates"); until("All of 2026"); shot("14-dates-sheet"); click("All of 2026"); until("Medical, 2026"); shot("15-filtered")
        val want = all().filter { it.type == "medical" && it.dateTime.year == 2026 }
        rule.onNodeWithText(DaybookViewModel.expenses(want.size)).assertExists(); rule.onNodeWithContentDescription(full(want.sumOf { it.amount })).assertExists()
    }

    @Test fun insights() {
        seed(); until("Balance"); tab("Insights"); until("Where it went"); shot("20-insights")
        rule.onNodeWithText("Where it went").performScrollTo(); rule.onNodeWithText("Total spent").performScrollTo(); shot("21-pie")
        rule.onAllNodesWithText("Meal").onFirst().performClick(); idle(); shot("22-pie-picked")
        rule.onNodeWithText("Paid with").performScrollTo(); shot("23-insights-lower")
        rule.onNode(hasText("Custom") and hasClickAction()).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); until("Custom dates"); shot("24-custom-sheet"); click("Last 14 days"); click("Show these dates"); until("12 to 25 Dec 2026"); shot("25-custom")
        val want = all().filter { it.day > today.toEpochDay() - 14 }
        rule.onNodeWithText(DaybookViewModel.expenses(want.size), substring = true).assertExists()
        click("Year"); until("2026"); shot("26-year")
        val y = all().filter { it.dateTime.year == 2026 }; until(DaybookViewModel.expenses(y.size), true)
        click("Quarter"); until("Oct to Dec 2026"); press("Make a PDF report"); until("Share report"); shot("27-report-sheet")
    }

    @Test fun peopleAndFamily() {
        seed(); until("Balance"); tab("People"); until("You are owed"); shot("30-people")
        click("Rafi"); until("Spent together"); shot("31-person")
        click("Settle up"); until("Save payment"); shot("32-settle"); val before = runBlocking { dao.tabs().first() }.filter { it.person == "Rafi" && it.loanId == null }.sumOf { it.owed }
        click("Save payment"); done("settled") { runBlocking { dao.tabs().first() }.filter { it.person == "Rafi" && it.loanId == null }.sumOf { it.owed } == 0L }; assertNotEquals(0L, before)
        press("Back"); tab("Home"); click("Family"); until("By purpose, all time"); shot("33-family")
    }

    @Test fun tours() {
        seed(); until("Balance"); tab("Tours"); until("Your share of every tour"); shot("40-tours")
        click("Cox's Bazar"); until("Who pays whom"); shot("41-tour"); rule.onNodeWithText("Every cost").performScrollTo(); shot("42-tour-lower")
        press("Back"); press("New tour"); until("Who is going"); type("Where are you going?", "Sylhet"); type("Add people", "Rafi, Nadia"); press("Add these people"); until("Nadia")
        click("Set proportions"); rule.onAllNodes(hasContentDescription("More parts for Me")).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(); until("50%"); shot("43-tour-new")
        click("Create tour"); until("Common cost"); click("Common cost"); until("New tour cost"); amount("1000"); click("Rafi"); until("৳500"); shot("44-tour-cost"); click("Save cost")
        until("You pay Rafi"); click("Personal cost"); until("Whose cost is it?"); amount("300"); rule.onAllNodes(hasText("Nadia") and hasClickAction()).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(); until("Nadia will owe you for this."); click("Save cost")
        done("mirror") { all().any { it.title() == "Tour, Sylhet" } }
        assertEquals(50000L, all().single { it.title() == "Tour, Sylhet" }.amount)
        val sylhet = runBlocking { dao.tours().first() }.single { it.name == "Sylhet" }
        assertEquals(mapOf("Nadia" to 30000L + 25000L - 0L), runBlocking { dao.shares("tour-${sylhet.id}") }.filter { it.owed > 0 }.associate { it.person to it.owed }.ifEmpty { mapOf("Nadia" to 55000L) })
        until("Who pays whom"); shot("45-sylhet")
        // The record in your own history opens the tour.
        press("Back"); tab("History"); until("Tour, Sylhet"); click("Tour, Sylhet"); until("Who pays whom")
    }

    @Test fun moneyPages() {
        seed(); until("Balance"); rule.onAllNodes(hasClickAction() and hasText("Balance")).onFirst().performClick(); until("How it adds up"); shot("50-balance")
        click("Set my real balance"); until("What do you have now?"); amount("50000", "Your money right now"); click("Set balance"); until("Balance"); done("balance") { rule.onAllNodesWithContentDescription(full(5000000)).fetchSemanticsNodes().isNotEmpty() }
        press("Back"); click("Budgets"); until("By type"); shot("51-budgets"); press("Back")
        click("Loans"); until("Still to come back to you"); shot("52-loans"); click("Tanvir"); until("Lent to Tanvir"); click("Tanvir paid me back"); until("Save repayment"); amount("99999"); click("Save repayment"); until("That is more than", true); amount("10000"); click("Save repayment"); until("Repaid in full"); shot("53-loan"); press("Back")
        press("Add a loan"); until("New loan"); click("Save loan"); until("Write the name"); amount("2500"); type("Lent to", "Sumaiya"); click("Save loan"); until("Sumaiya"); press("Back")
        click("Savings goals"); until("New phone"); shot("54-goals"); click("New phone"); until("Add money"); shot("55-goal"); click("Add money"); until("Put money aside"); amount("1000"); click("Save"); done("goal") { runBlocking { dao.potEntries().first() }.any { it.amount == 100000L } }; press("Back"); press("Back")
        click("Investments"); until("Worth now"); shot("56-investments"); click("DSE shares"); until("Update what it is worth"); click("Update what it is worth"); until("What is it worth today?"); amount("61000", "Worth today"); click("Save"); until("Up ৳11,000, 22%"); shot("57-investment")
    }

    @Test fun todosEventsAndCards() {
        seed(); until("Balance"); press("To-dos"); until("Earlier"); shot("60-todos")
        click("To-do"); until("New to-do"); type("What needs doing?", "Pay rent"); click("Tomorrow"); rule.onNodeWithContentDescription("Remind me").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); until("9:00 AM"); click("Monthly"); shot("61-todo-new"); click("Save to-do")
        done("todo") { runBlocking { dao.todos().first() }.any { it.title == "Pay rent" && it.day == today.toEpochDay() + 1 && it.minute == 540 && it.repeat == "monthly" } }
        done("alarm") { shadowOf(app.getSystemService(android.app.AlarmManager::class.java)).nextScheduledAlarm != null }
        rule.onAllNodes(hasContentDescription("Not done")).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); done("ticked") { runBlocking { dao.todos().first() }.any { it.done != null } }
        click("Event"); until("New event"); type("What is it?", "Lunch"); type("Who with", "Rafi"); type("Where", "Star Kabab"); shot("62-event-new"); click("Save and make the card"); until("Share the card"); type("Your name on the card", "Adnan"); done("card") { rule.onAllNodesWithContentDescription("Invitation", substring = true).fetchSemanticsNodes().isNotEmpty() }; Thread.sleep(800); shot("63-card")
        rule.onNodeWithContentDescription("night card").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); rule.onNodeWithText("Email").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        var sent: Intent? = null
        done("sent") { sent = sent?.takeIf { it.selector != null } ?: shadowOf(rule.activity).nextStartedActivity; sent?.selector != null }
        val i = sent!!; assertEquals("mailto", i.selector!!.data!!.scheme); assertNull(i.type); assertEquals("Invitation: Lunch", i.getStringExtra(Intent.EXTRA_SUBJECT)); assertTrue(i.getStringExtra(Intent.EXTRA_TEXT)!!.contains("2:00 PM"))
        @Suppress("DEPRECATION") val bytes = app.contentResolver.openInputStream(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!)!!.use { it.readBytes() }; assertTrue(bytes.size > 20_000)
        rule.onNodeWithText("WhatsApp").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); sent = null; done("whatsapp") { sent = sent ?: shadowOf(rule.activity).nextStartedActivity; sent != null }
        assertEquals("com.whatsapp", sent!!.`package`); assertEquals("image/png", sent!!.type)
    }

    @Test fun settingsTypesAndLooks() {
        seed(); until("Balance"); press("Settings"); until("Developed by Adnan"); shot("70-settings"); rule.onNodeWithText("Developed by Adnan").performScrollTo(); shot("70b-about"); rule.onNodeWithText("Look").performScrollTo()
        click("Expense types"); until("No types of your own"); shot("71a-types"); rule.onAllNodesWithContentDescription("Close").onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); done("closed") { !app.settings.now.typesNote }; idle(); rule.onNodeWithText("No types of your own").assertDoesNotExist(); shot("71b-types-closed"); app.settings.set { it.copy(typesNote = true) }; until("No types of your own"); click("New type"); until("Name"); type("Name", "Pet care"); shot("71-new-type"); click("Add type"); done("type") { Types.custom.any { it.label == "Pet care" } }; press("Back")
        click("Backup and restore"); until("Email a backup"); until("2,", substring = true); shot("72-backup"); type("Your email", "me@example.com"); click("Email a backup")
        var sent: Intent? = null; done("backup") { sent = sent ?: shadowOf(rule.activity).nextStartedActivity; sent != null }; assertEquals("me@example.com", sent!!.getStringArrayExtra(Intent.EXTRA_EMAIL)!![0]); press("Back")
        click("Dark"); shot("73-dark-settings"); press("Back"); shot("74-dark-home"); tab("Insights"); shot("75-dark-insights"); up(700f); shot("76-dark-pie"); tab("People"); shot("77-dark-people"); press("Add expense"); until("New expense"); shot("78-dark-entry")
        app.settings.set { it.copy(look = Look.LIGHT) }
    }

    @Test fun yourOwnTypesAndChoices() {
        until("Welcome to Daybook"); press("Add expense"); until("New expense"); amount("900"); click("New type"); until("Name"); type("Name", "Pet care"); press("paw"); press("Any colour"); until("Colour code")
        shot("a1-type-colour"); rule.onNode(hasSetTextAction() and hasText("Colour code")).performTextReplacement("#7A5CFF"); idle(); click("Use this colour"); until("Add type"); rule.onNode(hasSetTextAction() and hasText("Name")).assertTextContains("Pet care", substring = true); shot("a2-type"); click("Add type")
        until("Which kind"); click("Add your own"); until("Name of the choice"); shot("a3-choice"); type("Name of the choice", "Vet"); click("Add"); until("Vet"); type("What it was for", "Miu's vaccine"); shot("a4-entry"); click("Save expense"); done("own type") { all().size == 1 }
        val e = all().single(); assertEquals("own/Vet", e.kind); assertEquals("Vet, Miu's vaccine", e.title()); assertEquals(0xFF7A5CFF, Types.of(e.type).color); assertEquals("Pet care", Types.of(e.type).label)
        // A choice of your own inside a built in type, offered again the next time.
        press("Add expense"); until("New expense"); amount("120"); click("Transport"); until("How you travelled"); click("Metro rail"); shot("a7-transport"); click("Add your own"); type("Name of the choice", "Boat"); click("Add"); type("Route", "Sadarghat"); click("Save expense"); done("boat") { all().size == 2 }
        press("Add expense"); until("New expense"); click("Transport"); until("Boat"); click("Add your own"); type("Name of the choice", "bus"); click("Add"); amount("30"); click("Save expense"); done("bus") { all().size == 3 }; assertEquals(1, all().count { it.kind == "bus" })
        tab("History"); until("Boat, Sadarghat"); shot("a5-history"); rule.onNode(hasSetTextAction()).performTextInput("boat"); until("1 expense"); tab("Insights"); until("Pet care"); up(900f); shot("a6-insights")
        val back = Csv.read(Csv.write(all(), Currency.BDT)); assertEquals(setOf("own/Vet", "own/Boat", "bus"), back.expenses.map { it.kind }.toSet())
    }

    @Test fun pinnedReminders() {
        val center = app.getSystemService(android.app.NotificationManager::class.java)
        // The phone would deliver these; here they go straight to the receiver.
        fun fire(i: android.app.PendingIntent) = ReminderReceiver().onReceive(app, shadowOf(i).savedIntent)
        fun pins() = center.activeNotifications.filter { it.tag == "pin" }
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        seed(); until("Balance"); press("To-dos"); until("Earlier"); rule.onNodeWithContentDescription("Pin Call the landlord").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(); done("pin") { pins().size == 1 }
        val n = pins().single().notification
        assertEquals("Call the landlord", n.extras.getString("android.title")); assertTrue(n.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0); assertEquals(listOf("Done", "Unpin"), n.actions.map { it.title.toString() })
        rule.onNodeWithText("Call the landlord").performScrollTo(); shot("b1-pinned")
        // Swiped away: it comes back.
        center.cancel("pin", "td3".hashCode()); assertEquals(0, pins().size); fire(n.deleteIntent); done("back again") { pins().size == 1 }
        // Pinned while writing it, then finished from the notification.
        click("To-do"); until("New to-do"); type("What needs doing?", "Submit the visa form"); rule.onNodeWithContentDescription("Pin to lock screen and notifications").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); idle(); shot("b2-pin-form"); click("Save to-do"); done("two") { pins().size == 2 }
        val visa = pins().first { it.notification.extras.getString("android.title") == "Submit the visa form" }.notification; fire(visa.actions[0].actionIntent); done("done") { pins().size == 1 }; assertTrue(runBlocking { dao.todos().first() }.first { it.title == "Submit the visa form" }.done != null)
        press("Back"); until("To do today")
        for ((name, views, h) in listOf(Triple("w1-todos", runBlocking { TodoWidget.views(app) }, 250), Triple("w2-today", runBlocking { TodayWidget.views(app) }, 72), Triple("w3-today", runBlocking { TodayWidget.views(app) }, 130))) {
            val d = app.resources.displayMetrics.density; val w = (330 * d).toInt(); val box = android.widget.FrameLayout(rule.activity); val v = views.apply(rule.activity, box)
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec((h * d).toInt(), android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, (h * d).toInt())
            val b = android.graphics.Bitmap.createBitmap(w, (h * d).toInt(), android.graphics.Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b)); java.io.File("build/shots/$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        fire(n.actions[1].actionIntent); done("unpinned") { pins().isEmpty() }; assertFalse(runBlocking { dao.todo("td3") }!!.pinned)
    }

    @Test fun everyColour() {
        seed(); until("Balance"); press("Settings"); until("Colour"); press("Blue"); done("blue") { app.settings.now.theme == Tone.BLUE.color }; shot("90-blue-settings"); press("Back"); shot("91-blue-home")
        press("Add expense"); until("New expense"); click("Meal"); shot("92-blue-entry"); press("Back"); app.settings.set { it.copy(theme = Tone.GREEN.color) }; tab("Insights"); shot("93-green-insights")
        app.settings.set { it.copy(theme = Tone.PURPLE.color, look = Look.DARK) }; tab("People"); shot("94-purple-dark-people"); app.settings.set { it.copy(look = Look.LIGHT, theme = Tone.GOLD.color) }; tab("Tours"); shot("95-gold-tours")
        app.settings.set { it.copy(theme = Tone.TEAL.color) }; tab("Home"); shot("96-teal"); app.settings.set { it.copy(theme = Tone.PINK.color) }; shot("97-pink"); app.settings.set { it.copy(theme = Tone.ORANGE.color) }; shot("98-orange"); app.settings.set { it.copy(theme = Tone.GRAPHITE.color) }; shot("99-graphite")
        press("Settings"); press("Your own colour"); until("Use this colour"); shot("9a-mixer"); rule.onNode(hasSetTextAction() and hasText("Colour code")).performTextReplacement("#ffe600"); idle(); shot("9b-mixer-yellow"); click("Use this colour")
        done("own") { app.settings.now.theme == 0xFFFFE600 }; press("Back"); shot("9c-yellow-home")
    }

    @Test fun textReadsOnEveryColour() {
        val seeds = Tone.entries.map { it.color } + listOf(0xFFFFFFFF, 0xFF000000, 0xFFFFE600, 0xFF00FF66, 0xFF00E5FF, 0xFFFF00FF, 0xFFB5E61D, 0xFF808080, 0xFF0000FF)
        val white = androidx.compose.ui.graphics.Color.White
        for (seed in seeds) for (dark in listOf(false, true)) {
            val p = paletteFor(seed, dark); val name = "%06X dark=$dark".format(seed and 0xFFFFFF)
            fun atLeast(what: String, a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color, r: Float) = contrast(a, b).let { assertTrue("$name $what $it", it >= r) }
            atLeast("accent on card", p.accent, if (dark) p.sheet else white, 4.5f); atLeast("button", white, p.actionEnd, 4.5f); atLeast("button top", white, p.actionTop, 3.8f); atLeast("title", white, p.heroDeep, 7f); atLeast("middle", white, p.heroMid, 5f); atLeast("bright", white, p.heroBright, 3.8f)
        }
    }

    @Test @Config(sdk = [28], qualifiers = "w320dp-h600dp-xhdpi", fontScale = 1.3f) fun smallOldPhoneWithLargeText() {
        seed(); until("Balance"); shot("80-small-home"); tab("Insights").also { }; shot("81-small-insights"); press("Add expense"); until("New expense"); shot("82-small-entry"); press("Back"); tab("Tours"); click("Cox's Bazar"); shot("83-small-tour")
    }

    private fun newThings(name: String) {
        seed(); tab("People"); until("Rafi"); shot("$name-people")
        tab("Home"); press("Settings"); click("Expense types"); until("Most used first"); shot("$name-types"); press("Back"); press("Back")
        java.io.File(app.cacheDir, "wide.jpg").also { f -> android.graphics.Bitmap.createBitmap(1600, 900, android.graphics.Bitmap.Config.ARGB_8888).also { b -> b.eraseColor(0xFFE8B070.toInt()) }.let { b -> f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) } } }.let { f ->
            val photo = runBlocking { Photos.keep(app, Uri.fromFile(f), Photos.CARD_SIDE) }!!; val e = Todo("evc", "Coffee with the team", day = today.toEpochDay(), minute = 1020, event = true, person = "Rafi"); runBlocking { dao.save(e) }
            app.settings.set { it.copy(cards = mapOf("evc" to CardBack(photo, "DUSK"))) }; press("To-dos"); until("Coffee with the team", true); rule.onAllNodesWithContentDescription("Share the card").onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); until("Colour over the photo"); repeat(8) { Thread.sleep(100); idle() }; shot("$name-card"); press("Back"); press("Back")
        }
        press("Add expense"); until("New expense"); amount("50"); type("Who you were with", "Turzo Bhai, Rafi, Abdullah Al Mahmud Chowdhury Rahman, Nadia, Su"); shot("$name-names")
        rule.onAllNodesWithText("Change").onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); until("Next"); click("Next"); until("Choose the hour"); shot("$name-hour"); rule.onNodeWithContentDescription("Minute, 24").performClick(); shot("$name-minute")
        click("Cancel"); rule.onNode(hasSetTextAction() and hasContentDescription("Who you were with")).performScrollTo().performTextClearance(); rule.mainClock.advanceTimeBy(600); idle(); shot("$name-suggested")
    }
    @Test @Config(sdk = [28], qualifiers = "w320dp-h600dp-xhdpi", fontScale = 1.3f) fun newThingsOnASmallPhone() = newThings("90-small")
    @Test fun newThingsInTheDark() { app.settings.set { it.copy(look = Look.DARK, theme = Tone.TEAL.color) }; newThings("91-dark") }

    @Test fun manyRecordsStayQuick() {
        runBlocking { (0 until 50_000).map { Expense("m$it", today.toEpochDay() - it / 11, it % 80_000, "meal", "lunch", 100L * (it % 700 + 1), "Place ${it % 90}", "Rafi", "", it.toLong()) }.chunked(1000).forEach { dao.addMissing(it) } }
        val t = System.nanoTime(); until("Latest"); val home = (System.nanoTime() - t) / 1_000_000
        val h = System.nanoTime(); tab("History"); until("50,000 expenses"); println("PERF home=${home}ms history=${(System.nanoTime() - h) / 1_000_000}ms")
    }
}
