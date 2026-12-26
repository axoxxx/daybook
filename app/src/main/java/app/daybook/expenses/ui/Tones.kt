package app.daybook.expenses.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.daybook.expenses.data.Tone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** Lightness, strength and hue in OKLCH, where the same lightness looks equally light in every hue. */
private class Lch(val l: Float, val c: Float, val h: Float)

private fun linear(v: Float) = if (v <= .04045f) v / 12.92f else ((v + .055f) / 1.055f).pow(2.4f)
private fun curved(v: Float) = if (v <= .0031308f) v * 12.92f else 1.055f * v.pow(1 / 2.4f) - .055f

private fun Color.lch(): Lch {
    val r = linear(red); val g = linear(green); val b = linear(blue)
    val l = cbrt(.41222147f * r + .53633254f * g + .06144599f * b)
    val m = cbrt(.2119035f * r + .6806995f * g + .10739696f * b)
    val s = cbrt(.08830246f * r + .28171884f * g + .6299787f * b)
    val a = 1.9779985f * l - 2.4285922f * m + .4505937f * s
    val bb = .02590404f * l + .78277177f * m - .80867577f * s
    return Lch(.21045426f * l + .7936178f * m - .00407205f * s, hypot(a, bb), (atan2(bb, a) * 180 / PI).toFloat())
}

/** The nearest colour a screen can show: strength gives way before lightness or hue does. */
private fun Lch.color(alpha: Float = 1f): Color {
    var strength = c
    while (true) {
        val a = strength * cos(h * PI / 180).toFloat(); val b = strength * sin(h * PI / 180).toFloat()
        val x = (l + .39633778f * a + .21580376f * b).pow(3); val y = (l - .10556135f * a - .06385417f * b).pow(3); val z = (l - .08948418f * a - 1.2914855f * b).pow(3)
        val rgb = floatArrayOf(4.0767417f * x - 3.3077116f * y + .23096994f * z, -1.268438f * x + 2.6097574f * y - .3413194f * z, -.00419609f * x - .7034186f * y + 1.7076147f * z)
        if (strength <= .002f || rgb.all { it in -.0008f..1.0008f }) return Color(curved(rgb[0].coerceIn(0f, 1f)), curved(rgb[1].coerceIn(0f, 1f)), curved(rgb[2].coerceIn(0f, 1f)), alpha)
        strength -= .004f
    }
}

fun contrast(a: Color, b: Color): Float { val x = a.luminance(); val y = b.luminance(); return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f) }

/** [this], made darker or lighter until it reads against [on]. */
private fun Color.readable(on: Color, ratio: Float): Color {
    if (contrast(this, on) >= ratio) return this
    val from = lch(); val step = if (on.luminance() > .5f) -.01f else .01f
    var l = from.l
    while (l in .05f..0.98f) { l += step; val c = Lch(l, from.c, from.h).color(); if (contrast(c, on) >= ratio) return c }
    return this
}

/** The palettes for a colour. Red is drawn by hand; every other colour keeps red's lightness steps, so text reads as well on it. */
fun paletteFor(theme: Long, dark: Boolean): Palette {
    val base = if (dark) DarkPalette else LightPalette
    if (theme == 0L || theme == Tone.RED.color) return base
    val seed = Color(theme).lch()
    val red = LightPalette.accent.lch()
    val scale = (seed.c / red.c).coerceIn(0f, 1.12f)
    val lift = ((seed.l - .52f) * .4f).coerceIn(-.07f, .045f)
    // The glow leans toward the neighbouring hue that looks brighter: red to orange, blue to cyan, purple to pink.
    val lean = if ((seed.h + 360) % 360 in 70f..285f) -1.5f else 1.2f
    fun tone(from: Color, leaning: Boolean = false, moves: Boolean = true): Color {
        val t = from.lch()
        var turn = t.h - red.h; if (turn > 180) turn -= 360; if (turn < -180) turn += 360
        return Lch((t.l + if (moves) lift else 0f).coerceIn(0f, 1f), t.c * scale, seed.h + if (leaning) abs(turn) * lean else 0f).color(from.alpha)
    }
    val accent = if (dark) tone(base.accent, moves = false).readable(base.sheet, 5.5f) else tone(base.accent).readable(Color.White, 5f)
    return Palette(
        dark, base.page, base.card, base.cardEdge, base.sheet, base.ink, base.ink2, base.ink3, base.rule, base.fill,
        accent = accent, tint = tone(base.tint, moves = false), good = base.good, goodTint = base.goodTint, bad = base.bad,
        actionTop = tone(base.actionTop).readable(Color.White, 3.9f), actionEnd = tone(base.actionEnd).readable(Color.White, 5.5f),
        heroDeep = tone(base.heroDeep), heroMid = tone(base.heroMid).readable(Color.White, 5.5f), heroBright = tone(base.heroBright, leaning = true).readable(Color.White, 3.9f), heroGlow = tone(base.heroGlow, leaning = true),
        glass = base.glass, glassSolid = base.glassSolid, glassEdge = base.glassEdge,
    )
}
