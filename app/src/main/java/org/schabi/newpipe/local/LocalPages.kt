package org.schabi.newpipe.local

import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import org.schabi.newpipe.R
import org.schabi.newpipe.database.LocalItem
import org.schabi.newpipe.fragments.PageStatus
import org.schabi.newpipe.info_list.HeroHeader
import org.schabi.newpipe.info_list.SubPage
import org.schabi.newpipe.info_list.SubPageEvents
import org.schabi.newpipe.info_list.look
import org.schabi.newpipe.windtunnel.ComposePages
import org.schabi.newpipe.windtunnel.EntryKind
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowEntryRow
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.PageHeader
import org.schabi.newpipe.windtunnel.PageRoom
import org.schabi.newpipe.windtunnel.PlayButtons
import org.schabi.newpipe.windtunnel.PlayEvents
import org.schabi.newpipe.windtunnel.SortPage
import org.schabi.newpipe.windtunnel.TunnelTabs
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.scrolled
import org.schabi.newpipe.windtunnel.surroundingTabs

/** What a list kept on the phone can ask for. */
interface LocalListEvents : SubPageEvents {
    fun onPicked(item: LocalItem)
    fun onHeld(item: LocalItem)

    /** Something was dragged to another place. */
    fun onMoved(from: Int, to: Int) = Unit

    /** The new order is complete. */
    fun onSorted() = Unit
}

/** What a playlist kept on the phone shows above its videos. */
@Stable
class LocalPlaylistPageState {
    var summary by mutableStateOf("")
}

object LocalPages {
    /** All playlists, own ones and those of online services. */
    @JvmStatic
    fun playlists(fragment: Fragment, items: LocalItems, status: PageStatus, events: LocalListEvents): View = ComposePages.create(fragment.requireContext()) {
        val list = rememberFlowListState()
        val tabs = fragment.surroundingTabs()
        tabs?.Follow(fragment, list, 1)
        PlaylistsScreen(items, status, events, list, tabs?.blocks.orEmpty())
    }

    @JvmStatic
    fun playlist(fragment: Fragment, page: LocalPlaylistPageState, items: LocalItems, status: PageStatus, events: LocalListEvents, play: PlayEvents, onTitle: Runnable): View = ComposePages.create(fragment.requireContext()) {
        val list = rememberFlowListState()
        val tabs = fragment.surroundingTabs()
        tabs?.Follow(fragment, list, 1)
        LocalPlaylistScreen(page, items, status, events, play, { onTitle.run() }, list, tabs?.blocks.orEmpty())
    }

    /** @param sorting which one of [HistoryState.names] the history is sorted by */
    @JvmStatic
    fun history(fragment: Fragment, sorting: HistoryState, items: LocalItems, status: PageStatus, events: LocalListEvents, play: PlayEvents): View = ComposePages.create(fragment.requireContext()) {
        val list = rememberFlowListState()
        val tabs = fragment.surroundingTabs()
        tabs?.Follow(fragment, list, 1)
        HistoryScreen(sorting, items, status, events, play, list, tabs?.blocks.orEmpty())
    }
}

@Composable
fun PlaylistsScreen(items: LocalItems, status: PageStatus, events: LocalListEvents, list: LazyListState = rememberFlowListState(), tabs: List<FlowBlock> = emptyList()) {
    val count = items.itemsList.size
    val header = remember(count, tabs.size) {
        FlowBlock("title") { PageHeader(stringResource(R.string.tab_bookmarks_short), if (count > 0) pluralStringResource(R.plurals.playlists_summary, count, count) else "", tools = if (count > 1) 2 else 1) }
    }
    LocalList(stringResource(R.string.tab_bookmarks_short), items, status, events, list, listOf(header) + tabs)
}

@Composable
fun LocalPlaylistScreen(
    page: LocalPlaylistPageState,
    items: LocalItems,
    status: PageStatus,
    events: LocalListEvents,
    play: PlayEvents,
    onTitle: () -> Unit,
    list: LazyListState = rememberFlowListState(),
    tabs: List<FlowBlock> = emptyList()
) {
    val context = LocalContext.current
    val first = items.itemsList.firstOrNull()
    val picture = remember(first) { first?.let { LocalEntries.of(it, "", context) }?.let { it.largePictures + it.pictures }.orEmpty() }
    val header = remember(picture) {
        FlowBlock("title") {
            HeroHeader(status.title, picture, EntryKind.PLAYLIST) {
                if (page.summary.isNotEmpty()) Text(page.summary, color = WindTunnel.Saffron, style = WindTunnel.Small)
                Row(
                    Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onTitle).padding(vertical = 8.dp),
                    Arrangement.spacedBy(7.dp),
                    Alignment.CenterVertically
                ) {
                    Icon(WindTunnelIcons.Edit, null, Modifier.size(16.dp), WindTunnel.Milk.copy(alpha = 0.7f))
                    Text(stringResource(R.string.rename_playlist), color = WindTunnel.Milk.copy(alpha = 0.8f), style = WindTunnel.Small)
                }
            }
        }
    }
    val buttons = remember(play) { FlowBlock("buttons") { PlayButtons(play) } }
    LocalList(status.title, items, status, events, list, listOf(header) + tabs + listOfNotNull(buttons.takeIf { items.itemsList.isNotEmpty() }), afterHero = true)
}

/** How the history can be sorted. */
@Stable
class HistoryState(val names: List<String>, private val onPicked: java.util.function.IntConsumer) {
    var selected by mutableStateOf(0)

    fun pick(index: Int) {
        if (index == selected) return
        selected = index
        onPicked.accept(index)
    }
}

@Composable
fun HistoryScreen(sorting: HistoryState, items: LocalItems, status: PageStatus, events: LocalListEvents, play: PlayEvents, list: LazyListState = rememberFlowListState(), tabs: List<FlowBlock> = emptyList()) {
    val header = remember { FlowBlock("title") { PageHeader(stringResource(R.string.title_activity_history), below = events.canGoBack(), tools = 1) } }
    val order = remember(sorting) {
        FlowBlock("order") {
            androidx.compose.foundation.layout.Box(Modifier.padding(vertical = 8.dp)) { TunnelTabs(sorting.names, sorting.selected, sorting::pick) }
        }
    }
    val buttons = remember(play) { FlowBlock("buttons") { PlayButtons(play) } }
    val hasItems = items.itemsList.isNotEmpty()
    LocalList(stringResource(R.string.title_activity_history), items, status, events, list, listOf(header) + tabs + listOfNotNull(order.takeIf { hasItems }, buttons.takeIf { hasItems }), canSort = false)
}

@Composable
private fun LocalList(
    title: String,
    items: LocalItems,
    status: PageStatus,
    events: LocalListEvents,
    list: LazyListState,
    before: List<FlowBlock>,
    afterHero: Boolean = false,
    canSort: Boolean = true
) {
    val context = LocalContext.current
    val shown = if (status.error != null) emptyList() else items.itemsList
    val keys = remember(shown) { LocalEntries.keys(shown) }
    val entries = remember(shown, context) { shown.mapIndexed { index, item -> LocalEntries.of(item, keys[index], context) } }
    val known = remember(shown) { keys.zip(shown).toMap() }
    if (items.isSorting && canSort) {
        // nothing left to sort
        LaunchedEffect(entries.size) { if (entries.size < 2) items.isSorting = false }
        SortPage(title, remember(entries) { entries.map(LocalEntries::forSorting) }, events::onMoved) {
            items.isSorting = false
            events.onSorted()
        }
        return
    }

    val scrolled by list.scrolled()
    SubPage(
        scrolled,
        events,
        tools = {
            if (canSort && entries.size > 1) IconTap(WindTunnelIcons.Reorder, stringResource(R.string.sort_start), { items.isSorting = true })
        }
    ) {
        FlowList(
            entries = entries,
            look = items.viewMode.look(afterHero),
            list = list,
            before = before,
            center = if (entries.isEmpty()) status.center() else null,
            footer = PageRoom.footer()
        ) { entry, spot, rowTop ->
            val item = known[entry.key] ?: return@FlowList
            FlowEntryRow(entry, spot, rowTop, { events.onPicked(item) }, { events.onHeld(item) }, remember(item) { LocalEntries.state(item, context) })
        }
    }
}
