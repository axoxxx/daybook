package app.daybook.expenses.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.daybook.expenses.R

/**
 * Coloured light falling through glass, red unless you choose otherwise. The colour lives at the top of each page and in the one main action;
 * everything you read sits on white or near-black cards, and the controls float above as clear glass.
 */
@Immutable
class Palette(
    val dark: Boolean,
    val page: Color, val card: Color, val cardEdge: Color, val sheet: Color,
    val ink: Color, val ink2: Color, val ink3: Color, val rule: Color, val fill: Color,
    /** The app's colour for text and icons, and a wash of it for a selected thing. */
    val accent: Color, val tint: Color,
    val good: Color, val goodTint: Color,
    /** Over a limit, late, or owed by you. Stays red whatever colour the app wears. */
    val bad: Color,
    val actionTop: Color, val actionEnd: Color,
    val heroDeep: Color, val heroMid: Color, val heroBright: Color, val heroGlow: Color,
    /** The body of clear glass, and what replaces it on phones too old to blur. */
    val glass: Color, val glassSolid: Color, val glassEdge: Color,
)

val LightPalette = Palette(
    dark = false,
    page = Color(0xFFF4F2F6), card = Color.White.copy(alpha = .86f), cardEdge = Color.White, sheet = Color(0xFFFAF9FB),
    ink = Color(0xFF17151A), ink2 = Color(0xFF66616D), ink3 = Color(0xFFA7A1AE), rule = Color(0xFFE7E3EA), fill = Color(0xFFEDEAF0),
    accent = Color(0xFFB91C34), tint = Color(0xFFFBE4E8), good = Color(0xFF0F7A3E), goodTint = Color(0xFFE0F3E7), bad = Color(0xFFB91C34),
    actionTop = Color(0xFFE23A52), actionEnd = Color(0xFFA9142D),
    heroDeep = Color(0xFF6E0A1E), heroMid = Color(0xFFAB1730), heroBright = Color(0xFFDE3A4F), heroGlow = Color(0xFFFF7A5E),
    glass = Color.White.copy(alpha = .52f), glassSolid = Color.White.copy(alpha = .96f), glassEdge = Color.White.copy(alpha = .9f),
)

val DarkPalette = Palette(
    dark = true,
    page = Color(0xFF0D0B0F), card = Color.White.copy(alpha = .075f), cardEdge = Color.White.copy(alpha = .09f), sheet = Color(0xFF1B181E),
    ink = Color(0xFFF7F4F8), ink2 = Color(0xFFABA4B1), ink3 = Color(0xFF6F6976), rule = Color.White.copy(alpha = .09f), fill = Color.White.copy(alpha = .10f),
    accent = Color(0xFFFF6B7F), tint = Color(0xFF3D1520), good = Color(0xFF4CD07D), goodTint = Color(0xFF10331E), bad = Color(0xFFFF6B7F),
    actionTop = Color(0xFFE23A52), actionEnd = Color(0xFFA9142D),
    heroDeep = Color(0xFF2B040E), heroMid = Color(0xFF6E0F22), heroBright = Color(0xFF9A1B31), heroGlow = Color(0xFFE2503F),
    glass = Color(0xFF241F28).copy(alpha = .5f), glassSolid = Color(0xFF221E26).copy(alpha = .97f), glassEdge = Color.White.copy(alpha = .28f),
)

/** As the types store their colours. */
val Color.argb: Long get() = toArgb().toLong() and 0xFFFFFFFF

val LocalPalette = staticCompositionLocalOf { LightPalette }

private val Sans = FontFamily(
    Font(R.font.sans_regular, FontWeight.Normal), Font(R.font.sans_medium, FontWeight.Medium), Font(R.font.sans_semibold, FontWeight.SemiBold),
)
private val Display = FontFamily(Font(R.font.display_semibold, FontWeight.SemiBold), Font(R.font.display_bold, FontWeight.Bold))

private fun style(size: Double, line: Int, weight: FontWeight, track: Double, family: FontFamily = Sans) = TextStyle(
    fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = track.sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None, LineHeightStyle.Mode.Tight),
)

object Type {
    val hero = style(48.0, 56, FontWeight.SemiBold, -2.0, Display)
    val figure = style(28.0, 34, FontWeight.SemiBold, -.9, Display)
    val large = style(32.0, 38, FontWeight.Bold, -1.0, Display)
    val title = style(21.0, 27, FontWeight.SemiBold, -.5, Display)
    val heading = style(17.0, 23, FontWeight.SemiBold, -.3)
    val strong = style(15.5, 21, FontWeight.SemiBold, -.2)
    val body = style(15.5, 22, FontWeight.Normal, -.15)
    val medium = style(15.5, 21, FontWeight.Medium, -.15)
    val small = style(13.0, 18, FontWeight.Normal, -.05)
    val smallMedium = style(13.0, 18, FontWeight.Medium, -.05)
    val tick = style(11.0, 14, FontWeight.Medium, 0.0)
}

@Composable
fun DaybookTheme(dark: Boolean, theme: Long = 0, content: @Composable () -> Unit) {
    val p = remember(dark, theme) { paletteFor(theme, dark) }
    // Material pieces (date and time pickers, snackbars) take the same few colours.
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.accent, onPrimary = if (dark) p.heroDeep else Color.White, primaryContainer = p.tint, onPrimaryContainer = p.ink,
        secondary = p.accent, onSecondary = p.sheet, secondaryContainer = p.tint, onSecondaryContainer = p.ink,
        tertiary = p.accent, tertiaryContainer = p.tint, onTertiaryContainer = p.ink,
        background = p.page, onBackground = p.ink, surface = p.sheet, onSurface = p.ink, surfaceVariant = p.fill, onSurfaceVariant = p.ink2, surfaceTint = p.sheet,
        surfaceContainerLowest = p.sheet, surfaceContainerLow = p.sheet, surfaceContainer = p.sheet, surfaceContainerHigh = p.sheet, surfaceContainerHighest = if (dark) Color(0xFF2A262E) else p.fill,
        outline = p.ink2, outlineVariant = p.rule, inverseSurface = if (dark) Color(0xFFF1EDF3) else Color(0xFF26222A), inverseOnSurface = if (dark) p.page else Color.White,
        inversePrimary = remember(dark, theme) { paletteFor(theme, !dark).accent },
    )
    val m = Typography()
    fun TextStyle.ours() = copy(fontFamily = Sans)
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(14.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(18.dp),
                large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(30.dp),
            ),
            typography = Typography(
                displayLarge = m.displayLarge.ours(), displayMedium = m.displayMedium.ours(), displaySmall = m.displaySmall.ours(),
                headlineLarge = m.headlineLarge.ours(), headlineMedium = m.headlineMedium.ours(), headlineSmall = m.headlineSmall.ours(),
                titleLarge = m.titleLarge.ours(), titleMedium = m.titleMedium.ours(), titleSmall = m.titleSmall.ours(),
                bodyLarge = m.bodyLarge.ours(), bodyMedium = m.bodyMedium.ours(), bodySmall = m.bodySmall.ours(),
                labelLarge = m.labelLarge.ours(), labelMedium = m.labelMedium.ours(), labelSmall = m.labelSmall.ours(),
            ),
            content = content,
        )
    }
}
