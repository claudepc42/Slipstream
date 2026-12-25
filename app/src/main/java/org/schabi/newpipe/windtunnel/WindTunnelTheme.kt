package org.schabi.newpipe.windtunnel

import androidx.compose.foundation.background
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.schabi.newpipe.R

/**
 * The "Wind tunnel" look: light rounded type, and streamlines that part around whatever sits on the
 * page. The colours are called after those of the original, which is petrol; see [Palettes].
 */
open class Look internal constructor(private val palette: () -> Palette) {
    val isLight: Boolean get() = palette().isLight

    /** Text and the plain streamlines. */
    val Milk: Color get() = palette().milk

    /** What has been watched, and the main action. */
    val Coral: Color get() = palette().coral

    /** Times, marks and the chosen option. */
    val Saffron: Color get() = palette().saffron
    val Mint: Color get() = palette().mint
    val Rose: Color get() = palette().rose

    /** Behind everything, from the brightest spot to the edges. */
    val Glow: Color get() = palette().glow
    val Deep: Color get() = palette().deep
    val Night: Color get() = palette().night

    /** Behind a picture that is still loading. */
    val Well: Color get() = palette().well
    val Control: Color get() = palette().control
    val SheetTop: Color get() = palette().sheetTop
    val SheetBottom: Color get() = palette().sheetBottom

    /** Ink on milk, and on coral. */
    val Ink: Color get() = palette().ink
    val CoralInk: Color get() = palette().coralInk

    /** Coral that is still readable on a milk background. */
    val CoralOnMilk: Color get() = palette().coralOnMilk

    /** One colour per download connection, repeating. */
    val Threads: List<Color> get() = palette().threads

    /**
     * M PLUS Rounded 1c, trimmed to European letters and with less empty space above and below a
     * line. Anything else comes from the system font. Its digits are equally wide, so running clocks
     * do not twitch.
     */
    val Font = FontFamily(
        Font(R.font.mplus_rounded_light, FontWeight.Light),
        Font(R.font.mplus_rounded_regular, FontWeight.Normal),
        Font(R.font.mplus_rounded_medium, FontWeight.Medium),
        Font(R.font.mplus_rounded_bold, FontWeight.Bold)
    )

    private fun style(size: Float, weight: FontWeight, line: Float, spacing: Float = 0f) = TextStyle(
        fontFamily = Font,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size * line).sp,
        letterSpacing = spacing.em,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        // spread evenly, the way a browser does it
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
    )

    val PageTitle = style(31f, FontWeight.Light, 1.1f, -0.01f)
    val SheetTitle = style(24f, FontWeight.Normal, 1.12f)
    val HeroTitle = style(20f, FontWeight.Normal, 1.14f)
    val HeroTitleLong = style(17f, FontWeight.Normal, 1.17f)
    val EpisodeTitle = style(16f, FontWeight.Medium, 1.17f)
    val Clock = style(46f, FontWeight.Light, 1f, -0.02f)
    val Button = style(16f, FontWeight.Bold, 1.2f)
    val MenuItem = style(16f, FontWeight.Normal, 1.25f)
    val Label = style(14f, FontWeight.Normal, 1.25f)
    val LabelStrong = style(14f, FontWeight.Medium, 1.25f)
    val Small = style(12.5f, FontWeight.Normal, 1.3f)

    val PageBackground: Brush get() = palette().page
    val SheetBackground: Brush get() = palette().sheet
}

/** The look in the version that has been chosen. */
object WindTunnel : Look({ Palettes.current })

/**
 * The same for what lies on a video, and for pages around one: always the dark version. Files that
 * need nothing else import it as `WindTunnel`.
 */
object WindTunnelOnVideo : Look({ Palettes.PETROL })

/** The look of this part of the screen. */
val LocalLook = staticCompositionLocalOf<Look> { WindTunnel }

fun Modifier.windTunnelPage(): Modifier = background(WindTunnel.PageBackground)

/** The same style in another size. */
fun TextStyle.scaled(factor: Float): TextStyle = if (factor == 1f) this else copy(fontSize = fontSize * factor, lineHeight = lineHeight * factor)

/** For places without room to spare: text grows with the system setting, but only up to [most]. */
@Composable
fun LimitedTextSize(most: Float = 1.2f, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (density.fontScale <= most) {
        content()
    } else {
        CompositionLocalProvider(LocalDensity provides Density(density.density, most), content = content)
    }
}

/** @param look [WindTunnelOnVideo] for what has to be dark in any case */
@Composable
fun WindTunnelTheme(look: Look = WindTunnel, content: @Composable () -> Unit) {
    val colors = (if (look.isLight) lightColorScheme() else darkColorScheme()).copy(
        primary = look.Coral,
        onPrimary = look.CoralInk,
        primaryContainer = look.Coral,
        onPrimaryContainer = look.CoralInk,
        secondary = look.Saffron,
        onSecondary = look.Ink,
        secondaryContainer = look.Control,
        onSecondaryContainer = look.Milk,
        tertiary = look.Mint,
        onTertiary = look.Ink,
        background = look.Deep,
        onBackground = look.Milk,
        surface = look.SheetTop,
        onSurface = look.Milk,
        surfaceVariant = look.Control,
        onSurfaceVariant = look.Milk,
        surfaceContainerLowest = look.Night,
        surfaceContainerLow = look.SheetTop,
        surfaceContainer = look.SheetTop,
        surfaceContainerHigh = look.SheetTop,
        surfaceContainerHighest = look.Control,
        outline = look.Milk.copy(alpha = 0.35f),
        outlineVariant = look.Milk.copy(alpha = 0.16f)
    )
    val type = Typography(
        titleLarge = WindTunnel.SheetTitle,
        titleMedium = WindTunnel.EpisodeTitle,
        bodyLarge = WindTunnel.Label.copy(fontSize = 16.sp, lineHeight = 21.sp),
        bodyMedium = WindTunnel.Label,
        bodySmall = WindTunnel.Small,
        labelLarge = WindTunnel.LabelStrong,
        labelMedium = WindTunnel.Small,
        labelSmall = WindTunnel.Small
    )
    MaterialTheme(colorScheme = colors, typography = type) {
        CompositionLocalProvider(
            LocalLook provides look,
            LocalContentColor provides look.Milk,
            LocalTextStyle provides WindTunnel.Label
        ) {
            content()
        }
    }
}
