package org.schabi.newpipe.fragments.detail

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import org.schabi.newpipe.R
import org.schabi.newpipe.util.text.LinkedText
import org.schabi.newpipe.windtunnel.ComposePages
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.LEFT_ONLY
import org.schabi.newpipe.windtunnel.PageMessage
import org.schabi.newpipe.windtunnel.PageRoom
import org.schabi.newpipe.windtunnel.SPARSE
import org.schabi.newpipe.windtunnel.TabbedPageState
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.surroundingTabs
import org.schabi.newpipe.windtunnel.windTunnelPage

/** One fact about a video or a channel. */
class Fact(val name: String, val value: CharSequence, val onHeld: Runnable)

/** What the description tab shows. The fragments fill it in. */
@Stable
class DescriptionPageState {
    /** When it was published. */
    var date by mutableStateOf("")
    var text by mutableStateOf<CharSequence?>(null)
    var facts by mutableStateOf(emptyList<Fact>())
    var tags by mutableStateOf(emptyList<String>())

    fun add(fact: Fact) {
        facts = facts + fact
    }
}

interface DescriptionEvents {
    fun onTag(tag: String)
    fun onTagHeld(tag: String)
}

object DescriptionPages {
    @JvmStatic
    fun create(fragment: Fragment, page: DescriptionPageState, events: DescriptionEvents): View = ComposePages.create(fragment.requireContext()) {
        DescriptionScreen(page, events, fragment.surroundingTabs(), fragment)
    }
}

@Composable
fun DescriptionScreen(page: DescriptionPageState, events: DescriptionEvents, tabs: TabbedPageState?, owner: Any) {
    val list = rememberFlowListState()
    tabs?.Follow(owner, list)
    val words = remember { FlowBlock("words") { Words(page) } }
    val tags = remember { FlowBlock("tags") { Tags(page.tags, events) } }
    val facts = remember(page.facts) { page.facts.mapIndexed { index, fact -> FlowBlock("fact $index") { FactRow(fact) } } }
    val nothing = page.date.isEmpty() && page.text == null && page.facts.isEmpty() && page.tags.isEmpty()
    Box(Modifier.fillMaxSize().windTunnelPage().nestedScroll(rememberNestedScrollInteropConnection())) {
        FlowList(
            entries = emptyList(),
            list = list,
            before = tabs?.blocks.orEmpty() + listOfNotNull(words.takeIf { page.date.isNotEmpty() || page.text != null }),
            after = facts + listOfNotNull(tags.takeIf { page.tags.isNotEmpty() }),
            center = if (nothing) EMPTY else null,
            footer = tabs?.footer() ?: PageRoom.footer(),
            gap = SPARSE
        )
    }
}

private val EMPTY = FlowBlock("empty") { PageMessage(stringResource(R.string.no_description)) }

/** How far the text is from the left edge; the lines run beside it. */
private val INDENT = 44.dp

@Composable
private fun Words(page: DescriptionPageState) {
    var selecting by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(start = INDENT)) {
        Column(
            Modifier
                .fillMaxWidth()
                .partsTheFlow(corner = 24.dp, side = 0.dp, above = 0.dp, at = LEFT_ONLY)
                .padding(start = 14.dp, end = 17.dp, top = 10.dp, bottom = 14.dp),
            Arrangement.spacedBy(10.dp)
        ) {
            if (page.date.isNotEmpty()) Text(page.date, Modifier.padding(end = 44.dp), WindTunnel.Saffron, style = WindTunnel.Label)
            // the button that lets the text be selected is at the end of the first line
            val room = Modifier.padding(end = if (page.date.isEmpty()) 34.dp else 0.dp)
            page.text?.let { text ->
                if (selecting) {
                    // links would get in the way of selecting
                    SelectionContainer(room) { Text(text.toString(), style = WindTunnel.Label.copy(lineHeight = WindTunnel.Label.fontSize * 1.45f)) }
                } else {
                    LinkedText(text, room, style = WindTunnel.Label.copy(lineHeight = WindTunnel.Label.fontSize * 1.45f))
                }
            }
        }
        if (page.text != null) {
            IconTap(
                if (selecting) WindTunnelIcons.Close else WindTunnelIcons.Copy,
                stringResource(if (selecting) R.string.description_select_disable else R.string.description_select_enable),
                { selecting = !selecting },
                Modifier.align(Alignment.TopEnd).padding(end = 9.dp),
                iconSize = 20.dp,
                tint = if (selecting) WindTunnel.Saffron else WindTunnel.Milk.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun FactRow(fact: Fact) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = INDENT)
            .partsTheFlow(corner = 24.dp, side = 0.dp, above = 1.dp, at = LEFT_ONLY)
            .combinedClickable(interactionSource = null, indication = null, onLongClickLabel = stringResource(android.R.string.copy), onLongClick = { fact.onHeld.run() }) { }
            .padding(start = 14.dp, end = 17.dp, top = 6.dp, bottom = 6.dp),
        Arrangement.spacedBy(14.dp)
    ) {
        Text(fact.name, Modifier.width(104.dp), WindTunnel.Milk.copy(alpha = 0.6f), style = WindTunnel.Label)
        LinkedText(fact.value, Modifier.weight(1f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tags(tags: List<String>, events: DescriptionEvents) {
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(start = INDENT)
            .partsTheFlow(corner = 24.dp, side = 0.dp, above = 2.dp, at = LEFT_ONLY)
            .padding(start = 14.dp, end = 17.dp, top = 14.dp, bottom = 8.dp),
        Arrangement.spacedBy(8.dp),
        Arrangement.spacedBy(8.dp)
    ) {
        for (tag in tags) {
            Text(
                tag,
                Modifier
                    .clip(CircleShape)
                    .background(WindTunnel.Control)
                    .border(1.dp, WindTunnel.Milk.copy(alpha = 0.25f), CircleShape)
                    .combinedClickable(role = Role.Button, onLongClickLabel = stringResource(android.R.string.copy), onLongClick = { events.onTagHeld(tag) }) { events.onTag(tag) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                style = WindTunnel.Small
            )
        }
    }
}
