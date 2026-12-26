package app.daybook.expenses.logic

import app.daybook.expenses.data.DayTotal
import app.daybook.expenses.data.ExpenseType
import app.daybook.expenses.data.Method
import app.daybook.expenses.data.Slice
import app.daybook.expenses.data.Types
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** One column of the chart. [until] is exclusive. */
data class Column(
    val from: LocalDate, val until: LocalDate, val name: String, val tick: String?,
    val total: Long, val before: Long?, val future: Boolean,
)

data class Glance(val label: String, val period: Period, val total: Long)

/** [change] is the percentage by which the shown period is above (+) or below (-) this one. */
data class Comparison(val label: String, val total: Long, val change: Int?)

data class Named(val name: String, val total: Long, val count: Int)
data class TypeShare(val type: ExpenseType, val total: Long, val count: Int, val share: Int, val parts: List<Named>)

data class Dashboard(
    val period: Period, val today: LocalDate,
    val total: Long, val count: Int, val perDay: Long,
    val columns: List<Column>, val glance: List<Glance>, val comparisons: List<Comparison>,
    val types: List<TypeShare>, val people: List<Named>, val places: List<Named>, val methods: List<Named>,
    val empty: Boolean,
) {
    val hasNext get() = period.end <= today
}

fun List<DayTotal>.between(from: LocalDate, until: LocalDate): Long {
    val a = from.toEpochDay()
    val b = until.toEpochDay()
    return sumOf { if (it.day in a until b) it.total else 0L }
}

fun buildDashboard(period: Period, today: LocalDate, days: List<DayTotal>, slices: List<Slice>): Dashboard {
    val total = slices.sumOf { it.total }
    val count = slices.sumOf { it.count }
    // Average over the days that have passed, starting from the first record if that is later.
    val first = days.firstOrNull()?.let { maxOf(LocalDate.ofEpochDay(it.day), period.start) } ?: period.start
    val until = minOf(period.end, today.plusDays(1))
    val elapsed = ChronoUnit.DAYS.between(first, until).coerceAtLeast(1)
    return Dashboard(
        period = period, today = today, total = total, count = count, perDay = total / elapsed,
        columns = columns(period, today, days),
        glance = glance(today, days),
        comparisons = comparisons(period, today, days),
        types = types(slices, total),
        people = people(slices),
        places = slices.filter { Types.of(it.type).placeIsLocation && it.place.isNotBlank() }
            .named { it.place.trim() },
        methods = slices.named { Method.of(it.method)?.label ?: "Not set" },
        empty = days.isEmpty(),
    )
}

fun glance(today: LocalDate, days: List<DayTotal>): List<Glance> {
    val year = Period.of(Span.YEAR, today)
    return listOf(
        "This month" to Period.of(Span.MONTH, today),
        "This quarter" to Period.of(Span.QUARTER, today),
        "This year" to year,
        "Last year" to year.shift(-1),
    ).map { (label, p) -> Glance(label, p, days.between(p.start, p.end)) }
}

/** Days of a month, weeks of a quarter, or months of a year beside the same months a year before. */
fun columns(period: Period, today: LocalDate, days: List<DayTotal>): List<Column> = when (period.span) {
    Span.MONTH -> generateSequence(period.start) { it.plusDays(1) }.takeWhile { it < period.end }.map { d ->
        Column(
            d, d.plusDays(1), d.format(DAY_SHORT_MONTH), if (d.dayOfMonth % 7 == 1) d.dayOfMonth.toString() else null,
            days.between(d, d.plusDays(1)), null, d > today,
        )
    }.toList()

    Span.QUARTER -> generateSequence(period.start) { it.plusDays(7) }.takeWhile { it < period.end }.map { d ->
        val until = minOf(d.plusDays(7), period.end)
        val month = generateSequence(d) { it.plusDays(1) }.takeWhile { it < until }.firstOrNull { it.dayOfMonth == 1 }
        val last = until.minusDays(1)
        val name = if (last.month == d.month) "${d.dayOfMonth} to ${last.format(DAY_SHORT_MONTH)}"
        else "${d.format(DAY_SHORT_MONTH)} to ${last.format(DAY_SHORT_MONTH)}"
        Column(d, until, name, month?.format(SHORT_MONTH), days.between(d, until), null, d > today)
    }.toList()

    Span.YEAR -> (0L until 12L).map { m ->
        val d = period.start.plusMonths(m)
        Column(
            d, d.plusMonths(1), d.format(MONTH_YEAR), d.format(SHORT_MONTH), days.between(d, d.plusMonths(1)),
            days.between(d.minusYears(1), d.minusYears(1).plusMonths(1)), d > today,
        )
    }

    // Any dates: days up to a month and a half, then weeks up to eight months, then months, then years.
    Span.CUSTOM -> {
        val step: (LocalDate) -> LocalDate = when {
            period.days <= 45 -> { d -> d.plusDays(1) }
            period.days <= 240 -> { d -> d.plusDays(7) }
            period.days <= 1100 -> { d -> d.withDayOfMonth(1).plusMonths(1) }
            else -> { d -> LocalDate.of(d.year + 1, 1, 1) }
        }
        val starts = generateSequence(period.start, step).takeWhile { it < period.end }.toList()
        val every = (starts.size + 5) / 6
        starts.mapIndexed { i, d ->
            val until = minOf(step(d), period.end)
            val tick = when {
                i % every != 0 -> null
                period.days <= 240 -> d.format(DAY_SHORT_MONTH)
                period.days <= 1100 -> d.format(SHORT_MONTH)
                else -> d.year.toString()
            }
            Column(d, until, shortRange(d, until), tick, days.between(d, until), null, d > today)
        }
    }
}

/**
 * The period before this one, and the same period a year earlier. While the shown period is still
 * running, the other one is cut at the same number of days so the two are fair to compare.
 */
fun comparisons(period: Period, today: LocalDate, days: List<DayTotal>): List<Comparison> {
    val running = today in period && today.plusDays(1) < period.end
    val now = days.between(period.start, period.end)
    val others = buildList {
        add(period.shift(-1))
        when (period.span) {
            Span.YEAR -> Unit
            Span.CUSTOM -> if (period.days < 365) add(Period.custom(period.start.minusYears(1), period.start.minusYears(1).plusDays(period.days)))
            else -> add(Period.of(period.span, period.start.minusYears(1)))
        }
    }
    return others.mapNotNull { other ->
        val until = when {
            !running -> other.end
            period.span == Span.YEAR -> today.minusYears(1).plusDays(1)
            else -> minOf(other.end, other.start.plusDays(ChronoUnit.DAYS.between(period.start, today) + 1))
        }
        val total = days.between(other.start, until)
        if (total == 0L) return@mapNotNull null
        Comparison(
            label = if (until == other.end) other.label() else rangeName(other.start, until),
            total = total,
            change = ((now - total) * 100.0 / total).roundToInt(),
        )
    }
}

fun types(slices: List<Slice>, total: Long): List<TypeShare> =
    slices.groupBy { Types.of(it.type) }.map { (type, rows) ->
        val sum = rows.sumOf { it.total }
        TypeShare(
            type, sum, rows.sumOf { it.count }, if (total == 0L) 0 else (sum * 100.0 / total).roundToInt(),
            if (type.kinds.isNotEmpty() || rows.any { it.kind != null }) rows.named { type.kind(it.kind)?.label ?: it.place.trim().ifEmpty { "Not specified" } }
            else rows.named { it.place.trim().ifEmpty { "Not specified" } },
        )
    }.sortedByDescending { it.total }

/** An expense shared with two people counts once for each of them. */
fun people(slices: List<Slice>): List<Named> =
    slices.flatMap { s -> splitPeople(s.person).map { s.copy(person = it) } }.named { it.person }

fun splitPeople(text: String): List<String> =
    text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

/** [people] with the names in [more] added at the end; a name already there stays where it is. */
fun addPeople(people: String, more: String): String = splitPeople("$people,$more").joinToString(", ")

/** Names as you would say them: "Rafi, Nadia and Tanvir". */
fun named(people: String): String = splitPeople(people).let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString(", ") + " and " + it.last() }

/** Totals per name, ignoring case, and showing the spelling used most. */
private fun List<Slice>.named(name: (Slice) -> String): List<Named> =
    groupBy { name(it).lowercase() }.values.map { rows ->
        Named(
            rows.groupBy(name).maxBy { (_, r) -> r.sumOf { it.count } }.key,
            rows.sumOf { it.total }, rows.sumOf { it.count },
        )
    }.sortedByDescending { it.total }
