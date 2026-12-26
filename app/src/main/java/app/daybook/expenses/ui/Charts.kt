package app.daybook.expenses.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.daybook.expenses.logic.Column as Bin
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.Money
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow

private fun niceCeiling(v: Double): Double {
    if (v <= 0) return 1.0
    val unit = 10.0.pow(ceil(log10(v)) - 1)
    return listOf(1.0, 1.5, 2.0, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0).map { it * unit }.first { it >= v - 1e-6 }
}

/** Spending over time as rounded bars. Touch or slide to read one; the caller says what [picked] is. */
@Composable
fun Bars(bins: List<Bin>, picked: Int, currency: Currency, description: String, height: Dp = 178.dp, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    val text = rememberTextMeasurer()
    val latest by rememberUpdatedState(picked)
    val grow = remember { Animatable(0f) }
    LaunchedEffect(bins) { grow.snapTo(0f); grow.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
    val top = niceCeiling(bins.maxOf { maxOf(it.total, it.before ?: 0) } / 100.0)
    val soft = p.ink2
    // The scale sits in its own margin, so no bar ever runs under a label.
    val marks = remember(top, currency, soft) { listOf(top, top / 2).map { it to text.measure(Money.axis((it * 100).toLong(), currency), Type.tick.copy(color = soft)) } }
    val gutter = marks.maxOf { it.second.size.width } + with(LocalDensity.current) { 10.dp.toPx() }
    fun at(x: Float, width: Float) = ((x - gutter) / ((width - gutter) / bins.size)).toInt().coerceIn(0, bins.lastIndex)

    Canvas(
        Modifier.fillMaxWidth().height(height).semantics { contentDescription = description }
            .pointerInput(bins, gutter) { detectTapGestures { onPick(at(it.x, size.width.toFloat()).let { i -> if (i == latest) -1 else i }) } }
            .pointerInput(bins, gutter) { detectHorizontalDragGestures { change, _ -> onPick(at(change.position.x, size.width.toFloat())) } },
    ) {
        val foot = 24.dp.toPx()
        val head = 8.dp.toPx()
        val plot = size.height - foot - head
        val base = head + plot
        marks.forEach { (v, label) ->
            val y = base - (v / top * plot).toFloat()
            drawLine(p.rule, Offset(gutter, y), Offset(size.width, y), 1.dp.toPx())
            drawText(label, topLeft = Offset(0f, y - label.size.height / 2f))
        }
        val slot = (size.width - gutter) / bins.size
        val paired = bins.any { (it.before ?: 0) > 0 }
        val gap = 2.dp.toPx()
        val bar = if (paired) minOf((slot * .74f - gap) / 2, 13.dp.toPx()) else minOf(slot * .68f, 26.dp.toPx())
        // With few columns each stands in a faint track, which keeps empty days in the picture.
        val tracks = !paired && bins.size <= 16
        bins.forEachIndexed { i, b ->
            val mid = gutter + slot * i + slot / 2
            val strength = if (picked == -1 || picked == i) 1f else .32f
            fun h(v: Long) = (v / 100.0 / top * plot).toFloat() * grow.value
            if (paired) {
                pill(mid - gap / 2 - bar, base, bar, h(b.before ?: 0), p.ink3.copy(alpha = .55f * strength), p.ink3.copy(alpha = .55f * strength))
                pill(mid + gap / 2, base, bar, h(b.total), p.actionTop.copy(alpha = strength), p.actionEnd.copy(alpha = strength))
            } else {
                if (tracks) pill(mid - bar / 2, base, bar, plot, p.fill.copy(alpha = p.fill.alpha * if (b.future) .45f else 1f), p.fill.copy(alpha = p.fill.alpha * if (b.future) .45f else 1f))
                else if (b.total == 0L && !b.future) drawRoundRect(p.ink3.copy(alpha = .4f), Offset(mid - bar / 2, base - 2.dp.toPx()), Size(bar, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
                pill(mid - bar / 2, base, bar, h(b.total), p.actionTop.copy(alpha = strength), p.actionEnd.copy(alpha = strength))
            }
            b.tick?.let { tick ->
                val m = text.measure(tick, Type.tick.copy(color = if (picked == i) p.accent else soft))
                drawText(m, topLeft = Offset((mid - m.size.width / 2f).coerceIn(gutter, maxOf(gutter, size.width - m.size.width)), base + 8.dp.toPx()))
            }
        }
    }
}

private fun DrawScope.pill(x: Float, base: Float, width: Float, height: Float, top: Color, end: Color) {
    if (height < 1f) return
    val h = maxOf(height, minOf(width, 4.dp.toPx()))
    drawRoundRect(Brush.verticalGradient(listOf(top, end), base - h, base), Offset(x, base - h), Size(width, h), CornerRadius(minOf(width / 2, h / 2)))
}

/** The last seven days, each in its track, with today in red. */
@Composable
fun Week(days: List<HomeDay>, currency: Currency, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val most = days.maxOf { it.total }.coerceAtLeast(1)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        days.forEachIndexed { i, d ->
            val today = i == days.lastIndex
            val share by animateFloatAsState(d.total.toFloat() / most, tween(520, easing = FastOutSlowInEasing), label = "day")
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "${d.date.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }}, ${Money.full(d.total, currency)}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.width(26.dp).height(84.dp).clip(Pill).background(p.fill), contentAlignment = Alignment.BottomCenter) {
                    if (d.total > 0) Box(
                        Modifier.fillMaxWidth().height((84 * share).coerceAtLeast(9f).dp).clip(Pill)
                            .background(if (today) Brush.verticalGradient(listOf(p.actionTop, p.actionEnd)) else Brush.verticalGradient(listOf(p.ink3.copy(alpha = .75f), p.ink3.copy(alpha = .75f)))),
                    )
                }
                Text(d.date.dayOfWeek.name.take(1) + d.date.dayOfWeek.name.substring(1, 3).lowercase(), Modifier.padding(top = 7.dp), color = if (today) p.accent else p.ink2, style = Type.tick, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible)
            }
        }
    }
}

class Slice(val label: String, val color: Color, val value: Long)

/** A ring cut into its parts. Tap a part to read it in the middle; tap again for the whole. */
@Composable
fun Donut(slices: List<Slice>, picked: Int, currency: Currency, whole: String, modifier: Modifier = Modifier, size: Dp = 216.dp, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    val total = slices.sumOf { it.value }.coerceAtLeast(1)
    val open = remember { Animatable(0f) }
    LaunchedEffect(slices.map { it.value }) { open.snapTo(0f); open.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val latest by rememberUpdatedState(picked)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.fillMaxSize()
                .semantics { contentDescription = slices.joinToString(", ", "$whole: ") { "${it.label} ${Math.round(it.value * 100.0 / total)}%" } }
                .pointerInput(slices) {
                    detectTapGestures { at ->
                        val dx = at.x - this.size.width / 2f
                        val dy = at.y - this.size.height / 2f
                        if (hypot(dx, dy) < this.size.width * .28f) return@detectTapGestures onPick(-1)
                        val angle = ((atan2(dy, dx) * 180 / PI + 450) % 360) / 360 * total
                        var sum = 0L
                        val i = slices.indexOfFirst { sum += it.value; angle < sum }
                        onPick(if (i == latest) -1 else i)
                    }
                },
        ) {
            val band = this.size.width * .135f
            val r = (this.size.width - band) / 2 - 4.dp.toPx()
            val gap = if (slices.size > 1) (3.dp.toPx() / r * 180 / PI).toFloat() else 0f
            var from = -90f
            slices.forEachIndexed { i, s ->
                val sweep = s.value * 360f / total * open.value
                val on = picked == i
                val wide = if (on) band + 7.dp.toPx() else band
                val body = if (picked == -1 || on) s.color else s.color.copy(alpha = .25f)
                val shown = (sweep - gap).coerceAtLeast(.8f)
                drawArc(
                    Brush.sweepGradient(listOf(body, body), center), from + gap / 2, shown, false, Offset(center.x - r, center.y - r), Size(r * 2, r * 2),
                    style = Stroke(wide, cap = StrokeCap.Butt),
                )
                from += sweep
            }
        }
        val s = slices.getOrNull(picked)
        Column(Modifier.width(size * .56f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(s?.label ?: whole, color = p.ink2, style = Type.small, textAlign = TextAlign.Center, maxLines = 2)
            Sum(s?.value ?: slices.sumOf { it.value }, currency, style = Type.figure, rounded = true, align = TextAlign.Center)
            if (s != null) Text("${Math.round(s.value * 100.0 / total)}%", color = p.accent, style = Type.smallMedium)
        }
    }
}

/** Progress round a circle. */
@Composable
fun Ring(progress: Float, modifier: Modifier = Modifier, size: Dp = 64.dp, band: Dp = 8.dp, color: Color = LocalPalette.current.actionTop, track: Color = LocalPalette.current.fill, content: @Composable () -> Unit = {}) {
    val shown by animateFloatAsState(progress, tween(700, easing = FastOutSlowInEasing), label = "ring")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = band.toPx()
            val inset = Offset(w / 2, w / 2)
            val s = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, inset, s, style = Stroke(w))
            if (shown > 0f) drawArc(color, -90f, 360f * shown, false, inset, s, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun Meter(progress: Float, modifier: Modifier = Modifier, color: Color = LocalPalette.current.actionTop, height: Dp = 8.dp) {
    val shown by animateFloatAsState(progress, tween(600, easing = FastOutSlowInEasing), label = "meter")
    Box(modifier.fillMaxWidth().height(height).clip(Pill).background(LocalPalette.current.fill)) {
        if (shown > 0f) Box(Modifier.fillMaxWidth(shown.coerceAtLeast(.02f)).height(height).clip(Pill).background(Brush.horizontalGradient(listOf(lerp(color, Color.White, .16f), color))))
    }
}
