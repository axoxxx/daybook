package app.daybook.expenses.phone

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import app.daybook.expenses.R
import app.daybook.expenses.data.CardBack
import app.daybook.expenses.data.Todo
import app.daybook.expenses.logic.DAY_MONTH_YEAR
import app.daybook.expenses.logic.TIME
import app.daybook.expenses.logic.WEEKDAY
import app.daybook.expenses.logic.named
import app.daybook.expenses.logic.splitPeople
import java.io.File
import java.io.OutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Two ends of a wash of colour and the two lights that fall on it. */
enum class CardStyle(val top: Long, val end: Long, val glow: Long, val shade: Long, val ink: Long = 0xFFFFFFFF, val tile: Long = 0xFFFFFFFF) {
    RED(0xFF8A1027, 0xFFE8485A, 0xFFFF9A6B, 0xFF4B0614),
    DUSK(0xFF3B1E6E, 0xFFE0567F, 0xFFFFB07A, 0xFF1C0F45),
    NIGHT(0xFF0B1026, 0xFF274690, 0xFF6FA8FF, 0xFF05070F),
    SEA(0xFF075E63, 0xFF2BB59B, 0xFFB7F0C2, 0xFF033A45),
    FIELD(0xFF1F4D2B, 0xFF6FA83A, 0xFFE9E27A, 0xFF0F2E1C),
    PEARL(0xFFFFFFFF, 0xFFF7D9DE, 0xFFFFC9A8, 0xFFFFFFFF, ink = 0xFF3A0A16, tile = 0xFFB3182F),
}

/** How far two colours stand apart, from 1 to 21. Unlike the library's own, it does not mind a colour that a blend left a hair short of solid. */
fun contrast(a: Int, b: Int): Double {
    val x = ColorUtils.calculateLuminance(a)
    val y = ColorUtils.calculateLuminance(b)
    return (max(x, y) + .05) / (min(x, y) + .05)
}

/** The colours a card is drawn with: one of the styles, or worked out from a colour of your own. */
class CardLook(val top: Int, val end: Int, val glow: Int, val shade: Int, val ink: Int, val tile: Int, val onTile: Int) {
    /** What is laid behind the writing on a picture. */
    val veil get() = if (pale) Color.WHITE else ColorUtils.blendARGB(shade, Color.BLACK, .55f)

    /** Dark writing on a pale card. */
    val pale get() = ink != Color.WHITE

    /** The same colours with the writing the other way round: dark for light, or light for dark. */
    fun turned() = if (pale) CardLook(top, end, glow, ColorUtils.blendARGB(ink, Color.BLACK, .4f), Color.WHITE, Color.WHITE, ColorUtils.setAlphaComponent(ink, 255))
    else ColorUtils.setAlphaComponent(ColorUtils.blendARGB(onTile, Color.BLACK, .4f), 255).let { CardLook(top, end, glow, Color.WHITE, it, onTile, Color.WHITE) }

    companion object {
        fun of(s: CardStyle) = CardLook(s.top.toInt(), s.end.toInt(), s.glow.toInt(), s.shade.toInt(), s.ink.toInt(), s.tile.toInt(), if (s == CardStyle.PEARL) Color.WHITE else s.top.toInt())

        fun of(color: Int): CardLook {
            val c = ColorUtils.setAlphaComponent(color, 255)
            var deep = c
            while (contrast(Color.WHITE, deep) < 6.0) deep = ColorUtils.blendARGB(deep, Color.BLACK, .08f)
            // White writing on most colours; dark on the pale ones, where white could not be read.
            return if (contrast(Color.WHITE, c) >= 2.2) CardLook(ColorUtils.blendARGB(c, Color.BLACK, .38f), c, c, deep, Color.WHITE, Color.WHITE, deep)
            else ColorUtils.blendARGB(deep, Color.BLACK, .45f).let { ink -> CardLook(ColorUtils.blendARGB(c, Color.WHITE, .45f), c, c, Color.WHITE, ink, ink, Color.WHITE) }
        }
    }
}

/** Your picture, ready to be drawn, with the choices that go with it. */
class CardPhoto(val photo: Bitmap, val back: CardBack) {
    val look = back.color?.let { CardLook.of(it.toInt()) } ?: CardLook.of(CardStyle.entries.firstOrNull { it.name == back.style } ?: CardStyle.RED)
}

/** An invitation as a picture, made to look good in a chat. */
object Invite {
    enum class Where(val label: String, val app: String?) { WHATSAPP("WhatsApp", "com.whatsapp"), MESSENGER("Messenger", "com.facebook.orca"), EMAIL("Email", null), MORE("Another app", null) }

    const val WIDTH = 1080
    const val HEIGHT = 1350
    private const val EDGE = 84f
    private val MONTH_SHORT = DateTimeFormatter.ofPattern("MMMM", Locale.US)

    private fun clock(minute: Int) = LocalTime.of(minute / 60, minute % 60).format(TIME)

    fun timeText(e: Todo): String {
        val from = e.minute ?: return "All day"
        return e.until?.let { "${clock(from)} to ${clock(it)}" } ?: clock(from)
    }

    /** What goes with the picture, so the details can also be read, copied and searched. */
    fun text(e: Todo, from: String): String = buildString {
        val day = LocalDate.ofEpochDay(e.day ?: 0)
        append(if (e.person.isBlank()) "You\u2019re invited" else "Hi ${named(e.person)}, you\u2019re invited").append("\n\n")
        append(e.title).append("\n").append(day.format(WEEKDAY)).append(", ").append(day.format(DAY_MONTH_YEAR)).append("\n").append(timeText(e))
        if (e.place.isNotBlank()) append("\n").append(e.place)
        if (e.note.isNotBlank()) append("\n\n").append(e.note)
        if (from.isNotBlank()) append("\n\n").append(from)
    }

    fun draw(context: Context, e: Todo, from: String, style: CardStyle, scale: Float = 1f, own: CardPhoto? = null): Bitmap {
        val picture = Bitmap.createBitmap((WIDTH * scale).toInt(), (HEIGHT * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(picture).apply { scale(scale, scale) }
        val bold = context.resources.getFont(R.font.display_bold)
        val semi = context.resources.getFont(R.font.display_semibold)
        val plain = context.resources.getFont(R.font.sans_medium)
        val ground = own?.let { Ground(it) }
        val look = ground?.look ?: CardLook.of(style)
        val ink = look.ink
        val light = look.pale
        fun paint(size: Float, face: Typeface, color: Int = ink, alpha: Float = 1f, track: Float = -.02f) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; typeface = face; this.color = color; this.alpha = (255 * alpha).toInt(); letterSpacing = track; if (own != null && color == ink) setShadowLayer(size * .22f, 0f, 2f, ColorUtils.setAlphaComponent(if (light) Color.WHITE else Color.BLACK, 90)) }
        fun fade(color: Int, alpha: Float) = ColorUtils.setAlphaComponent(color, (255 * alpha).toInt())
        val w = WIDTH.toFloat()
        val h = HEIGHT.toFloat()

        // The wash, its lights, and two large rings of glass cut by the edges.
        if (own == null) {
            c.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, w * .7f, h, look.top, look.end, Shader.TileMode.CLAMP) })
            fun lightAt(x: Float, y: Float, r: Float, color: Int, a: Float) = c.drawRect(0f, 0f, w, h, Paint().apply { shader = RadialGradient(x, y, r, fade(color, a), fade(color, 0f), Shader.TileMode.CLAMP) })
            lightAt(w * 1.05f, h * .12f, w * .95f, look.glow, .72f)
            lightAt(0f, h, w * .95f, look.shade, if (light) .5f else .8f)
            lightAt(w * .9f, h * .95f, w * .7f, look.glow, .25f)
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; strokeWidth = 92f; shader = LinearGradient(w * .5f, 0f, w, h * .4f, if (light) fade(Color.WHITE, .75f) else fade(Color.WHITE, .17f), fade(Color.WHITE, .02f), Shader.TileMode.CLAMP) }
            c.drawCircle(w * .96f, h * .10f, 300f, ring)
            c.drawCircle(w * .96f, h * .10f, 470f, ring.apply { strokeWidth = 34f })
        }

        // Who it is for, and what it is.
        val inner = w - EDGE * 2
        val names = splitPeople(e.person)
        fun others(n: Int) = "${names.take(n).joinToString(", ")} and ${names.size - n} others"
        // The longest greeting that fits on its line.
        val greeting = listOfNotNull(named(e.person).takeIf { names.isNotEmpty() }, others(2).takeIf { names.size > 3 }, others(1).takeIf { names.size > 2 }).map { "$it, you\u2019re invited" }
            .firstOrNull { paint(42f, plain).measureText(it) <= inner - 60f } ?: "You\u2019re invited"
        var size = 168f
        var title: StaticLayout
        do {
            val p = paint(size, bold, track = -.035f)
            title = StaticLayout.Builder.obtain(e.title, 0, e.title.length, p, inner.toInt()).setLineSpacing(0f, .98f).setMaxLines(4).setEllipsize(TextUtils.TruncateAt.END).setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED).setIncludePad(false).build()
            size -= 8f
        } while (size > 64f && (title.height > 390 || title.lineCount > 3 || (title.lineCount > 1 && size > 118f)))

        // The picture, with just enough shade behind the writing for it to be read.
        val veil = look.veil
        if (ground != null) {
            ground.picture(c)
            c.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, w * .7f, h, fade(look.top, own.back.strength), fade(look.end, own.back.strength), Shader.TileMode.CLAMP) })
            val reach = 190f + title.height
            val over = ground.needed(RectF(EDGE, 100f, w - EDGE, reach), look, 3.6)
            c.drawRect(0f, 0f, w, reach + 220f, Paint().apply { shader = LinearGradient(0f, 0f, 0f, reach + 220f, intArrayOf(fade(veil, over), fade(veil, over), fade(veil, 0f)), floatArrayOf(0f, reach / (reach + 220f), 1f), Shader.TileMode.CLAMP) })
            val under = ground.needed(RectF(EDGE, h - 130f, w - EDGE, h - 60f), look, 3.6)
            c.drawRect(0f, h - 320f, w, h, Paint().apply { shader = LinearGradient(0f, h - 320f, 0f, h, intArrayOf(fade(veil, 0f), fade(veil, under), fade(veil, under)), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP) })
        }
        c.drawText(greeting, EDGE, 148f, paint(42f, plain, alpha = if (own == null) .88f else 1f, track = 0f))
        c.save(); c.translate(EDGE, 190f); title.draw(c); c.restore()

        // The pane of glass that holds the date and time.
        val rows = listOfNotNull(e.place.takeIf { it.isNotBlank() }?.let { R.drawable.ic_pin to it }, e.note.takeIf { it.isNotBlank() }?.let { R.drawable.ic_note to it.replace('\n', ' ') })
        val paneEnd = h - 178f
        val pane = RectF(EDGE - 24, paneEnd - 356f - rows.size * 82f - if (rows.isEmpty()) 0f else 18f, w - EDGE + 24, paneEnd)
        val shape = Path().apply { addRoundRect(pane, 64f, 64f, Path.Direction.CW) }
        c.save(); c.clipOutPath(shape); c.drawPath(shape, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(if (light) 34 else 74, 20, 0, 8); maskFilter = BlurMaskFilter(54f, BlurMaskFilter.Blur.NORMAL) }); c.restore()
        // Over a picture the pane is frosted: what is behind it shows, but softly.
        if (ground != null) {
            c.save(); c.clipPath(shape); ground.frost(c); c.restore()
            c.drawPath(shape, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fade(veil, ground.needed(pane, look, 5.6, frosted = true)) })
        }
        c.drawPath(shape, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fade(Color.WHITE, if (ground != null) .10f else if (light) .72f else .16f) })
        c.drawPath(shape, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; strokeWidth = 2.5f; shader = LinearGradient(pane.left, pane.top, pane.right, pane.bottom, fade(Color.WHITE, .75f), fade(Color.WHITE, .16f), Shader.TileMode.CLAMP) })

        // A torn-off calendar day.
        val day = LocalDate.ofEpochDay(e.day ?: 0)
        val tile = RectF(pane.left + 44, pane.top + 44, pane.left + 44 + 262, pane.top + 44 + 268)
        c.drawRoundRect(tile, 46f, 46f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.tile })
        val onTile = look.onTile
        fun centred(text: String, y: Float, p: TextPaint) = c.drawText(text, tile.centerX() - p.measureText(text) / 2, y, p)
        centred(day.format(MONTH_SHORT), tile.top + 66f, paint(38f, plain, onTile, track = 0f).apply { if (measureText("September") > 230f) textSize = 36f })
        centred(day.dayOfMonth.toString(), tile.top + 214f, paint(164f, bold, onTile, track = -.05f))

        val x = tile.right + 46
        val room = pane.right - 40 - x
        fun fitted(text: String, start: Float, face: Typeface, alpha: Float = 1f): TextPaint { val p = paint(start, face, alpha = alpha); while (p.measureText(text) > room && p.textSize > 26f) p.textSize -= 2f; return p }
        c.drawText(day.format(WEEKDAY), x, tile.top + 62f, fitted(day.format(WEEKDAY), 44f, plain, .9f))
        c.drawText(timeText(e).substringBefore(" to "), x, tile.top + 158f, fitted(timeText(e).substringBefore(" to "), 104f, semi))
        val under = if (e.until != null) "to ${clock(e.until)}" else day.year.toString()
        c.drawText(under, x, tile.top + 226f, fitted(under, 44f, plain, .9f))

        rows.forEachIndexed { i, (icon, text) ->
            val y = pane.top + 356f + i * 82f
            val d = context.getDrawable(icon)!!.mutate().apply { setTint(ink); setBounds((pane.left + 48).toInt(), (y + 2).toInt(), (pane.left + 96).toInt(), (y + 50).toInt()) }
            d.draw(c)
            val p = paint(40f, plain, track = -.01f)
            c.drawText(TextUtils.ellipsize(text, p, pane.width() - 176f, TextUtils.TruncateAt.END).toString(), pane.left + 120, y + 40f, p)
        }

        // Who it is from.
        val foot = h - 84f
        if (from.isNotBlank()) c.drawText(TextUtils.ellipsize("From $from", paint(44f, semi), inner * .62f, TextUtils.TruncateAt.END).toString(), EDGE, foot, paint(44f, semi))
        val mark = paint(34f, plain, alpha = .72f, track = 0f)
        c.drawText("Daybook", w - EDGE - mark.measureText("Daybook"), foot, mark)
        return picture
    }

    /** The part of a picture of [width] by [height] that fills the card. Its spare room is all on one side: across, or up and down. */
    fun part(width: Int, height: Int, at: Float): Rect {
        val scale = max(WIDTH.toFloat() / width, HEIGHT.toFloat() / height)
        val w = (WIDTH / scale).roundToInt().coerceAtMost(width)
        val h = (HEIGHT / scale).roundToInt().coerceAtMost(height)
        val x = ((width - w) * at).roundToInt()
        val y = ((height - h) * at).roundToInt()
        return Rect(x, y, x + w, y + h)
    }

    /** Whether the picture has more to show at the sides (true), above and below (false), or nothing worth moving for (null). */
    fun sideways(width: Int, height: Int): Boolean? = part(width, height, 0f).let { if (width - it.width() > width * .02f) true else if (height - it.height() > height * .02f) false else null }

    /** A picture with its colour over it, also kept small and soft: for the frosted pane, and to measure how bright it is. */
    /** The colours a card with your own picture ends up with. */
    fun lookOn(own: CardPhoto): CardLook = Ground(own).look

    private class Ground(private val own: CardPhoto) {
        private val from = part(own.photo.width, own.photo.height, own.back.at)
        private val brush = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        /** The same, before it was softened: what the writing outside the pane really stands on. */
        private lateinit var sharp: IntArray
        private val soft: Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            // By halves, or most of the picture would be skipped over rather than averaged.
            var step = own.photo
            var cut = from
            while (cut.width() > W * 2) {
                val next = Bitmap.createBitmap((cut.width() / 2).coerceAtLeast(1), (cut.height() / 2).coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                Canvas(next).drawBitmap(step, cut, Rect(0, 0, next.width, next.height), brush)
                step = next; cut = Rect(0, 0, next.width, next.height)
            }
            c.drawBitmap(step, cut, Rect(0, 0, W, H), brush)
            fun over(color: Int) = ColorUtils.setAlphaComponent(color, (255 * own.back.strength).toInt())
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, W * .7f, H.toFloat(), over(own.look.top), over(own.look.end), Shader.TileMode.CLAMP) })
            val px = IntArray(W * H)
            b.getPixels(px, 0, W, 0, 0, W, H)
            sharp = px.copyOf()
            repeat(3) { smooth(px, W, H, 1, W); smooth(px, H, W, W, 1) }
            b.setPixels(px, 0, W, 0, 0, W, H)
        }

        fun picture(c: Canvas) = c.drawBitmap(own.photo, from, RectF(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat()), brush)
        fun frost(c: Canvas) = c.drawBitmap(soft, null, RectF(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat()), brush)

        /** How strong the veil has to be over [area] for the writing to stand out by [least] nearly everywhere in it. */
        fun needed(area: RectF, look: CardLook, least: Double, frosted: Boolean = false): Float {
            val k = W / WIDTH.toFloat()
            val x0 = (area.left * k).toInt().coerceIn(0, W - 1); val x1 = (area.right * k).toInt().coerceIn(x0 + 1, W)
            val y0 = (area.top * k).toInt().coerceIn(0, H - 1); val y1 = (area.bottom * k).toInt().coerceIn(y0 + 1, H)
            val all = if (frosted) IntArray(W * H).also { soft.getPixels(it, 0, W, 0, 0, W, H) } else sharp
            val light = DoubleArray((x1 - x0) * (y1 - y0)) { ColorUtils.calculateLuminance(all[(y0 + it / (x1 - x0)) * W + x0 + it % (x1 - x0)]) }
            val order = light.indices.sortedBy { if (look.pale) light[it] else -light[it] }
            val at = order[order.size / 20]
            val hardest = all[(y0 + at / (x1 - x0)) * W + x0 + at % (x1 - x0)]
            var a = 0f
            while (a < .92f && contrast(look.ink, ColorUtils.blendARGB(hardest, look.veil, a)) < least) a += .04f
            return a
        }

        /** How much veil the top of the card would need: the less, the more of the picture is left. */
        private fun haze(look: CardLook) = needed(RectF(EDGE, 100f, WIDTH - EDGE, 480f), look, 3.6)

        /** On a bright picture with little colour over it dark writing reads better than light, and the other way round. */
        val look: CardLook = own.look.turned().let { other -> if (haze(own.look) > .3f && haze(other) < haze(own.look) - .12f) other else own.look }

        private companion object {
            const val W = 108
            const val H = 135

            /** Averages every pixel with its neighbours along one direction. */
            fun smooth(px: IntArray, length: Int, lines: Int, step: Int, line: Int) {
                val reach = 4
                val out = IntArray(length)
                for (l in 0 until lines) {
                    for (i in 0 until length) {
                        var r = 0; var g = 0; var b = 0
                        for (d in -reach..reach) { val c = px[l * line + (i + d).coerceIn(0, length - 1) * step]; r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255 }
                        val n = reach * 2 + 1
                        out[i] = Color.rgb(r / n, g / n, b / n)
                    }
                    for (i in 0 until length) px[l * line + i * step] = out[i]
                }
            }
        }
    }

    suspend fun write(context: Context, e: Todo, from: String, style: CardStyle, target: OutputStream, own: CardPhoto? = null) = withContext(Dispatchers.Default) {
        target.use { draw(context, e, from, style, own = own).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The background you chose for an event, with its picture no larger than [longSide]; null without one, or when its file is gone. */
    suspend fun photo(context: Context, back: CardBack?, longSide: Int = Photos.CARD_SIDE): CardPhoto? = back?.let { b -> Photos.load(context, b.photo, longSide)?.let { CardPhoto(it, b) } }

    /** False when the app asked for is not on this phone. */
    suspend fun share(context: Context, e: Todo, from: String, style: CardStyle, where: Where, own: CardPhoto? = null): Boolean {
        val folder = File(context.cacheDir, "cards").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val file = File(folder, "invitation-${System.currentTimeMillis()}.png")
        write(context, e, from, style, file.outputStream(), own)
        val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val message = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text(e, from))
            putExtra(Intent.EXTRA_SUBJECT, "Invitation: ${e.title}")
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val intent = when (where) {
            // No type here: see Backup.email for why an email selector needs that.
            Where.EMAIL -> message.apply { selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")) }
            Where.MORE -> Intent.createChooser(message.setType("image/png"), null)
            else -> message.setType("image/png").setPackage(where.app)
        }
        return try { context.startActivity(intent); true } catch (_: ActivityNotFoundException) { false }
    }
}
