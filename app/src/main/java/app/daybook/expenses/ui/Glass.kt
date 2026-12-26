package app.daybook.expenses.ui

import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import kotlin.math.ceil

/**
 * What lies behind the glass. Content marked with [backdropSource] is recorded once, and every piece
 * of [glass] draws the part of that recording it covers, blurred and bent at its rim.
 */
@Stable
class Backdrop(val layer: GraphicsLayer) { var origin by mutableStateOf(Offset.Zero) }

val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun rememberBackdrop(): Backdrop = rememberGraphicsLayer().let { remember(it) { Backdrop(it) } }

/** Goes up when anything on screen may have changed, and every pane of glass redraws with it. */
private val beat = mutableIntStateOf(0)

/**
 * Moving a layer (a scroll, an animation) does not redraw the glass that samples it, so this follows
 * every change of state and asks for one more frame. Used once, around the whole app. The beat itself
 * does not count as a change, or the screen would never rest.
 */
@Composable
fun KeepGlassFresh() {
    if (Build.VERSION.SDK_INT < 31) return
    val changes = remember { Channel<Unit>(Channel.CONFLATED) }
    DisposableEffect(Unit) {
        val watch = Snapshot.registerApplyObserver { changed, _ -> if (changed.any { it !== beat }) changes.trySend(Unit) }
        onDispose { watch.dispose() }
    }
    LaunchedEffect(Unit) { for (change in changes) { withFrameNanos { }; beat.intValue++ } }
}

fun Modifier.backdropSource(backdrop: Backdrop): Modifier =
    if (Build.VERSION.SDK_INT < 31) this
    else onGloballyPositioned { backdrop.origin = it.positionInRoot() }.graphicsLayer().drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }

/** A pane of clear glass with rounded corners. On Android 11 and older it is a plain, nearly solid pane. */
@Composable
fun Modifier.glass(
    corner: Dp, backdrop: Backdrop? = LocalBackdrop.current, body: Color = LocalPalette.current.glass,
    blur: Dp = 9.dp, rim: Dp = 16.dp, shadow: Boolean = true, edge: Boolean = true,
): Modifier {
    val p = LocalPalette.current
    val layer = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    val lens = remember { if (Build.VERSION.SDK_INT >= 33) Lens() else null }
    return this.onGloballyPositioned { at = it.positionInRoot() }.graphicsLayer().drawBehind {
        val r = minOf(corner.toPx(), size.minDimension / 2)
        val shape = Path().apply { addRoundRect(RoundRect(size.toRect(), CornerRadius(r))) }
        if (shadow) castShadow(shape, p.dark)
        if (backdrop != null && Build.VERSION.SDK_INT >= 31) {
            beat.intValue
            layer.record(size = IntSize(ceil(size.width).toInt(), ceil(size.height).toInt())) {
                translate(backdrop.origin.x - at.x, backdrop.origin.y - at.y) { drawLayer(backdrop.layer) }
            }
            layer.renderEffect = when {
                Build.VERSION.SDK_INT >= 33 && lens != null -> lens.over(size.width, size.height, r, rim.toPx(), blur.toPx())
                else -> android.graphics.RenderEffect.createBlurEffect(blur.toPx() * 1.6f, blur.toPx() * 1.6f, Shader.TileMode.CLAMP)
            }.asComposeRenderEffect()
            clipPath(shape) { drawLayer(layer) }
            drawPath(shape, body)
        } else drawPath(shape, (if (body == p.glass) p.glassSolid else body).copy(alpha = 1f))
        if (edge) polish(r, p)
    }
}

/** Light catching the upper left edge of the glass and leaving at the lower right. */
fun DrawScope.polish(r: Float, p: Palette, strength: Float = 1f) {
    val line = 1.dp.toPx()
    drawRoundRect(
        Brush.linearGradient(
            0f to p.glassEdge.copy(alpha = p.glassEdge.alpha * strength), .35f to p.glassEdge.copy(alpha = p.glassEdge.alpha * .25f * strength),
            .65f to p.glassEdge.copy(alpha = p.glassEdge.alpha * .12f * strength), 1f to p.glassEdge.copy(alpha = p.glassEdge.alpha * .6f * strength),
            start = Offset.Zero, end = Offset(size.width, size.height),
        ),
        topLeft = Offset(line / 2, line / 2), size = androidx.compose.ui.geometry.Size(size.width - line, size.height - line),
        cornerRadius = CornerRadius(r - line / 2), style = Stroke(line),
    )
}

/** A soft shadow kept outside the shape, since glass would otherwise show it through. */
private fun DrawScope.castShadow(shape: Path, dark: Boolean) {
    if (Build.VERSION.SDK_INT < 28) return
    clipPath(shape, ClipOp.Difference) {
        drawIntoCanvas {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.Black.copy(alpha = .01f).toArgb()
                setShadowLayer(22.dp.toPx(), 0f, 8.dp.toPx(), (if (dark) Color.Black.copy(alpha = .55f) else Color(0xFF1A1016).copy(alpha = .18f)).toArgb())
            }
            it.nativeCanvas.drawPath(shape.asAndroidPath(), paint)
        }
    }
}

@RequiresApi(33)
private class Lens {
    private val shader = RuntimeShader(CODE)

    fun over(width: Float, height: Float, radius: Float, rim: Float, blur: Float): android.graphics.RenderEffect {
        shader.setFloatUniform("size", width, height)
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("rim", minOf(rim, minOf(width, height) / 2))
        return android.graphics.RenderEffect.createChainEffect(
            android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "behind"),
            android.graphics.RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP),
        )
    }

    private companion object {
        /** Bends what is behind the rim inward, the way the rounded edge of a thick pane does, with a trace of colour fringing. */
        const val CODE = """
            uniform shader behind;
            uniform float2 size;
            uniform float radius;
            uniform float rim;

            float edge(float2 p) {
                float2 q = abs(p) - size * 0.5 + radius;
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
            }

            half4 main(float2 at) {
                float2 p = at - size * 0.5;
                float inside = -edge(p);
                if (inside >= rim) return behind.eval(at);
                float t = 1.0 - clamp(inside / rim, 0.0, 1.0);
                float bend = 1.0 - sqrt(max(1.0 - t * t, 0.0));
                float2 n = float2(edge(p + float2(1.0, 0.0)) - edge(p - float2(1.0, 0.0)), edge(p + float2(0.0, 1.0)) - edge(p - float2(0.0, 1.0)));
                n = n / max(length(n), 0.0001);
                float2 to = at - n * bend * rim * 1.5;
                float2 fringe = n * bend * 3.0;
                half4 c = behind.eval(to);
                return half4(behind.eval(to - fringe).r, c.g, behind.eval(to + fringe).b, c.a);
            }
        """
    }
}
