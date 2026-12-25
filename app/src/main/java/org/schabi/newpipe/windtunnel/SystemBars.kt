package org.schabi.newpipe.windtunnel

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge

object SystemBars {
    /**
     * Lets an activity draw behind the bars of the system, whose signs have to be seen on it.
     *
     * @param isDark for pages that are dark whatever has been chosen
     */
    @JvmStatic
    @JvmOverloads
    fun clear(activity: ComponentActivity, isDark: Boolean = !Palettes.current.isLight) {
        val bars = if (isDark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        activity.enableEdgeToEdge(bars, bars)
    }
}
