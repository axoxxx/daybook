package app.daybook.expenses.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.PeopleSort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** The colours on offer. Any other colour works too; it is kept as a number in [SettingsState.theme]. */
enum class Tone(val label: String, val color: Long) {
    RED("Red", 0xFFB91C34), PINK("Pink", 0xFFC2267A), ORANGE("Orange", 0xFFC2500F), GOLD("Gold", 0xFF946A00), GREEN("Green", 0xFF17803D),
    TEAL("Teal", 0xFF0B7A75), BLUE("Blue", 0xFF1F55D6), PURPLE("Purple", 0xFF7A3FE0), GRAPHITE("Graphite", 0xFF535A68),
}

enum class Look(val label: String) { LIGHT("Light"), DARK("Dark"), PHONE("Phone") }

/** Your own picture behind an event's card, and the colour laid over it. */
data class CardBack(
    /** Its file name among the photos. */
    val photo: String,
    /** The card colour over it, by name; [color] takes its place when you mixed one yourself. */
    val style: String,
    val color: Long? = null,
    /** How much of the picture the colour covers, from 0 to 0.9. */
    val strength: Float = .4f,
    /** Which part of the picture shows, from 0 (left or top) to 1 (right or bottom). */
    val at: Float = .5f,
) {
    fun json(): JSONObject = JSONObject().put("photo", photo).put("style", style).put("strength", strength.toDouble()).put("at", at.toDouble()).also { if (color != null) it.put("color", color) }

    companion object {
        fun all(json: JSONObject?): Map<String, CardBack> = json?.keys()?.asSequence()?.mapNotNull { id ->
            val o = json.optJSONObject(id) ?: return@mapNotNull null
            id to CardBack(o.optString("photo"), o.optString("style"), if (o.has("color")) o.getLong("color") else null, o.optDouble("strength", .4).toFloat().coerceIn(0f, .9f), o.optDouble("at", .5).toFloat().coerceIn(0f, 1f))
        }?.filter { it.second.photo.isNotEmpty() }?.toMap().orEmpty()

        fun json(all: Map<String, CardBack>) = JSONObject().also { for ((id, b) in all) it.put(id, b.json()) }
    }
}

data class SettingsState(
    val email: String = "",
    /** Your name, as it appears on invitation cards. */
    val name: String = "",
    /** The last card style you shared. */
    val card: String = "",
    /** Backgrounds of your own, by the id of the event. */
    val cards: Map<String, CardBack> = emptyMap(),
    val currency: Currency = Currency.BDT,
    val look: Look = Look.LIGHT,
    /** ARGB of the app's colour. */
    val theme: Long = Tone.RED.color,
    val lock: Boolean = false,
    /** What you had before your first record, so the balance matches your pocket. */
    val opening: Long = 0,
    val openingSet: Boolean = false,
    /** Minute of the day for the daily reminder, or -1 when it is off. */
    val dailyAt: Int = -1,
    val backupReminder: Boolean = false,
    val method: String = "cash",
    /** Whether the note about making your own types still shows. */
    val typesNote: Boolean = true,
    val peopleSort: PeopleSort = PeopleSort.SPENT,
    /** Names in the order you dragged them into. */
    val peopleOrder: List<String> = emptyList(),
    /** Names you crossed out of the suggestions. Records that have them keep them. */
    val unsuggested: List<String> = emptyList(),
    /** Places and items you crossed out, each as its type's key, a tab and the text. */
    val unsuggestedPlaces: List<String> = emptyList(),
    /** Keys of the expense types in your order; empty shows the most used first. */
    val typeOrder: List<String> = emptyList(),
    /** Epoch milliseconds, or 0 if no backup file has been made yet. */
    val lastBackup: Long = 0,
    val lastBackupCount: Int = 0,
)

class Settings(context: Context) {
    private val store: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(read())
    val state: StateFlow<SettingsState> = current.asStateFlow()
    val now get() = current.value

    private fun read() = SettingsState(
        email = store.getString("email", "").orEmpty(),
        name = store.getString("name", "").orEmpty(),
        card = store.getString("card", "").orEmpty(),
        cards = CardBack.all(runCatching { JSONObject(store.getString("cards", "").orEmpty()) }.getOrNull()),
        currency = Currency.entries.firstOrNull { it.name == store.getString("currency", null) } ?: Currency.BDT,
        look = Look.entries.firstOrNull { it.name == store.getString("look", null) } ?: Look.LIGHT,
        theme = store.getLong("theme", Tone.RED.color),
        lock = store.getBoolean("lock", false),
        opening = store.getLong("opening", 0),
        openingSet = store.getBoolean("openingSet", false),
        dailyAt = store.getInt("dailyAt", -1),
        backupReminder = store.getBoolean("backupReminder", false),
        method = store.getString("method", "cash").orEmpty(),
        typesNote = store.getBoolean("typesNote", true),
        peopleSort = PeopleSort.entries.firstOrNull { it.name == store.getString("peopleSort", null) } ?: PeopleSort.SPENT,
        peopleOrder = lines("peopleOrder"), unsuggested = lines("unsuggested"), unsuggestedPlaces = lines("unsuggestedPlaces"), typeOrder = lines("typeOrder"),
        lastBackup = store.getLong("lastBackup", 0),
        lastBackupCount = store.getInt("lastBackupCount", 0),
    )

    private fun lines(key: String) = store.getString(key, "").orEmpty().split('\n').filter { it.isNotEmpty() }

    fun set(change: (SettingsState) -> SettingsState) {
        val s = change(current.value)
        store.edit {
            putString("email", s.email); putString("name", s.name); putString("card", s.card); putString("cards", CardBack.json(s.cards).toString()); putString("currency", s.currency.name); putString("look", s.look.name); putLong("theme", s.theme)
            putBoolean("lock", s.lock); putLong("opening", s.opening); putBoolean("openingSet", s.openingSet)
            putInt("dailyAt", s.dailyAt); putBoolean("backupReminder", s.backupReminder); putString("method", s.method); putBoolean("typesNote", s.typesNote)
            putString("peopleSort", s.peopleSort.name); putString("peopleOrder", s.peopleOrder.joinToString("\n")); putString("unsuggested", s.unsuggested.joinToString("\n")); putString("unsuggestedPlaces", s.unsuggestedPlaces.joinToString("\n")); putString("typeOrder", s.typeOrder.joinToString("\n"))
            putLong("lastBackup", s.lastBackup); putInt("lastBackupCount", s.lastBackupCount)
        }
        current.value = s
    }
}
