package app.daybook.expenses.phone

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import app.daybook.expenses.DaybookApp
import app.daybook.expenses.data.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/** Receipts and card backgrounds are kept inside the app, small enough to email and large enough to read. */
object Photos {
    private const val LONG_SIDE = 1600
    /** Enough for a wide picture to fill a tall card without blurring. */
    const val CARD_SIDE = 2400

    fun file(context: Context, name: String) = File((context.applicationContext as DaybookApp).backup.photos, name)

    /** Copies a picture into the app and returns its file name, or null if it cannot be read. */
    suspend fun keep(context: Context, source: Uri, longSide: Int = LONG_SIDE): String? = withContext(Dispatchers.IO) {
        try {
            val open = { context.contentResolver.openInputStream(source)!! }
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { BitmapFactory.decodeStream(it, null, size) }
            if (size.outWidth <= 0) return@withContext null
            var sample = 1
            while (max(size.outWidth, size.outHeight) / (sample * 2) >= longSide) sample *= 2
            val raw = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return@withContext null
            val turn = when (open().use { ExifInterface(it) }.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val scale = (longSide.toFloat() / max(raw.width, raw.height)).coerceAtMost(1f)
            val ready = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postScale(scale, scale); postRotate(turn) }, true)
            val name = newId() + ".jpg"
            file(context, name).outputStream().use { ready.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            name
        } catch (_: Exception) {
            null
        }
    }

    suspend fun load(context: Context, name: String, longSide: Int): Bitmap? = withContext(Dispatchers.IO) {
        val path = file(context, name).path
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, size)
        var sample = 1
        while (max(size.outWidth, size.outHeight) / (sample * 2) >= longSide) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Removes pictures that no expense and no event's card uses any more. */
    suspend fun tidy(app: DaybookApp) = withContext(Dispatchers.IO) {
        val old = System.currentTimeMillis() - 86_400_000L
        // The background of a deleted event goes too, but not at once: deleting can be undone.
        val events = app.database.dao().todoIds().toSet()
        val left = app.settings.now.cards.filter { (id, back) -> id !in events && file(app, back.photo).lastModified() < old }.keys
        if (left.isNotEmpty()) app.settings.set { it.copy(cards = it.cards - left) }
        val used = app.database.dao().photos().toSet() + app.settings.now.cards.values.map { it.photo }
        app.backup.photos.listFiles()?.filter { it.name !in used && it.lastModified() < old }?.forEach { it.delete() }
    }
}
