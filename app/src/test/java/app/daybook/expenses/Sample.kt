package app.daybook.expenses

import app.daybook.expenses.data.Expense
import java.time.LocalDate
import java.time.LocalTime
import kotlin.random.Random

/** Made-up records for tests and screenshots. Never part of the app. */
object Sample {
    private class T(val type: String, val kind: String?, val places: List<String>, val people: List<String>, val low: Int, val high: Int, val from: Int, val to: Int, val odds: Double, val notes: List<String> = listOf(""))

    private val ts = listOf(
        T("transport", "rickshaw", listOf("Home to office", "Office to market", ""), listOf(""), 40, 120, 8, 10, .75),
        T("transport", "bus", listOf("Office to home", ""), listOf(""), 20, 60, 17, 19, .45),
        T("transport", "cng", listOf("Office to New Market", "Home to airport"), listOf("", "Nadia"), 180, 420, 11, 20, .18),
        T("transport", "bike", listOf("Office to home"), listOf(""), 90, 190, 17, 21, .25),
        T("transport", "car", listOf("Family visit"), listOf("Nadia"), 500, 1400, 10, 19, .05),
        T("meal", "breakfast", listOf("Corner tea stall", "Office canteen"), listOf(""), 40, 130, 8, 9, .4),
        T("meal", "lunch", listOf("Star Kabab", "Office canteen", "Kacchi Bhai"), listOf("Rafi", "Rafi, Sumaiya", "", "Tanvir"), 140, 520, 13, 14, .7, listOf("", "", "", "Rafi pays next time")),
        T("meal", "dinner", listOf("Star Kabab", "Takeout", "Chillox"), listOf("Nadia", "Tanvir", ""), 220, 950, 20, 22, .22),
        T("meal", "snacks", listOf("Corner tea stall", "North End"), listOf("Tanvir", "Sumaiya"), 60, 380, 16, 18, .4),
        T("purchase", null, listOf("Groceries", "Medicine", "Shirt", "Phone cover", "Groceries"), listOf(""), 250, 2600, 11, 21, .22, listOf("", "For the week")),
        T("hangout", null, listOf("North End", "Star Cineplex", "Rafi's place"), listOf("Rafi, Tanvir", "Nadia"), 300, 1500, 17, 22, .1),
        T("outing", null, listOf("Sonargaon", "Savar"), listOf("Nadia, Rafi"), 1500, 5200, 9, 15, .025, listOf("Tickets and lunch")),
        T("other", null, listOf("Haircut", "Gift for Sumaiya"), listOf(""), 150, 1200, 12, 20, .05),
    )

    fun make(from: LocalDate, to: LocalDate, seed: Int = 7): List<Expense> {
        val r = Random(seed)
        val out = ArrayList<Expense>()
        var d = from
        while (d <= to) {
            for (t in ts) if (r.nextDouble() < t.odds) out += Expense(
                "s${out.size}", d.toEpochDay(), LocalTime.of(r.nextInt(t.from, t.to + 1), r.nextInt(60), r.nextInt(60)).toSecondOfDay(), t.type, t.kind,
                r.nextInt(t.low, t.high) / 10 * 10 * 100L, t.places.random(r), t.people.random(r), t.notes.random(r), out.size.toLong(),
            )
            if (d.dayOfMonth == 5) out += Expense("b$d", d.toEpochDay(), 39_000, "bills", null, r.nextInt(900, 2400) * 100L, "Electricity", "", "", 1)
            d = d.plusDays(1)
        }
        return out
    }

    /** One of each newer kind, spread over the last two months. */
    fun extras(to: LocalDate): List<Expense> = listOf(
        listOf("medical", "medicine", "Napa, antacid", "", 38000, 2), listOf("medical", "medtest", "Popular Diagnostic", "", 240000, 9), listOf("medical", "doctor", "Dr. Karim", "", 100000, 10), listOf("education", "tuition", "January term", "", 850000, 14),
        listOf("job", "jobfee", "Bank officer exam", "", 50000, 6), listOf("subscription", null, "Netflix", "", 65000, 4), listOf("subscription", null, "iCloud", "", 13000, 12), listOf("donation", "charity", "Winter blankets", "", 200000, 7),
        listOf("family", "famhousehold", "", "Mother", 1000000, 20), listOf("family", "fammedical", "Eye treatment", "Father", 450000, 11), listOf("family", "famfestival", "Eid shopping", "Mother", 700000, 48), listOf("family", "fameducation", "Exam fee", "Shuvo", 320000, 33),
        listOf("gift", "giftmarriage", "Saree", "Sumaiya", 500000, 8), listOf("gift", "giftfestival", "Panjabi", "Father", 220000, 47), listOf("groceries", null, "Rice, fish, oil", "", 285000, 1), listOf("home", "rent", "December", "", 1200000, 21), listOf("bills", "internet", "", "", 100000, 5),
    ).mapIndexed { i, r -> Expense("ex$i", to.toEpochDay() - (r[5] as Int), 40_000 + i * 900, r[0] as String, r[1] as String?, (r[4] as Int).toLong(), r[2] as String, r[3] as String, "", 900L + i) }
}
