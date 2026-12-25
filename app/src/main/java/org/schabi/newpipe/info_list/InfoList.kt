package org.schabi.newpipe.info_list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.fragments.PageStatus
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowEntryRow
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.FlowLook
import org.schabi.newpipe.windtunnel.ROUND
import org.schabi.newpipe.windtunnel.TunnelSpinner
import org.schabi.newpipe.windtunnel.partsTheFlow

/** What a list of online items can ask for. */
interface InfoListEvents {
    fun onPicked(item: InfoItem)
    fun onHeld(item: InfoItem)

    /** The end of what has been loaded comes into view. */
    fun onEndReached()
}

/** How the "list view mode" setting looks in this app. */
fun ItemViewMode.look(afterHero: Boolean = false): FlowLook = when (this) {
    ItemViewMode.GRID -> FlowLook.GRID
    ItemViewMode.CARD -> FlowLook.LARGE
    else -> if (afterHero) FlowLook.WINDING_EVEN else FlowLook.WINDING
}

/**
 * Videos, channels and playlists of an online service.
 *
 * @param before what is above them
 * @param afterHero whether [before] ends with a large picture, so that the first item does not need one
 * @param hidden shows neither items nor messages, only [before]
 */
@Composable
fun InfoList(
    items: InfoItems,
    status: PageStatus,
    events: InfoListEvents,
    list: LazyListState,
    before: List<FlowBlock>,
    footer: Dp,
    modifier: Modifier = Modifier,
    afterHero: Boolean = false,
    hidden: Boolean = false
) {
    // while a page loads, what was there before is of no use any more
    val shown = if (hidden || status.loading || status.error != null) emptyList() else items.itemsList
    val pairs = rememberInfoEntries(shown, items.isMixed)
    val entries = remember(pairs) { pairs.map { it.second } }
    val known = remember(pairs) { pairs.associate { it.second.key to it.first } }

    LaunchedEffect(items.target, entries.size) {
        if (items.target in entries.indices) {
            list.animateScrollToItem(before.size + items.target)
            items.target = -1
        }
    }

    FlowList(
        entries = entries,
        modifier = modifier,
        look = items.viewMode.look(afterHero),
        list = list,
        before = before,
        after = if (items.isFooterShown && entries.isNotEmpty()) listOf(MORE) else emptyList(),
        center = if (hidden) null else status.center(),
        footer = footer,
        onEnd = events::onEndReached
    ) { entry, spot, rowTop ->
        val item = known[entry.key] ?: return@FlowList
        FlowEntryRow(entry, spot, rowTop, { events.onPicked(item) }, { events.onHeld(item) }, infoEntryState(item).copy(isNew = item.url in items.fresh))
    }
}

private val MORE = FlowBlock("more") {
    Box(Modifier.fillMaxWidth().padding(vertical = 22.dp), Alignment.Center) {
        TunnelSpinner(Modifier.partsTheFlow(ROUND, 8.dp, 8.dp), 36.dp, 2.5.dp)
    }
}
