package org.schabi.newpipe

import android.view.View
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import java.util.function.Consumer
import org.schabi.newpipe.windtunnel.BottomTabs
import org.schabi.newpipe.windtunnel.MainTab
import org.schabi.newpipe.windtunnel.PageRoom
import org.schabi.newpipe.windtunnel.WindTunnelTheme

/** The three main pages, at the bottom of the main window. They sink out of sight when a video opens. */
@Stable
class MainTabs(private val view: ComposeView, onPick: Consumer<MainTab>) {
    var current by mutableStateOf<MainTab?>(null)

    /** From 0, all there, to 1, out of sight. */
    private var sunk by mutableFloatStateOf(0f)

    init {
        view.setContent {
            WindTunnelTheme {
                val isTyping = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                if (!isTyping) {
                    BottomTabs(
                        current,
                        Modifier.graphicsLayer {
                            translationY = size.height * sunk
                            alpha = 1 - sunk
                        },
                        solid = PageRoom.miniPlayer > 0.dp
                    ) { onPick.accept(it) }
                }
            }
        }
    }

    fun sink(part: Float) {
        sunk = part.coerceIn(0f, 1f)
        view.visibility = if (sunk >= 1f) View.GONE else View.VISIBLE
    }

    companion object {
        /** Height of the tabs themselves, without the system bar below them. */
        const val HEIGHT = 52
    }
}
