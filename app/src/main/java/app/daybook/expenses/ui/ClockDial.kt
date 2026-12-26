package app.daybook.expenses.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Chooses a time on a clock face: the hour first, then the minute. There is one value for each, and the
 * figures at the top, the hand and the marked number are all drawn from it, so they always agree.
 */
@Composable
fun TimeDialog(start: LocalTime, onClose: () -> Unit, onPick: (LocalTime) -> Unit) {
    val p = LocalPalette.current
    var hour by rememberSaveable { mutableIntStateOf(start.hour) }
    var minute by rememberSaveable { mutableIntStateOf(start.minute) }
    var minutes by rememberSaveable { mutableStateOf(false) }
    val afternoon = hour >= 12
    fun turn(by: Int) { val m = (hour * 60 + minute + by).mod(1440); hour = m / 60; minute = m % 60 }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(horizontal = 24.dp, vertical = 16.dp).widthIn(max = 360.dp).clip(RoundedCornerShape(32.dp)).background(p.sheet)
                .verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(if (minutes) "Choose the minute" else "Choose the hour", Modifier.fillMaxWidth().semantics { heading() }, color = p.ink, style = Type.title)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Figure(twelve(hour).toString(), "Hour, ${twelve(hour)}", !minutes, Modifier.weight(1f), { turn(-60) }, { turn(60) }) { minutes = false }
                Text(":", Modifier.width(20.dp).padding(start = 5.dp), color = p.ink2, style = Type.figure)
                Figure(minute.toString().padStart(2, '0'), "Minute, $minute", minutes, Modifier.weight(1f), { turn(-1) }, { turn(1) }) { minutes = true }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.width(62.dp).height(72.dp).clip(RoundedCornerShape(20.dp)).background(p.fill).padding(3.dp)) {
                    listOf(false, true).forEach { pm ->
                        val on = pm == afternoon
                        Box(
                            Modifier.weight(1f).fillMaxWidth().press(role = Role.RadioButton, sink = .95f) { hour = hour % 12 + if (pm) 12 else 0 }.semantics { selected = on }
                                .clip(RoundedCornerShape(17.dp)).background(if (on) p.actionEnd else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) { Text(if (pm) "PM" else "AM", color = if (on) Color.White else p.ink2, style = Type.smallMedium) }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            if (minutes) Dial(minute, 60, 5, { it.toString().padStart(2, '0') }, { if (it == 1) "1 minute" else "$it minutes" }, { minute = it })
            else Dial(hour % 12, 12, 1, { twelve(it).toString() }, { "${twelve(it)} o\u2019clock" }, { hour = it + if (hour >= 12) 12 else 0 }) { minutes = true }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClose) { Text("Cancel", color = p.accent, style = Type.medium) }
                TextButton({ onPick(LocalTime.of(hour, minute)) }) { Text("Set", color = p.accent, style = Type.strong) }
            }
        }
    }
}

private fun twelve(hour: Int) = if (hour % 12 == 0) 12 else hour % 12

@Composable
private fun Figure(text: String, spoken: String, on: Boolean, modifier: Modifier, less: () -> Unit, more: () -> Unit, onClick: () -> Unit) {
    val p = LocalPalette.current
    val size = with(LocalDensity.current) { 40.dp.toSp() }
    Box(
        modifier.height(72.dp).press(sink = .97f, onClick = onClick).semantics {
            selected = on; contentDescription = spoken
            customActions = listOf(CustomAccessibilityAction("One more") { more(); true }, CustomAccessibilityAction("One less") { less(); true })
        }.clip(RoundedCornerShape(20.dp)).background(if (on) p.tint else p.fill),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (on) p.accent else p.ink, style = Type.hero.copy(fontSize = size, lineHeight = size, letterSpacing = Type.figure.letterSpacing), maxLines = 1) }
}

/** A round face with [count] places and a number at every [step]. Tap a number, or drag the hand around. */
@Composable
private fun Dial(value: Int, count: Int, step: Int, label: (Int) -> String, spoken: (Int) -> String, onChange: (Int) -> Unit, onDone: () -> Unit = {}) = BoxWithConstraints {
    // Always round, and a little smaller on a narrow phone.
    val face = minOf(maxWidth, 256.dp)
    val reach = face / 2 - 28.dp
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val pen = rememberTextMeasurer()
    val plain = Type.medium.copy(fontSize = with(density) { 16.dp.toSp() }, lineHeight = with(density) { 20.dp.toSp() })
    val strong = Type.strong.copy(fontSize = plain.fontSize, lineHeight = plain.lineHeight)
    val now by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)

    fun set(to: Int) { if (to != now) { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); change(to) } }

    Box(
        Modifier.size(face).clip(CircleShape).background(p.fill)
            .pointerInput(count, step) {
                fun at(o: Offset): Int = (angleOf(o - Offset(size.width / 2f, size.height / 2f)) / (2 * PI) * count).roundToInt().mod(count)
                // A finger that lands next to a number means that number; between two of them it means the minute itself.
                fun near(v: Int) = when (v % step) { 1 -> v - 1; step - 1 -> (v + 1) % count; else -> v }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    set(if (step > 2) near(at(down.position)) else at(down.position))
                    var dragging = false
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (c.changedToUp()) { c.consume(); break }
                        if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) dragging = true
                        if (dragging) set(at(c.position))
                        c.consume()
                    }
                    done()
                }
            }
            .drawBehind {
                val middle = Offset(size.width / 2, size.height / 2)
                val far = reach.toPx()
                fun spot(v: Int, away: Float = far): Offset { val a = v * 2 * PI / count; return middle + Offset((sin(a) * away).toFloat(), (-cos(a) * away).toFloat()) }
                val tip = spot(value)
                if (step > 1) for (v in 0 until count) if (v % step != 0) drawCircle(p.ink3.copy(alpha = .7f), 1.2.dp.toPx(), spot(v, size.width / 2 - 8.dp.toPx()))
                drawLine(p.actionEnd, middle, tip, 2.5.dp.toPx(), StrokeCap.Round)
                drawCircle(p.actionEnd, 4.dp.toPx(), middle)
                for (v in 0 until count step step) {
                    // The hand covers its nearest numbers; they step aside so that only the chosen one is read.
                    val apart = abs(v - value).let { minOf(it, count - it) } * (60 / count)
                    if (apart < 4) continue
                    val text = pen.measure(label(v), plain)
                    drawText(text, p.ink, spot(v) - Offset(text.size.width / 2f, text.size.height / 2f))
                }
                drawCircle(p.actionEnd, Knob.toPx(), tip)
                val text = pen.measure(label(value), strong)
                drawText(text, Color.White, tip - Offset(text.size.width / 2f, text.size.height / 2f))
            },
        contentAlignment = Alignment.Center,
    ) {
        // The same numbers for a screen reader, which cannot see what is drawn.
        for (v in 0 until count step step) {
            val a = v * 2 * PI / count
            Box(
                Modifier.offset { IntOffset((sin(a) * reach.toPx()).roundToInt(), (-cos(a) * reach.toPx()).roundToInt()) }.size(40.dp)
                    .semantics { contentDescription = spoken(v); selected = v == value; onClick { set(v); done(); true } },
            )
        }
    }
}

/** Clockwise from twelve, in radians. */
private fun angleOf(o: Offset): Double = atan2(o.x.toDouble(), -o.y.toDouble()).let { if (it < 0) it + 2 * PI else it }

private val Knob: Dp = 22.dp
