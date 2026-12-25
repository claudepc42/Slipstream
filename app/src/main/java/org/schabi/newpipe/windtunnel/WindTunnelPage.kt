package org.schabi.newpipe.windtunnel

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.schabi.newpipe.R
import org.schabi.newpipe.util.text.LinkedText

/*
 * What the pages have in common: the large title the lines run around, the buttons in the corners,
 * the tabs at the bottom, and what is shown in the middle while there is nothing else to show.
 */

val TITLE_LEFT = 22.dp

@Composable
fun statusBarHeight(): Dp = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }

@Composable
fun navigationBarHeight(): Dp = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }

/** Keeps clear of what is at the sides of the screen when the phone is held sideways: buttons of the system, or a camera. */
@Composable
fun Modifier.clearOfTheSides(): Modifier = windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))

/** Room that [BottomTabs] take at the end of a page. */
@Composable
fun bottomTabsHeight(): Dp = navigationBarHeight() + 92.dp

/** Whether the page has left its beginning, so that something lies behind the buttons at the top. */
@Composable
fun LazyListState.scrolled(): State<Boolean> = remember(this) { derivedStateOf { firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset > 60 } }

/**
 * The large title of a page, for the first [FlowBlock] of a [FlowList].
 *
 * @param visible whether it can be seen; it keeps its place
 * @param below leaves a row for [PageBack] and [PageTools] above the title
 * @param tools how many buttons there will be in the corner, for the lines to go around
 * @param after room for the lines to cross the page below the title, [SWEEP] on pages of [Station]s
 * @param words takes the place of the summary
 */
@Composable
fun PageHeader(
    title: String,
    summary: String = "",
    visible: Boolean = true,
    below: Boolean = false,
    tools: Int = 2,
    after: Dp = 8.dp,
    words: @Composable () -> Unit = { Text(summary, Modifier.padding(start = 1.dp, top = 2.dp), WindTunnel.Milk.copy(alpha = 0.8f), style = WindTunnel.Label) }
) {
    val top = statusBarHeight()
    val shown by animateFloatAsState(if (visible) 1f else 0f, label = "title")
    Box(Modifier.fillMaxWidth().heightIn(min = top + if (below) 116.dp else 76.dp).padding(bottom = after)) {
        if (tools > 0) {
            Spacer(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = top + 13.dp, end = 13.dp)
                    .size((36 * tools - 6).dp, 30.dp)
                    .partsTheFlow(corner = 20.dp, side = 7.dp, above = 6.dp, shift = 8.dp)
            )
        }
        if (below) Spacer(Modifier.padding(start = 12.dp, top = top + 13.dp).size(26.dp, 30.dp).partsTheFlow(corner = 20.dp, side = 7.dp, above = 6.dp, shift = (-6).dp))
        Column(
            Modifier
                .padding(start = TITLE_LEFT, top = top + if (below) 54.dp else 10.dp, end = if (below) TITLE_LEFT else (36 * tools + 30).dp)
                .partsTheFlow(corner = 24.dp, side = 14.dp, above = 11.dp, at = 57.4.dp)
                .graphicsLayer { alpha = shown }
        ) {
            val long = title.length > if (below) 20 else 16
            Heading(
                title,
                if (long) WindTunnel.SheetTitle.copy(fontWeight = FontWeight.Light) else WindTunnel.PageTitle,
                Modifier.semantics { heading() },
                maxLines = if (below) 4 else 2
            )
            words()
        }
    }
}

/** Keeps the clock and the buttons readable once pictures scroll behind them. */
@Composable
fun TopShade(visible: Boolean) = AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(statusBarHeight() + 64.dp)
            .background(Brush.verticalGradient(0f to WindTunnel.Deep, 0.45f to WindTunnel.Deep.copy(alpha = 0.85f), 1f to WindTunnel.Deep.copy(alpha = 0f)))
    )
}

/** The buttons in the upper right corner. They get a backing once the page [scrolled] beneath them. */
@Composable
fun PageTools(scrolled: Boolean, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val backing by animateFloatAsState(if (scrolled) 0.88f else 0f, label = "backing")
    Row(
        modifier
            .clearOfTheSides()
            .padding(top = statusBarHeight() + 4.dp, end = 7.dp)
            .background(WindTunnel.SheetTop.copy(alpha = backing), CircleShape)
            .padding(horizontal = 4.dp),
        content = content
    )
}

/** The way back, in the upper left corner. */
@Composable
fun PageBack(scrolled: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val backing by animateFloatAsState(if (scrolled) 0.88f else 0f, label = "backing")
    Box(modifier.clearOfTheSides().padding(top = statusBarHeight() + 4.dp, start = 5.dp).background(LocalLook.current.SheetTop.copy(alpha = backing), CircleShape)) {
        IconTap(WindTunnelIcons.Back, stringResource(R.string.page_back), onBack)
    }
}

/** A "more" button with its menu. Shows nothing if there is nothing to choose from. */
@Composable
fun MoreMenu(choices: List<Choice>) {
    if (choices.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconTap(WindTunnelIcons.More, stringResource(R.string.downloads_more_options), { open = true })
        TunnelMenu(open, { open = false }, choices)
    }
}

enum class MainTab(@StringRes val label: Int) {
    SEARCH(R.string.search),
    DOWNLOADS(R.string.downloads_title),
    PLAYLISTS(R.string.tab_bookmarks_short)
}

/**
 * The three main pages, at the bottom of each of them.
 *
 * @param solid whether something lies right above the tabs, so that they cannot fade out upwards
 */
@Composable
fun BottomTabs(current: MainTab?, modifier: Modifier = Modifier, solid: Boolean = false, onPick: (MainTab) -> Unit) {
    val inset = navigationBarHeight()
    Box(
        modifier
            .fillMaxWidth()
            .height(inset + if (solid) 52.dp else 92.dp)
            .background(if (solid) SolidColor(WindTunnel.Night) else Brush.verticalGradient(0f to Color.Transparent, 0.58f to WindTunnel.Night, 1f to WindTunnel.Night)),
        contentAlignment = Alignment.BottomCenter
    ) {
        LimitedTextSize(1.3f) {
            Row(Modifier.padding(bottom = inset + 4.dp)) {
                for (tab in MainTab.entries) {
                    Box(
                        Modifier
                            .height(48.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Tab) { onPick(tab) }
                            .semantics { selected = tab == current }
                            .padding(horizontal = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stringResource(tab.label),
                            color = if (tab == current) WindTunnel.Coral else WindTunnel.Milk.copy(alpha = 0.75f),
                            style = WindTunnel.Label.copy(fontWeight = if (tab == current) FontWeight.Bold else FontWeight.Normal)
                        )
                    }
                }
            }
        }
    }
}

/** A message in the middle of a page, with things to do about it. For [FlowList]'s center. */
@Composable
fun PageMessage(title: String, text: CharSequence = "", choices: List<Choice> = emptyList()) {
    Column(
        Modifier.padding(horizontal = 48.dp, vertical = 14.dp).partsTheFlow(corner = 28.dp, side = 16.dp, above = 14.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterHorizontally
    ) {
        Text(title, style = WindTunnel.SheetTitle, textAlign = TextAlign.Center)
        if (text.isNotEmpty()) LinkedText(text, color = WindTunnel.Milk.copy(alpha = 0.86f), textAlign = TextAlign.Center)
        choices.forEachIndexed { index, choice ->
            TunnelButton(choice.label, choice.onPick, Modifier.padding(top = if (index == 0) 12.dp else 2.dp), primary = index == 0, icon = choice.icon)
        }
    }
}

/** A large round button: filled for what is most likely wanted, else only a line around it. */
@Composable
fun TunnelButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, icon: ImageVector? = null, enabled: Boolean = true) {
    val color = if (primary) WindTunnel.CoralInk else WindTunnel.Milk
    Row(
        modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .then(if (primary) Modifier.background(WindTunnel.Coral) else Modifier.border(1.dp, WindTunnel.Milk.copy(alpha = 0.35f), CircleShape))
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (icon == null) 24.dp else 20.dp, vertical = 8.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(20.dp), color)
        val style = if (primary) WindTunnel.Button else WindTunnel.EpisodeTitle
        // rather a bit smaller than a word broken in two
        Text(label, color = color, autoSize = TextAutoSize.StepBased(11.sp, style.fontSize, 0.5.sp), textAlign = TextAlign.Center, maxLines = if (' ' in label) 2 else 1, style = style)
    }
}

/** Something is on its way: a line that runs around a circle. */
@Composable
fun TunnelSpinner(modifier: Modifier = Modifier, size: Dp = 52.dp, width: Dp = 3.dp) {
    val look = LocalLook.current
    val turn by rememberInfiniteTransition(label = "spinner").animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "turn")
    Box(
        modifier
            .size(size)
            .semantics { progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate }
            .drawBehind {
                val inset = width.toPx() / 2
                val box = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
                drawCircle(look.Milk, box.minDimension / 2, alpha = 0.3f, style = Stroke(1.dp.toPx()))
                // two lines of the current, one chasing the other
                drawArc(look.Coral, turn, 96f, false, Offset(inset, inset), box, style = roundStroke(width.toPx()))
                drawArc(look.Saffron, turn + 180f, 40f, false, Offset(inset, inset), box, style = roundStroke(width.toPx()))
            }
    )
}

/** [TunnelSpinner] for the middle of a page. */
@Composable
fun PageSpinner() = TunnelSpinner(Modifier.padding(14.dp).partsTheFlow(ROUND, 10.dp, 10.dp), 60.dp)

/** Moves something without changing how much room it takes. */
internal fun Modifier.nudge(x: Dp = 0.dp, y: Dp = 0.dp) = offset(x, y)
