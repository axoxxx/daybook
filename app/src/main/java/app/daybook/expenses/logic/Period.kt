package app.daybook.expenses.logic

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The phone's clock, replaceable in tests. */
object Now {
    var source: () -> LocalDateTime = { LocalDateTime.now() }
    fun dateTime(): LocalDateTime = source()
    fun date(): LocalDate = source().toLocalDate()
}

enum class Span(val label: String) { MONTH("Month"), QUARTER("Quarter"), YEAR("Year"), CUSTOM("Custom") }

/** [customEnd] is exclusive and set only for [Span.CUSTOM]. */
data class Period(val span: Span, val start: LocalDate, val customEnd: LocalDate? = null) {
    val end: LocalDate
        get() = when (span) {
            Span.MONTH -> start.plusMonths(1)
            Span.QUARTER -> start.plusMonths(3)
            Span.YEAR -> start.plusYears(1)
            Span.CUSTOM -> customEnd ?: start.plusDays(1)
        }

    val days: Long get() = ChronoUnit.DAYS.between(start, end)

    operator fun contains(day: LocalDate) = day >= start && day < end

    fun shift(by: Long): Period = when (span) {
        Span.MONTH -> of(span, start.plusMonths(by))
        Span.QUARTER -> of(span, start.plusMonths(3 * by))
        Span.YEAR -> of(span, start.plusYears(by))
        Span.CUSTOM -> custom(start.plusDays(days * by), end.plusDays(days * by))
    }

    fun label(): String = when (span) {
        Span.MONTH -> start.format(MONTH_YEAR)
        Span.QUARTER -> "${start.format(SHORT_MONTH)} to ${end.minusDays(1).format(SHORT_MONTH)} ${start.year}"
        Span.YEAR -> start.year.toString()
        Span.CUSTOM -> shortRange(start, end)
    }

    /** Without the year, for use where the year is obvious. */
    fun shortLabel(): String = when (span) {
        Span.MONTH -> start.format(MONTH)
        Span.QUARTER -> "${start.format(SHORT_MONTH)} to ${end.minusDays(1).format(SHORT_MONTH)}"
        Span.YEAR -> start.year.toString()
        Span.CUSTOM -> "these dates"
    }

    companion object {
        /** [until] is exclusive. */
        fun custom(from: LocalDate, until: LocalDate) = Period(Span.CUSTOM, from, until)

        fun of(span: Span, day: LocalDate) = when (span) {
            Span.MONTH -> Period(span, day.withDayOfMonth(1))
            Span.QUARTER -> Period(span, LocalDate.of(day.year, (day.monthValue - 1) / 3 * 3 + 1, 1))
            Span.YEAR -> Period(span, LocalDate.of(day.year, 1, 1))
            Span.CUSTOM -> custom(day, day.plusDays(1))
        }
    }
}

private fun format(pattern: String) = DateTimeFormatter.ofPattern(pattern, Locale.US)
val MONTH_YEAR: DateTimeFormatter = format("MMMM yyyy")
val MONTH: DateTimeFormatter = format("MMMM")
val SHORT_MONTH: DateTimeFormatter = format("MMM")
val DAY_MONTH: DateTimeFormatter = format("d MMMM")
val DAY_MONTH_YEAR: DateTimeFormatter = format("d MMMM yyyy")
val DAY_SHORT_MONTH: DateTimeFormatter = format("d MMM")
val WEEKDAY: DateTimeFormatter = format("EEEE")
val TIME: DateTimeFormatter = format("h:mm a")

/** "Today, 25 December", "Wednesday, 23 December", "Wednesday, 24 December 2025". */
fun dayName(day: LocalDate, today: LocalDate): String {
    val date = day.format(if (day.year == today.year) DAY_MONTH else DAY_MONTH_YEAR)
    return when (ChronoUnit.DAYS.between(day, today)) {
        0L -> "Today, $date"
        1L -> "Yesterday, $date"
        else -> "${day.format(WEEKDAY)}, $date"
    }
}

/** "1 to 25 November 2026", "1 July to 24 September 2026". [until] is exclusive. */
fun rangeName(from: LocalDate, until: LocalDate): String {
    val last = until.minusDays(1)
    return when {
        from == last -> last.format(DAY_MONTH_YEAR)
        YearMonth.from(from) == YearMonth.from(last) -> "${from.dayOfMonth} to ${last.format(DAY_MONTH_YEAR)}"
        else -> "${from.format(DAY_MONTH)} to ${last.format(DAY_MONTH_YEAR)}"
    }
}

/** "3 to 17 Dec 2026", "28 Nov to 17 Dec 2026", "3 Dec 2025 to 2 Jan 2026". [until] is exclusive. */
fun shortRange(from: LocalDate, until: LocalDate): String {
    val last = until.minusDays(1)
    val end = "${last.format(DAY_SHORT_MONTH)} ${last.year}"
    return when {
        from == last -> end
        YearMonth.from(from) == YearMonth.from(last) -> "${from.dayOfMonth} to $end"
        from.year == last.year -> "${from.format(DAY_SHORT_MONTH)} to $end"
        else -> "${from.format(DAY_SHORT_MONTH)} ${from.year} to $end"
    }
}

/** "today", "tomorrow", "in 5 days", "3 days ago"; further away, the date itself. */
fun dueName(day: LocalDate, today: LocalDate): String = when (val n = ChronoUnit.DAYS.between(today, day)) {
    0L -> "today"
    1L -> "tomorrow"
    -1L -> "yesterday"
    in 2L..13L -> "in $n days"
    in -13L..-2L -> "${-n} days ago"
    else -> "on " + day.format(if (day.year == today.year) DAY_MONTH else DAY_MONTH_YEAR)
}
