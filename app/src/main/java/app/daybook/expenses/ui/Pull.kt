package app.daybook.expenses.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/** What a pull from the top starts, for every page of the app. */
class Refresh(val busy: State<Boolean>, val sign: State<String>, val go: () -> Unit)

val LocalRefresh = staticCompositionLocalOf<Refresh?> { null }

/** A pull on one page. */
@OptIn(ExperimentalMaterial3Api::class)
@Stable
class Pull(val state: PullToRefreshState, val refresh: Refresh) {
    /** 0 at rest, 1 when letting go starts a refresh, and a little more beyond that. */
    val amount get() = state.distanceFraction.coerceIn(0f, 1.7f)
    /** How far the page moves down to make room for the coin. */
    fun room(density: Density) = with(density) { 74.dp.toPx() } * amount
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberPull(): Pull? {
    val refresh = LocalRefresh.current ?: return null
    val state = rememberPullToRefreshState()
    return remember(state, refresh) { Pull(state, refresh) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Modifier.pulls(pull: Pull?): Modifier = if (pull == null) this else pullToRefresh(pull.refresh.busy.value, pull.state, threshold = 84.dp, onRefresh = pull.refresh.go)

/** Room at the top that opens with the pull. */
fun Modifier.pulledDown(pull: Pull?): Modifier = if (pull == null) this else layout { measurable, constraints ->
    val it = measurable.measure(constraints)
    val room = pull.room(this).roundToInt()
    layout(it.width, it.height + room) { it.place(0, room) }
}

/** A coin that drops in with the pull and flips while the page is refreshed. The ring around it fills until you may let go. */
@Composable
fun BoxScope.Coin(pull: Pull) {
    val away by remember(pull) { derivedStateOf { pull.amount <= .01f } }
    if (away) return
    val p = LocalPalette.current
    val haptic = LocalHapticFeedback.current
    val busy by pull.refresh.busy
    val ready by remember(pull) { derivedStateOf { pull.amount >= 1f } }
    LaunchedEffect(ready) { if (ready && !busy) haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    val turning = busy
    val spin = rememberInfiniteTransition(label = "coin")
    val flip = if (turning) spin.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Restart), "flip") else Still
    val sweep = if (turning) spin.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), "sweep") else Still
    val pen = rememberTextMeasurer()
    val sign = pull.refresh.sign.value
    val size = with(LocalDensity.current) { (if (sign.length > 2) 11.dp else if (sign.length > 1) 15.dp else 22.dp).toSp() }
    val mark = remember(sign, p, size) { pen.measure(sign, Type.title.copy(fontSize = size, lineHeight = size, letterSpacing = Type.small.letterSpacing), maxLines = 1) }

    Box(
        Modifier.align(Alignment.TopCenter).statusBarsPadding().offset { IntOffset(0, (58.dp.toPx() + pull.room(this) / 2 - 26.dp.toPx()).roundToInt()) }.size(52.dp)
            .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = if (busy) "Refreshing" else if (ready) "Let go to refresh" else "Pull to refresh" }
            .graphicsLayer { alpha = (pull.amount * 1.6f).coerceAtMost(1f); val k = .5f + .5f * pull.amount.coerceAtMost(1f); scaleX = k; scaleY = k }
            .drawBehind {
                val line = 2.5.dp.toPx()
                val box = Size(this.size.width - line, this.size.height - line)
                drawArc(Color.White.copy(alpha = .28f), 0f, 360f, false, Offset(line / 2, line / 2), box, style = Stroke(line))
                drawArc(Color.White, -90f + if (turning) sweep.value else 0f, if (turning) 100f else 360f * pull.amount.coerceAtMost(1f), false, Offset(line / 2, line / 2), box, style = Stroke(line, cap = StrokeCap.Round))
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(38.dp).graphicsLayer {
                // Follows the finger first, then turns by itself. The far side carries the same sign, the right way round.
                rotationY = if (turning) flip.value else 180f * (1f - pull.amount.coerceAtMost(1f))
                cameraDistance = 10f * density
            }.drawBehind {
                val turn = if (turning) flip.value else 180f * (1f - pull.amount.coerceAtMost(1f))
                val face = cos(Math.toRadians(turn.toDouble())).toFloat()
                val r = this.size.minDimension / 2
                val body = lerp(Color.White, p.heroGlow, .10f + .22f * (1f - abs(face)))
                drawCircle(Brush.linearGradient(listOf(Color.White, body), Offset.Zero, Offset(this.size.width, this.size.height)), r)
                drawCircle(p.actionEnd.copy(alpha = .22f), r - 3.dp.toPx(), style = Stroke(1.2.dp.toPx()))
                val at = Offset((this.size.width - mark.size.width) / 2f, (this.size.height - mark.size.height) / 2f)
                if (face >= 0) drawText(mark, p.actionEnd, at)
                else { drawContext.canvas.save(); drawContext.transform.scale(-1f, 1f, center); drawText(mark, p.actionEnd, at); drawContext.canvas.restore() }
            },
        )
    }
}

/** The coin at rest. A plain value, which any page may read at any time. */
private object Still : State<Float> { override val value = 0f }
