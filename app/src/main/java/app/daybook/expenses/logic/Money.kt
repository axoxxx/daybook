package app.daybook.expenses.logic

import java.util.Locale

/** [lakh] is true where numbers are grouped 1,00,000 instead of 100,000. */
enum class Currency(val symbol: String, val label: String, val lakh: Boolean = false) {
    BDT("৳", "Bangladeshi taka", true),
    INR("₹", "Indian rupee", true),
    PKR("Rs ", "Pakistani rupee", true),
    USD("$", "US dollar"),
    EUR("€", "Euro"),
    GBP("£", "British pound"),
    AED("AED ", "UAE dirham"),
    SAR("SAR ", "Saudi riyal"),
    MYR("RM ", "Malaysian ringgit"),
    SGD("S$", "Singapore dollar"),
}

object Money {
    const val MAX_WHOLE_DIGITS = 9

    fun group(whole: String, lakh: Boolean): String {
        if (whole.length <= 3) return whole
        val tail = whole.takeLast(3)
        val step = if (lakh) 2 else 3
        val head = whole.dropLast(3).reversed().chunked(step).joinToString(",").reversed()
        return "$head,$tail"
    }

    /** 1,18,420 or 1,18,420.50. The decimals appear only when there are some. */
    fun digits(minor: Long, currency: Currency): String {
        val cents = minor % 100
        val whole = group((minor / 100).toString(), currency.lakh)
        return if (cents == 0L) whole else whole + "." + cents.toString().padStart(2, '0')
    }

    /** For totals and averages, where hundredths are noise. */
    fun rounded(minor: Long, currency: Currency) =
        currency.symbol + group(((minor + 50) / 100).toString(), currency.lakh)

    fun full(minor: Long, currency: Currency) = currency.symbol + digits(minor, currency)

    /** Short form for a chart axis: 950, 1.5K, 20K, 1.2L or 1.2M. */
    fun axis(minor: Long, currency: Currency): String {
        val v = minor / 100.0
        fun short(x: Double) = String.format(Locale.US, "%.1f", x).removeSuffix(".0")
        return currency.symbol + when {
            v < 1_000 -> short(v)
            currency.lakh && v >= 10_000_000 -> short(v / 10_000_000) + "Cr"
            currency.lakh && v >= 100_000 -> short(v / 100_000) + "L"
            v >= 1_000_000 -> short(v / 1_000_000) + "M"
            else -> short(v / 1_000) + "K"
        }
    }

    /** Keeps only what can be an amount: digits in any script, one point, two decimals. */
    fun clean(typed: String): String {
        val out = StringBuilder()
        var decimals = -1
        for (c in typed) {
            val digit = Character.digit(c, 10)
            when {
                digit >= 0 && decimals < 0 -> if (out.length < MAX_WHOLE_DIGITS) out.append(digit)
                digit >= 0 -> if (decimals < 2) { out.append(digit); decimals++ }
                (c == '.' || c == '٫') && decimals < 0 -> { out.append('.'); decimals = 0 }
            }
        }
        val text = out.toString()
        val dot = text.indexOf('.')
        val whole = (if (dot < 0) text else text.take(dot)).trimStart('0')
        return when {
            dot >= 0 -> whole.ifEmpty { "0" } + text.drop(dot)
            text.isNotEmpty() && whole.isEmpty() -> "0"
            else -> whole
        }
    }

    /** Hundredths, or null when there is no amount above zero. */
    fun parse(clean: String): Long? {
        val parts = clean.split('.')
        val whole = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
        val cents = parts.getOrElse(1) { "" }.padEnd(2, '0').take(2).toLongOrNull() ?: return null
        return (whole * 100 + cents).takeIf { it > 0 }
    }

    /** The inverse of [parse], for putting a saved amount back in the entry field. */
    fun editable(minor: Long): String {
        val cents = minor % 100
        return (minor / 100).toString() + if (cents == 0L) "" else "." + cents.toString().padStart(2, '0')
    }
}
