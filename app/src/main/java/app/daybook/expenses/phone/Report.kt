package app.daybook.expenses.phone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import app.daybook.expenses.DaybookApp
import app.daybook.expenses.R
import app.daybook.expenses.data.Expense
import app.daybook.expenses.data.Income
import app.daybook.expenses.data.Method
import app.daybook.expenses.data.Types
import app.daybook.expenses.data.title
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.DAY_MONTH_YEAR
import app.daybook.expenses.logic.DAY_SHORT_MONTH
import app.daybook.expenses.logic.Dashboard
import app.daybook.expenses.logic.Money
import app.daybook.expenses.logic.Named
import app.daybook.expenses.logic.Now
import app.daybook.expenses.logic.TIME
import app.daybook.expenses.logic.named
import app.daybook.expenses.logic.rangeName
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** An A4 report of one period in plain black text, ready to print. */
object Report {
    const val WIDTH = 595
    const val HEIGHT = 842
    private const val EDGE = 50f
    private const val RIGHT = WIDTH - EDGE
    private const val BOTTOM = HEIGHT - 62f

    fun fileName(d: Dashboard) = "Daybook report ${d.period.label()}.pdf"

    suspend fun write(context: Context, d: Dashboard, target: OutputStream): Int = withContext(Dispatchers.IO) {
        val app = context.applicationContext as DaybookApp
        val from = d.period.start.toEpochDay()
        val until = d.period.end.toEpochDay()
        val expenses = app.database.dao().between(from, until)
        val incomes = app.database.dao().incomes().first().filter { it.day in from until until }.reversed()
        // Drawn twice: the first pass only counts the pages, so each footer can say how many there are.
        val pages = Page(context, app.settings.now.currency, 0, PdfSheets(null)).apply { draw(d, expenses, incomes) }.finish()
        Page(context, app.settings.now.currency, pages, PdfSheets(target)).apply { draw(d, expenses, incomes) }.finish()
    }

    /** Draws onto any set of pages; how the layout is checked in tests. */
    fun draw(context: Context, d: Dashboard, expenses: List<Expense>, incomes: List<Income>, currency: Currency, sheets: Sheets) =
        Page(context, currency, 0, sheets).apply { draw(d, expenses, incomes) }.finish()

    interface Sheets { fun start(number: Int): Canvas; fun end(); fun finish() }

    private class PdfSheets(private val target: OutputStream?) : Sheets {
        private val pdf = PdfDocument()
        private var page: PdfDocument.Page? = null
        override fun start(number: Int): Canvas = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create()).also { page = it }.canvas
        override fun end() { pdf.finishPage(page) }
        override fun finish() { target?.let(pdf::writeTo); pdf.close() }
    }

    private class Page(context: Context, private val currency: Currency, private val of: Int, private val sheets: Sheets) {
        private val regular: Typeface = context.resources.getFont(R.font.report_regular)
        private val bold: Typeface = context.resources.getFont(R.font.report_bold)
        private var number = 0
        private lateinit var canvas: Canvas
        private var y = 0f

        private fun paint(size: Float, face: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = face; color = Color.BLACK }
        private val body = paint(11f, regular)
        private val strong = paint(11f, bold)
        private val heading = paint(14f, bold)
        private val title = paint(16f, bold)
        private val rule = Paint().apply { color = Color.BLACK; strokeWidth = .6f }

        init { next() }

        private fun next() {
            close()
            number++
            canvas = sheets.start(number)
            canvas.drawColor(Color.WHITE)
            y = 60f
        }

        private fun close() {
            if (number == 0) return
            right(if (of == 0) "Page $number" else "Page $number of $of", HEIGHT - 34f, body)
            canvas.drawText("Daybook", EDGE, HEIGHT - 34f, body)
            sheets.end()
        }

        fun finish(): Int {
            close()
            sheets.finish()
            return number
        }

        private fun room(needed: Float) { if (y + needed > BOTTOM) next() }
        private fun right(text: String, at: Float, p: Paint, edge: Float = RIGHT) = canvas.drawText(text, edge - p.measureText(text), at, p)
        private fun fit(text: String, p: TextPaint, width: Float) = TextUtils.ellipsize(text, p, width, TextUtils.TruncateAt.END).toString()

        private fun head(text: String) {
            room(64f)
            y += 26f
            canvas.drawText(text, EDGE, y, heading)
            y += 8f
            canvas.drawLine(EDGE, y, RIGHT, y, rule)
            y += 4f
        }

        /** [columns] pairs a text with the x it starts at, or ends at when [toRight] says so. */
        private fun line(columns: List<Triple<String, Float, Boolean>>, p: TextPaint = body, widths: List<Float> = emptyList()) {
            room(17f)
            y += 16f
            columns.forEachIndexed { i, (text, x, toRight) ->
                val shown = widths.getOrNull(i)?.let { fit(text, p, it) } ?: text
                if (toRight) right(shown, y, p, x) else canvas.drawText(shown, x, y, p)
            }
        }

        private fun pair(name: String, value: String, p: TextPaint = body) = line(listOf(Triple(name, EDGE, false), Triple(value, RIGHT, true)), p)

        fun draw(d: Dashboard, expenses: List<Expense>, incomes: List<Income>) {
            canvas.drawText("Expense report", EDGE, y, title)
            y += 22f
            canvas.drawText(rangeName(d.period.start, d.period.end), EDGE, y, heading)
            y += 18f
            canvas.drawText("Prepared on ${Now.date().format(DAY_MONTH_YEAR)}. Amounts in ${currency.label}.", EDGE, y, body)

            head("Summary")
            pair("Total spent", Money.full(d.total, currency), strong)
            val income = incomes.sumOf { it.amount }
            if (income > 0) {
                pair("Total income", Money.full(income, currency))
                val left = income - d.total
                pair(if (left >= 0) "Income left after spending" else "Spent beyond income", Money.full(kotlin.math.abs(left), currency))
            }
            pair("Number of expenses", d.count.toString())
            pair("Average per day", Money.full(d.perDay, currency))

            if (d.types.isNotEmpty()) {
                head("Spending by type")
                pie(d)
                line(listOf(Triple("Type", EDGE, false), Triple("Expenses", 330f, true), Triple("Share", 420f, true), Triple("Amount", RIGHT, true)), strong)
                d.types.forEach {
                    line(listOf(Triple(it.type.label, EDGE, false), Triple("${it.count}", 330f, true), Triple("${it.share}%", 420f, true), Triple(Money.full(it.total, currency), RIGHT, true)))
                }
            }
            named("Spending by person", d.people)
            named("Paid with", d.methods)

            if (incomes.isNotEmpty()) {
                head("Income")
                incomes.forEach { line(listOf(Triple(it.dateTime.format(DAY_SHORT_MONTH), EDGE, false), Triple(it.title(), 110f, false), Triple(Money.full(it.amount, currency), RIGHT, true)), widths = listOf(55f, 320f)) }
            }
            if (expenses.isNotEmpty()) {
                head("Every expense")
                val widths = listOf(55f, 55f, 235f, 60f)
                line(listOf(Triple("Date", EDGE, false), Triple("Time", 98f, false), Triple("Details", 158f, false), Triple("Paid with", 400f, false), Triple("Amount", RIGHT, true)), strong)
                expenses.forEach { e ->
                    val what = e.title() + if (e.person.isBlank()) "" else if (Types.of(e.type).forPerson) " for ${named(e.person)}" else " with ${named(e.person)}"
                    line(
                        listOf(
                            Triple(e.dateTime.format(DAY_SHORT_MONTH), EDGE, false), Triple(e.dateTime.format(TIME), 98f, false), Triple(what, 158f, false),
                            Triple(Method.of(e.method)?.label.orEmpty(), 400f, false), Triple(Money.full(e.amount, currency), RIGHT, true),
                        ), widths = widths,
                    )
                }
                y += 4f
                canvas.drawLine(EDGE, y, RIGHT, y, rule)
                pair("Total", Money.full(expenses.sumOf { it.amount }, currency), strong)
            }
        }

        private fun named(name: String, rows: List<Named>) {
            if (rows.isEmpty()) return
            head(name)
            rows.take(15).forEach {
                line(listOf(Triple(it.name, EDGE, false), Triple(if (it.count == 1) "1 expense" else "${it.count} expenses", 420f, true), Triple(Money.full(it.total, currency), RIGHT, true)), widths = listOf(260f))
            }
        }

        private fun pie(d: Dashboard) {
            room(180f)
            val box = RectF(EDGE + 6, y + 16, EDGE + 146, y + 156)
            var from = -90f
            val fill = Paint(Paint.ANTI_ALIAS_FLAG)
            val gap = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 1.5f }
            val parts = slicesOf(d)
            parts.forEach { (_, color, total) ->
                val sweep = total * 360f / d.total
                fill.color = color.toInt()
                canvas.drawArc(box, from, sweep, true, fill)
                if (parts.size > 1) canvas.drawArc(box, from, sweep, true, gap)
                from += sweep
            }
            parts.forEachIndexed { i, (name, color, total) ->
                val at = y + 36 + i * 18
                fill.color = color.toInt()
                canvas.drawRect(236f, at - 9, 246f, at + 1, fill)
                canvas.drawText(name, 254f, at, body)
                right("${Math.round(total * 100.0 / d.total)}%", at, body, 440f)
            }
            y += 168f
        }
    }
}

/** The biggest types, with the small ones gathered into one last slice so every slice can be read. */
fun slicesOf(d: Dashboard, most: Int = 6): List<Triple<String, Long, Long>> {
    val shown = if (d.types.size <= most + 1) d.types else d.types.take(most)
    val rest = d.total - shown.sumOf { it.total }
    return shown.map { Triple(it.type.label, it.type.color, it.total) } + if (rest > 0) listOf(Triple("Everything else", 0xFFB9B3BF, rest)) else emptyList()
}
