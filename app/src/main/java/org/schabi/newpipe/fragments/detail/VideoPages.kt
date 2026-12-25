package org.schabi.newpipe.fragments.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import org.schabi.newpipe.fragments.PageStatus
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.TabbedPageState
import org.schabi.newpipe.windtunnel.WindTunnelTheme

/** Connects the parts of the video page that are drawn with Compose to the views of [VideoDetailFragment]. */
object VideoPages {
    /** What the pages in the tabs show above their own content. */
    @JvmStatic
    fun header(page: VideoPageState, events: VideoPageEvents): List<FlowBlock> = listOf(FlowBlock("video") { VideoHeader(page, events) })

    @JvmStatic
    fun showStart(view: ComposeView, page: VideoPageState, events: VideoPageEvents, status: PageStatus) = view.show { VideoStart(page, events, hasFailed = status.error != null) }

    @JvmStatic
    fun showWaiting(view: ComposeView, page: VideoPageState, tabs: TabbedPageState, status: PageStatus) = view.show { VideoWaiting(page, tabs, status) }

    @JvmStatic
    fun showTopEdge(view: ComposeView, page: VideoPageState, tabs: TabbedPageState) = view.show { VideoTopEdge(page, tabs) }

    @JvmStatic
    fun showMiniPlayer(view: ComposeView, mini: MiniPlayerState, events: MiniPlayerEvents) = view.show { MiniPlayer(mini, events) }

    private fun ComposeView.show(content: @Composable () -> Unit) {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent { WindTunnelTheme { content() } }
    }
}
