package app.daybook.expenses.logic

import app.daybook.expenses.data.Expense
import app.daybook.expenses.data.TabEntry
import app.daybook.expenses.data.Tour
import app.daybook.expenses.data.TourCost
import app.daybook.expenses.data.TourExpense
import app.daybook.expenses.data.TourMember
import app.daybook.expenses.data.Types

/** Divides [amount] by [weights] to the last paisa: the parts always add up to the whole. */
fun shareOut(amount: Long, weights: List<Pair<String, Int>>): Map<String, Long> {
    val all = weights.filter { it.second > 0 }
    val total = all.sumOf { it.second.toLong() }
    if (total == 0L) return emptyMap()
    val shares = all.associate { (id, w) -> id to amount * w / total }.toMutableMap()
    var rest = amount - shares.values.sum()
    // The odd paisa go one each to those who lost most to rounding, first named first.
    for ((id, _) in all.sortedByDescending { (_, w) -> amount * w % total }) {
        if (rest == 0L) break
        shares[id] = shares.getValue(id) + 1
        rest--
    }
    return shares
}

fun readParts(text: String): List<Pair<String, Int>> =
    text.split(';').mapNotNull { p -> p.split('=').takeIf { it.size == 2 }?.let { (id, n) -> n.toIntOrNull()?.let { id to it } } }

fun writeParts(parts: List<Pair<String, Int>>) = parts.filter { it.second > 0 }.joinToString(";") { "${it.first}=${it.second}" }

/** [net] above zero: the others owe them. Below zero: they still have to pay. */
data class MemberSum(val member: TourMember, val paid: Long, val common: Long, val personal: Long, val net: Long) {
    /** What the tour costs this person. */
    val cost get() = common + personal
}

data class Transfer(val from: TourMember, val to: TourMember, val amount: Long)

data class TourView(val tour: Tour, val members: List<TourMember>, val expenses: List<TourExpense>) {
    val equal get() = members.all { it.parts == members.first().parts }
    val me get() = members.firstOrNull { it.me }
    val costs = expenses.filter { it.kind != "payment" }
    val total = costs.sumOf { it.amount }
    val common = costs.filter { it.kind == "common" }.sumOf { it.amount }
    val personal get() = total - common

    fun sharesOf(e: TourExpense): Map<String, Long> = when (e.kind) {
        "common" -> shareOut(e.amount, readParts(e.parts).filter { p -> members.any { it.id == p.first } }.ifEmpty { members.map { it.id to it.parts } })
        "personal" -> mapOf((e.target ?: e.payer) to e.amount)
        else -> emptyMap()
    }

    val sums: List<MemberSum> = run {
        val paid = HashMap<String, Long>()
        val shared = HashMap<String, Long>()
        val own = HashMap<String, Long>()
        val moved = HashMap<String, Long>()
        for (e in expenses) {
            if (e.kind == "payment") {
                moved.merge(e.payer, e.amount, Long::plus)
                e.target?.let { moved.merge(it, -e.amount, Long::plus) }
                continue
            }
            paid.merge(e.payer, e.amount, Long::plus)
            sharesOf(e).forEach { (id, n) -> (if (e.kind == "common") shared else own).merge(id, n, Long::plus) }
        }
        members.map { m ->
            val p = paid[m.id] ?: 0
            val c = shared[m.id] ?: 0
            val o = own[m.id] ?: 0
            MemberSum(m, p, c, o, p - c - o + (moved[m.id] ?: 0))
        }
    }

    /** The fewest simple payments that leave everyone even. */
    val transfers: List<Transfer> = run {
        val owed = sums.filter { it.net > 0 }.map { it.member to it.net }.sortedByDescending { it.second }.toMutableList()
        val owes = sums.filter { it.net < 0 }.map { it.member to -it.net }.sortedByDescending { it.second }.toMutableList()
        buildList {
            while (owed.isNotEmpty() && owes.isNotEmpty()) {
                val (to, due) = owed.first()
                val (from, debt) = owes.first()
                val amount = minOf(due, debt)
                add(Transfer(from, to, amount))
                if (due == amount) owed.removeAt(0) else owed[0] = to to due - amount
                if (debt == amount) owes.removeAt(0) else owes[0] = from to debt - amount
            }
        }
    }

    val byCost: List<Pair<TourCost, Long>> = costs.groupBy { TourCost.of(it.cost) }.map { (c, r) -> c to r.sumOf { it.amount } }.sortedByDescending { it.second }

    /** What the tour writes into your own records: one expense for each day of your share, and who owes whom with you. */
    fun mirror(): Pair<List<Expense>, List<TabEntry>> {
        val mine = me?.id
        if (!tour.counted || mine == null) return emptyList<Expense>() to emptyList()
        val days = costs.mapNotNull { e -> sharesOf(e)[mine]?.takeIf { it > 0 }?.let { e to it } }.groupBy { it.first.day }
        val spent = days.map { (day, rows) ->
            Expense(
                id = "tour-${tour.id}-$day", day = day, second = rows.maxOf { it.first.second }, type = Types.TOUR.key,
                amount = rows.sumOf { it.second }, place = tour.name, person = members.filter { !it.me }.joinToString(", ") { it.name },
                created = rows.maxOf { it.first.created },
            )
        }
        val last = expenses.maxByOrNull { it.day * 86_400 + it.second } ?: return emptyList<Expense>() to emptyList()
        val shares = transfers.filter { it.from.me || it.to.me }.map { t ->
            val other = if (t.to.me) t.from else t.to
            TabEntry(
                id = "tour-${tour.id}-${other.id}", person = other.name, kind = "share", owed = if (t.to.me) t.amount else -t.amount,
                day = last.day, second = last.second, note = tour.name, expenseId = "tour-${tour.id}", created = last.created,
            )
        }
        return spent to shares
    }

    fun summary(currency: Currency, myName: String = ""): String = buildString {
        fun full(n: Long) = Money.full(n, currency)
        // The others read this too, so "Me" gives way to your name.
        fun name(m: TourMember) = if (m.me && myName.isNotBlank()) myName.trim() else m.name
        append("${tour.name}\nTotal ${full(total)}: common ${full(common)}, personal ${full(personal)}\n")
        for (s in sums) append("\n${name(s.member)}: paid ${full(s.paid)}, cost ${full(s.cost)}")
        append("\n\n")
        if (transfers.isEmpty()) append("Everyone is even.")
        else transfers.joinTo(this, "\n") { "${name(it.from)} pays ${name(it.to)} ${full(it.amount)}" }
    }
}

fun tours(tours: List<Tour>, members: List<TourMember>, expenses: List<TourExpense>): List<TourView> {
    val m = members.groupBy { it.tourId }
    val e = expenses.groupBy { it.tourId }
    return tours.map { TourView(it, m[it.id].orEmpty(), e[it.id].orEmpty()) }
}
