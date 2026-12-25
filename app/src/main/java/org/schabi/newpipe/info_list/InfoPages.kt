package org.schabi.newpipe.info_list

import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import org.schabi.newpipe.R
import org.schabi.newpipe.fragments.PageStatus
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.ComposePages
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.Heading
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.MoreMenu
import org.schabi.newpipe.windtunnel.PageBack
import org.schabi.newpipe.windtunnel.PageHeader
import org.schabi.newpipe.windtunnel.PageRoom
import org.schabi.newpipe.windtunnel.PageTools
import org.schabi.newpipe.windtunnel.PlayButtons
import org.schabi.newpipe.windtunnel.PlayEvents
import org.schabi.newpipe.windtunnel.ROUND
import org.schabi.newpipe.windtunnel.TITLE_LEFT
import org.schabi.newpipe.windtunnel.TabbedPageState
import org.schabi.newpipe.windtunnel.TopShade
import org.schabi.newpipe.windtunnel.TunnelToggle
import org.schabi.newpipe.windtunnel.VideoPicture
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.rim
import org.schabi.newpipe.windtunnel.scrolled
import org.schabi.newpipe.windtunnel.statusBarHeight
import org.schabi.newpipe.windtunnel.surroundingTabs
import org.schabi.newpipe.windtunnel.windTunnelPage

/** The buttons at the top of a page below the main ones. */
interface SubPageEvents {
    /** To the search results or the first page. */
    fun onBack()

    /** Whether there is a way back. Pages in the tabs of the first page have none. */
    fun canGoBack(): Boolean = true

    /** Behind the "more" button. */
    fun menu(): List<Choice>
}

/** The background and the buttons all pages below the main ones have in common. */
@Composable
fun SubPage(scrolled: Boolean, events: SubPageEvents, tools: @Composable RowScope.() -> Unit = {}, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().windTunnelPage()) {
        content()
        TopShade(scrolled)
        if (events.canGoBack()) PageBack(scrolled, events::onBack)
        PageTools(scrolled, Modifier.align(Alignment.TopEnd)) {
            tools()
            MoreMenu(events.menu())
        }
    }
}

/** What the page of an online playlist shows above its videos. */
@Stable
class PlaylistPageState {
    var title by mutableStateOf("")
    var picture by mutableStateOf(emptyList<String>())
    var uploader by mutableStateOf("")
    var uploaderPicture by mutableStateOf(emptyList<String>())

    /** Made up by the service, like a radio station, instead of put together by somebody. */
    var isMix by mutableStateOf(false)
    var summary by mutableStateOf("")
    var description by mutableStateOf<CharSequence?>(null)

    /** Whether it is among the bookmarked playlists, or null as long as that is not known. */
    var isBookmarked by mutableStateOf<Boolean?>(null)
}

interface PlaylistEvents :
    InfoListEvents,
    SubPageEvents {
    fun onUploader()
    fun onBookmark()
}

/** The pages of online lists. The fragments call these, as they are not written in Kotlin. */
object InfoPages {
    /** A list with a title, on its own or in one of the tabs of the first page. */
    @JvmStatic
    fun simple(fragment: Fragment, items: InfoItems, status: PageStatus, events: InfoListEvents, buttons: SubPageEvents): View = ComposePages.create(fragment.requireContext()) {
        val list = rememberFlowListState()
        val tabs = fragment.surroundingTabs()
        tabs?.Follow(fragment, list, 1)
        val title = remember { FlowBlock("title") { PageHeader(status.title, below = buttons.canGoBack(), tools = 1) } }
        val scrolled by list.scrolled()
        SubPage(scrolled, buttons) {
            InfoList(items, status, events, list, listOf(title) + tabs?.blocks.orEmpty(), PageRoom.footer())
        }
    }

    /**
     * A list in a tab of a channel, below the title of that channel.
     *
     * @param play what the round buttons do, or null if there is nothing to play
     */
    @JvmStatic
    fun channelTab(fragment: Fragment, items: InfoItems, status: PageStatus, events: InfoListEvents, play: PlayEvents?): View = ComposePages.create(fragment.requireContext()) {
        val list = rememberFlowListState()
        val tabs = fragment.surroundingTabs()
        tabs?.Follow(fragment, list)
        val buttons = remember { FlowBlock("buttons") { PlayButtons(play ?: return@FlowBlock) } }
        val title = remember { FlowBlock("title") { PageHeader(status.title, tools = 0) } }
        Box(Modifier.fillMaxSize().windTunnelPage()) {
            val before = (tabs?.blocks ?: listOf(title)) + listOfNotNull(buttons.takeIf { play != null && items.itemsList.isNotEmpty() && !status.loading })
            InfoList(items, status, events, list, before, PageRoom.footer(), afterHero = tabs != null)
        }
    }

    /**
     * Videos that go with the one being played, in a tab below it.
     *
     * @param autoplay whether to go on with the first of them
     */
    @JvmStatic
    fun related(fragment: Fragment, items: InfoItems, status: PageStatus, events: InfoListEvents, autoplay: AutoplayState): View = ComposePages.create(fragment.requireContext()) {
        RelatedScreen(items, status, events, autoplay, fragment.surroundingTabs(), fragment)
    }

    @JvmStatic
    fun playlist(fragment: Fragment, page: PlaylistPageState, items: InfoItems, status: PageStatus, events: PlaylistEvents, play: PlayEvents): View = ComposePages.create(fragment.requireContext()) {
        val list = rememberFlowListState()
        val tabs = fragment.surroundingTabs()
        tabs?.Follow(fragment, list, 1)
        PlaylistScreen(page, items, status, events, play, list, tabs?.blocks.orEmpty())
    }
}

@Composable
fun RelatedScreen(items: InfoItems, status: PageStatus, events: InfoListEvents, autoplay: AutoplayState, tabs: TabbedPageState?, owner: Any) {
    val list = rememberFlowListState()
    tabs?.Follow(owner, list)
    val header = remember { FlowBlock("autoplay") { NextUp(autoplay) } }
    Box(Modifier.fillMaxSize().windTunnelPage().nestedScroll(rememberNestedScrollInteropConnection())) {
        val before = tabs?.blocks.orEmpty() + listOfNotNull(header.takeIf { items.itemsList.isNotEmpty() })
        InfoList(items, status, events, list, before, tabs?.footer() ?: PageRoom.footer())
    }
}

/** Whether the player goes on with the next related video. */
@Stable
class AutoplayState(on: Boolean, private val onChange: (Boolean) -> Unit) {
    var on by mutableStateOf(on)

    fun change(value: Boolean) {
        on = value
        onChange(value)
    }
}

@Composable
private fun NextUp(autoplay: AutoplayState) {
    Row(Modifier.fillMaxWidth().padding(start = TITLE_LEFT, end = 17.dp, top = 4.dp, bottom = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(stringResource(R.string.related_next), Modifier.partsTheFlow(at = 57.4.dp).semantics { heading() }, style = WindTunnel.SheetTitle)
        Row(
            Modifier
                .clip(CircleShape)
                .toggleable(autoplay.on, role = Role.Switch, onValueChange = autoplay::change)
                .heightIn(min = 44.dp)
                .padding(horizontal = 8.dp)
                .partsTheFlow(20.dp, 8.dp, (-2).dp),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.auto_queue_toggle), style = WindTunnel.Label)
            TunnelToggle(autoplay.on)
        }
    }
}

@Composable
fun PlaylistScreen(page: PlaylistPageState, items: InfoItems, status: PageStatus, events: PlaylistEvents, play: PlayEvents, list: LazyListState = rememberFlowListState(), tabs: List<FlowBlock> = emptyList()) {
    val header = remember(page) { FlowBlock("header") { PlaylistHeader(page, events) } }
    val buttons = remember(play) { FlowBlock("buttons") { PlayButtons(play) } }
    val scrolled by list.scrolled()
    SubPage(
        scrolled,
        events,
        tools = {
            page.isBookmarked?.let { on ->
                IconTap(
                    WindTunnelIcons.Bookmark,
                    stringResource(if (on) R.string.unbookmark_playlist else R.string.bookmark_playlist),
                    events::onBookmark,
                    tint = if (on) WindTunnel.Saffron else WindTunnel.Milk
                )
            }
        }
    ) {
        val hasItems = items.itemsList.isNotEmpty() && !status.loading
        InfoList(items, status, events, list, listOf(header) + tabs + listOfNotNull(buttons.takeIf { hasItems }), PageRoom.footer(), afterHero = hasItems)
    }
}

/** A large round picture with the most important words beside it, like the first entry of a list. */
@Composable
fun HeroHeader(title: String, pictures: List<String>, kind: org.schabi.newpipe.windtunnel.EntryKind, words: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = statusBarHeight() + 50.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = TITLE_LEFT, end = 16.dp, bottom = 12.dp), Arrangement.spacedBy(22.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Column(Modifier.widthIn(max = 380.dp).partsTheFlow(at = 57.4.dp), Arrangement.spacedBy(4.dp)) {
                    Heading(title, if (title.length > 34) WindTunnel.HeroTitleLong else WindTunnel.HeroTitle, Modifier.semantics { heading() }, maxLines = 6)
                    words()
                }
            }
            Box(Modifier.size(156.dp).partsTheFlow(ROUND, 5.dp, 5.dp, shift = 14.dp).rim(stacked = kind == org.schabi.newpipe.windtunnel.EntryKind.PLAYLIST), Alignment.Center) {
                VideoPicture(pictures, Modifier.fillMaxSize().clip(CircleShape), trim = kind != org.schabi.newpipe.windtunnel.EntryKind.CHANNEL) {
                    Icon(
                        if (kind == org.schabi.newpipe.windtunnel.EntryKind.CHANNEL) WindTunnelIcons.Person else WindTunnelIcons.Playlist,
                        null,
                        Modifier.fillMaxSize(0.36f),
                        WindTunnel.Milk.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistHeader(page: PlaylistPageState, events: PlaylistEvents) {
    Column(Modifier.fillMaxWidth()) {
        HeroHeader(page.title, page.picture, org.schabi.newpipe.windtunnel.EntryKind.PLAYLIST) {
            if (page.uploader.isNotEmpty()) {
                Row(
                    Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = events::onUploader).padding(vertical = 6.dp),
                    Arrangement.spacedBy(8.dp),
                    Alignment.CenterVertically
                ) {
                    if (page.isMix) {
                        Icon(WindTunnelIcons.Feed, null, Modifier.size(20.dp), WindTunnel.Milk)
                    } else {
                        SmallPicture(page.uploaderPicture)
                    }
                    Text(page.uploader, maxLines = 2, overflow = TextOverflow.Ellipsis, style = WindTunnel.Label)
                }
            }
            if (page.summary.isNotEmpty()) Text(page.summary, color = WindTunnel.Saffron, style = WindTunnel.Small)
        }
        page.description?.let { ExpandingText(it, Modifier.padding(horizontal = TITLE_LEFT, vertical = 6.dp).widthIn(max = 440.dp).partsTheFlow()) }
    }
}
