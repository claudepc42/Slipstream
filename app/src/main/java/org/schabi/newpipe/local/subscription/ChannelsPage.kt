package org.schabi.newpipe.local.subscription

import android.view.View
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import org.schabi.newpipe.R
import org.schabi.newpipe.database.feed.model.FeedGroupEntity
import org.schabi.newpipe.fragments.PageStatus
import org.schabi.newpipe.info_list.InfoItems
import org.schabi.newpipe.info_list.InfoList
import org.schabi.newpipe.info_list.InfoListEvents
import org.schabi.newpipe.info_list.SubPage
import org.schabi.newpipe.info_list.SubPageEvents
import org.schabi.newpipe.windtunnel.ComposePages
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.LimitedTextSize
import org.schabi.newpipe.windtunnel.PageHeader
import org.schabi.newpipe.windtunnel.PageRoom
import org.schabi.newpipe.windtunnel.SignIcon
import org.schabi.newpipe.windtunnel.TITLE_LEFT
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.scrolled
import org.schabi.newpipe.windtunnel.surroundingTabs

/** The subscribed channels and the groups they are in. */
@Stable
class ChannelsPageState {
    val channels = InfoItems(isMixed = false)
    var groups by mutableStateOf(emptyList<FeedGroupEntity>())

    /** Whether the groups are in one line that can be scrolled, instead of below each other. */
    var hasGroupsInLine by mutableStateOf(true)
}

interface ChannelsPageEvents :
    InfoListEvents,
    SubPageEvents {
    /** @param group null for all channels */
    fun onGroupPicked(group: FeedGroupEntity?)
    fun onGroupHeld(group: FeedGroupEntity)
    fun onNewGroup()
    fun onSortGroups()
    fun onArrangeGroups()
}

object ChannelsPages {
    fun create(fragment: Fragment, page: ChannelsPageState, status: PageStatus, events: ChannelsPageEvents): View = ComposePages.create(fragment.requireContext()) {
        val list = rememberFlowListState()
        val tabs = fragment.surroundingTabs()
        tabs?.Follow(fragment, list, 1)
        ChannelsScreen(page, status, events, list, tabs?.blocks.orEmpty())
    }
}

@Composable
fun ChannelsScreen(page: ChannelsPageState, status: PageStatus, events: ChannelsPageEvents, list: LazyListState = rememberFlowListState(), tabs: List<FlowBlock> = emptyList()) {
    val title = remember(events) { FlowBlock("title") { PageHeader(stringResource(R.string.tab_subscriptions), below = events.canGoBack(), tools = 1) } }
    val groups = remember(page, events) { FlowBlock("groups") { Groups(page, events) } }
    val scrolled by list.scrolled()
    SubPage(scrolled, events) {
        InfoList(page.channels, status, events, list, listOf(title) + tabs + groups, PageRoom.footer(), afterHero = true)
    }
}

private class GroupSign(val key: String, val name: String, @DrawableRes val sign: Int, val onPicked: () -> Unit, val onHeld: (() -> Unit)? = null)

/** Room for one group. */
private val SLOT = 80.dp
private val SIGN = 54.dp
private val SLOTS_LEFT = 12.dp

@Composable
private fun Groups(page: ChannelsPageState, events: ChannelsPageEvents) = Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp), Arrangement.spacedBy(6.dp)) {
    Row(Modifier.fillMaxWidth().padding(start = TITLE_LEFT, end = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(R.string.feed_groups_header_title), Modifier.weight(1f, fill = false).partsTheFlow(at = 57.4.dp).semantics { heading() }, style = WindTunnel.SheetTitle)
        Row(Modifier.partsTheFlow(20.dp, 6.dp, (-4).dp)) {
            if (page.groups.size > 1) IconTap(WindTunnelIcons.Reorder, stringResource(R.string.sort_start), events::onSortGroups)
            IconTap(if (page.hasGroupsInLine) WindTunnelIcons.Grid else WindTunnelIcons.Queue, stringResource(R.string.list_view_mode), events::onArrangeGroups)
        }
    }
    val all = stringResource(R.string.all)
    val new = stringResource(R.string.feed_create_new_group_button_title)
    val signs = remember(page.groups, all, new, events) {
        listOf(GroupSign("all", all, FeedGroupIcon.WHATS_NEW.drawableResource, { events.onGroupPicked(null) })) +
            page.groups.map { group -> GroupSign("group ${group.uid}", group.name, group.icon.drawableResource, { events.onGroupPicked(group) }, { events.onGroupHeld(group) }) } +
            GroupSign("new", new, R.drawable.ic_add, events::onNewGroup)
    }
    // there is only so much room for the names
    LimitedTextSize(1.1f) { if (page.hasGroupsInLine) GroupLine(signs) else GroupField(signs) }
}

/**
 * One line of groups. The lines of the page go through between them, so they always come to rest in
 * the same places, whichever they are.
 */
@Composable
private fun GroupLine(signs: List<GroupSign>) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val slots = ((maxWidth - SLOTS_LEFT) / SLOT).toInt().coerceAtLeast(1)
    val words = with(LocalDensity.current) { 34.sp.toDp() }
    Row(Modifier.padding(start = SLOTS_LEFT)) {
        repeat(minOf(slots, signs.size)) { Spacer(Modifier.padding(horizontal = 8.dp, vertical = 4.dp).size(SLOT - 16.dp, SIGN + 6.dp + words).partsTheFlow(corner = 24.dp, side = 0.dp, above = 0.dp)) }
    }
    val list = rememberLazyListState()
    LazyRow(
        Modifier.fillMaxWidth(),
        list,
        PaddingValues(start = SLOTS_LEFT, end = (maxWidth - SLOTS_LEFT - SLOT * slots).coerceAtLeast(0.dp)),
        flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Start)
    ) {
        items(signs, { it.key }) { Group(it, Modifier.animateItem()) }
    }
}

/** All groups at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupField(signs: List<GroupSign>) = FlowRow(Modifier.fillMaxWidth().padding(start = SLOTS_LEFT)) {
    for (sign in signs) Group(sign, Modifier.partsTheFlow(corner = 24.dp, side = (-6).dp, above = (-2).dp))
}

@Composable
private fun Group(group: GroupSign, modifier: Modifier) = Column(
    modifier
        .width(SLOT)
        .clip(RoundedCornerShape(26.dp))
        .combinedClickable(role = Role.Button, onLongClickLabel = stringResource(R.string.group_edit), onLongClick = group.onHeld, onClick = group.onPicked)
        .padding(vertical = 4.dp, horizontal = 5.dp),
    Arrangement.spacedBy(6.dp),
    Alignment.CenterHorizontally
) {
    val isNew = group.sign == R.drawable.ic_add
    Box(
        Modifier.size(SIGN).background(WindTunnel.Control.copy(alpha = if (isNew) 0.4f else 1f), CircleShape).drawBehind {
            val dashes = if (isNew) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())) else null
            drawCircle(WindTunnel.Milk, size.minDimension / 2, alpha = 0.55f, style = Stroke(1.3.dp.toPx(), pathEffect = dashes))
        },
        Alignment.Center
    ) { SignIcon(group.sign, Modifier.size(25.dp)) }
    Text(group.name, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, style = WindTunnel.Small)
}
