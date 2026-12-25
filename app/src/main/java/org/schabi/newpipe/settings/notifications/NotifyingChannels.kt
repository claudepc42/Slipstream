package org.schabi.newpipe.settings.notifications

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import org.schabi.newpipe.R
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.PageBack
import org.schabi.newpipe.windtunnel.PageHeader
import org.schabi.newpipe.windtunnel.PageMessage
import org.schabi.newpipe.windtunnel.PageTools
import org.schabi.newpipe.windtunnel.SPARSE
import org.schabi.newpipe.windtunnel.SWEEP
import org.schabi.newpipe.windtunnel.SignPicture
import org.schabi.newpipe.windtunnel.Station
import org.schabi.newpipe.windtunnel.TopShade
import org.schabi.newpipe.windtunnel.TunnelSpinner
import org.schabi.newpipe.windtunnel.TunnelToggle
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.navigationBarHeight
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.scrolled
import org.schabi.newpipe.windtunnel.windTunnelPage

/** A channel, and whether there are notifications for its new videos. */
data class NotifyingChannel(val serviceId: Int, val url: String, val name: String, val pictures: List<String>, val notifies: Boolean)

@Stable
class NotifyingChannelsState {
    /** Null as long as they are being looked up. */
    var channels by mutableStateOf<List<NotifyingChannel>?>(null)
}

@Composable
fun NotifyingChannelsScreen(page: NotifyingChannelsState, onChange: (NotifyingChannel, Boolean) -> Unit, onToggleAll: () -> Unit, onBack: () -> Unit) {
    val list = rememberFlowListState()
    val scrolled by list.scrolled()
    val channels = page.channels
    val blocks = remember(channels) {
        channels.orEmpty().map { channel -> FlowBlock("channel ${channel.serviceId} ${channel.url}") { Channel(channel) { onChange(channel, !channel.notifies) } } }
    }
    Box(Modifier.fillMaxSize().windTunnelPage()) {
        FlowList(
            entries = emptyList(),
            list = list,
            before = TITLE,
            after = blocks,
            center = when {
                channels == null -> LOADING
                channels.isEmpty() -> NOTHING
                else -> null
            },
            footer = navigationBarHeight() + 24.dp,
            gap = SPARSE
        )
        TopShade(scrolled)
        PageBack(scrolled, onBack)
        if (!channels.isNullOrEmpty()) {
            PageTools(scrolled, Modifier.align(Alignment.TopEnd)) { IconTap(WindTunnelIcons.CheckAll, stringResource(R.string.toggle_all), onToggleAll) }
        }
    }
}

private val TITLE = listOf(FlowBlock("title") { PageHeader(stringResource(R.string.channels), stringResource(R.string.enable_streams_notifications_summary), below = true, tools = 1, after = SWEEP) })
private val LOADING = FlowBlock("loading") { TunnelSpinner() }
private val NOTHING = FlowBlock("nothing") { PageMessage(stringResource(R.string.no_channel_subscribed_yet)) }

@Composable
private fun Channel(channel: NotifyingChannel, onClick: () -> Unit) = Station(
    { SignPicture(channel.pictures) },
    Modifier.semantics { toggleableState = ToggleableState(channel.notifies) },
    onClick = onClick,
    role = Role.Switch
) {
    Text(channel.name, Modifier.weight(1f), style = WindTunnel.MenuItem)
    TunnelToggle(channel.notifies)
}
