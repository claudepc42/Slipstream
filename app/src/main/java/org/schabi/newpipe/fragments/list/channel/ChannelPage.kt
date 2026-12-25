package org.schabi.newpipe.fragments.list.channel

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.viewpager.widget.ViewPager
import org.schabi.newpipe.R
import org.schabi.newpipe.fragments.PageStatus
import org.schabi.newpipe.info_list.HeroHeader
import org.schabi.newpipe.info_list.SmallPicture
import org.schabi.newpipe.info_list.SubPageEvents
import org.schabi.newpipe.windtunnel.ComposePages
import org.schabi.newpipe.windtunnel.EntryKind
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.MoreMenu
import org.schabi.newpipe.windtunnel.PageBack
import org.schabi.newpipe.windtunnel.PageMessage
import org.schabi.newpipe.windtunnel.PageRoom
import org.schabi.newpipe.windtunnel.PageTools
import org.schabi.newpipe.windtunnel.PinnedTabs
import org.schabi.newpipe.windtunnel.TabbedPageState
import org.schabi.newpipe.windtunnel.TopShade
import org.schabi.newpipe.windtunnel.TunnelButton
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.WindTunnelTheme
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.windTunnelPage

/** What is shown of a channel above its tabs. */
@Stable
class ChannelPageState {
    var name by mutableStateOf("")
    var picture by mutableStateOf(emptyList<String>())
    var subscribers by mutableStateOf("")

    /** The channel this one belongs to, or empty. */
    var parent by mutableStateOf("")
    var parentPicture by mutableStateOf(emptyList<String>())

    /** null as long as it is not known */
    var isSubscribed by mutableStateOf<Boolean?>(null)

    /** Whether new videos are announced; null if they cannot be. */
    var isNotified by mutableStateOf<Boolean?>(null)

    /** The service has this channel, but this app cannot show it. */
    var isUnsupported by mutableStateOf(false)
}

interface ChannelEvents : SubPageEvents {
    fun onSubscribe()
    fun onNotify()
    fun onParent()
}

/**
 * The view of a channel: its tabs lie next to each other in a [pager], and each of them shows the
 * channel at its own top. Until there are any, a page in front of it says what is going on.
 */
class ChannelView(context: Context, page: ChannelPageState, tabs: TabbedPageState, status: PageStatus, events: ChannelEvents, onItsOwn: Boolean, around: TabbedPageState?) : FrameLayout(context) {
    val pager = ViewPager(context).apply { id = R.id.view_pager }

    init {
        tabs.header = listOf(FlowBlock("channel") { ChannelHeader(page, events) }) + around?.blocks.orEmpty()
        addView(pager, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(
            ComposeView(context).apply {
                id = R.id.compose_page
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setContent { WindTunnelTheme { ChannelFrame(page, tabs, status, events, onItsOwn) } }
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }
}

/** What lies in front of the tabs of a channel. */
@Composable
fun ChannelFrame(page: ChannelPageState, tabs: TabbedPageState, status: PageStatus, events: ChannelEvents, onItsOwn: Boolean) {
    Box(Modifier.fillMaxSize()) {
        if (tabs.titles.isEmpty()) {
            Box(Modifier.fillMaxSize().windTunnelPage()) {
                FlowList(entries = emptyList(), before = tabs.header, center = if (page.isUnsupported) UNSUPPORTED else status.center(), footer = PageRoom.footer())
            }
        }
        val scrolled = tabs.scrolled && tabs.titles.isNotEmpty()
        TopShade(scrolled)
        if (onItsOwn) PageBack(scrolled, events::onBack)
        PageTools(scrolled, Modifier.align(Alignment.TopEnd)) {
            page.isNotified?.let { on ->
                IconTap(
                    WindTunnelIcons.Bell,
                    stringResource(R.string.get_notified),
                    events::onNotify,
                    tint = if (on) WindTunnel.Saffron else WindTunnel.Milk
                )
            }
            MoreMenu(events.menu())
        }
        PinnedTabs(tabs, Modifier.align(Alignment.TopCenter))
    }
}

private val UNSUPPORTED = FlowBlock("unsupported") { PageMessage(stringResource(R.string.content_not_supported)) }

@Composable
private fun ChannelHeader(page: ChannelPageState, events: ChannelEvents) {
    HeroHeader(page.name, page.picture, EntryKind.CHANNEL) {
        if (page.subscribers.isNotEmpty()) Text(page.subscribers, color = WindTunnel.Saffron, style = WindTunnel.Small)
        if (page.parent.isNotEmpty()) {
            Row(
                Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = events::onParent).padding(vertical = 4.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically
            ) {
                SmallPicture(page.parentPicture, size = 22.dp)
                Text(page.parent, maxLines = 2, overflow = TextOverflow.Ellipsis, style = WindTunnel.Small)
            }
        }
        page.isSubscribed?.let { on ->
            TunnelButton(stringResource(if (on) R.string.subscribed_button_title else R.string.subscribe_button_title), events::onSubscribe, Modifier.padding(top = 8.dp), primary = !on, icon = if (on) WindTunnelIcons.Check else WindTunnelIcons.Add)
        }
    }
}
