package app.daybook.expenses.backup

import app.daybook.expenses.data.Expense
import app.daybook.expenses.data.Method
import app.daybook.expenses.data.Types
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.Money
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/**
 * Expenses as a plain CSV that opens in Excel or Google Sheets. Version 1 of the app used this file
 * as its backup, so it can still be restored.
 */
object Csv {
    private val COLUMNS = listOf("Date", "Time", "Type", "Kind", "Amount", "Currency", "Place", "With", "Note", "Paid with", "Recorded", "Id")
    private val TIMES = listOf("H:mm:ss", "H:mm", "h:mm:ss a", "h:mm a").map(::pattern)
    private val DATES = listOf("yyyy-M-d", "d/M/yyyy", "d-M-yyyy", "d-MMM-yyyy", "d MMM yyyy").map(::pattern)

    private fun pattern(p: String): DateTimeFormatter =
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(p).toFormatter(Locale.US)

    class NotABackup : Exception()

    fun write(expenses: List<Expense>, currency: Currency): String = buildString {
        append('\uFEFF') // tells Excel the file is UTF-8, so Bangla text survives
        append(COLUMNS.joinToString(",")).append("\r\n")
        for (e in expenses) {
            val type = Types.of(e.type)
            listOf(
                LocalDate.ofEpochDay(e.day).toString(),
                LocalTime.ofSecondOfDay(e.second.toLong()).format(DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)),
                type.label,
                type.kind(e.kind)?.label.orEmpty(),
                Money.editable(e.amount),
                currency.name,
                e.place, e.person, e.note,
                Method.of(e.method)?.label.orEmpty(),
                Instant.ofEpochMilli(e.created).toString(),
                e.id,
            ).joinTo(this, ",") { quote(it) }
            append("\r\n")
        }
    }

    /** Version 1 called an outing a "Town outing". */
    private fun typeNamed(label: String) = (Types.builtIn + Types.custom).firstOrNull { it.label.equals(label.replace("Town outing", "Outing", true), true) } ?: Types.OTHER

    private fun quote(v: String) =
        if (v.any { it == ',' || it == '"' || it == '\n' || it == '\r' } || v != v.trim()) "\"" + v.replace("\"", "\"\"") + "\"" else v

    /** Reads a backup. Rows without a usable date or amount are counted in [Parsed.unreadable]. */
    fun read(text: String): Parsed {
        val rows = split(text.removePrefix("\uFEFF"))
        val head = rows.firstOrNull()?.map { it.trim().lowercase() } ?: throw NotABackup()
        val at = COLUMNS.associateWith { head.indexOf(it.lowercase()) }
        if (listOf("Date", "Type", "Amount", "Id").any { at.getValue(it) < 0 }) throw NotABackup()

        var bad = 0
        val out = ArrayList<Expense>(rows.size)
        for (row in rows.drop(1)) {
            if (row.all { it.isBlank() }) continue
            fun cell(name: String) = row.getOrElse(at.getValue(name)) { "" }
            val date = DATES.firstNotNullOfOrNull { f -> runCatching { LocalDate.parse(cell("Date").trim(), f) }.getOrNull() }
            val amount = cell("Amount").replace(",", "").trim().toBigDecimalOrNull()
                ?.movePointRight(2)?.setScale(0, java.math.RoundingMode.HALF_UP)?.toLong()
            if (date == null || amount == null || amount <= 0) { bad++; continue }
            val time = TIMES.firstNotNullOfOrNull { f -> runCatching { LocalTime.parse(cell("Time").trim(), f) }.getOrNull() }
                ?: LocalTime.NOON
            val type = typeNamed(cell("Type").trim())
            val recorded = runCatching { Instant.parse(cell("Recorded").trim()).toEpochMilli() }.getOrDefault(0L)
            val base = Expense(
                day = date.toEpochDay(), second = time.toSecondOfDay(), type = type.key,
                kind = type.kindNamed(cell("Kind")),
                amount = amount, place = cell("Place"), person = cell("With"), note = cell("Note"), created = recorded,
                method = Method.entries.firstOrNull { it.label.equals(cell("Paid with").trim(), true) }?.key.orEmpty(),
            )
            out += cell("Id").trim().takeIf { it.isNotEmpty() }?.let { base.copy(id = it) } ?: base
        }
        return Parsed(out, bad)
    }

    class Parsed(val expenses: List<Expense>, val unreadable: Int)

    private fun split(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                c == '"' && (quoted || cell.isEmpty()) -> quoted = !quoted
                quoted -> cell.append(c)
                c == ',' -> { row.add(cell.toString()); cell.clear() }
                c == '\n' -> { row.add(cell.toString()); cell.clear(); rows.add(row); row = ArrayList() }
                c != '\r' -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); rows.add(row) }
        return rows
    }
}
