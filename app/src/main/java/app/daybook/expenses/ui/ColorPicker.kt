package app.daybook.expenses.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.daybook.expenses.R
import app.daybook.expenses.data.Tone

internal val RAINBOW = listOf(0f, 60f, 120f, 180f, 240f, 300f, 360f).map { Color.hsv(it, .85f, .95f) }

/** The ready colours, and a last one that opens the mixer. */
@Composable
fun Swatches(current: Long, onPick: (Long) -> Unit, onMix: () -> Unit) {
    val p = LocalPalette.current
    val own = Tone.entries.none { it.color == current }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        (Tone.entries.toList<Tone?>() + null).chunked(5).forEach { row ->
            Row {
                row.forEach { t ->
                    val on = if (t == null) own else t.color == current
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(48.dp).press(label = t?.label ?: "Your own colour") { if (t == null) onMix() else onPick(t.color) }.semantics { selected = on; contentDescription = t?.label ?: "Your own colour" }
                                .then(if (on) Modifier.border(2.5.dp, p.accent, CircleShape) else Modifier),
                            contentAlignment = Alignment.Center,
                        ) {
                            val look = remember(t, current) { paletteFor(t?.color ?: current, false) }
                            val fill = if (t == null) Brush.sweepGradient(RAINBOW) else Brush.linearGradient(listOf(look.heroGlow, look.heroBright, look.heroMid))
                            Box(Modifier.size(38.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
                                if (t == null) Box(Modifier.size(26.dp).clip(CircleShape).background(if (own) look.actionEnd else Color.White), contentAlignment = Alignment.Center) {
                                    Glyph(if (own) R.drawable.ic_check else R.drawable.ic_plus, if (own) Color.White else Color(0xFF26222A), 14.dp)
                                } else if (on) Glyph(R.drawable.ic_check, Color.White, 17.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Mix any colour, with a small page above it showing how the app will look, or the icon [tile] when the colour is for a type. */
@Composable
fun ColorSheet(current: Long, tile: Int? = null, onDone: (Long) -> Unit) {
    val p = LocalPalette.current
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(current.toInt(), it) } }
    var hue by rememberSaveable { mutableFloatStateOf(start[0]) }
    var strength by rememberSaveable { mutableFloatStateOf(start[1]) }
    var light by rememberSaveable { mutableFloatStateOf(start[2]) }
    val color = Color.hsv(hue.coerceIn(0f, 360f), strength, light)
    var typed by rememberSaveable { mutableStateOf(code(color)) }
    var wrong by rememberSaveable { mutableStateOf(false) }
    fun mix(h: Float = hue, s: Float = strength, v: Float = light) { hue = h; strength = s; light = v; typed = code(Color.hsv(h.coerceIn(0f, 360f), s, v)); wrong = false }

    SheetTitle(if (tile == null) "Your own colour" else "Any colour")
    Scrolling {
        Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val look = remember(color, p.dark) { paletteFor(color.argb, p.dark) }
            if (tile != null) Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(22.dp)).background(p.fill), contentAlignment = Alignment.Center) { Tile(tile, color.argb, 62.dp, glow = true) }
            else Row(
                Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(22.dp)).background(look.page).drawBehind { heroLight(look, size.height * 1.7f) }.padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Spent today", color = Color.White.copy(alpha = .84f), style = Type.small)
                    Text("1,260", color = Color.White, style = Type.large)
                }
                Text("Add", Modifier.clip(Pill).background(Brush.verticalGradient(listOf(look.actionTop, look.actionEnd))).border(1.dp, Color.White.copy(alpha = .35f), Pill).padding(horizontal = 22.dp, vertical = 12.dp), color = Color.White, style = Type.strong)
            }
            Box(
                Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = "Strength and brightness" }.follow { x, y -> mix(s = x, v = 1f - y) }.drawBehind {
                    val round = CornerRadius(20.dp.toPx())
                    drawRoundRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f))), cornerRadius = round)
                    drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), cornerRadius = round)
                    knob(Offset(size.width * strength, size.height * (1f - light)), color)
                },
            )
            Box(
                Modifier.fillMaxWidth().height(34.dp).semantics {
                    contentDescription = "Hue"; progressBarRangeInfo = ProgressBarRangeInfo(hue, 0f..360f); setProgress { mix(h = it.coerceIn(0f, 360f)); true }
                }.follow { x, _ -> mix(h = x * 360f) }.drawBehind {
                    val band = 18.dp.toPx()
                    drawRoundRect(Brush.horizontalGradient(RAINBOW), Offset(0f, (size.height - band) / 2), Size(size.width, band), CornerRadius(band / 2))
                    knob(Offset(size.width * hue / 360f, size.height / 2), Color.hsv(hue.coerceIn(0f, 360f), .85f, .95f))
                },
            )
            Box(Modifier.clip(RoundedCornerShape(20.dp)).background(p.fill)) {
                Field(
                    "Colour code", typed, { v ->
                        typed = v; wrong = false
                        parse(v)?.let { c -> FloatArray(3).also { android.graphics.Color.colorToHSV(c.toInt(), it) }.let { hue = it[0]; strength = it[1]; light = it[2] } }
                    }, hint = "#1F55D6", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    error = if (wrong) "Use six letters or digits, like #1F55D6" else null,
                )
            }
            if (tile == null) Text("Very light colours are deepened a little so white text stays easy to read.", color = p.ink2, style = Type.small)
            MainButton("Use this colour", Modifier.fillMaxWidth()) { if (parse(typed) == null) wrong = true else onDone(color.argb) }
            Spacer(Modifier.height(2.dp))
        }
    }
}

/** A value from 0 to 1 on a band, with its name on the left and what it means now on the right. */
@Composable
fun Slide(label: String, value: Float, now: String, band: Brush, knob: Color, onChange: (Float) -> Unit) {
    val p = LocalPalette.current
    val change by rememberUpdatedState(onChange)
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, Modifier.weight(1f), color = p.ink, style = Type.medium)
            Text(now, color = p.ink2, style = Type.medium)
        }
        Box(
            Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = "$label, $now"; progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f); setProgress { change(it.coerceIn(0f, 1f)); true } }
                .follow { x, _ -> change(x) }.drawBehind {
                    val high = 18.dp.toPx()
                    val top = Offset(0f, (size.height - high) / 2)
                    drawRoundRect(p.fill, top, Size(size.width, high), CornerRadius(high / 2))
                    drawRoundRect(band, top, Size(size.width, high), CornerRadius(high / 2))
                    drawRoundRect(p.rule, top, Size(size.width, high), CornerRadius(high / 2), style = Stroke(1.dp.toPx()))
                    knob(Offset(13.dp.toPx() + (size.width - 26.dp.toPx()) * value, size.height / 2), knob)
                },
        )
    }
}

private fun code(c: Color) = "#%06X".format(java.util.Locale.US, c.argb and 0xFFFFFF)
private fun parse(text: String): Long? = text.trim().removePrefix("#").takeIf { t -> t.length == 6 && t.all { it.isDigit() || it.uppercaseChar() in 'A'..'F' } }?.let { 0xFF000000 or it.toLong(16) }

private fun DrawScope.knob(at: Offset, color: Color) {
    val r = 13.dp.toPx()
    val c = Offset(at.x.coerceIn(r, size.width - r), at.y.coerceIn(r, size.height - r))
    drawCircle(Color.Black.copy(alpha = .18f), r + 1.dp.toPx(), c + Offset(0f, 1.dp.toPx()))
    drawCircle(color, r, c)
    drawCircle(Color.White, r - 1.5.dp.toPx(), c, style = Stroke(3.dp.toPx()))
}

/** Reports where a finger is, from 0 to 1 each way, from the first touch until it lifts. */
private fun Modifier.follow(at: (Float, Float) -> Unit) = pointerInput(Unit) {
    fun tell(o: Offset) = at((o.x / size.width).coerceIn(0f, 1f), (o.y / size.height).coerceIn(0f, 1f))
    awaitEachGesture {
        val down = awaitFirstDown(); down.consume(); tell(down.position)
        while (true) {
            val move = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            if (!move.pressed) break
            move.consume(); tell(move.position)
        }
    }
}
