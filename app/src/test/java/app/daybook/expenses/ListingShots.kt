package app.daybook.expenses

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import app.daybook.expenses.data.*
import app.daybook.expenses.logic.*
import app.daybook.expenses.phone.CardStyle
import app.daybook.expenses.phone.Invite
import app.daybook.expenses.phone.Photos
import app.daybook.expenses.phone.Reminders
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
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
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.random.Random

/** The app screens used in the store listing, with made-up records. Runs only when LISTING is set, with LISTING_PHOTO as the path of a picture for the card. */
@OptIn(ExperimentalRoborazziApi::class, ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class ListingShots {
    private val app get() = ApplicationProvider.getApplicationContext<DaybookApp>()
    private val dao get() = app.database.dao()
    private val today = LocalDate.of(2027, 1, 21)
    private val rule = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() { assumeTrue(System.getenv("LISTING") != null); Now.source = { LocalDateTime.of(2027, 1, 21, 20, 10) } }
    }).around(rule)

    private fun idle() { ShadowLooper.idleMainLooper(); rule.waitForIdle() }
    private fun settle() { repeat(4) { Thread.sleep(150); rule.mainClock.advanceTimeBy(700); idle() } }
    private fun shot(name: String) { settle(); captureScreenRoboImage("build/listing/$name.png") }
    private fun until(text: String) = rule.waitUntil(12_000) { ShadowLooper.idleMainLooper(); rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(m: SemanticsMatcher) { rule.onAllNodes(m and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle() }
    private fun up(by: Float) { rule.onRoot().performTouchInput { swipeUp(startY = 1900f, endY = 1900f - by, durationMillis = 1500) }; settle() }

    private fun seed() = runBlocking {
        val r = Random(11); var n = 0
        fun day(back: Int) = today.toEpochDay() - back
        suspend fun add(back: Int, h: Int, m: Int, type: String, kind: String?, taka: Int, place: String = "", person: String = "", method: String = "cash") =
            dao.save(Expense("l${n++}", day(back), LocalTime.of(h, m).toSecondOfDay(), type, kind, taka * 100L, place, person, "", n.toLong(), method = method))
        for (b in 0..95) {
            if (r.nextDouble() < .8) add(b, 9, r.nextInt(5, 50), "transport", listOf("metro", "rickshaw", "bus").random(r), r.nextInt(4, 11) * 10, "Home to office", method = "bkash")
            if (r.nextDouble() < .75 ) add(b, 13, r.nextInt(5, 50), "meal", "lunch", r.nextInt(16, 42) * 10, listOf("Office canteen", "Green Kitchen", "Lake Cafe").random(r), listOf("Rafi", "", "Nadia", "Rafi, Tanvir").random(r), listOf("cash", "bkash", "card").random(r))
            if (r.nextDouble() < .35 ) add(b, 17, r.nextInt(5, 50), "meal", "snacks", r.nextInt(6, 24) * 10, "Tea stall", listOf("Sumaiya", "Tanvir", "").random(r))
            if (r.nextDouble() < .16 ) add(b, 19, r.nextInt(5, 50), "hangout", null, r.nextInt(30, 95) * 10, listOf("Lake Cafe", "Rooftop garden").random(r), listOf("Nadia, Rafi", "Tanvir", "Sumaiya").random(r), "card")
            if (b % 7 == 2) add(b, 18, 20, "groceries", null, r.nextInt(140, 260) * 10, "Rice, fish, vegetables")
        }
        add(0, 17, 40, "purchase", null, 890, "Phone cover", "", "card")
        for (k in 0..2) { add(20 + 30 * k, 11, 0, "home", "rent", 14000, "Rent", method = "bank"); add(16 + 30 * k, 12, 0, "bills", "internet", 1000, "", method = "bkash"); add(15 + 30 * k, 12, 5, "bills", "electricity", 1450 + 130 * k, "", method = "bkash"); add(12 + 30 * k, 20, 0, "family", "famhousehold", 6000, "", "Mother", "bkash") }
        add(6, 16, 0, "medical", "medtest", 1800, "Blood test"); add(9, 15, 0, "education", "course", 4500, "Design course", method = "card"); add(4, 19, 10, "purchase", null, 2350, "Winter jacket", method = "card"); add(11, 18, 0, "gift", "giftbirthday", 1500, "Books", "Sumaiya"); add(13, 18, 0, "family", "fameducation", 3200, "Exam fee", "Shuvo", "bkash"); add(43, 18, 0, "family", "fameducation", 2400, "Books", "Shuvo", "bkash"); add(2, 20, 0, "subscription", null, 450, "Music")
        for (m in 0..3) dao.save(Income("in$m", today.withDayOfMonth(1).minusMonths(m.toLong()).toEpochDay(), 36000, "salary", 6800000, "Office", "bank"))
        dao.save(Income("fr", day(8), 60000, "freelance", 1200000, "Logo design", "bkash"))
        app.settings.set { it.copy(opening = 5200000, openingSet = true, name = "Adnan") }
        listOf(Budget("", 7800000), Budget("meal", 1200000), Budget("transport", 300000)).forEach { dao.save(it) }
        dao.save(TabEntry("a1", "Rafi", "share", 64000, day(1), 1, note = "Lunch at Green Kitchen")); dao.save(TabEntry("a2", "Nadia", "share", -35000, day(3), 1, note = "Snacks")); dao.save(TabEntry("a3", "Tanvir", "loan", 500000, day(24), 1, due = today.toEpochDay() + 9)); 
        dao.save(Pot("g1", "goal", "New phone", target = 4000000, due = today.plusMonths(4).toEpochDay()), listOf(PotEntry("ge1", "g1", "in", 1800000, day(30), 1)))
        dao.save(Todo("t1", "Pay the internet bill", day = today.toEpochDay(), minute = 18 * 60, repeat = "monthly")); dao.save(Todo("t2", "Submit the visa form", "Take two photos", today.toEpochDay() + 1, 10 * 60, pinned = true)); dao.save(Todo("t3", "Call the landlord", day = today.toEpochDay() + 3, minute = 600)); dao.save(Todo("t4", "Renew library card", day = today.toEpochDay() + 5))
        dao.save(event)
        val m = listOf(TourMember("m0", "tr", "Me", 1, true, 0), TourMember("m1", "tr", "Rafi", 1, false, 1), TourMember("m2", "tr", "Nadia", 1, false, 2), TourMember("m3", "tr", "Tanvir", 1, false, 3))
        val d = LocalDate.of(2027, 1, 14).toEpochDay()
        dao.save(Tour("tr", "Sea beach trip", d, d + 3), m)
        listOf(
            TourExpense("x1", "tr", "common", "Hotel", "stay", 1600000, "m0", day = d, second = 1), TourExpense("x2", "tr", "common", "Bus tickets", "transport", 720000, "m1", day = d, second = 2), TourExpense("x3", "tr", "common", "Seafood dinner", "food", 360000, "m2", day = d + 1, second = 3),
            TourExpense("x4", "tr", "personal", "Shell lamp", "shopping", 65000, "m0", "m2", day = d + 2, second = 4), TourExpense("x5", "tr", "personal", "Surf lesson", "tickets", 120000, "m3", "m3", day = d + 2, second = 5),
        ).forEach { dao.save(it) }
        val (spent, tabs) = TourView(dao.tour("tr")!!, dao.membersOf("tr"), dao.expensesOf("tr")).mirror(); dao.mirror("tr", spent, tabs)
    }
    private val event get() = Todo("ev", "Dinner by the lake", "Wear something warm", LocalDate.of(2027, 1, 22).toEpochDay(), 19 * 60 + 30, event = true, person = "Rafi", place = "Lake Cafe", until = 21 * 60 + 30, before = 60)

    @Test fun capture() {
        File("build/listing").mkdirs()
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val top = (16 * app.resources.displayMetrics.density).toInt()
        rule.runOnUiThread {
            val decor = rule.activity.window.decorView
            val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, top, 0, 0)).setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, top / 2)).build()
            ViewCompat.dispatchApplyWindowInsets(decor, insets)
        }
        seed(); until("Balance"); shot("home-red")
        for (t in Tone.entries) { app.settings.set { it.copy(theme = t.color) }; shot("home-" + t.name.lowercase()) }
        app.settings.set { it.copy(theme = Tone.RED.color) }
        tap(hasContentDescription("Add expense")); until("New expense"); rule.onNode(hasSetTextAction() and hasContentDescription("Amount")).performTextReplacement("320"); tap(hasText("Meal")); shot("entry")
        rule.onNode(hasSetTextAction() and hasText("Where you ate")).performScrollTo().performTextInput("Lake Cafe")
        rule.onNode(hasSetTextAction() and hasContentDescription("Who you were with")).performScrollTo().performTextInput("Rafi, Nadia,"); shot("entry-people")
        tap(hasContentDescription("Back")); tap(hasText("People")); until("You are owed"); shot("people")
        tap(hasText("Insights")); until("Where it went"); shot("insights"); app.settings.set { it.copy(look = Look.DARK) }; shot("insights-dark"); up(930f); shot("pie-dark"); app.settings.set { it.copy(look = Look.LIGHT) }; shot("pie")
        app.settings.set { it.copy(theme = Tone.TEAL.color) }; tap(hasText("Tours")); until("Sea beach trip"); tap(hasText("Sea beach trip")); until("Who pays whom"); shot("tour-teal"); tap(hasContentDescription("Back"))
        app.settings.set { it.copy(theme = Tone.BLUE.color) }; tap(hasText("Home")); tap(hasContentDescription("To-dos", substring = true)); until("Next 7 days"); shot("todos-blue"); up(760f); shot("todos-blue-lower")
        app.settings.set { it.copy(theme = Tone.RED.color) }; tap(hasContentDescription("Back")); tap(hasText("History")); shot("history")
        // The card with a picture of your own, from LISTING_PHOTO.
        System.getenv("LISTING_PHOTO")?.let { path ->
            val back = CardBack(runBlocking { Photos.keep(app, android.net.Uri.fromFile(File(path)), Photos.CARD_SIDE) }!!, "DUSK", strength = .28f, at = .78f)
            app.settings.set { it.copy(cards = mapOf("ev" to back)) }
            tap(hasText("Home")); tap(hasContentDescription("To-dos", substring = true)); until("Next 7 days"); tap(hasContentDescription("Share the card")); until("Colour over the photo"); shot("card-page"); shot("card-page")
            File("build/listing/card-photo.png").outputStream().use { o -> Invite.draw(app, event, "Adnan", CardStyle.RED, own = runBlocking { Invite.photo(app, back) }).compress(Bitmap.CompressFormat.PNG, 100, o) }
        }
        for (s in CardStyle.entries) File("build/listing/card-${s.name.lowercase()}.png").outputStream().use { o -> Invite.draw(app, event, "Adnan", s).compress(Bitmap.CompressFormat.PNG, 100, o) }
        // The real notification, drawn by Android's own template.
        runBlocking { Reminders.showPins(app) }
        val n: Notification = app.getSystemService(android.app.NotificationManager::class.java).activeNotifications.first { it.tag == "pin" }.notification
        val v = Notification.Builder.recoverBuilder(rule.activity, n).createBigContentView().apply(rule.activity, FrameLayout(rule.activity))
        val w = (364 * app.resources.displayMetrics.density).toInt(); v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED); v.layout(0, 0, w, v.measuredHeight)
        val b = Bitmap.createBitmap(w, v.measuredHeight, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("build/listing/notification.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
