package org.schabi.newpipe.local.feed

import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.R
import org.schabi.newpipe.fragments.PageStatus
import org.schabi.newpipe.info_list.InfoItems
import org.schabi.newpipe.info_list.InfoList
import org.schabi.newpipe.info_list.InfoListEvents
import org.schabi.newpipe.info_list.SubPage
import org.schabi.newpipe.info_list.SubPageEvents
import org.schabi.newpipe.windtunnel.ComposePages
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.PageHeader
import org.schabi.newpipe.windtunnel.PageRoom
import org.schabi.newpipe.windtunnel.TunnelButton
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.roundStroke
import org.schabi.newpipe.windtunnel.scrolled
import org.schabi.newpipe.windtunnel.statusBarHeight
import org.schabi.newpipe.windtunnel.surroundingTabs

/** The newest videos of the subscribed channels, or of one group of them. */
@Stable
class FeedPageState {
    val videos = InfoItems()

    /** Empty for all channels. */
    var group by mutableStateOf("")

    /** When the channels were last asked. */
    var updated by mutableStateOf("")

    /** How many of them have not been asked yet. */
    var notLoaded by mutableStateOf("")

    /** Whether there is something new that may not be on the screen. */
    var hasNews by mutableStateOf(false)
}

interface FeedPageEvents :
    InfoListEvents,
    SubPageEvents {
    fun onRefresh()
}

object FeedPages {
    fun create(fragment: Fragment, page: FeedPageState, status: PageStatus, events: FeedPageEvents): View = ComposePages.create(fragment.requireContext()) {
        val list = rememberFlowListState()
        val tabs = fragment.surroundingTabs()
        tabs?.Follow(fragment, list, 1)
        FeedScreen(page, status, events, list, tabs?.blocks.orEmpty())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(page: FeedPageState, status: PageStatus, events: FeedPageEvents, list: LazyListState = rememberFlowListState(), tabs: List<FlowBlock> = emptyList()) {
    val title = remember(page, events) {
        FlowBlock("title") { PageHeader(stringResource(R.string.fragment_feed_title), below = events.canGoBack(), tools = 2) { Facts(page) } }
    }
    val scrolled by list.scrolled()
    val pull = rememberPullToRefreshState()
    val scope = rememberCoroutineScope()

    // the button goes away by itself once it is of no use any more
    LaunchedEffect(page.hasNews) {
        if (!page.hasNews) return@LaunchedEffect
        withTimeoutOrNull(NEWS_SHOWN) { snapshotFlow { list.canScrollBackward }.dropWhile { !it }.first { !it } }
        page.hasNews = false
    }
    SubPage(
        scrolled,
        events,
        tools = { IconTap(WindTunnelIcons.Retry, stringResource(R.string.feed_refresh), events::onRefresh, iconSize = 21.dp, enabled = !status.loading) }
    ) {
        // the page itself shows how far it has got, so there is nothing to show here but the pulling
        PullToRefreshBox(false, { if (!status.loading) events.onRefresh() }, Modifier.fillMaxSize(), pull, indicator = { PullSign(pull, Modifier.align(Alignment.TopCenter)) }) {
            InfoList(page.videos, status, events, list, listOf(title) + tabs, PageRoom.footer())
        }
        AnimatedVisibility(
            page.hasNews && !status.loading,
            Modifier.align(Alignment.BottomCenter).padding(bottom = PageRoom.footer() - 12.dp),
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it }
        ) {
            TunnelButton(
                stringResource(R.string.feed_new_items),
                {
                    page.hasNews = false
                    scope.launch { list.animateScrollToItem(0) }
                },
                icon = WindTunnelIcons.Up
            )
        }
    }
}

/** How long the button for new videos stays, in milliseconds. */
private const val NEWS_SHOWN = 10_000L

@Composable
private fun Facts(page: FeedPageState) = Column(Modifier.padding(start = 1.dp, top = 2.dp)) {
    if (page.group.isNotEmpty()) Text(page.group, color = WindTunnel.Saffron, style = WindTunnel.LabelStrong)
    Text(page.updated, color = WindTunnel.Milk.copy(alpha = 0.8f), style = WindTunnel.Label)
    if (page.notLoaded.isNotEmpty()) Text(page.notLoaded, color = WindTunnel.Coral, style = WindTunnel.Label)
}

/** Follows the finger while the page is pulled down; its rim is closed as soon as letting go does something. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PullSign(pull: PullToRefreshState, modifier: Modifier) {
    val top = statusBarHeight()
    Box(
        modifier
            .graphicsLayer {
                val part = pull.distanceFraction
                translationY = top.toPx() + part.coerceAtMost(1.6f) * 74.dp.toPx() - size.height
                alpha = (part * 3).coerceIn(0f, 1f)
            }
            .size(46.dp)
            .background(WindTunnel.SheetTop, CircleShape)
            .drawBehind {
                val part = pull.distanceFraction.coerceIn(0f, 1f)
                val inset = 9.dp.toPx()
                val box = Size(size.width - 2 * inset, size.height - 2 * inset)
                drawArc(WindTunnel.Coral, -90f, 360f * part, false, Offset(inset, inset), box, style = roundStroke(3.dp.toPx()))
            }
    )
}
