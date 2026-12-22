package org.schabi.newpipe.windtunnel

import android.graphics.Matrix
import androidx.compose.foundation.background
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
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
 * The "Wind tunnel" look: deep petrol, light rounded type, and streamlines that part around
 * whatever sits on the page. Used by the downloads page, the local player and the download sheet.
 */
object WindTunnel {
    /** Text and the plain streamlines. */
    val Milk = Color(0xFFF3EAD9)

    /** What has been watched, and the main action. */
    val Coral = Color(0xFFFF7F66)

    /** Times, marks and the chosen option. */
    val Saffron = Color(0xFFFFC353)
    val Mint = Color(0xFF7FE0C4)
    val Rose = Color(0xFFFF9FBD)

    val Glow = Color(0xFF12606C)
    val Deep = Color(0xFF0A3F4A)
    val Night = Color(0xFF052027)

    /** Behind a picture that is still loading. */
    val Well = Color(0xFF0A3A43)
    val Control = Color(0xFF0D4C57)
    val SheetTop = Color(0xFF0D4B56)
    val SheetBottom = Color(0xFF05262D)

    /** Dark ink on milk, and on coral. */
    val Ink = Color(0xFF06252B)
    val CoralInk = Color(0xFF2A0A05)

    /** Coral that is still readable on a milk background. */
    val CoralOnMilk = Color(0xFFB23A22)

    /** One colour per download connection, repeating. */
    val Threads = listOf(Coral, Saffron, Mint, Rose)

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

    /** Light from the upper right, falling off to night at the bottom: an ellipse, 120% x 70%. */
    val PageBackground: Brush = object : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            val center = Offset(size.width * 0.7f, size.height * 0.12f)
            val radius = size.width * 1.2f
            return RadialGradientShader(center, radius, listOf(Glow, Deep, Night), listOf(0f, 0.42f, 1f)).also {
                it.setLocalMatrix(Matrix().apply { setScale(1f, size.height * 0.7f / radius, center.x, center.y) })
            }
        }
    }

    val PlayerBackground: Brush = Brush.verticalGradient(
        0f to Deep,
        0.36f to Deep,
        0.46f to Color(0xFF0C4A55),
        1f to Color(0xFF04191F)
    )

    val SheetBackground: Brush = Brush.verticalGradient(listOf(SheetTop, SheetBottom))
}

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

@Composable
fun WindTunnelTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = WindTunnel.Coral,
        onPrimary = WindTunnel.CoralInk,
        primaryContainer = WindTunnel.Coral,
        onPrimaryContainer = WindTunnel.CoralInk,
        secondary = WindTunnel.Saffron,
        onSecondary = WindTunnel.Ink,
        secondaryContainer = WindTunnel.Control,
        onSecondaryContainer = WindTunnel.Milk,
        tertiary = WindTunnel.Mint,
        onTertiary = WindTunnel.Ink,
        background = WindTunnel.Deep,
        onBackground = WindTunnel.Milk,
        surface = WindTunnel.SheetTop,
        onSurface = WindTunnel.Milk,
        surfaceVariant = WindTunnel.Control,
        onSurfaceVariant = WindTunnel.Milk,
        surfaceContainerLowest = WindTunnel.Night,
        surfaceContainerLow = WindTunnel.SheetTop,
        surfaceContainer = WindTunnel.SheetTop,
        surfaceContainerHigh = WindTunnel.SheetTop,
        surfaceContainerHighest = WindTunnel.Control,
        outline = WindTunnel.Milk.copy(alpha = 0.35f),
        outlineVariant = WindTunnel.Milk.copy(alpha = 0.16f)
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
            LocalContentColor provides WindTunnel.Milk,
            LocalTextStyle provides WindTunnel.Label
        ) {
            content()
        }
    }
}
