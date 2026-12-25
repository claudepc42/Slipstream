package org.schabi.newpipe.windtunnel

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.schabi.newpipe.R

/** Views for fragments whose page is drawn with Compose. */
object ComposePages {
    fun create(context: Context, content: @Composable () -> Unit): View = ComposeView(context).apply {
        id = R.id.compose_page
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent { WindTunnelTheme { content() } }
    }
}

/** What lies on top of the pages of the main window, for them to keep clear of it. */
object PageRoom {
    /** Height of the small player above the tabs, or 0. */
    var miniPlayer: Dp by mutableStateOf(0.dp)

    /** @param dp the same, for code that is not written in Kotlin */
    fun setMiniPlayerHeight(dp: Float) {
        miniPlayer = dp.dp
    }

    /** Space the last entries of a page need below them. */
    @Composable
    fun footer(): Dp = bottomTabsHeight() + miniPlayer
}
