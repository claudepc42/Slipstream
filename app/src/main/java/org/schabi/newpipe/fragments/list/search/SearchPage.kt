package org.schabi.newpipe.fragments.list.search

import android.content.Context
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import org.schabi.newpipe.R
import org.schabi.newpipe.fragments.PageStatus
import org.schabi.newpipe.info_list.InfoItems
import org.schabi.newpipe.info_list.InfoList
import org.schabi.newpipe.info_list.InfoListEvents
import org.schabi.newpipe.util.text.LinkedText
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.MoreMenu
import org.schabi.newpipe.windtunnel.PageHeader
import org.schabi.newpipe.windtunnel.PageTools
import org.schabi.newpipe.windtunnel.TITLE_LEFT
import org.schabi.newpipe.windtunnel.TopShade
import org.schabi.newpipe.windtunnel.TunnelChip
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.WindTunnelTheme
import org.schabi.newpipe.windtunnel.bottomTabsHeight
import org.schabi.newpipe.windtunnel.fadesWhereMoreFollows
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.scrolled
import org.schabi.newpipe.windtunnel.windTunnelPage

/** One kind of result to look for. [group] is the name of the part of the service it belongs to, if there are several. */
class SearchFilter(val id: String, val name: String, val group: String?)

/** Everything the search page shows. [SearchFragment] fills it in. */
@Stable
class SearchPageState {
    /** What is typed. */
    var field by mutableStateOf(TextFieldValue())

    /** The name of the service that is searched. */
    var service by mutableStateOf("")
    var filters by mutableStateOf(emptyList<SearchFilter>())
    var filter by mutableStateOf("")

    /** Whether suggestions are shown instead of results. */
    var suggesting by mutableStateOf(false)
    var suggestions by mutableStateOf(emptyList<SuggestionItem>())

    /** "Did you mean" with the better words marked, or null. */
    var correction by mutableStateOf<Correction?>(null)

    /** A note from the service, for example about where to get help. */
    var note by mutableStateOf<CharSequence?>(null)

    /** Counts up whenever the keyboard should come up or go away. */
    var keyboardWanted by mutableIntStateOf(0)
    var keyboardUnwanted by mutableIntStateOf(0)

    /** Whether the keyboard is still to come: the field may be scrolled away, or not be there yet. */
    var isKeyboardDue = false

    var isFocused = false

    fun type(text: String) {
        field = TextFieldValue(text, TextRange(text.length))
    }

    fun showKeyboard() {
        isKeyboardDue = true
        keyboardWanted++
    }

    fun hideKeyboard() {
        isKeyboardDue = false
        keyboardUnwanted++
    }

    /** @param text contains the [better] words once */
    class Correction(val text: String, val better: String)
}

interface SearchEvents : InfoListEvents {
    fun onTyped(text: String)
    fun onSearch(text: String)
    fun onFieldFocused()
    fun onCleared()
    fun onFilterPicked(filter: SearchFilter)
    fun onCorrectionPicked()
    fun onCorrectionHeld()
    fun onSuggestionPicked(item: SuggestionItem)
    fun onSuggestionInserted(item: SuggestionItem)
    fun onSuggestionHeld(item: SuggestionItem)

    /** Wiped away: only for those from the history. */
    fun onSuggestionSwiped(item: SuggestionItem)
    fun onServiceTapped()
    fun scanQr()

    /** The rest of the menu: settings and so on. */
    fun menu(): List<Choice>
}

object SearchPages {
    @JvmStatic
    fun create(context: Context, state: SearchPageState, items: InfoItems, status: PageStatus, events: SearchEvents): View = ComposeView(context).apply {
        id = R.id.compose_page
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent { WindTunnelTheme { SearchScreen(state, items, status, events) } }
    }
}

@Composable
fun SearchScreen(state: SearchPageState, items: InfoItems, status: PageStatus, events: SearchEvents, list: LazyListState = rememberFlowListState()) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val window = LocalWindowInfo.current
    LaunchedEffect(state.keyboardUnwanted) {
        if (state.keyboardUnwanted == 0) return@LaunchedEffect
        keyboard?.hide()
        focusManager.clearFocus()
    }

    val header = remember(state, events) {
        FlowBlock("header") {
            Column(Modifier.fillMaxWidth()) {
                PageHeader(stringResource(R.string.search)) { ServiceName(state.service, events::onServiceTapped) }
                SearchField(state, events, focus)
                if (state.filters.size > 1) Filters(state, events)
                state.correction?.let { Correction(it, events) }
                state.note?.let {
                    LinkedText(it, Modifier.padding(horizontal = TITLE_LEFT, vertical = 10.dp).partsTheFlow(), color = WindTunnel.Milk.copy(alpha = 0.86f))
                }
            }
        }
    }
    val suggestions = if (state.suggesting) {
        state.suggestions.distinctBy { it.query }.map { item ->
            remember(item.query, item.fromHistory, events) { FlowBlock("suggestion " + item.query) { Suggestion(item, events) } }
        }
    } else {
        emptyList()
    }

    val typing = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
    Box(Modifier.fillMaxSize().windTunnelPage()) {
        InfoList(
            items,
            status,
            events,
            list,
            before = listOf(header) + suggestions,
            footer = maxOf(bottomTabsHeight(), typing + 12.dp),
            hidden = state.suggesting
        )
        val scrolled by list.scrolled()
        TopShade(scrolled)
        PageTools(scrolled, Modifier.align(Alignment.TopEnd)) {
            // the field is far away once the results are scrolled
            AnimatedVisibility(scrolled, enter = fadeIn(), exit = fadeOut()) { IconTap(WindTunnelIcons.Search, stringResource(R.string.search), state::showKeyboard) }
            IconTap(WindTunnelIcons.Qr, stringResource(R.string.downloads_scan_qr), events::scanQr)
            MoreMenu(events.menu())
        }
    }
    // the field and the suggestions are at the top; only then the field can take the keyboard
    LaunchedEffect(state.suggesting, state.keyboardWanted) {
        if (state.suggesting || state.isKeyboardDue) list.animateScrollToItem(0)
        if (!state.isKeyboardDue) return@LaunchedEffect
        focus.requestFocus()
        // a window that is only just opening can not have the keyboard yet
        snapshotFlow { window.isWindowFocused }.first { it }
        if (state.isKeyboardDue) keyboard?.show()
        state.isKeyboardDue = false
    }
}

/** Which service is searched, below the title. */
@Composable
private fun ServiceName(name: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).clickable(role = Role.DropdownList, onClick = onClick).padding(start = 1.dp, end = 8.dp, top = 5.dp, bottom = 7.dp),
        Arrangement.spacedBy(4.dp),
        Alignment.CenterVertically
    ) {
        Text(name, color = WindTunnel.Saffron, style = WindTunnel.Label)
        Icon(WindTunnelIcons.Down, null, Modifier.size(16.dp), WindTunnel.Saffron)
    }
}

@Composable
private fun SearchField(state: SearchPageState, events: SearchEvents, focus: FocusRequester) {
    var focused by remember { mutableStateOf(false) }
    val label = stringResource(R.string.search)
    Row(
        Modifier
            .padding(horizontal = 17.dp, vertical = 8.dp)
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .partsTheFlow(corner = 32.dp, side = 5.dp, above = 5.dp)
            .background(WindTunnel.Well, CircleShape)
            .border(if (focused) 1.6.dp else 1.dp, if (focused) WindTunnel.Coral else WindTunnel.Milk.copy(alpha = 0.35f), CircleShape)
            .padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(WindTunnelIcons.Search, null, Modifier.size(20.dp), WindTunnel.Milk.copy(alpha = 0.7f))
        Box(Modifier.weight(1f).padding(horizontal = 12.dp), Alignment.CenterStart) {
            if (state.field.text.isEmpty()) {
                Text(stringResource(R.string.search_hint), color = WindTunnel.Milk.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.MenuItem)
            }
            BasicTextField(
                state.field,
                {
                    val changed = it.text != state.field.text
                    state.field = it
                    if (changed) events.onTyped(it.text)
                },
                Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .onFocusChanged {
                        focused = it.isFocused
                        state.isFocused = it.isFocused
                        if (it.isFocused) events.onFieldFocused()
                    }
                    .semantics { contentDescription = label },
                textStyle = WindTunnel.MenuItem.copy(color = WindTunnel.Milk),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { events.onSearch(state.field.text) }),
                singleLine = true,
                cursorBrush = SolidColor(WindTunnel.Coral)
            )
        }
        if (state.field.text.isNotEmpty()) IconTap(WindTunnelIcons.Close, stringResource(R.string.clear), events::onCleared, iconSize = 20.dp)
    }
}

@Composable
private fun Filters(state: SearchPageState, events: SearchEvents) {
    val scroll = rememberScrollState()
    Row(
        Modifier.fillMaxWidth().fadesWhereMoreFollows(scroll).horizontalScroll(scroll).padding(horizontal = 17.dp, vertical = 6.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically
    ) {
        state.filters.forEachIndexed { index, filter ->
            // the first part needs no name, it is the service itself
            if (index > 0 && filter.group != state.filters[index - 1].group) {
                Text(
                    filter.group.orEmpty(),
                    Modifier.padding(start = 6.dp).background(WindTunnel.Deep.copy(alpha = 0.88f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
                    WindTunnel.Milk.copy(alpha = 0.7f),
                    style = WindTunnel.Small
                )
            }
            TunnelChip(filter.name, filter.id == state.filter, { events.onFilterPicked(filter) }, Modifier.background(WindTunnel.Deep.copy(alpha = 0.86f), CircleShape), 16.dp)
        }
    }
}

@Composable
private fun Correction(correction: SearchPageState.Correction, events: SearchEvents) {
    val text = buildAnnotatedString {
        append(correction.text)
        val start = correction.text.indexOf(correction.better)
        if (start >= 0) addStyle(SpanStyle(color = WindTunnel.Saffron, fontWeight = FontWeight.Medium), start, start + correction.better.length)
    }
    Text(
        text,
        Modifier
            .padding(start = TITLE_LEFT - 8.dp, top = 6.dp, end = 17.dp)
            .clip(CircleShape)
            .combinedClickable(role = Role.Button, onLongClick = events::onCorrectionHeld, onClick = events::onCorrectionPicked)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .partsTheFlow(above = 4.dp),
        style = WindTunnel.Label
    )
}

/** Something that could be meant. The arrow puts it into the field to go on typing. */
@Composable
private fun Suggestion(item: SuggestionItem, events: SearchEvents) {
    if (!item.fromHistory) {
        SuggestionRow(item, events)
        return
    }
    val wipe = rememberSwipeToDismissBoxState()
    LaunchedEffect(wipe.currentValue) { if (wipe.currentValue != SwipeToDismissBoxValue.Settled) events.onSuggestionSwiped(item) }
    SwipeToDismissBox(
        wipe,
        {
            // the rows are see-through, so this may only be there while one is being wiped away
            val direction = wipe.dismissDirection
            if (direction != SwipeToDismissBoxValue.Settled) {
                Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd) {
                    Icon(WindTunnelIcons.Delete, null, Modifier.size(20.dp), WindTunnel.Coral)
                }
            }
        }
    ) { SuggestionRow(item, events) }
}

@Composable
private fun SuggestionRow(item: SuggestionItem, events: SearchEvents) {
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 9.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f, fill = false)
                .clip(CircleShape)
                .combinedClickable(role = Role.Button, onLongClick = if (item.fromHistory) ({ events.onSuggestionHeld(item) }) else null) { events.onSuggestionPicked(item) }
                .partsTheFlow(corner = 22.dp, side = 3.dp, above = 0.dp, at = 57.4.dp)
                .heightIn(min = 46.dp)
                .padding(horizontal = 13.dp, vertical = 6.dp),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterVertically
        ) {
            Icon(
                if (item.fromHistory) WindTunnelIcons.History else WindTunnelIcons.Search,
                null,
                Modifier.size(18.dp),
                if (item.fromHistory) WindTunnel.Saffron else WindTunnel.Milk.copy(alpha = 0.6f)
            )
            Text(item.query, maxLines = 2, overflow = TextOverflow.Ellipsis, style = WindTunnel.MenuItem)
        }
        IconTap(
            WindTunnelIcons.Insert,
            stringResource(R.string.search_insert),
            { events.onSuggestionInserted(item) },
            Modifier.padding(start = 8.dp).height(46.dp).partsTheFlow(corner = 20.dp, side = (-4).dp, above = (-3).dp),
            iconSize = 18.dp,
            tint = WindTunnel.Milk.copy(alpha = 0.7f)
        )
    }
}
