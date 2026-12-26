package app.daybook.expenses

import app.daybook.expenses.backup.Csv
import app.daybook.expenses.data.DayTotal
import app.daybook.expenses.data.Expense
import app.daybook.expenses.data.Slice
import app.daybook.expenses.data.title
import app.daybook.expenses.data.*
import app.daybook.expenses.logic.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class LogicTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun day(s: String, taka: Long) = DayTotal(d(s).toEpochDay(), taka * 100, 1)

    @Test fun moneyIsGroupedTheLocalWay() {
        assertEquals("৳1,18,420", Money.full(11842000, Currency.BDT))
        assertEquals("৳1,18,420.50", Money.full(11842050, Currency.BDT))
        assertEquals("৳12,34,56,789", Money.full(12345678900, Currency.BDT))
        assertEquals("$118,420", Money.full(11842000, Currency.USD))
        assertEquals("৳0", Money.full(0, Currency.BDT))
        assertEquals("৳420.05", Money.full(42005, Currency.BDT))
        assertEquals("৳1.5K", Money.axis(150000, Currency.BDT))
        assertEquals("৳1.2L", Money.axis(12000000, Currency.BDT))
        assertEquals("$1.2M", Money.axis(120000000, Currency.USD))
    }

    @Test fun amountsAreCleanedAndParsed() {
        assertEquals("420", Money.clean("৪২০"))
        assertEquals("420.55", Money.clean("0420.559"))
        assertEquals("0.5", Money.clean(".5"))
        assertEquals("12.34", Money.clean("12.3.4"))
        assertEquals("0", Money.clean("000"))
        assertEquals("118420", Money.clean("1,18,420"))
        assertEquals("123456789", Money.clean("1234567890123"))
        assertEquals(42050L, Money.parse("420.5"))
        assertEquals(42000L, Money.parse("420."))
        assertEquals(5L, Money.parse("0.05"))
        assertNull(Money.parse("")); assertNull(Money.parse("0")); assertNull(Money.parse("0.00"))
        for (v in listOf(1L, 99, 100, 42050, 42005, 99999999999)) assertEquals(v, Money.parse(Money.editable(v)))
    }

    @Test fun periodsStartAndEndWhereTheyShould() {
        val q = Period.of(Span.QUARTER, d("2026-12-25"))
        assertEquals(d("2026-10-01"), q.start); assertEquals(d("2027-01-01"), q.end)
        assertEquals("Oct to Dec 2026", q.label())
        assertEquals("Jul to Sep 2026", q.shift(-1).label())
        val c = Period.custom(d("2026-12-03"), d("2026-12-18"))
        assertEquals("3 to 17 Dec 2026", c.label()); assertEquals("18 Nov to 2 Dec 2026", c.shift(-1).label())
        assertEquals("January 2026", Period.of(Span.MONTH, d("2026-02-28")).shift(-1).label())
        assertEquals("2025", Period.of(Span.YEAR, d("2026-02-28")).shift(-1).label())
        assertEquals("1 to 25 November 2026", rangeName(d("2026-11-01"), d("2026-11-26")))
        assertEquals("1 July to 24 September 2026", rangeName(d("2026-07-01"), d("2026-09-25")))
    }

    @Test fun totalsAndFairComparisons() {
        val days = listOf(
            day("2025-12-10", 300), day("2025-12-30", 999), day("2026-11-05", 1000), day("2026-11-28", 5000),
            day("2026-12-01", 200), day("2026-12-24", 400),
        ).sortedBy { it.day }
        val today = d("2026-12-25")
        val g = glance(today, days).associate { it.label to it.total / 100 }
        assertEquals(mapOf("This month" to 600L, "This quarter" to 6600L, "This year" to 6600L, "Last year" to 1299L), g)

        // December is still running, so November is cut at the 25th and the 5000 on the 28th is left out.
        val c = comparisons(Period.of(Span.MONTH, today), today, days)
        assertEquals(listOf("1 to 25 November 2026", "1 to 25 December 2025"), c.map { it.label })
        assertEquals(listOf(100000L, 30000L), c.map { it.total })
        assertEquals(listOf(-40, 100), c.map { it.change })
        // A finished month is compared with whole months.
        val nov = comparisons(Period.of(Span.MONTH, d("2026-11-01")), today, days)
        assertTrue(nov.isEmpty())
        val y = comparisons(Period.of(Span.YEAR, today), today, days).single()
        assertEquals("1 January to 25 December 2025", y.label); assertEquals(30000L, y.total)
    }

    @Test fun everyColumnSetAddsUpToThePeriod() {
        val days = (0L until 800).map { DayTotal(d("2025-01-01").toEpochDay() + it, (it * 37 % 900) * 100 + 25, 1) }
        val today = d("2026-12-25")
        val customs = listOf(1L, 7, 14, 45, 46, 90, 240, 241, 400, 1200).map { Period.custom(today.minusDays(it - 1), today.plusDays(1)) }
        for (p in customs + Span.entries.filter { it != Span.CUSTOM }.flatMap { span -> (0L..12L).map { Period.of(span, today).shift(-it) } }) {
            val cols = columns(p, today, days)
            assertEquals(p.start, cols.first().from); assertEquals(p.end, cols.last().until)
            cols.zipWithNext { a, b -> assertEquals(a.until, b.from) }
            assertEquals("$p", days.between(p.start, p.end), cols.sumOf { it.total })
        }
    }

    @Test fun peopleAndTypes() {
        val s = listOf(
            Slice("meal", "lunch", "Star Kabab", "Rafi, Nadia", "cash", 60000, 2),
            Slice("meal", "dinner", "star kabab", "rafi", "bkash", 40000, 1),
            Slice("transport", "rickshaw", "Home to office", "", "cash", 10000, 3),
        )
        assertEquals(listOf(Named("Rafi", 100000, 3), Named("Nadia", 60000, 2)), people(s))
        val t = types(s, 110000)
        assertEquals(listOf(91, 9), t.map { it.share })
        assertEquals(listOf("Lunch", "Dinner"), t[0].parts.map { it.name })
        val dash = buildDashboard(Period.of(Span.MONTH, d("2026-12-05")), d("2026-12-05"), listOf(day("2026-12-02", 1100)), s)
        assertEquals(1, dash.places.size); assertEquals("Star Kabab", dash.places[0].name)
        assertEquals("average starts at the first record", 110000L / 4, dash.perDay)
    }

    @Test fun titles() {
        val e = Expense(day = 0, second = 0, type = "meal", kind = "lunch", amount = 1, place = "Star Kabab")
        assertEquals("Lunch at Star Kabab", e.title())
        assertEquals("Lunch", e.copy(place = "").title())
        assertEquals("Rickshaw, Home to office", e.copy(type = "transport", kind = "rickshaw", place = "Home to office").title())
        assertEquals("Transport", e.copy(type = "transport", kind = null, place = "").title())
        assertEquals("Marriage gift, Saree", e.copy(type = "gift", kind = "giftmarriage", place = "Saree").title())
        assertEquals("Tuition fee", e.copy(type = "education", kind = "tuition", place = "").title())
        assertEquals("Shoes", e.copy(type = "purchase", kind = null, place = "Shoes").title())
        assertEquals("Outing, Sonargaon", e.copy(type = "outing", kind = null, place = "Sonargaon").title())
    }

    @Test fun backupRoundTripKeepsEverything() {
        val all = listOf(
            Expense("a", 20812, 48245, "meal", "lunch", 42050, "Star, \"Kabab\"", "Rafi, Nadia", "line one\nline two", 1798205463957, method = "bkash"),
            Expense("b", 20811, 0, "transport", "cng", 1, "", "", "", 1798205463000),
            Expense("c", -100, 86399, "outing", null, 99999999999, " কক্সবাজার ", "রাফি", "=1+1", 0),
        )
        val text = Csv.write(all, Currency.BDT)
        val back = Csv.read(text)
        assertEquals(all, back.expenses); assertEquals(0, back.unreadable)
    }

    @Test fun backupSurvivesBeingResavedInASpreadsheet() {
        val r = Csv.read("date,time,type,kind,amount,currency,place,with,note,recorded,id\r\n25/12/2026,1:24 PM,meal,LUNCH,\"1,420.50\",BDT,Star,,,x,abc\r\n,,,,,,,,,,\r\nbad,,Meal,,5,,,,,,z\r\n")
        assertEquals(1, r.unreadable)
        val e = r.expenses.single()
        assertEquals(d("2026-12-25").toEpochDay(), e.day); assertEquals(LocalTime.of(13, 24).toSecondOfDay(), e.second)
        assertEquals(142050L, e.amount); assertEquals("lunch", e.kind); assertEquals("abc", e.id)
    }

    @Test(expected = Csv.NotABackup::class) fun otherFilesAreRefused() { Csv.read("name,phone\nx,1") }
    @Test(expected = Csv.NotABackup::class) fun emptyFilesAreRefused() { Csv.read("") }

    // Version 2

    @Test fun everyTypeAndKindIsUnique() {
        val kinds = Types.builtIn.flatMap { it.kinds }.map { it.key }
        assertEquals(kinds.size, kinds.toSet().size)
        assertEquals(Types.builtIn.size, Types.builtIn.map { it.key }.toSet().size)
        assertEquals(Types.builtIn.size, Types.builtIn.map { it.color }.toSet().size)
        for (name in listOf("Medical", "Education", "Job application", "Subscription", "Donation", "Family", "Gift", "Outing")) assertTrue(name, Types.pickable.any { it.label == name })
        assertFalse(Types.pickable.contains(Types.TOUR)); assertEquals("Outing", Types.of("outing").label)
    }

    @Test fun equalSharesStayWhole() {
        assertEquals(40000L, equalShare(120000, 2))       // 1200 between 3
        assertEquals(33300L, equalShare(100000, 2))       // 1000 between 3: 333 each, 334 for you
        assertEquals(50L, equalShare(100, 1))             // 1 between 2
        assertEquals(14016L, equalShare(42050, 2))
    }

    private fun members(vararg parts: Int) = parts.mapIndexed { i, n -> TourMember("m$i", "t", listOf("Me", "Rafi", "Nadia", "Tanvir")[i], n, me = i == 0, position = i) }
    private fun cost(id: String, kind: String, amount: Long, payer: String, target: String? = null, parts: String = "", day: Long = 100) = TourExpense(id, "t", kind, "", "food", amount, payer, target, parts, day, 0)

    @Test fun toursShareEquallyAndSettle() {
        val v = TourView(Tour("t", "Cox's Bazar", 100), members(1, 1, 1), listOf(
            cost("a", "common", 900000, "m0"), cost("b", "common", 300000, "m1"), cost("c", "personal", 50000, "m0", "m2"), cost("d", "personal", 20000, "m1", "m1"),
        ))
        assertEquals(1270000L, v.total); assertEquals(1200000L, v.common); assertEquals(70000L, v.personal)
        assertEquals(listOf(400000L, 420000L, 450000L), v.sums.map { it.cost })
        assertEquals(listOf(550000L, -100000L, -450000L), v.sums.map { it.net })
        assertEquals(listOf("Nadia" to 450000L, "Rafi" to 100000L), v.transfers.map { it.from.name to it.amount }); assertTrue(v.transfers.all { it.to.me })
        // Paying up brings everyone to even.
        val paid = v.copy(expenses = v.expenses + cost("p", "payment", 450000, "m2", "m0") + cost("q", "payment", 100000, "m1", "m0"))
        assertTrue(paid.transfers.isEmpty()); assertEquals(1270000L, paid.total); assertTrue(paid.sums.all { it.net == 0L })
    }

    @Test fun toursShareByProportion() {
        val v = TourView(Tour("t", "Sylhet", 100), members(2, 1, 1), listOf(cost("a", "common", 1000001, "m1"), cost("b", "common", 90000, "m0", parts = "m1=1;m2=2")))
        assertEquals(listOf(500001L, 250000L, 250000L), listOf("m0", "m1", "m2").map { v.sharesOf(v.expenses[0]).getValue(it) })
        assertEquals(mapOf("m1" to 30000L, "m2" to 60000L), v.sharesOf(v.expenses[1]))
        assertEquals(0L, v.sums.sumOf { it.net })
    }

    @Test fun sharesAlwaysAddUp() {
        val r = kotlin.random.Random(3)
        repeat(3000) {
            val amount = r.nextLong(1, 99_999_999_999)
            val w = (0 until r.nextInt(1, 9)).map { "p$it" to r.nextInt(0, 12) }
            if (w.any { it.second > 0 }) assertEquals(amount, shareOut(amount, w).values.sum())
        }
        repeat(500) {
            val m = members(r.nextInt(1, 4), r.nextInt(1, 4), r.nextInt(1, 4), r.nextInt(1, 4))
            val v = TourView(Tour("t", "x", 1), m, (0..r.nextInt(1, 9)).map { cost("e$it", listOf("common", "personal").random(r), r.nextLong(1, 999999), m.random(r).id, m.random(r).id) })
            assertEquals(0L, v.sums.sumOf { it.net }); assertEquals(v.total, v.sums.sumOf { it.cost })
            val after = v.copy(expenses = v.expenses + v.transfers.mapIndexed { i, t -> cost("t$i", "payment", t.amount, t.from.id, t.to.id) })
            assertTrue(after.transfers.isEmpty()); assertTrue(v.transfers.size < m.size)
        }
    }

    @Test fun aTourWritesYourShareOnce() {
        val v = TourView(Tour("t", "Cox's Bazar", 100), members(1, 1), listOf(cost("a", "common", 1000, "m0", day = 100), cost("b", "common", 600, "m0", day = 101), cost("c", "personal", 50, "m1", "m1", day = 101)))
        val (spent, tabs) = v.mirror()
        assertEquals(listOf(100L to 500L, 101L to 300L), spent.map { it.day to it.amount }); assertEquals("Tour, Cox's Bazar", spent[0].title())
        assertEquals(listOf("Rafi" to 800L), tabs.map { it.person to it.owed })
        // Cash out of your pocket is exactly what you paid.
        assertEquals(1600L, spent.sumOf { it.amount } + tabs.sumOf { it.owed })
        assertTrue(v.copy(tour = v.tour.copy(counted = false)).mirror().first.isEmpty())
    }

    @Test fun loansGoalsAndInvestments() {
        val tabs = listOf(
            TabEntry("l1", "Rafi", "loan", 500000, 100, 0, due = 130), TabEntry("r1", "Rafi", "settle", -200000, 110, 0, loanId = "l1"),
            TabEntry("l2", "Bank", "loan", -1000000, 90, 0), TabEntry("s1", "rafi", "share", 30000, 95, 0, expenseId = "x"), TabEntry("s2", "Rafi", "settle", -10000, 96, 0),
        )
        val (a, b) = loans(tabs)
        assertEquals("l1", a.entry.id); assertTrue(a.lent); assertEquals(300000L, a.left); assertFalse(b.lent); assertEquals(1000000L, b.left)
        val people = peopleList(emptyList(), tabs, PeopleSort.OWED)
        assertEquals(listOf("Bank" to -1000000L, "Rafi" to 320000L), people.map { it.name to it.owed }); assertEquals(20000L, people[1].shared)
        val w = worth(0, true, Flows(5000000, 1000000, tabs.sumOf { it.owed }, 200000, 300000, 1), tabs, listOf(Investment(Pot("p", "investment", "Gold", value = 350000), listOf(PotEntry("e", "p", "in", 300000, 1, 0)))))
        assertEquals(5000000L - 1000000 + 680000 - 200000 - 300000, w.balance)
        assertEquals(320000L, w.owedToMe); assertEquals(1000000L, w.iOwe); assertEquals(w.balance - 680000 + 200000 + 350000, w.everything)
        val i = Investment(Pot("p", "investment", "Shares", value = 90000), listOf(PotEntry("a", "p", "in", 100000, 1, 0), PotEntry("b", "p", "profit", 25000, 2, 0)))
        assertEquals(15000L, i.gain); assertEquals(15, i.gainPercent)
        val g = Goal(Pot("g", "goal", "Phone", target = 600000, due = d("2027-06-25").toEpochDay()), listOf(PotEntry("a", "g", "in", 100000, 1, 0), PotEntry("b", "g", "out", 40000, 1, 0)))
        assertEquals(60000L, g.saved); assertEquals(.1f, g.progress, .001f); assertEquals(90L, g.monthly(d("2026-12-25"))!! / 1000)
    }

    @Test fun budgetsSayWhatIsLeftPerDay() {
        val b = budgets(listOf(Budget("", 3100000), Budget("meal", 500000)), listOf(Slice("meal", null, "", "", "", 600000, 3), Slice("transport", null, "", "", "", 1100000, 3)), d("2026-12-25"))
        assertEquals(1400000L, b.overall!!.left); assertEquals(7, b.daysLeft); assertEquals(200000L, b.perDay); assertEquals(120, b.byType[0].percent)
    }

    @Test fun repeatingTodosMoveOn() {
        val t = Todo("a", "Rent", day = d("2026-10-31").toEpochDay(), minute = 540, repeat = "monthly")
        val (ticked, next) = complete(t, 5, d("2026-12-25")) { "b" }
        assertEquals(5L, ticked.done); assertEquals("", ticked.repeat)
        assertEquals("b", next.id); assertNull(next.done); assertEquals("monthly", next.repeat); assertTrue(LocalDate.ofEpochDay(next.day!!) > d("2026-12-25"))
        assertEquals(1, complete(t.copy(repeat = ""), 5, d("2026-12-25")) { "b" }.size)
    }

    @Test fun metroAndMonorailAreInTransport() {
        assertEquals(listOf("Metro rail", "Monorail"), Types.TRANSPORT.kinds.takeLast(2).map { it.label })
        val e = Expense(day = 1, second = 1, type = "transport", kind = "metro", amount = 6000, place = "Uttara to Motijheel")
        assertEquals("Metro rail, Uttara to Motijheel", e.title()); assertEquals("monorail", Types.TRANSPORT.kindNamed("monorail"))
        // Written by hand before the app had it.
        assertEquals("metro", Types.TRANSPORT.kind("own/metro rail")?.key); assertEquals("Boat", Types.TRANSPORT.kind("own/Boat")?.label)
    }

    @Test fun namesAreAddedMovedAndSaid() {
        assertEquals("Rafi, Nadia", addPeople("Rafi", " Nadia ")); assertEquals("Rafi, Nadia", addPeople("Rafi", "rafi, Nadia,")); assertEquals("", addPeople("", " , "))
        assertEquals("Rafi", named("Rafi")); assertEquals("Rafi and Nadia", named("Rafi, Nadia")); assertEquals("Rafi, Nadia and Tanvir", named("Rafi, Nadia, Tanvir")); assertEquals("", named(""))
    }

    @Test fun peopleInYourOwnOrder() {
        val tabs = listOf("Rafi" to 100L, "Nadia" to 300L, "Tanvir" to 200L, "Turzo Bhai" to 900L).map { (n, o) -> TabEntry(person = n, kind = "loan", owed = o, day = 1, second = 1) }
        assertEquals(listOf("Tanvir", "Rafi", "Nadia", "Turzo Bhai"), peopleList(emptyList(), tabs, PeopleSort.MINE, listOf("tanvir", "Rafi", "Somebody gone")).map { it.name })
    }

    @Test fun typesInYourOwnOrder() {
        assertEquals(Types.pickable, Types.inOrder(emptyList()))
        val mine = Types.inOrder(listOf("medical", "meal", "own-gone"))
        assertEquals(listOf("medical", "meal", "transport"), mine.take(3).map { it.key }); assertEquals(Types.pickable.toSet(), mine.toSet()); assertEquals(Types.pickable.size, mine.size)
    }
}
