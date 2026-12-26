package app.daybook.expenses.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangedIgnoreConsumed
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/** The scrolling part of a page or sheet, so that something being dragged can pull it along at its edges. */
class Scroller(val state: ScrollState, val top: Dp, val bottom: Dp) { var node: LayoutCoordinates? = null }

val LocalScroller = staticCompositionLocalOf<Scroller?> { null }

/**
 * Things that can be put in another order: touch and hold one, then drag it. Works in anything that lays out
 * all its children (a wrapping row, a [Grid]); each child wears [movable].
 */
@Stable
class Shelf internal constructor(private val scope: CoroutineScope, private val haptic: HapticFeedback, private val scroller: Scroller?, private val edges: Pair<Float, Float>) {
    var held by mutableStateOf<Any?>(null); private set
    internal var keys: List<Any> = emptyList()
    internal var onMove: (Int, Int) -> Unit = { _, _ -> }
    internal var onDrop: () -> Unit = {}
    internal val spots = HashMap<Any, Spot>()
    /** Where the finger is, inside the layout. */
    internal var point by mutableStateOf(Offset.Zero)
    internal var grab = Offset.Zero
    private var finger = Offset.Zero
    private var width = 0f
    private var waiting = false
    private var pull: Job? = null

    internal fun ready() { waiting = false }

    /** Where the held thing is drawn. It does not leave the layout at the sides. */
    internal fun corner(spot: Spot): Offset = (point - grab).let { Offset(it.x.coerceIn(0f, (width - spot.size.width).coerceAtLeast(0f)), it.y) }

    internal fun pick(spot: Spot, at: Offset) {
        val node = spot.node ?: return
        finger = at
        grab = node.windowToLocal(at)
        val parent = node.parentLayoutCoordinates ?: return
        point = parent.windowToLocal(at)
        width = parent.size.width.toFloat()
        waiting = false
        held = spot.key
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    internal fun drag(at: Offset) {
        finger = at
        settle()
        if (pull?.isActive != true) pull = scroller?.takeIf { pace(it) != 0f }?.let { s -> scope.launch { while (isActive && held != null && follow(s)) withFrameNanos { } } }
    }

    /** How fast to scroll: only while the finger is near the top or the bottom. */
    private fun pace(s: Scroller): Float {
        val view = s.node?.takeIf { it.isAttached }?.boundsInWindow() ?: return 0f
        val over = (view.top + edges.first - finger.y).coerceAtLeast(0f)
        val under = (finger.y - view.bottom + edges.second).coerceAtLeast(0f)
        return ((if (over > 0) -over else under) * .16f).coerceIn(-28f, 28f)
    }

    private fun follow(s: Scroller): Boolean {
        val by = pace(s)
        if (by == 0f || s.state.dispatchRawDelta(by) == 0f) return false
        settle()
        return true
    }

    private fun settle() {
        val spot = held?.let(spots::get) ?: return
        point = spot.node?.takeIf { it.isAttached }?.parentLayoutCoordinates?.windowToLocal(finger) ?: return
        if (waiting) return
        val middle = corner(spot) + Offset(spot.size.width / 2, spot.size.height / 2)
        val other = spots.values.firstOrNull { it !== spot && it.at.isSpecified && Rect(it.at, it.size).contains(middle) } ?: return
        val from = keys.indexOf(spot.key)
        val i = keys.indexOf(other.key)
        if (from < 0 || i < 0) return
        // Things of one size swap places as soon as they overlap. Otherwise the side of the middle decides, or a small one would hop back and forth over a wide one.
        val to = if (abs(other.size.width - spot.size.width) < 2) i else {
            val slot = if (middle.x < other.at.x + other.size.width / 2) i else i + 1
            if (slot > from) slot - 1 else slot
        }
        if (to == from) return
        waiting = true
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        onMove(from, to)
    }

    internal fun drop() {
        val spot = held?.let(spots::get)
        pull?.cancel()
        if (spot != null && spot.at.isSpecified) glide(spot, corner(spot) - spot.at)
        val was = held
        held = null
        if (was != null) onDrop()
    }

    /** Lets [spot] slide from [from] to where it belongs. */
    internal fun glide(spot: Spot, from: Offset) {
        spot.from = from
        spot.fresh = true
        scope.launch { spot.left.snapTo(1f); spot.fresh = false; spot.left.animateTo(0f, spring(dampingRatio = .82f, stiffness = 480f)) }
    }
}

internal class Spot(val key: Any) {
    var node: LayoutCoordinates? = null
    var at = Offset.Unspecified
    var size = Size.Zero
    var from = Offset.Zero
    /** Set until the slide begins, so that nothing is drawn at its new place for a single frame first. */
    var fresh = false
    val left = Animatable(0f)
}

/** [onMove] changes the order while dragging; [onDrop] is called once, at the end, to keep it. */
@Composable
fun rememberShelf(keys: List<Any>, onDrop: () -> Unit = {}, onMove: (from: Int, to: Int) -> Unit): Shelf {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val scroller = LocalScroller.current
    val density = LocalDensity.current
    val shelf = remember(scroller) { Shelf(scope, haptic, scroller, with(density) { (scroller?.top ?: 0.dp).toPx() to (scroller?.bottom ?: 0.dp).toPx() }) }
    SideEffect {
        if (shelf.keys != keys) { shelf.keys = keys; shelf.ready() }
        shelf.onMove = onMove
        shelf.onDrop = onDrop
    }
    return shelf
}

/** One thing on the [shelf]. It rises on a plate of [shape] while it is held. */
@Composable
fun Modifier.movable(shelf: Shelf, key: Any, shape: Shape): Modifier {
    val p = LocalPalette.current
    val spot = remember(shelf, key) { Spot(key) }
    DisposableEffect(spot) { shelf.spots[key] = spot; onDispose { if (shelf.spots[key] === spot) shelf.spots.remove(key) } }
    val held = shelf.held == key
    val lift by animateFloatAsState(if (held) 1f else 0f, spring(dampingRatio = .7f, stiffness = 600f), label = "lift")
    return this.zIndex(if (held) 2f else if (lift > 0f) 1f else 0f)
        .onPlaced { spot.node = it }
        .semantics {
            val i = shelf.keys.indexOf(key)
            fun to(label: String, by: Int) = CustomAccessibilityAction(label) { val at = shelf.keys.indexOf(key); if (at + by in shelf.keys.indices) { shelf.onMove(at, at + by); shelf.onDrop() }; true }
            if (shelf.keys.size > 1) customActions = listOfNotNull(to("Move earlier", -1).takeIf { i > 0 }, to("Move later", 1).takeIf { i < shelf.keys.lastIndex })
        }
        .pointerInput(shelf, key) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (shelf.keys.size < 2) return@awaitEachGesture
                val long = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                shelf.pick(spot, (spot.node ?: return@awaitEachGesture).localToWindow(long.position))
                try {
                    // Taken before anything below or above sees them: no scrolling, no tap at the end.
                    while (true) {
                        val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        val up = c.changedToUpIgnoreConsumed()
                        if (!up && c.positionChangedIgnoreConsumed()) spot.node?.takeIf { it.isAttached }?.let { shelf.drag(it.localToWindow(c.position)) }
                        c.consume()
                        if (up) break
                    }
                } finally { shelf.drop() }
            }
        }
        .layout { measurable, constraints ->
            val it = measurable.measure(constraints)
            layout(it.width, it.height) {
                val here = coordinates?.positionInParent() ?: Offset.Zero
                val left = spot.left.value
                val shift = if (held) {
                    spot.at = here
                    shelf.corner(spot) - here
                } else {
                    if (spot.at.isSpecified && spot.at != here) shelf.glide(spot, spot.at + spot.from * (if (spot.fresh) 1f else left) - here)
                    spot.at = here
                    spot.from * (if (spot.fresh) 1f else left)
                }
                spot.size = Size(it.width.toFloat(), it.height.toFloat())
                it.placeWithLayer(shift.round()) { scaleX = 1f + .04f * lift; scaleY = 1f + .04f * lift }
            }
        }
        .then(if (held) Modifier.shadow(14.dp, shape).background(p.sheet, shape) else Modifier)
}

/** Equal columns. Unlike rows inside a column, its children keep their identity when they change places. */
@Composable
fun Grid(columns: Int, modifier: Modifier = Modifier, gap: Dp = 0.dp, line: Dp = gap, content: @Composable () -> Unit) = Layout(content, modifier) { all, c ->
    val between = gap.roundToPx()
    val under = line.roundToPx()
    val width = ((c.maxWidth - between * (columns - 1)) / columns).coerceAtLeast(0)
    val placed = all.map { it.measure(Constraints.fixedWidth(width)) }
    val tops = ArrayList<Int>()
    var y = 0
    placed.chunked(columns).forEach { row -> tops += y; y += row.maxOf { it.height } + under }
    layout(c.maxWidth, (y - under).coerceAtLeast(0)) { placed.forEachIndexed { i, it -> it.place(i % columns * (width + between), tops[i / columns]) } }
}

fun <T> List<T>.moved(from: Int, to: Int): List<T> = if (from !in indices || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }
