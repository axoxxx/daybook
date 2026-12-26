package app.daybook.expenses.backup

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import app.daybook.expenses.data.CardBack
import app.daybook.expenses.data.DaybookDatabase
import app.daybook.expenses.data.Look
import app.daybook.expenses.data.Settings
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.DAY_MONTH_YEAR
import app.daybook.expenses.logic.Now
import app.daybook.expenses.logic.PeopleSort
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * One zip file with everything: `daybook.json` holds every table and is what a restore reads,
 * `expenses.csv` is the same expenses for a spreadsheet, and `photos/` holds the receipts.
 */
class Backup(private val context: Context, private val db: DaybookDatabase, private val settings: Settings) {

    class NotABackup : Exception()
    class Made(val uri: Uri, val file: File, val count: Int, val photosLeftOut: Boolean)
    class Restored(val added: Int, val alreadyHere: Int, val unreadable: Int)
    enum class Opened { EMAIL, SHARE, NOTHING }

    val photos = File(context.filesDir, "photos").apply { mkdirs() }

    fun fileName() = "daybook-${Now.date()}.zip"
    fun sheetName() = "daybook-expenses-${Now.date()}.csv"

    fun shared(name: String): File {
        val folder = File(context.cacheDir, "backup").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        return File(folder, name)
    }

    fun uriOf(file: File): Uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)

    /** Writes everything to a file the email app is allowed to read. Null when there is nothing to back up. */
    suspend fun make(): Made? = withContext(Dispatchers.IO) {
        if (count() == 0) return@withContext null
        val file = shared(fileName())
        file.outputStream().use { write(it, withPhotos = true) }
        // Gmail refuses attachments over 25 MB, and sending adds about a third to the size.
        val tooBig = file.length() > EMAIL_LIMIT
        if (tooBig) file.outputStream().use { write(it, withPhotos = false) }
        Made(uriOf(file), file, count(), tooBig)
    }

    suspend fun saveTo(target: Uri): Int = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(target, "wt")!!.use { write(it, withPhotos = true) }
        count()
    }

    suspend fun saveSheet(target: Uri): Int = withContext(Dispatchers.IO) {
        val all = db.dao().everything()
        context.contentResolver.openOutputStream(target, "wt")!!.use { it.write(Csv.write(all, settings.now.currency).toByteArray()) }
        all.size
    }

    /** Every record of every kind. */
    suspend fun count(): Int = withContext(Dispatchers.IO) {
        DaybookDatabase.TABLES.filter { it != "custom_type" }
            .sumOf { t -> db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $t").use { c -> c.moveToFirst(); c.getInt(0) } }
    }

    private suspend fun write(target: OutputStream, withPhotos: Boolean) {
        val json = JSONObject().put("app", "Daybook").put("version", 2).put("settings", settingsJson())
        val tables = JSONObject()
        for (t in DaybookDatabase.TABLES) {
            tables.put(t, db.openHelper.readableDatabase.query("SELECT * FROM $t").use { it.toJson() })
        }
        json.put("tables", tables)
        val expenses = db.dao().everything()
        ZipOutputStream(target).use { zip ->
            zip.putNextEntry(ZipEntry(DATA)); zip.write(json.toString().toByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry("expenses.csv")); zip.write(Csv.write(expenses, settings.now.currency).toByteArray()); zip.closeEntry()
            if (withPhotos) for (name in (expenses.mapNotNull { it.photo } + settings.now.cards.values.map { it.photo }).distinct()) {
                val photo = File(photos, name)
                if (!photo.exists()) continue
                zip.putNextEntry(ZipEntry("photos/$name")); photo.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
            }
        }
    }

    private fun settingsJson() = settings.now.let {
        JSONObject().put("email", it.email).put("name", it.name).put("currency", it.currency.name).put("opening", it.opening).put("openingSet", it.openingSet).put("look", it.look.name).put("theme", it.theme)
            .put("peopleSort", it.peopleSort.name).put("peopleOrder", JSONArray(it.peopleOrder)).put("unsuggested", JSONArray(it.unsuggested)).put("unsuggestedPlaces", JSONArray(it.unsuggestedPlaces)).put("cards", CardBack.json(it.cards)).put("typeOrder", JSONArray(it.typeOrder))
    }

    /** Adds what is missing from the phone. Records already here are left as they are. */
    suspend fun restore(source: Uri): Restored = withContext(Dispatchers.IO) {
        val head = ByteArray(2)
        context.contentResolver.openInputStream(source)!!.use { it.read(head) }
        if (head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()) restoreZip(source) else restoreCsv(source)
    }

    private suspend fun restoreCsv(source: Uri): Restored {
        val text = context.contentResolver.openInputStream(source)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        val parsed = try { Csv.read(text) } catch (_: Csv.NotABackup) { throw NotABackup() }
        val results = parsed.expenses.chunked(500).flatMap { db.dao().addMissing(it) }
        val added = results.count { it != -1L }
        return Restored(added, results.size - added, parsed.unreadable)
    }

    private suspend fun restoreZip(source: Uri): Restored {
        var json: JSONObject? = null
        context.contentResolver.openInputStream(source)!!.use { stream ->
            val zip = ZipInputStream(stream)
            while (true) {
                val entry = zip.nextEntry ?: break
                val photo = PHOTO.matchEntire(entry.name)
                if (entry.name == DATA) json = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                else if (photo != null) {
                    val file = File(photos, photo.groupValues[1])
                    if (!file.exists()) file.outputStream().use { zip.copyTo(it) }
                }
            }
        }
        val data = json?.takeIf { it.optString("app") == "Daybook" } ?: throw NotABackup()
        val tables = data.getJSONObject("tables")
        var added = 0
        var here = 0
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            for (t in DaybookDatabase.TABLES) {
                val rows = tables.optJSONArray(t) ?: continue
                val columns = sql.query("SELECT * FROM $t LIMIT 0").use { it.columnNames.toSet() }
                for (i in 0 until rows.length()) {
                    val values = rows.getJSONObject(i).toValues(columns)
                    if (sql.insert(t, SQLiteDatabase.CONFLICT_IGNORE, values) == -1L) here++ else added++
                }
            }
        }
        data.optJSONObject("settings")?.let(::restoreSettings)
        return Restored(added, here, 0)
    }

    /** Only fills in what this phone has not been given yet. */
    private fun restoreSettings(s: JSONObject) = settings.set { now ->
        now.copy(
            email = now.email.ifBlank { s.optString("email") },
            name = now.name.ifBlank { s.optString("name") },
            currency = Currency.entries.firstOrNull { it.name == s.optString("currency") } ?: now.currency,
            look = Look.entries.firstOrNull { it.name == s.optString("look") } ?: now.look,
            theme = if (s.has("theme")) s.getLong("theme") else now.theme,
            opening = if (now.openingSet) now.opening else s.optLong("opening"),
            openingSet = now.openingSet || s.optBoolean("openingSet"),
            peopleSort = PeopleSort.entries.firstOrNull { it.name == s.optString("peopleSort") } ?: now.peopleSort,
            cards = CardBack.all(s.optJSONObject("cards")) + now.cards,
            peopleOrder = now.peopleOrder.ifEmpty { s.lines("peopleOrder") }, unsuggested = now.unsuggested.ifEmpty { s.lines("unsuggested") }, unsuggestedPlaces = now.unsuggestedPlaces.ifEmpty { s.lines("unsuggestedPlaces") }, typeOrder = now.typeOrder.ifEmpty { s.lines("typeOrder") },
        )
    }

    private fun JSONObject.lines(key: String) = optJSONArray(key)?.let { a -> List(a.length()) { a.optString(it) }.filter { it.isNotEmpty() } }.orEmpty()

    private fun Cursor.toJson() = JSONArray().also { rows ->
        while (moveToNext()) rows.put(
            JSONObject().also { row ->
                for (i in 0 until columnCount) when (getType(i)) {
                    Cursor.FIELD_TYPE_NULL -> Unit
                    Cursor.FIELD_TYPE_INTEGER -> row.put(getColumnName(i), getLong(i))
                    Cursor.FIELD_TYPE_FLOAT -> row.put(getColumnName(i), getDouble(i))
                    else -> row.put(getColumnName(i), getString(i))
                }
            },
        )
    }

    private fun JSONObject.toValues(columns: Set<String>) = ContentValues().also { out ->
        for (key in keys()) if (key in columns) when (val v = get(key)) {
            is String -> out.put(key, v)
            is Number -> out.put(key, v.toLong())
            is Boolean -> out.put(key, v)
        }
    }

    /** Opens the phone's email app with the file attached, or the share sheet when there is no email app. */
    fun email(activity: Context, made: Made): Opened {
        val date = Now.date().format(DAY_MONTH_YEAR)
        val records = if (made.count == 1) "1 record" else "${made.count} records"
        val message = send(made.uri, made.file.name).apply {
            settings.now.email.trim().takeIf { it.isNotEmpty() }?.let { putExtra(Intent.EXTRA_EMAIL, arrayOf(it)) }
            putExtra(Intent.EXTRA_SUBJECT, "Daybook backup, $date")
            putExtra(
                Intent.EXTRA_TEXT,
                "$records up to $date. The attached file holds everything in Daybook, with a spreadsheet of your expenses inside.\n\n" +
                    "To put it back on a phone: save the attachment, open Daybook, go to Settings, then Backup, " +
                    "and tap Restore from a backup file.",
            )
        }
        // The selector narrows the choice to email apps. This intent must not carry a type: Android
        // would match it against the selector too, and no email app declares mailto: with a file type.
        val emailOnly = Intent(message).apply { selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")) }
        return if (activity.opens(emailOnly)) Opened.EMAIL
        else if (activity.opens(Intent.createChooser(Intent(message).setType("application/zip"), null))) Opened.SHARE else Opened.NOTHING
    }

    /** Offers a file to any app that takes it. */
    fun share(activity: Context, file: File, type: String): Boolean =
        activity.opens(Intent.createChooser(send(uriOf(file), file.name).setType(type), null))

    private fun send(uri: Uri, name: String) = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun Context.opens(intent: Intent) = try { startActivity(intent); true } catch (_: ActivityNotFoundException) { false }

    companion object {
        private const val DATA = "daybook.json"
        private const val EMAIL_LIMIT = 17L * 1024 * 1024
        private val PHOTO = Regex("photos/([A-Za-z0-9-]+\\.jpg)")
    }
}
