package app.daybook.expenses.data

import androidx.annotation.DrawableRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.daybook.expenses.R

/**
 * A choice inside a type, such as Rickshaw inside Transport. [key] is what the database stores, so it
 * is unique across all types and never changes. [title] is how it reads alone in the history.
 */
class Kind(val key: String, val label: String, @param:DrawableRes val icon: Int, val title: String = label) {
    companion object { const val OWN = "own/" }
}

/** What an expense was for. [key] is what the database stores, so never edit an existing one. */
class ExpenseType(
    val key: String,
    val label: String,
    @param:DrawableRes val icon: Int,
    /** ARGB. The same type keeps the same colour in every chart and list. */
    val color: Long,
    val placeLabel: String,
    val placeHint: String,
    val kindLabel: String = "",
    val kinds: List<Kind> = emptyList(),
    /** [Expense.place] is somewhere you were, so it belongs in the list of places. */
    val placeIsLocation: Boolean = false,
    /** Titles read "Hangout, North End" instead of just the place. */
    val titleLeadsWithType: Boolean = false,
    /** The person is who it was for, not who you were with. */
    val forPerson: Boolean = false,
    val custom: Boolean = false,
    val hidden: Boolean = false,
) {
    val personLabel get() = if (forPerson) "Who it was for" else "Who you were with"
    /** One of [kinds], or a choice you wrote yourself, which carries its own name. */
    fun kind(key: String?) = kinds.firstOrNull { it.key == key } ?: key?.takeIf { it.startsWith(Kind.OWN) }?.removePrefix(Kind.OWN)?.let { name ->
        // One you wrote yourself before the app had it, such as "Metro rail", now counts as the built in one.
        kinds.firstOrNull { it.label.equals(name, true) } ?: Kind(key, name, icon)
    }

    /** The key for a choice by its name: a built in one if it has that name, else your own. */
    fun kindNamed(name: String) = name.trim().takeIf { it.isNotEmpty() }?.let { n -> kinds.firstOrNull { it.label.equals(n, true) }?.key ?: (Kind.OWN + n) }
    override fun equals(other: Any?) = other is ExpenseType && other.key == key && other.label == label && other.color == color && other.icon == icon && other.hidden == hidden
    override fun hashCode() = key.hashCode()
}

object Types {
    val TRANSPORT = ExpenseType(
        "transport", "Transport", R.drawable.ic_transport, 0xFF2F7BE5, "Route", "Home to office", "How you travelled",
        listOf(
            Kind("bike", "Bike", R.drawable.ic_bike), Kind("car", "Car", R.drawable.ic_car),
            Kind("rickshaw", "Rickshaw", R.drawable.ic_rickshaw), Kind("bus", "Bus", R.drawable.ic_bus),
            Kind("cng", "CNG", R.drawable.ic_cng), Kind("train", "Train", R.drawable.ic_train),
            Kind("metro", "Metro rail", R.drawable.ic_metro), Kind("monorail", "Monorail", R.drawable.ic_monorail),
        ), titleLeadsWithType = true,
    )
    val MEAL = ExpenseType(
        "meal", "Meal", R.drawable.ic_meal, 0xFFF0702C, "Where you ate", "Restaurant or place", "Which meal",
        listOf(
            Kind("breakfast", "Breakfast", R.drawable.ic_breakfast), Kind("lunch", "Lunch", R.drawable.ic_lunch),
            Kind("dinner", "Dinner", R.drawable.ic_dinner), Kind("snacks", "Snacks", R.drawable.ic_snacks),
        ), placeIsLocation = true, titleLeadsWithType = true,
    )
    private val GROCERIES = ExpenseType("groceries", "Groceries", R.drawable.ic_groceries, 0xFF1F9D55, "What you bought", "Rice, fish, vegetables")
    private val PURCHASE = ExpenseType("purchase", "Purchase", R.drawable.ic_purchase, 0xFFE0508F, "What you bought", "Shoes, phone cover")
    private val MEDICAL = ExpenseType(
        "medical", "Medical", R.drawable.ic_medical, 0xFFE5383B, "Details", "Medicine name, clinic or doctor", "What it was for",
        listOf(
            Kind("medicine", "Medicine", R.drawable.ic_pill), Kind("medtest", "Test", R.drawable.ic_test, "Medical test"),
            Kind("doctor", "Doctor", R.drawable.ic_doctor, "Doctor's fee"), Kind("hospital", "Hospital", R.drawable.ic_hospital, "Hospital bill"),
        ),
    )
    private val EDUCATION = ExpenseType(
        "education", "Education", R.drawable.ic_education, 0xFF6C4FE0, "Details", "School, university or course", "What it was for",
        listOf(
            Kind("tuition", "Tuition fee", R.drawable.ic_education), Kind("examfee", "Exam fee", R.drawable.ic_exam),
            Kind("books", "Books", R.drawable.ic_books), Kind("course", "Course", R.drawable.ic_laptop),
        ),
    )
    private val JOB = ExpenseType(
        "job", "Job application", R.drawable.ic_job, 0xFF0E7C86, "Which job", "Company or exam", "What it was for",
        listOf(
            Kind("jobfee", "Application fee", R.drawable.ic_document, "Job application fee"), Kind("jobdocs", "Documents", R.drawable.ic_idcard, "Job documents"),
            Kind("jobtravel", "Travel", R.drawable.ic_bus, "Travel for a job"),
        ),
    )
    private val SUBSCRIPTION = ExpenseType("subscription", "Subscription", R.drawable.ic_subscription, 0xFF9C36B5, "Which service", "Streaming, music, cloud storage")
    private val BILLS = ExpenseType(
        "bills", "Bills", R.drawable.ic_bills, 0xFFD99100, "Details", "Month or account", "Which bill",
        listOf(
            Kind("electricity", "Electricity", R.drawable.ic_lightning, "Electricity bill"), Kind("gas", "Gas", R.drawable.ic_flame, "Gas bill"),
            Kind("water", "Water", R.drawable.ic_drop, "Water bill"), Kind("internet", "Internet", R.drawable.ic_wifi, "Internet bill"),
            Kind("mobile", "Mobile", R.drawable.ic_phone, "Mobile recharge"),
        ),
    )
    private val HOME = ExpenseType(
        "home", "Rent and home", R.drawable.ic_home, 0xFF8A5A3C, "Details", "Month, shop or item", "What it was for",
        listOf(
            Kind("rent", "Rent", R.drawable.ic_key), Kind("repairs", "Repairs", R.drawable.ic_wrench, "Home repairs"),
            Kind("furniture", "Furniture", R.drawable.ic_armchair), Kind("househelp", "House help", R.drawable.ic_broom),
        ),
    )
    val FAMILY = ExpenseType(
        "family", "Family", R.drawable.ic_family, 0xFF3B5BDB, "Details", "What the money was for", "Purpose",
        listOf(
            Kind("famhousehold", "Household", R.drawable.ic_home, "Family household"), Kind("fammedical", "Medical", R.drawable.ic_medical, "Family medical"),
            Kind("fameducation", "Education", R.drawable.ic_education, "Family education"), Kind("famfestival", "Festival", R.drawable.ic_confetti, "Family festival"),
            Kind("famloan", "Family debt", R.drawable.ic_handcoins), Kind("famother", "Other support", R.drawable.ic_heart, "Family support"),
        ), forPerson = true,
    )
    private val GIFT = ExpenseType(
        "gift", "Gift", R.drawable.ic_gift, 0xFFD6336C, "What you gave", "Cash, clothes, jewellery", "Occasion",
        listOf(
            Kind("giftfestival", "Festival", R.drawable.ic_confetti, "Festival gift"), Kind("giftmarriage", "Marriage", R.drawable.ic_diamond, "Marriage gift"),
            Kind("giftbirthday", "Birthday", R.drawable.ic_gift, "Birthday gift"), Kind("giftbaby", "New baby", R.drawable.ic_baby, "New baby gift"),
        ), forPerson = true,
    )
    private val DONATION = ExpenseType(
        "donation", "Donation", R.drawable.ic_donation, 0xFF00A58E, "Given to", "Person, fund or organisation", "What kind",
        listOf(
            Kind("charity", "Charity", R.drawable.ic_donation), Kind("zakat", "Zakat", R.drawable.ic_hands),
            Kind("worship", "Place of worship", R.drawable.ic_mosque, "Donation, place of worship"), Kind("relief", "Relief fund", R.drawable.ic_heart),
        ),
    )
    private val HANGOUT = ExpenseType("hangout", "Hangout", R.drawable.ic_hangout, 0xFF12A5C6, "Where you hung out", "Cafe, cinema, a friend's place", placeIsLocation = true, titleLeadsWithType = true)
    private val OUTING = ExpenseType("outing", "Outing", R.drawable.ic_outing, 0xFF5C9E1B, "Where you went", "Park, riverside, a nearby town", placeIsLocation = true, titleLeadsWithType = true)
    private val TRAVEL = ExpenseType(
        "travel", "Travel", R.drawable.ic_travel, 0xFF5C7CFA, "Where to", "City or country", "What it was for",
        listOf(
            Kind("tickets", "Tickets", R.drawable.ic_ticket, "Travel tickets"), Kind("hotel", "Hotel", R.drawable.ic_bed),
            Kind("visa", "Visa", R.drawable.ic_idcard, "Visa fee"),
        ), titleLeadsWithType = true,
    )
    private val CARE = ExpenseType("care", "Personal care", R.drawable.ic_care, 0xFF4A9BC7, "What it was for", "Haircut, skincare")
    private val FITNESS = ExpenseType("fitness", "Fitness", R.drawable.ic_fitness, 0xFF4F6D7A, "What it was for", "Gym, sports, turf")
    private val FEES = ExpenseType(
        "fees", "Fees and tax", R.drawable.ic_fees, 0xFF5C6370, "Details", "Bank, office or policy", "What kind",
        listOf(
            Kind("bankfee", "Bank fee", R.drawable.ic_bank), Kind("tax", "Tax", R.drawable.ic_document),
            Kind("interest", "Loan interest", R.drawable.ic_fees), Kind("insurance", "Insurance", R.drawable.ic_heart),
        ),
    )
    /** Written by the Tours tab: your share of a tour, one record a day. You never pick this one by hand. */
    val TOUR = ExpenseType("tour", "Tour", R.drawable.ic_tour, 0xFF0C8599, "Which tour", "", titleLeadsWithType = true)
    val OTHER = ExpenseType("other", "Other", R.drawable.ic_other, 0xFF747A8C, "What it was for", "Anything else")

    val builtIn = listOf(
        TRANSPORT, MEAL, GROCERIES, PURCHASE, BILLS, HOME, MEDICAL, EDUCATION, FAMILY, GIFT, HANGOUT, OUTING,
        SUBSCRIPTION, DONATION, JOB, TRAVEL, CARE, FITNESS, FEES, TOUR, OTHER,
    )

    /** Types you made yourself, kept in step with the database by the app. */
    var custom by mutableStateOf(emptyList<ExpenseType>())

    /** Every type you can pick, with Other last. */
    val pickable: List<ExpenseType> get() = builtIn.dropLast(2) + custom.filter { !it.hidden } + OTHER

    /** [pickable] in your own [order]; types you have not placed follow in the usual one. */
    fun inOrder(order: List<String>): List<ExpenseType> = pickable.let { all -> if (order.isEmpty()) all else order.mapNotNull { k -> all.firstOrNull { it.key == k } } + all.filter { it.key !in order } }

    fun of(key: String): ExpenseType = builtIn.firstOrNull { it.key == key } ?: custom.firstOrNull { it.key == key } ?: OTHER

    val customIcons = linkedMapOf(
        "star" to R.drawable.ic_star, "heart" to R.drawable.ic_heart, "shirt" to R.drawable.ic_shirt, "paw" to R.drawable.ic_paw,
        "baby" to R.drawable.ic_baby, "game" to R.drawable.ic_game, "music" to R.drawable.ic_music, "laptop" to R.drawable.ic_laptop,
        "plant" to R.drawable.ic_plant, "store" to R.drawable.ic_store, "building" to R.drawable.ic_building, "globe" to R.drawable.ic_globe,
        "ticket" to R.drawable.ic_ticket, "diamond" to R.drawable.ic_diamond, "wrench" to R.drawable.ic_wrench, "books" to R.drawable.ic_books,
        "food" to R.drawable.ic_lunch, "coffee" to R.drawable.ic_hangout, "car" to R.drawable.ic_car, "bike" to R.drawable.ic_bike,
        "plane" to R.drawable.ic_travel, "tree" to R.drawable.ic_outing, "gift" to R.drawable.ic_gift, "party" to R.drawable.ic_confetti,
        "job" to R.drawable.ic_job, "study" to R.drawable.ic_education, "gym" to R.drawable.ic_fitness, "pill" to R.drawable.ic_pill,
        "phone" to R.drawable.ic_phone, "key" to R.drawable.ic_key, "scissors" to R.drawable.ic_care, "hands" to R.drawable.ic_hands,
    )
    val customColors = listOf(0xFF2F7BE5, 0xFFF0702C, 0xFF1F9D55, 0xFFE0508F, 0xFFE5383B, 0xFF6C4FE0, 0xFF0E7C86, 0xFFD99100, 0xFF8A5A3C, 0xFF4F6D7A, 0xFF12A5C6)
}

fun CustomType.toType() = ExpenseType(
    key, label, Types.customIcons[icon] ?: R.drawable.ic_star, color, "What it was for", "Details", custom = true, hidden = hidden,
)

/** How a record reads in the history: "Lunch at Star Kabab", "Rickshaw, home to office", "Marriage gift, saree". */
fun Expense.title(): String {
    val type = Types.of(type)
    val kindTitle = type.kind(kind)?.title
    return when {
        type == Types.MEAL -> (kindTitle ?: type.label) + if (place.isBlank()) "" else " at $place"
        kindTitle != null || type.titleLeadsWithType -> (kindTitle ?: type.label) + if (place.isBlank()) "" else ", $place"
        else -> place.ifBlank { type.label }
    }
}

@DrawableRes
fun Expense.icon(): Int = Types.of(type).let { it.kind(kind)?.icon ?: it.icon }

enum class Method(val key: String, val label: String, @param:DrawableRes val icon: Int, val color: Long) {
    CASH("cash", "Cash", R.drawable.ic_money, 0xFF1F9D55),
    CARD("card", "Card", R.drawable.ic_card, 0xFF2F7BE5),
    BKASH("bkash", "bKash", R.drawable.ic_phone, 0xFFD6236B),
    NAGAD("nagad", "Nagad", R.drawable.ic_phone, 0xFFE8611C),
    BANK("bank", "Bank", R.drawable.ic_bank, 0xFF5B4FD6);

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } }
}

enum class Source(val key: String, val label: String, @param:DrawableRes val icon: Int) {
    SALARY("salary", "Salary", R.drawable.ic_job),
    BUSINESS("business", "Business", R.drawable.ic_store),
    FREELANCE("freelance", "Freelance", R.drawable.ic_laptop),
    ALLOWANCE("allowance", "Allowance", R.drawable.ic_heart),
    GIFT("gift", "Gift", R.drawable.ic_gift),
    REFUND("refund", "Refund", R.drawable.ic_restore),
    OTHER("other", "Other", R.drawable.ic_coins);

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: OTHER }
}

/** What a tour cost was for. */
enum class TourCost(val key: String, val label: String, @param:DrawableRes val icon: Int, val color: Long) {
    TRANSPORT("transport", "Transport", R.drawable.ic_bus, 0xFF2F7BE5),
    STAY("stay", "Stay", R.drawable.ic_bed, 0xFF6C4FE0),
    FOOD("food", "Food", R.drawable.ic_meal, 0xFFF0702C),
    TICKETS("tickets", "Tickets", R.drawable.ic_ticket, 0xFF00A58E),
    SHOPPING("shopping", "Shopping", R.drawable.ic_purchase, 0xFFE0508F),
    OTHER("other", "Other", R.drawable.ic_other, 0xFF747A8C);

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: OTHER }
}

fun Income.title() = Source.of(source).label + if (origin.isBlank()) "" else ", $origin"

enum class Asset(val key: String, val label: String, @param:DrawableRes val icon: Int) {
    SAVINGS("savings", "Savings certificate", R.drawable.ic_vault),
    DEPOSIT("deposit", "Bank deposit", R.drawable.ic_bank),
    STOCKS("stocks", "Stocks", R.drawable.ic_bars),
    FUND("fund", "Mutual fund", R.drawable.ic_chart),
    GOLD("gold", "Gold", R.drawable.ic_diamond),
    BUSINESS("business", "Business", R.drawable.ic_store),
    LAND("land", "Land or flat", R.drawable.ic_building),
    OTHER("other", "Other", R.drawable.ic_trend);

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: OTHER }
}
