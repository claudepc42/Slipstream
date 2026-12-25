package org.schabi.newpipe.windtunnel

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import java.util.function.IntConsumer
import kotlinx.coroutines.flow.first
import org.schabi.newpipe.R

/**
 * What a page with tabs shares with the pages in its tabs. They show its title and its tabs at their
 * own top, so that all of it is one flowing page.
 */
@Stable
class TabbedPageState {
    /** What is above the tabs. */
    var header by mutableStateOf(emptyList<FlowBlock>())
    var titles by mutableStateOf(emptyList<String>())
    var selected by mutableIntStateOf(0)

    /** Whether the pages lie on top of the tabs of the main window, like that of a video. */
    var coversMainTabs = false

    /** Space the last entries of the pages need below them. */
    @Composable
    fun footer(): Dp = if (coversMainTabs) navigationBarHeight() + 40.dp else PageRoom.footer()

    /** The tabs lie at the bottom of the screen all the time instead of on the pages. */
    var atBottom by mutableStateOf(false)

    /** The page in front, one of those that call [follow]. */
    var current by mutableStateOf<Any?>(null)
    private val scrolledAway = mutableStateMapOf<Any, Boolean>()

    /** Whether the tabs have been scrolled away, so that they are needed somewhere else. */
    val tabsGone: Boolean get() = titles.size > 1 && !atBottom && current?.let { scrolledAway[it] } == true

    /** Whether something lies behind the buttons at the top. */
    private val left = mutableStateMapOf<Any, Boolean>()
    val scrolled: Boolean get() = current?.let { left[it] } == true
    private var onPick = IntConsumer { }

    fun setOnPick(listener: IntConsumer) {
        onPick = listener
    }

    fun pick(tab: Int) = onPick.accept(tab)

    // pages with tabs can be in the tabs of the first page, so there may be two of these
    private val tabs = FlowBlock("tabs ${System.identityHashCode(this)}") {
        Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), Alignment.Center) { TunnelTabs(titles, selected, ::pick) }
    }

    /** What belongs at the top of every page inside. */
    val blocks: List<FlowBlock> get() = if (titles.size > 1 && !atBottom) header + tabs else header

    /**
     * Called by the pages inside to say how far they have been scrolled.
     *
     * @param own number of things a page shows above the tabs by itself
     */
    @Composable
    fun Follow(page: Any, list: LazyListState, own: Int = 0) {
        val count = blocks.size
        LaunchedEffect(page, list, count, own) {
            snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { (index, offset) ->
                scrolledAway[page] = index >= count + own
                left[page] = index > 0 || offset > 60
            }
        }
    }
}

/** A fragment that shows others in tabs. */
interface TabbedPage {
    val tabs: TabbedPageState
}

/** The page with tabs that this one is shown in, if any. On tablets related videos have a place beside the tabs. */
fun Fragment.surroundingTabs(): TabbedPageState? = (parentFragment as? TabbedPage)?.tabs?.takeIf { id != R.id.relatedItemsLayout }

/** A few choices in one long pill; the chosen one is filled. Scrolls if there are many. */
@Composable
fun TunnelTabs(titles: List<String>, selected: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    val places = remember(titles) { arrayOfNulls<IntRange>(titles.size) }
    LaunchedEffect(titles, selected) {
        snapshotFlow { scroll.viewportSize }.first { it > 0 }
        val place = places.getOrNull(selected) ?: return@LaunchedEffect
        val room = scroll.viewportSize / 5
        when {
            place.first - room < scroll.value -> scroll.animateScrollTo(place.first - room)
            place.last + room > scroll.value + scroll.viewportSize -> scroll.animateScrollTo(place.last + room - scroll.viewportSize)
        }
    }
    Row(
        modifier
            .padding(horizontal = 17.dp)
            .partsTheFlow(corner = 28.dp, side = 4.dp, above = 5.dp)
            .clip(CircleShape)
            .background(WindTunnel.Deep.copy(alpha = 0.9f))
            .border(1.dp, WindTunnel.Milk.copy(alpha = 0.35f), CircleShape)
            .fadesWhereMoreFollows(scroll)
            .horizontalScroll(scroll)
            .selectableGroup()
    ) {
        titles.forEachIndexed { index, title ->
            val on = index == selected
            Box(
                Modifier
                    .onPlaced { places[index] = it.positionInParent().x.toInt().let { left -> left..left + it.size.width } }
                    .heightIn(min = 44.dp)
                    .widthIn(min = 68.dp)
                    .clip(CircleShape)
                    .background(if (on) WindTunnel.Milk else Color.Transparent)
                    .selectable(on, role = Role.Tab) { onPick(index) }
                    .padding(horizontal = 18.dp),
                Alignment.Center
            ) {
                Text(title, color = if (on) WindTunnel.Ink else WindTunnel.Milk, maxLines = 1, style = if (on) WindTunnel.Label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) else WindTunnel.Label)
            }
        }
    }
}

/** Lets a row end softly on the side where it can be scrolled further, so that one sees that there is more. */
fun Modifier.fadesWhereMoreFollows(scroll: ScrollState, length: Dp = 44.dp) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val end = length.toPx()
    val before = (scroll.value / end).coerceIn(0f, 1f)
    val after = if (scroll.maxValue == Int.MAX_VALUE) 0f else ((scroll.maxValue - scroll.value) / end).coerceIn(0f, 1f)
    if (before > 0f) drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 1f - before), Color.Black), 0f, end), Offset.Zero, Size(end, size.height), blendMode = BlendMode.DstIn)
    if (after > 0f) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Black.copy(alpha = 1f - after)), size.width - end, size.width), Offset(size.width - end, 0f), Size(end, size.height), blendMode = BlendMode.DstIn)
}

/** Lets a list disappear softly before it gets to something at the top of the page. @param from where nothing of it is left */
fun Modifier.fadesAtTheTop(from: Dp, length: Dp = 22.dp) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), from.toPx(), (from + length).toPx()), size = Size(size.width, (from + length).toPx()), blendMode = BlendMode.DstIn)
}

/** The tabs again at the top of the screen, once those on the page have been scrolled away. */
@Composable
fun PinnedTabs(tabs: TabbedPageState, modifier: Modifier = Modifier, top: Dp = statusBarHeight() + 54.dp) = AnimatedVisibility(tabs.tabsGone, modifier, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut() + slideOutVertically { -it / 2 }) {
    TunnelTabs(tabs.titles, tabs.selected, tabs::pick, Modifier.clearOfTheSides().padding(top = top))
}
