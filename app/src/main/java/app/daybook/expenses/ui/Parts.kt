package app.daybook.expenses.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import app.daybook.expenses.R
import app.daybook.expenses.logic.Currency
import app.daybook.expenses.logic.Money
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** The left and right edge of every page. */
val Edge = 18.dp
val CardShape = RoundedCornerShape(26.dp)
val Pill = CircleShape

/** Room under the last thing on a page for the floating tab bar. */
val TabBarRoom = 112.dp

@Composable
fun Glyph(@DrawableRes icon: Int, tint: Color, size: Dp = 22.dp, description: String? = null) =
    Icon(painterResource(icon), description, Modifier.size(size), tint)

/** A press that gives a little, like a real button. */
fun Modifier.press(enabled: Boolean = true, role: Role = Role.Button, label: String? = null, sink: Float = .97f, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) sink else 1f, spring(dampingRatio = .6f, stiffness = 700f), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (down) .86f else 1f }
        .clickable(source, null, enabled, label, role, onClick)
}

// The page

/** Red light at the top of a page, brightest at the upper right, gone by the time the reading starts. */
fun DrawScope.heroLight(p: Palette, height: Float) {
    val w = size.width
    drawRect(Brush.verticalGradient(0f to p.heroDeep, .40f to p.heroMid, .74f to p.heroBright, 1f to p.heroBright, startY = 0f, endY = height), size = Size(w, height))
    drawRect(Brush.radialGradient(listOf(p.heroGlow.copy(alpha = .78f), Color.Transparent), Offset(w * 1.02f, height * .30f), w * .82f), size = Size(w, height))
    drawRect(Brush.radialGradient(listOf(p.heroDeep.copy(alpha = .85f), Color.Transparent), Offset(0f, 0f), w * .95f), size = Size(w, height))
    drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = if (p.dark) .05f else .13f), Color.Transparent), Offset(w * .22f, height * .62f), w * .55f), size = Size(w, height))
    drawRect(Brush.verticalGradient(0f to p.page.copy(alpha = 0f), .55f to p.page.copy(alpha = 0f), .80f to p.page.copy(alpha = .55f), 1f to p.page, startY = 0f, endY = height), size = Size(w, height + 1f))
}

/** Light icons over the red, dark ones once white content has scrolled under them. */
@Composable
private fun StatusIcons(overHero: Boolean) {
    val view = LocalView.current
    val dark = LocalPalette.current.dark
    SideEffect {
        val window = generateSequence(view.context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !overHero && !dark
    }
}

/**
 * A page: a large title on red light, then cards. Once you scroll, the title moves into a strip of
 * glass at the top. [lead] sits on the red, under the title.
 */
@Composable
fun Page(
    title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, heroHeight: Dp = 380.dp, bottom: Dp = TabBarRoom,
    scroll: ScrollState = rememberScrollState(), smallTitle: Boolean = false, footer: (@Composable () -> Unit)? = null, refreshes: Boolean = footer == null,
    lead: @Composable ColumnScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    val scrolled by remember { derivedStateOf { scroll.value > 120 } }
    val behind = rememberBackdrop()
    val pull = if (refreshes) rememberPull() else null
    val scroller = remember(scroll) { Scroller(scroll, 130.dp, if (footer == null) bottom + 40.dp else 70.dp) }
    Box(Modifier.fillMaxSize().background(p.page).pulls(pull)) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Column(
                Modifier.weight(1f).onPlaced { scroller.node = it }.backdropSource(behind).background(p.page)
                    .drawBehind { translate(top = -scroll.value.toFloat()) { heroLight(p, heroHeight.toPx() + (pull?.room(this) ?: 0f)) } }
                    .verticalScroll(scroll),
            ) {
                Column(Modifier.fillMaxWidth().statusBarsPadding().pulledDown(pull).padding(top = if (smallTitle) 64.dp else 60.dp)) {
                    if (!smallTitle) Text(title, Modifier.padding(horizontal = Edge).semantics { heading() }, color = Color.White, style = Type.large, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    lead()
                }
                androidx.compose.runtime.CompositionLocalProvider(LocalScroller provides scroller) { content() }
                Spacer(Modifier.height(if (footer == null) bottom else 20.dp))
            }
            if (footer != null) Box(Modifier.fillMaxWidth().background(p.page).navigationBarsPadding().padding(horizontal = Edge, vertical = 10.dp)) { footer() }
        }
        TopBar(title, scrolled, smallTitle, behind, onBack, actions)
        if (pull != null) Coin(pull)
    }
}

@Composable
fun BoxScope.TopBar(title: String, scrolled: Boolean, alwaysTitled: Boolean, behind: Backdrop, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit) {
    val p = LocalPalette.current
    val shown by animateFloatAsState(if (scrolled) 1f else 0f, label = "bar")
    StatusIcons(!scrolled)
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
        if (shown > 0f) Box(Modifier.matchParentSize().graphicsLayer { alpha = shown }.glass(0.dp, behind, body = p.page.copy(alpha = .62f), blur = 14.dp, rim = 0.dp, shadow = false, edge = false).drawBehind { drawRect(p.rule, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) })
        Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = Edge - 4.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.runtime.CompositionLocalProvider(LocalOverHero provides !scrolled) {
                if (onBack != null) RoundButton(R.drawable.ic_back, "Back", onClick = onBack)
                Text(
                    title, Modifier.weight(1f).padding(horizontal = 12.dp).graphicsLayer { alpha = if (alwaysTitled) 1f else shown },
                    color = if (scrolled) p.ink else Color.White, style = Type.heading, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
    }
}

/** Whether a control sits on the red light, where it turns white. */
val LocalOverHero = androidx.compose.runtime.compositionLocalOf { false }

@Composable
fun RoundButton(@DrawableRes icon: Int, description: String, badge: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    val over = LocalOverHero.current
    val ink by animateColorAsState(if (over) Color.White else p.ink, label = "ink")
    val body by animateColorAsState(if (over) Color.White.copy(alpha = .17f) else p.card, label = "body")
    Box(
        Modifier.size(44.dp).press(enabled, sink = .9f, onClick = onClick).clip(CircleShape).background(body).drawBehind { polish(size.minDimension / 2, p, if (over) .55f else .8f) }
            .graphicsLayer { alpha = if (enabled) 1f else .4f },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(icon, ink, 21.dp, description)
        if (badge) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(8.dp).clip(CircleShape).background(if (over) Color.White else p.accent))
    }
}

// Cards and rows

@Composable
fun Card(modifier: Modifier = Modifier, shape: Shape = CardShape, padding: PaddingValues = PaddingValues(18.dp), onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.press(sink = .985f, onClick = onClick) else Modifier)
            .clip(shape).background(p.card).border(1.dp, p.cardEdge, shape).padding(padding),
        content = content,
    )
}

/** A card holding a list; its rows run to the edges. */
@Composable
fun ListCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Card(modifier.padding(horizontal = Edge), padding = PaddingValues(vertical = 6.dp), content = content)

@Composable
fun Heading(text: String, action: String? = null, onAction: () -> Unit = {}) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(start = Edge + 4.dp, end = Edge, top = 26.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, color = p.ink, style = Type.title)
        if (action != null) Text(action, Modifier.press(onClick = onAction).padding(horizontal = 6.dp, vertical = 6.dp), color = p.accent, style = Type.medium)
    }
}

/** The two ends of a tile's gradient: a lighter, shifted hue at the upper left and a deeper one at the lower right. */
private fun tileEnds(color: Long): Pair<Color, Color> {
    val hsl = FloatArray(3).also { androidx.core.graphics.ColorUtils.colorToHSL(color.toInt(), it) }
    val turn = when { hsl[1] < .2f -> 0f; hsl[0] < 60f -> 13f; hsl[0] < 180f -> -16f; hsl[0] < 225f -> -14f; hsl[0] < 290f -> 20f; else -> 18f }
    fun step(degrees: Float, light: Float) = Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf((hsl[0] + degrees + 360f) % 360f, (hsl[1] + .04f).coerceAtMost(1f).takeIf { turn != 0f } ?: hsl[1], (hsl[2] + light).coerceIn(0f, 1f))))
    return step(turn, .08f) to step(-turn / 2, -.09f)
}

/** A solid white symbol on a glossy tile of the type's colour. [glow] adds a soft shadow of that colour, for tiles that stand alone. */
@Composable
fun Tile(@DrawableRes icon: Int, color: Long, size: Dp = 42.dp, glow: Boolean = false) {
    val (light, deep) = remember(color) { tileEnds(color) }
    val dark = LocalPalette.current.dark
    val shape = RoundedCornerShape(size * .32f)
    val symbol = painterResource(icon)
    Box(
        Modifier.size(size)
            .then(if (glow) Modifier.dropShadow(shape) { radius = 11.dp.toPx(); offset = Offset(0f, 5.dp.toPx()); this.color = deep; alpha = if (dark) .45f else .34f } else Modifier)
            .drawWithCache {
                val round = CornerRadius(size.toPx() * .32f)
                val line = 1.dp.toPx()
                val fill = Brush.linearGradient(listOf(light, deep), Offset(this.size.width * .1f, 0f), Offset(this.size.width * .9f, this.size.height))
                val light1 = Brush.radialGradient(listOf(Color.White.copy(alpha = .34f), Color.Transparent), Offset(this.size.width * .2f, 0f), this.size.width * .95f)
                val rim = Brush.linearGradient(0f to Color.White.copy(alpha = .70f), .45f to Color.White.copy(alpha = .06f), 1f to Color.White.copy(alpha = .30f))
                val s = this.size.width * .59f
                val at = (this.size.width - s) / 2
                val shade = ColorFilter.tint(deep.copy(alpha = .30f))
                val white = ColorFilter.tint(Color.White)
                onDrawBehind {
                    drawRoundRect(fill, cornerRadius = round)
                    drawRoundRect(light1, cornerRadius = round)
                    drawRoundRect(rim, Offset(line / 2, line / 2), Size(this.size.width - line, this.size.height - line), CornerRadius(round.x - line / 2), style = Stroke(line))
                    translate(at, at + this.size.width * .028f) { with(symbol) { draw(Size(s, s), colorFilter = shade) } }
                    translate(at, at) { with(symbol) { draw(Size(s, s), colorFilter = white) } }
                }
            },
    )
}

private val FACES = listOf(0xFFC2364C, 0xFF3B6FD8, 0xFF1F8F6B, 0xFFB8641B, 0xFF7A4FD0, 0xFF0E7C86, 0xFFC04A8B, 0xFF5B7A12)
fun faceColor(name: String) = FACES[Math.floorMod(name.trim().lowercase().hashCode(), FACES.size)]

@Composable
fun Face(name: String, size: Dp = 42.dp) {
    val base = Color(faceColor(name))
    Box(
        Modifier.size(size).clip(CircleShape).background(Brush.verticalGradient(listOf(lerp(base, Color.White, .24f), base))), contentAlignment = Alignment.Center,
    ) { Text(name.trim().firstOrNull()?.uppercase() ?: "?", color = Color.White, style = Type.heading.copy(fontSize = (size.value * .42f).sp)) }
}

/** One line of a list: something on the left, a title over a detail, and a figure on the right. */
@Composable
fun Line(
    title: String, detail: String = "", modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null, more: String = "",
    trailing: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null,
) {
    val p = LocalPalette.current
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.press(sink = .985f, onClick = onClick) else Modifier).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(13.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = p.ink, style = Type.strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, color = p.ink2, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (more.isNotEmpty()) Text(more, color = p.ink2, style = Type.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) { Spacer(Modifier.width(10.dp)); trailing() }
    }
}

@Composable
fun Rule(start: Dp = 71.dp) = Box(Modifier.fillMaxWidth().padding(start = start).height(1.dp).background(LocalPalette.current.rule))

/** The hairline between form rows. */
@Composable
fun FormRule() = Rule(18.dp)

// Money

/** The sign and the decimals step back so the whole number reads first. */
fun money(minor: Long, currency: Currency, rounded: Boolean = false, soft: Float = .55f, color: Color): AnnotatedString = buildAnnotatedString {
    val text = Money.digits(if (rounded) (minor + 50) / 100 * 100 else minor, currency)
    append(currency.symbol)
    append(text.substringBefore('.'))
    if ('.' in text) withStyle(SpanStyle(color = color.copy(alpha = color.alpha * soft))) { append("." + text.substringAfter('.')) }
}

/** An amount that shrinks to stay on its line. Measured without wrapping, so a tight fit never drops the last digit. */
@Composable
fun Sum(minor: Long, currency: Currency, modifier: Modifier = Modifier, style: TextStyle = Type.strong, color: Color = LocalPalette.current.ink, rounded: Boolean = false, sign: String = "", align: TextAlign = TextAlign.Start) {
    val value = money(kotlin.math.abs(minor), currency, rounded, color = color)
    val lead = sign.ifEmpty { if (minor < 0) "\u2212" else "" }
    val shown = buildAnnotatedString { append(lead); append(value) }
    val spoken = lead + Money.full(kotlin.math.abs(minor), currency)
    val measurer = rememberTextMeasurer(2)
    val drawn = remember(shown, style, color, measurer) { measurer.measure(shown, style.copy(color = color, fontFeatureSettings = if (style.fontSize.value < 20f) "tnum" else null), softWrap = true, maxLines = 1, constraints = Constraints.fixedWidth(WIDE)) }
    val need = kotlin.math.ceil(drawn.getLineRight(0)).toInt() + 1
    Layout(
        {}, modifier.semantics { contentDescription = spoken; text = shown }.drawBehind {
            val k = (size.width / need).coerceAtMost(1f)
            val x = when (align) { TextAlign.End -> size.width - need * k; TextAlign.Center -> (size.width - need * k) / 2; else -> 0f }
            withTransform({ translate(x, 0f); scale(k, k, Offset.Zero) }) { drawText(drawn) }
        },
    ) { _, c ->
        val width = need.coerceIn(c.minWidth, c.maxWidth)
        val k = (width.toFloat() / need).coerceAtMost(1f)
        layout(width, c.constrainHeight((drawn.size.height * k).toInt()), mapOf(FirstBaseline to (drawn.firstBaseline * k).toInt(), LastBaseline to (drawn.firstBaseline * k).toInt())) {}
    }
}

private const val WIDE = 6000

// Buttons and choices

@Composable
fun MainButton(label: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        modifier.defaultMinSize(minHeight = 54.dp).press(onClick = onClick).clip(Pill).background(Brush.verticalGradient(listOf(p.actionTop, p.actionEnd)))
            .drawBehind { polish(size.minDimension / 2, p, .5f) }.padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Glyph(icon, Color.White, 20.dp)
        Text(label, color = Color.White, style = Type.heading.copy(fontSize = 16.sp), maxLines = 1)
    }
}

/** The main action when it sits on the coloured light at the top of a page. */
@Composable
fun HeroButton(label: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val ink = if (p.dark) p.heroDeep else p.accent
    Row(
        modifier.defaultMinSize(minHeight = 52.dp).press(onClick = onClick).clip(Pill).background(Color.White.copy(alpha = .94f)).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Glyph(icon, ink, 19.dp)
        Text(label, color = ink, style = Type.heading.copy(fontSize = 16.sp), maxLines = 1)
    }
}

@Composable
fun SoftButton(label: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        modifier.defaultMinSize(minHeight = 48.dp).press(onClick = onClick).clip(Pill).background(p.tint).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Glyph(icon, p.accent, 18.dp)
        Text(label, color = p.accent, style = Type.strong, maxLines = 1)
    }
}

@Composable
fun Chip(label: String, selected: Boolean, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, @DrawableRes trailing: Int? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val body by animateColorAsState(if (selected) p.actionEnd else p.fill, label = "body")
    val ink by animateColorAsState(if (selected) Color.White else p.ink, label = "ink")
    Row(
        modifier.heightIn(min = 42.dp).press(sink = .95f, onClick = onClick).clip(Pill).background(body).semantics { this.selected = selected }
            .padding(start = if (icon == null) 16.dp else 13.dp, end = if (trailing == null) 16.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (icon != null) Glyph(icon, ink, 19.dp)
        Text(label, color = ink, style = Type.medium.copy(fontSize = 14.5.sp), maxLines = 1)
        if (trailing != null) Glyph(trailing, ink, 14.dp)
    }
}

/** A row of choices that slides sideways. */
@Composable
fun <T> ChipRow(all: List<T>, label: (T) -> String, selected: (T) -> Boolean, modifier: Modifier = Modifier, icon: (T) -> Int? = { null }, edge: Dp = Edge, onPick: (T) -> Unit) =
    LazyRow(modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = edge), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(all) { Chip(label(it), selected(it), icon = icon(it)) { onPick(it) } }
    }

/** A switch between a few views; the light thumb slides to the one you pick. */
@Composable
fun <T> Segments(all: List<T>, current: T, label: (T) -> String, modifier: Modifier = Modifier, overHero: Boolean = false, onPick: (T) -> Unit) {
    val p = LocalPalette.current
    BoxWithConstraints(
        modifier.fillMaxWidth().height(46.dp).clip(Pill).background(if (overHero) Color.White.copy(alpha = .16f) else p.fill)
            .drawBehind { if (overHero) polish(size.height / 2, p, .45f) }.padding(4.dp),
    ) {
        val each = maxWidth / all.size
        val at by animateDpAsState(each * all.indexOf(current).coerceAtLeast(0), spring(dampingRatio = .78f, stiffness = 500f), label = "thumb")
        Box(Modifier.offset(x = at).width(each).fillMaxHeight().clip(Pill).background(if (overHero || !p.dark) Color.White else Color.White.copy(alpha = .20f)))
        Row(Modifier.fillMaxSize()) {
            all.forEach { t ->
                val on = t == current
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(Pill).selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab) { onPick(t) }, contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        label(t), style = Type.medium.copy(fontSize = 14.5.sp, color = if (overHero) (if (on) (if (p.dark) p.actionEnd else p.accent) else Color.White) else if (on) p.ink else p.ink2),
                        maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(9.sp, 14.5.sp, .5.sp),
                    )
                }
            }
        }
    }
}

@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit, label: String) {
    val p = LocalPalette.current
    val body by animateColorAsState(if (on) p.actionEnd else p.ink3.copy(alpha = .45f), label = "body")
    val x by animateDpAsState(if (on) 23.dp else 3.dp, spring(dampingRatio = .7f, stiffness = 600f), label = "knob")
    Box(
        Modifier.size(52.dp, 32.dp).clip(Pill).background(body).clickable(remember { MutableInteractionSource() }, null, role = Role.Switch) { onChange(!on) }
            .semantics { contentDescription = label; toggleableState = if (on) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off },
    ) { Box(Modifier.offset(x = x, y = 3.dp).size(26.dp).clip(CircleShape).background(Color.White)) }
}

// Forms

/** A card of form rows, inset like a settings list. */
@Composable
fun Form(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Card(modifier.padding(horizontal = Edge), padding = PaddingValues(vertical = 4.dp), content = content)

@Composable
fun FormLabel(text: String) = Text(text, Modifier.padding(start = Edge + 6.dp, end = Edge, top = 20.dp, bottom = 9.dp).semantics { heading() }, color = LocalPalette.current.ink2, style = Type.smallMedium)

/**
 * Scrolls what [view] marks into sight while [on], and again whenever [key] changes. The keyboard takes room as it
 * opens, some faster than others, so this waits until it has stopped moving.
 */
@Composable
fun KeepInSight(view: BringIntoViewRequester, on: Boolean, key: Any? = null) {
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime
    LaunchedEffect(on, key) { if (on) snapshotFlow { keyboard.getBottom(density) }.collectLatest { delay(180); view.bringIntoView() } }
}

/** One written line of a form. Suggestions show only while you write on it. */
@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, hint: String = "", suggestions: List<String> = emptyList(),
    onSuggestion: (String) -> Unit = onChange, keyboard: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default, lines: Int = 1, error: String? = null,
    onForget: ((name: String, forget: Boolean) -> Unit)? = null,
) {
    val p = LocalPalette.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    // Keeps the suggestions in sight too, above the keyboard and the button.
    val view = remember { BringIntoViewRequester() }
    KeepInSight(view, focused && suggestions.isNotEmpty())
    Column(modifier.fillMaxWidth().bringIntoViewRequester(view)) {
        BasicTextField(
            value, onChange, Modifier.fillMaxWidth(), textStyle = Type.body.copy(color = p.ink, fontSize = 16.sp), cursorBrush = SolidColor(p.accent),
            singleLine = lines == 1, maxLines = lines, keyboardOptions = keyboard, keyboardActions = actions, interactionSource = source,
            decorationBox = { inner ->
                Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Text(label, color = if (error != null) p.bad else if (focused) p.accent else p.ink2, style = Type.small)
                    Box(Modifier.padding(top = 2.dp)) {
                        if (value.isEmpty()) Text(hint, color = p.ink3, style = Type.body.copy(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        inner()
                    }
                }
            },
        )
        if (error != null) Text(error, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp), color = p.bad, style = Type.smallMedium)
        if (focused) Suggestions(suggestions, onForget, onSuggestion)
    }
}

/**
 * What you wrote before, to tap instead of typing. With [onForget] each one has a cross that takes it out of the
 * suggestions, and Undo stands in its place until you do something else.
 */
@Composable
fun Suggestions(all: List<String>, onForget: ((name: String, forget: Boolean) -> Unit)? = null, onPick: (String) -> Unit) {
    val p = LocalPalette.current
    var gone by remember { mutableStateOf<String?>(null) }
    var place by remember { mutableIntStateOf(0) }
    // Null is the place of the one just crossed out.
    val shown: List<String?> = if (gone == null) all else all.toMutableList<String?>().apply { add(place.coerceAtMost(size), null) }
    if (shown.isEmpty()) return
    LazyRow(Modifier.padding(bottom = 12.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(shown, key = { it ?: "\nundo" }) { s ->
            val name = gone
            if (s == null) Box(
                Modifier.animateItem().height(38.dp).press { gone = null; if (name != null) onForget?.invoke(name, false) }.clip(Pill).background(p.tint).padding(horizontal = 14.dp), contentAlignment = Alignment.Center,
            ) { Text("Undo ${name.orEmpty()}", color = p.accent, style = Type.smallMedium, maxLines = 1) }
            else Row(Modifier.animateItem().height(38.dp).clip(Pill).background(p.fill), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.fillMaxHeight().press { gone = null; onPick(s) }.padding(start = 14.dp, end = if (onForget == null) 14.dp else 2.dp), contentAlignment = Alignment.Center) {
                    Text(s, color = p.ink, style = Type.smallMedium, maxLines = 1)
                }
                if (onForget != null) Box(Modifier.size(38.dp).press(sink = .88f) { place = all.indexOf(s); gone = s; onForget(s, true) }, contentAlignment = Alignment.Center) { Glyph(R.drawable.ic_close, p.ink2, 13.dp, "Stop suggesting $s") }
            }
        }
    }
}

/** A form row that opens something: a date, a choice, a person. It puts the keyboard away, which would otherwise come back afterwards. */
@Composable
fun PickRow(label: String, value: String, @DrawableRes icon: Int? = null, action: String = "Change", onClick: () -> Unit) {
    val p = LocalPalette.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Row(Modifier.fillMaxWidth().press(sink = .985f) { focus.clearFocus(); onClick() }.heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = p.ink2, style = Type.small)
            Text(value, Modifier.padding(top = 2.dp), color = p.ink, style = Type.body.copy(fontSize = 16.sp))
        }
        if (icon != null) Glyph(icon, p.accent, 20.dp) else Text(action, color = p.accent, style = Type.medium)
    }
}

@Composable
fun SwitchRow(title: String, detail: String, on: Boolean, @DrawableRes icon: Int? = null, color: Long? = null, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { if (color != null) Tile(icon, color, 34.dp) else Glyph(icon, p.accent, 23.dp); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = p.ink, style = Type.strong)
            if (detail.isNotEmpty()) Text(detail, color = p.ink2, style = Type.small)
        }
        Toggle(on, onChange, title)
    }
}

/** A settings row that leads somewhere. */
@Composable
fun LinkRow(@DrawableRes icon: Int, title: String, detail: String = "", value: String = "", color: Long? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().press(sink = .985f, onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (color != null) Tile(icon, color, 34.dp) else Glyph(icon, p.accent, 23.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = p.ink, style = Type.strong)
            if (detail.isNotEmpty()) Text(detail, color = p.ink2, style = Type.small)
        }
        if (value.isNotEmpty()) Text(value, Modifier.padding(start = 10.dp), color = p.ink2, style = Type.body)
        Spacer(Modifier.width(6.dp))
        Glyph(R.drawable.ic_caret_right, p.ink3, 16.dp)
    }
}

@Composable
fun Empty(title: String, detail: String, button: String? = null, onClose: (() -> Unit)? = null, onClick: () -> Unit = {}) {
    val p = LocalPalette.current
    Card(Modifier.padding(horizontal = Edge), padding = PaddingValues(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = p.ink, style = Type.title)
            // The touch area is 44 dp; only the cross inside it is small.
            if (onClose != null) Box(Modifier.offset(x = 12.dp, y = (-10).dp).size(44.dp).press(sink = .88f, onClick = onClose).semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(p.fill), contentAlignment = Alignment.Center) { Glyph(R.drawable.ic_close, p.ink2, 15.dp) }
            }
        }
        Text(detail, Modifier.padding(top = 6.dp), color = p.ink2, style = Type.body)
        if (button != null) MainButton(button, Modifier.padding(top = 18.dp), R.drawable.ic_plus, onClick)
    }
}
