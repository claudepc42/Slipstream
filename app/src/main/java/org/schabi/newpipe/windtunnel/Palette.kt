package org.schabi.newpipe.windtunnel

import android.content.Context
import android.graphics.Matrix
import androidx.annotation.StyleRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import org.schabi.newpipe.R
import org.schabi.newpipe.util.ThemeHelper

/** All colours of the look, in one version. See [Look] for what they are used for. */
@Immutable
class Palette internal constructor(
    val isLight: Boolean,
    /** The same for what is not drawn with Compose. */
    @StyleRes val style: Int,
    val milk: Color,
    val coral: Color,
    val saffron: Color,
    val mint: Color,
    val rose: Color,
    val glow: Color,
    val deep: Color,
    val night: Color,
    val well: Color,
    val control: Color,
    val sheetTop: Color,
    val sheetBottom: Color,
    val ink: Color,
    val coralInk: Color,
    val coralOnMilk: Color
) {
    val threads = listOf(coral, saffron, mint, rose)

    /** Light from the upper right, falling off to night at the bottom: an ellipse, 120% x 70%. */
    val page: Brush = object : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            val center = Offset(size.width * 0.7f, size.height * 0.12f)
            val radius = size.width * 1.2f
            return RadialGradientShader(center, radius, listOf(glow, deep, night), listOf(0f, 0.42f, 1f)).also {
                it.setLocalMatrix(Matrix().apply { setScale(1f, size.height * 0.7f / radius, center.x, center.y) })
            }
        }
    }
    val sheet: Brush = Brush.verticalGradient(listOf(sheetTop, sheetBottom))
}

/** The versions the user can choose from with the "theme" setting. */
object Palettes {
    /** Deep petrol, the original. */
    val PETROL = Palette(
        isLight = false,
        style = R.style.WindTunnelTheme,
        milk = Color(0xFFF3EAD9),
        coral = Color(0xFFFF7F66),
        saffron = Color(0xFFFFC353),
        mint = Color(0xFF7FE0C4),
        rose = Color(0xFFFF9FBD),
        glow = Color(0xFF12606C),
        deep = Color(0xFF0A3F4A),
        night = Color(0xFF052027),
        well = Color(0xFF0A3A43),
        control = Color(0xFF0D4C57),
        sheetTop = Color(0xFF0D4B56),
        sheetBottom = Color(0xFF05262D),
        ink = Color(0xFF06252B),
        coralInk = Color(0xFF2A0A05),
        coralOnMilk = Color(0xFFB23A22)
    )

    /** For screens that do not light up where they are black. */
    val BLACK = Palette(
        isLight = false,
        style = R.style.WindTunnelTheme_Black,
        milk = PETROL.milk,
        coral = PETROL.coral,
        saffron = PETROL.saffron,
        mint = PETROL.mint,
        rose = PETROL.rose,
        glow = Color(0xFF081214),
        deep = Color.Black,
        night = Color.Black,
        well = Color(0xFF0E181A),
        control = Color(0xFF132326),
        sheetTop = Color(0xFF0F1B1D),
        sheetBottom = Color(0xFF050A0B),
        ink = PETROL.ink,
        coralInk = PETROL.coralInk,
        coralOnMilk = PETROL.coralOnMilk
    )

    /** Petrol on paper: the same with light and dark the other way round. */
    val DAY = Palette(
        isLight = true,
        style = R.style.WindTunnelTheme_Day,
        milk = Color(0xFF12363E),
        coral = Color(0xFFBF3F1E),
        saffron = Color(0xFF875800),
        mint = Color(0xFF0B7260),
        rose = Color(0xFFB03A6B),
        glow = Color(0xFFFFFCF5),
        deep = Color(0xFFF4ECDD),
        night = Color(0xFFE4D8C3),
        well = Color(0xFFE6DCC9),
        control = Color(0xFFFFFDF8),
        sheetTop = Color(0xFFFBF5EA),
        sheetBottom = Color(0xFFEFE5D3),
        ink = Color(0xFFF7F0E3),
        coralInk = Color(0xFFFFF8EE),
        coralOnMilk = Color(0xFFFF9A85)
    )

    /** The one that is in use. */
    @JvmStatic
    var current: Palette by mutableStateOf(PETROL)

    /** @return the one the user wants */
    @JvmStatic
    fun chosen(context: Context): Palette {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val theme = prefs.getString(context.getString(R.string.theme_key), null)
        return when {
            theme != context.getString(R.string.auto_device_theme_key) -> named(context, theme)
            ThemeHelper.isDeviceDarkThemeEnabled(context) -> named(context, prefs.getString(context.getString(R.string.night_theme_key), null))
            else -> DAY
        }
    }

    private fun named(context: Context, theme: String?) = when (theme) {
        context.getString(R.string.light_theme_key) -> DAY
        context.getString(R.string.black_theme_key) -> BLACK
        else -> PETROL
    }

    /**
     * There was a time when everything was petrol, whatever the setting said, and it said
     * "automatic" unless somebody had changed it. This leaves things as they looked.
     */
    @JvmStatic
    fun keepTheLook(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (prefs.getBoolean(KEPT, false)) return
        val key = context.getString(R.string.theme_key)
        prefs.edit {
            if (prefs.getString(key, null) == context.getString(R.string.auto_device_theme_key)) putString(key, context.getString(R.string.dark_theme_key))
            putBoolean(KEPT, true)
        }
    }

    private const val KEPT = "wind_tunnel_look_kept"
}
