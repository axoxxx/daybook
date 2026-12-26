package app.daybook.expenses

import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.daybook.expenses.backup.Backup
import app.daybook.expenses.data.*
import app.daybook.expenses.logic.*
import app.daybook.expenses.phone.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StorageTest {
    private val app get() = ApplicationProvider.getApplicationContext<DaybookApp>()
    private val dao get() = app.database.dao()

    /** FileProvider remembers folders across tests, but every test runs in a new one. */
    @org.junit.Before fun forgetFolders() { androidx.core.content.FileProvider::class.java.declaredFields.filter { java.util.Map::class.java.isAssignableFrom(it.type) }.forEach { it.isAccessible = true; (it.get(null) as MutableMap<*, *>).clear() } }

    /** Builds a database exactly as [version] made it, from the schema that version exported. */
    private fun old(version: Int, fill: (SQLiteDatabase) -> Unit): DaybookDatabase {
        val file = app.getDatabasePath("old.db").apply { parentFile!!.mkdirs() }
        val schema = JSONObject(File("schemas/app.daybook.expenses.data.DaybookDatabase/$version.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val all = schema.getJSONArray("entities")
            for (n in 0 until all.length()) {
                val e = all.getJSONObject(n); val table = e.getString("tableName")
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                val ix = e.optJSONArray("indices") ?: continue
                for (i in 0 until ix.length()) db.execSQL(ix.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries"); for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            fill(db)
            db.version = version
        }
        return androidx.room.Room.databaseBuilder(app, DaybookDatabase::class.java, "old.db").build()
    }

    private fun version1(rows: Int) = old(1) { db ->
        for (i in 0 until rows) db.execSQL("INSERT INTO expense (id, day, second, type, kind, amount, place, person, note, created) VALUES ('v$i', ${20800 + i}, 3600, 'outing', NULL, ${100 * (i + 1)}, 'Sonargaon', 'Rafi, Nadia', 'note', $i)")
    }

    /** Phones already hold this version. A change to a table needs a new number and an upgrade, not a new shape for this one. */
    @Test fun theDatabaseIsStillTheOneOnYourPhone() {
        app.database.openHelper.readableDatabase.query("SELECT identity_hash FROM room_master_table").use { it.moveToFirst(); assertEquals("56fd865f7ef27beb858c7dded9a2aebb", it.getString(0)) }
        assertEquals(2, app.database.openHelper.readableDatabase.version)
    }

    @Test fun versionOneRecordsComeAcross() = runBlocking {
        val dao = version1(40).dao()
        val all = dao.everything()
        assertEquals(40, all.size)
        assertEquals(Expense("v0", 20800, 3600, "outing", null, 100, "Sonargaon", "Rafi, Nadia", "note", 0), all[0])
        assertEquals("Outing, Sonargaon", all[0].title())
        dao.save(Income(day = 1, second = 1, source = "salary", amount = 5)); assertEquals(5L, dao.flows().first().income)
        assertEquals(2, peopleList(dao.slices(0, 99999).first(), dao.tabs().first(), PeopleSort.SPENT).size)
    }

    private suspend fun fill() {
        val today = LocalDate.of(2026, 12, 25)
        Sample.make(today.minusDays(40), today).forEach { dao.save(it) }
        File(app.backup.photos, "0a-1b.jpg").writeBytes(ByteArray(5000) { (it * 31).toByte() })
        dao.save(Expense("split", today.toEpochDay(), 5, "meal", "dinner", 40000, person = "Rafi, Nadia", bill = 120000, photo = "0a-1b.jpg", method = "bkash"), listOf(TabEntry("t1", "Rafi", "share", 40000, 1, 1, expenseId = "split"), TabEntry("t2", "Nadia", "share", 40000, 1, 1, expenseId = "split")))
        dao.save(Income("i1", 1, 1, "salary", 9000000, "Office", "bank", "বেতন"))
        dao.save(TabEntry("l1", "Tanvir", "loan", 500000, 1, 1, due = 9)); dao.save(TabEntry("r1", "Tanvir", "settle", -100000, 2, 1, loanId = "l1"))
        dao.save(Pot("p1", "goal", "Phone", target = 100), listOf(PotEntry("e1", "p1", "in", 50, 1, 1)))
        dao.save(Budget("", 5)); dao.save(CustomType("own-1", "Pet care", "paw", 0xFF1F9D55)); dao.save(Todo("td", "Rent", day = 5, minute = 60, repeat = "monthly", event = true, person = "Rafi", until = 90))
        val m = listOf(TourMember("m0", "tour1", "Me", 2, true, 0), TourMember("m1", "tour1", "Rafi", 1, false, 1))
        dao.save(Tour("tour1", "Sylhet", 5), m); dao.save(TourExpense("x1", "tour1", "common", "Hotel", "stay", 300, "m0", day = 5, second = 1))
    }

    private fun dump() = DaybookDatabase.TABLES.associateWith { t -> app.database.openHelper.readableDatabase.query("SELECT * FROM $t ORDER BY 1").use { c -> buildList { while (c.moveToNext()) add((0 until c.columnCount).map { c.getString(it) }) } } }

    @Test fun oneBackupHoldsEverythingAndPutsItBack() = runBlocking {
        fill()
        app.settings.set { it.copy(email = "me@example.com", opening = 700, openingSet = true, currency = Currency.INR, peopleSort = PeopleSort.MINE, peopleOrder = listOf("Nadia", "Rafi"), unsuggested = listOf("Uber"), unsuggestedPlaces = listOf("meal\tcanteen", "gift\tbooks"), typeOrder = listOf("meal", "own-1")) }
        val before = dump()
        val made = app.backup.make()!!
        val copy = File(app.cacheDir, "kept.zip").also { made.file.copyTo(it) }
        val names = java.util.zip.ZipFile(copy).use { z -> z.entries().toList().map { it.name } }
        assertEquals(listOf("daybook.json", "expenses.csv", "photos/0a-1b.jpg"), names)

        // A new phone: nothing in it.
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.database.clearAllTables() }; File(app.backup.photos, "0a-1b.jpg").delete()
        app.settings.set { SettingsState() }
        assertTrue(dump().values.all { it.isEmpty() })
        val r = app.backup.restore(Uri.fromFile(copy))
        assertEquals(before, dump()); assertEquals(before.values.sumOf { it.size }, r.added)
        assertEquals(5000L, File(app.backup.photos, "0a-1b.jpg").length())
        assertEquals(700L, app.settings.now.opening); assertEquals(Currency.INR, app.settings.now.currency); assertEquals("me@example.com", app.settings.now.email)
        assertEquals(listOf(PeopleSort.MINE, listOf("Nadia", "Rafi"), listOf("meal", "own-1"), "Uber", "meal\tcanteen", "gift\tbooks"), app.settings.now.let { listOf(it.peopleSort, it.peopleOrder, it.typeOrder) + it.unsuggested + it.unsuggestedPlaces })
        // Again: nothing doubles, and a change made since stays.
        dao.save(Budget("", 77)); val again = app.backup.restore(Uri.fromFile(copy))
        assertEquals(0, again.added); assertEquals(77L, dao.budgets().first().single().amount)
        // The table watchers noticed the rows put in behind Room's back.
        assertEquals(before.getValue("expense").size, dao.allDayTotals().first().sumOf { it.count })
    }

    @Test fun versionOneBackupsStillRestore() = runBlocking {
        val old = File(app.cacheDir, "daybook-2026-12-25.csv").apply { writeText("\uFEFFDate,Time,Type,Kind,Amount,Currency,Place,With,Note,Recorded,Id\r\n2026-12-25,20:22:36,Transport,Rickshaw,80,BDT,,,,2026-12-25T14:22:36.146Z,ee20\r\n2026-12-24,10:00:00,Town outing,,500,BDT,Sonargaon,Rafi,,2026-12-25T14:22:36.146Z,ee21\r\n") }
        assertEquals(2, app.backup.restore(Uri.fromFile(old)).added)
        assertEquals("rickshaw", dao.get("ee20")!!.kind); assertEquals("outing", dao.get("ee21")!!.type)
        try { app.backup.restore(Uri.fromFile(File(app.cacheDir, "x.txt").apply { writeText("hello") })); fail() } catch (_: Backup.NotABackup) { }
    }

    @Test fun deletingASplitExpenseClearsWhatWasOwed() = runBlocking {
        fill()
        assertEquals(2, dao.shares("split").size); dao.delete("split"); assertEquals(0, dao.shares("split").size)
    }

    @Test fun remindersPickTheNextMoment() {
        val now = LocalDateTime.of(2026, 12, 25, 13, 0)
        val day = now.toLocalDate().toEpochDay()
        val late = Todo("a", "x", day = day, minute = 12 * 60); val soon = Todo("b", "y", day = day, minute = 15 * 60, before = 30); val quiet = Todo("c", "z", day = day, minute = 13 * 60 + 5, before = null)
        assertEquals(now.withHour(14).withMinute(30), Reminders.next(now, listOf(late, soon, quiet), SettingsState()))
        assertEquals(now.plusMinutes(10), Reminders.next(now, listOf(soon), SettingsState(dailyAt = 13 * 60 + 10)))
        assertEquals(now.plusDays(1).withHour(9), Reminders.next(now, emptyList(), SettingsState(dailyAt = 9 * 60)))
        assertNull(Reminders.next(now, listOf(late), SettingsState()))
    }

    @Test fun dailyReminderKeepsAmountsPrivateWhenLocked() = runBlocking {
        val today = LocalDate.of(2026, 12, 25)
        dao.save(Expense(day = today.toEpochDay(), second = 1, type = "meal", amount = 78000)); dao.save(TabEntry("l1", "Rafi", "loan", 500000, 1, 1, due = today.toEpochDay() + 1))
        app.settings.set { it.copy(dailyAt = 1200, backupReminder = true) }
        assertEquals(listOf("৳780 recorded today. Anything missing?", "৳5,000 from Rafi is due tomorrow.", "You have not made a backup yet."), Reminders.dailyLines(app, today))
        app.settings.set { it.copy(lock = true) }
        assertTrue(Reminders.dailyLines(app, today).none { '৳' in it })
    }

    @Test fun reportAndCards() = runBlocking {
        fill()
        val day = LocalDate.of(2026, 12, 25)
        val p = Period.of(Span.MONTH, day)
        val d = buildDashboard(p, day, dao.allDayTotals().first(), dao.slices(p.start.toEpochDay(), p.end.toEpochDay()).first())
        val out = File("build/shots").apply { mkdirs() }
        val pages = ArrayList<android.graphics.Bitmap>()
        Report.draw(app, d, dao.between(p.start.toEpochDay(), p.end.toEpochDay()), listOf(Income("i", day.toEpochDay(), 1, "salary", 6000000, "Office")), Currency.BDT, object : Report.Sheets {
            override fun start(number: Int) = android.graphics.Bitmap.createBitmap(Report.WIDTH * 2, Report.HEIGHT * 2, android.graphics.Bitmap.Config.ARGB_8888).also { pages += it }.let { android.graphics.Canvas(it).apply { scale(2f, 2f) } }
            override fun end() = Unit
            override fun finish() = Unit
        })
        pages.take(2).forEachIndexed { i, b -> File(out, "report-${i + 1}.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
        assertTrue(pages.size >= 2)
        val e = Todo("e", "Lunch and project meeting", day = LocalDate.of(2026, 12, 27).toEpochDay(), minute = 13 * 60 + 30, until = 15 * 60, event = true, person = "Rafi", place = "North End, Dhanmondi", note = "Bring the budget sheet")
        CardStyle.entries.forEach { s -> Invite.write(app, e, "Adnan", s, File(out, "card-$s.png").outputStream()) }
        Invite.write(app, e.copy(title = "Annual family get together, dinner and the cricket match on the rooftop", person = "", place = "", note = "", until = null, day = LocalDate.of(2026, 9, 30).toEpochDay()), "", CardStyle.NIGHT, File(out, "card-long.png").outputStream())
        Invite.write(app, e.copy(person = "Rafi, Nadia, Tanvir Ahmed Chowdhury, Sumaiya, Turzo Bhai"), "Adnan", CardStyle.RED, File(out, "card-many.png").outputStream())
        Invite.write(app, e.copy(title = "Eid", note = ""), "Adnan", CardStyle.RED, File(out, "card-short.png").outputStream())
        assertEquals("Hi Rafi, you\u2019re invited\n\nLunch and project meeting\nSunday, 27 December 2026\n1:30 PM to 3:00 PM\nNorth End, Dhanmondi\n\nBring the budget sheet\n\nAdnan", Invite.text(e, "Adnan"))
    }

    private fun plain(w: Int, h: Int, at: (Int, Int) -> Int) = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { b -> b.setPixels(IntArray(w * h) { at(it % w, it / w) }, 0, w, 0, 0, w, h) }

    /** Whatever the picture and however thin the colour, the writing has to stand out from what is behind it. */
    @Test fun writingOnYourOwnPhotoStaysReadable() {
        val e = Todo("e", "Eid", day = 20814, minute = 810, until = 900, event = true, person = "Rafi", place = "Dhanmondi")
        val photos = mapOf(
            "white" to plain(400, 300) { _, _ -> -1 }, "black" to plain(300, 700) { _, _ -> 0xFF000000.toInt() },
            "checks" to plain(640, 360) { x, y -> if ((x / 40 + y / 40) % 2 == 0) -1 else 0xFF101010.toInt() }, "yellow" to plain(500, 500) { _, _ -> 0xFFFFE25A.toInt() },
        )
        val colours = CardStyle.entries.map { CardBack("p", it.name) } + listOf(0xFFFFEE88, 0xFF22CCEE, 0xFF000000, 0xFFFFFFFF, 0xFF7A3FE0).map { CardBack("p", "RED", it) }
        for ((name, photo) in photos) for (c in colours) for (strength in listOf(0f, .4f, .9f)) {
            val own = CardPhoto(photo, c.copy(strength = strength))
            val b = Invite.draw(app, e, "Adnan", CardStyle.RED, .5f, own)
            val look = Invite.lookOn(own)
            // Beside the short title, and in the pane to the right of the time.
            for ((area, least) in listOf(android.graphics.Rect(340, 70, 495, 160) to 3.0, android.graphics.Rect(498, 390, 506, 540) to 4.0)) {
                val px = IntArray(area.width() * area.height()); b.getPixels(px, 0, area.width(), area.left, area.top, area.width(), area.height())
                val hard = px.map { contrast(look.ink, it) }.sorted()[px.size / 10]
                assertTrue("$name, ${c.style} ${c.color?.toString(16)} at $strength in $area: $hard", hard >= least)
            }
            assertTrue(contrast(look.onTile, look.tile) >= 4.5)
        }
    }

    @Test fun aPhotoFillsTheCardAndMovesOneWay() {
        assertEquals(true, Invite.sideways(1600, 900)); assertEquals(false, Invite.sideways(900, 1600)); assertNull(Invite.sideways(1080, 1350)); assertNull(Invite.sideways(800, 1000))
        for ((w, h) in listOf(1600 to 900, 900 to 1600, 10 to 10, 2400 to 1350, 1 to 1)) for (at in listOf(0f, .5f, 1f)) {
            val r = Invite.part(w, h, at); assertTrue("$w $h $at $r", r.left >= 0 && r.top >= 0 && r.right <= w && r.bottom <= h && r.width() > 0 && r.height() > 0)
        }
        assertEquals(0, Invite.part(1600, 900, 0f).left); assertEquals(1600, Invite.part(1600, 900, 1f).right); assertEquals(1600, Invite.part(900, 1600, 1f).bottom)
    }

    @Test fun cardPhotosAreKeptBackedUpAndCleanedUp() = runBlocking {
        val source = File(app.cacheDir, "in.jpg").also { f -> f.outputStream().use { plain(3000, 1500) { x, _ -> if (x < 1500) 0xFF2266AA.toInt() else 0xFFEEEEEE.toInt() }.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) } }
        val name = Photos.keep(app, android.net.Uri.fromFile(source), Photos.CARD_SIDE)!!
        assertEquals(2400, android.graphics.BitmapFactory.decodeFile(Photos.file(app, name).path).width)
        dao.save(Todo("ev", "Lunch", day = 20814, event = true)); val back = CardBack(name, "SEA", 0xFF112233, .25f, .8f)
        app.settings.set { it.copy(cards = mapOf("ev" to back)) }
        assertEquals(back, Settings(app).now.cards["ev"])
        val made = app.backup.make()!!; Photos.file(app, name).delete(); app.settings.set { it.copy(cards = emptyMap()) }
        app.backup.restore(android.net.Uri.fromFile(made.file)); assertEquals(back, app.settings.now.cards["ev"]); assertTrue(Photos.file(app, name).exists()); assertNotNull(Invite.photo(app, back))
        // An old picture stays while its event does, and goes when the event has gone.
        Photos.file(app, name).setLastModified(1_000_000_000L); Photos.tidy(app); assertTrue(Photos.file(app, name).exists())
        dao.deleteTodo("ev"); Photos.tidy(app); assertFalse(Photos.file(app, name).exists()); assertTrue(app.settings.now.cards.isEmpty())
    }
}
