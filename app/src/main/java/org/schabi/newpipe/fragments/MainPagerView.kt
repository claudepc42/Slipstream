package org.schabi.newpipe.fragments

import android.content.Context
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.viewpager.widget.ViewPager
import org.schabi.newpipe.R
import org.schabi.newpipe.windtunnel.PageRoom
import org.schabi.newpipe.windtunnel.PinnedTabs
import org.schabi.newpipe.windtunnel.TabbedPageState
import org.schabi.newpipe.windtunnel.TunnelTabs
import org.schabi.newpipe.windtunnel.WindTunnelTheme

/** The first page with the tabs the user has put together, next to each other. */
class MainPagerView(context: Context, tabs: TabbedPageState) : FrameLayout(context) {
    val pager = ViewPager(context).apply { id = R.id.pager }

    init {
        addView(pager, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(
            ComposeView(context).apply {
                id = R.id.compose_page
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setContent {
                    WindTunnelTheme {
                        Box(Modifier.fillMaxSize()) {
                            PinnedTabs(tabs, Modifier.align(Alignment.TopCenter))
                            if (tabs.atBottom && tabs.titles.size > 1) {
                                TunnelTabs(tabs.titles, tabs.selected, tabs::pick, Modifier.align(Alignment.BottomCenter).padding(bottom = PageRoom.footer() - 32.dp))
                            }
                        }
                    }
                }
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }
}
