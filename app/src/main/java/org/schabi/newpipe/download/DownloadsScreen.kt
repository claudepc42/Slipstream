package org.schabi.newpipe.download

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.schabi.newpipe.R
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.LimitedTextSize
import org.schabi.newpipe.windtunnel.SheetChoices
import org.schabi.newpipe.windtunnel.TunnelMenu
import org.schabi.newpipe.windtunnel.TunnelSheet
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.windTunnelPage
import us.shandian.giga.get.Mission

/** Everything the page can ask for. Implemented by [DownloadActivity]. */
interface DownloadsEvents {
    fun play(episode: Episode)
    fun scanQr()
    fun scanFolder()
    fun openSearch()
    fun openPlaylists()
    fun openSettings()
    fun startAll()
    fun pauseAll()
    fun clearHistory()
    fun share(missions: List<Mission>)
    fun delete(missions: List<Mission>)
    fun undoDelete()

    /** What can be done with a single entry, depending on the state it is in. */
    fun choicesFor(episode: Episode): List<Choice>
    fun needDuration(episode: Episode)
}

@Composable
fun DownloadsScreen(
    state: DownloadsState,
    progress: Map<String, DownloadProgress>,
    durations: Map<String, Long>,
    pendingDelete: List<Mission>,
    events: DownloadsEvents
) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var selection by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var details by remember { mutableStateOf<String?>(null) }

    // entries can disappear while they are selected
    val known = remember(state.episodes) { state.episodes.associateBy { it.key } }
    val chosen = selection.mapNotNull(known::get)
    BackHandler(selection.isNotEmpty()) { selection = emptyList() }

    fun toggle(key: String) {
        selection = if (key in selection) selection - key else selection + key
    }

    BoxWithConstraints(Modifier.fillMaxSize().windTunnelPage()) {
        val page = rememberDownloadsPage(state, summaryOf(state), maxWidth, maxHeight)
        if (page != null) {
            val flowing = remember(progress.runningKey()) { progress.filterValues { it.isFlowing }.keys }
            // The list is taller than the screen. Rows get ready before they scroll into view, and
            // stay until the last bit of a picture that sticks out of its row is gone.
            LazyColumn(Modifier.reachBeyond(BEYOND), list, PaddingValues(vertical = BEYOND)) {
                item(key = "header", contentType = "header") {
                    PageSlice(page, 0, page.headerPx, flowing) { Header(summaryOf(state), selection.isEmpty()) }
                }
                items(page.spots, key = { it.spot.episode.key }, contentType = { "episode" }) { placed ->
                    val episode = placed.spot.episode
                    PageSlice(page, placed.topPx, placed.heightPx, flowing) {
                        EpisodeRow(
                            spot = placed.spot,
                            progress = progress[episode.key],
                            durationMs = episode.durationMs.takeIf { it > 0 } ?: durations[episode.key] ?: 0,
                            selecting = selection.isNotEmpty(),
                            selected = episode.key in selection,
                            onClick = {
                                when {
                                    selection.isNotEmpty() -> if (episode.finished != null) toggle(episode.key)
                                    episode.active != null -> details = episode.key
                                    else -> events.play(episode)
                                }
                            },
                            onLongClick = {
                                when {
                                    episode.finished != null -> toggle(episode.key)
                                    episode.active != null -> details = episode.key
                                }
                            }
                        )
                    }
                    LaunchedEffect(episode.key) { events.needDuration(episode) }
                }
                item(key = "footer", contentType = "footer") {
                    PageSlice(page, page.footerTopPx, page.heightPx - page.footerTopPx, flowing) {}
                }
            }
            if (state.episodes.isEmpty()) EmptyMessage(Modifier.align(Alignment.Center))
        } else {
            Header("", true)
        }

        val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 60 } }
        AnimatedVisibility(scrolled, enter = fadeIn(), exit = fadeOut()) { TopShade() }
        AnimatedVisibility(selection.isEmpty(), Modifier.align(Alignment.TopEnd), enter = fadeIn(), exit = fadeOut()) {
            PageTools(state, scrolled, events)
        }
        AnimatedVisibility(selection.isNotEmpty(), Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            SelectionBar(
                count = chosen.size,
                onClose = { selection = emptyList() },
                onShare = {
                    events.share(chosen.mapNotNull { it.mission })
                    selection = emptyList()
                },
                onDelete = {
                    events.delete(chosen.mapNotNull { it.mission })
                    selection = emptyList()
                },
                onMore = chosen.singleOrNull()?.let { only -> { details = only.key } }
            )
        }
        BottomTabs(
            Modifier.align(Alignment.BottomCenter),
            onSearch = events::openSearch,
            onDownloads = { scope.launch { list.animateScrollToItem(0) } },
            onPlaylists = events::openPlaylists
        )
        UndoBar(pendingDelete, events::undoDelete, Modifier.align(Alignment.BottomCenter))
    }

    val shown = details?.let(known::get)
    if (shown != null) {
        EpisodeSheet(shown, progress[shown.key], events.choicesFor(shown)) {
            details = null
            selection = emptyList()
        }
    }
}

private val BEYOND = 280.dp

/** Makes the content [distance] taller at the top and at the bottom than the space it takes. */
private fun Modifier.reachBeyond(distance: Dp) = layout { measurable, constraints ->
    val extra = distance.roundToPx()
    val height = constraints.maxHeight + 2 * extra
    val content = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
    layout(content.width, constraints.maxHeight) { content.place(0, -extra) }
}

private val DownloadProgress.isFlowing get() = status == DownloadStatus.RUNNING || status == DownloadStatus.FINISHING

/** Changes only when a download starts or stops flowing, not with every update of its progress. */
private fun Map<String, DownloadProgress>.runningKey() = entries.filter { it.value.isFlowing }.joinToString("|") { it.key }

@Composable
private fun summaryOf(state: DownloadsState): String = when {
    state.savedCount == 0 -> ""
    state.savedBytes == 0L -> stringResource(R.string.downloads_summary_count, state.savedCount)
    else -> stringResource(R.string.downloads_summary, state.savedCount, formatSize(state.savedBytes))
}

@Composable
private fun Header(summary: String, visible: Boolean) {
    val top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    val shown by animateFloatAsState(if (visible) 1f else 0f, label = "title")
    Column(Modifier.padding(start = TITLE_LEFT, top = top + 10.dp).graphicsLayer { alpha = shown }) {
        Text(stringResource(R.string.downloads_title), Modifier.semantics { heading() }, style = WindTunnel.PageTitle, maxLines = 1)
        Text(summary, Modifier.padding(start = 1.dp, top = 2.dp), WindTunnel.Milk.copy(alpha = 0.8f), style = WindTunnel.Label)
    }
}

/** Keeps the clock and the buttons readable once pictures scroll behind them. */
@Composable
private fun TopShade() {
    val top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(top + 64.dp)
            .background(Brush.verticalGradient(0f to WindTunnel.Deep, 0.45f to WindTunnel.Deep.copy(alpha = 0.85f), 1f to WindTunnel.Deep.copy(alpha = 0f)))
    )
}

@Composable
private fun PageTools(state: DownloadsState, scrolled: Boolean, events: DownloadsEvents) {
    val top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    val backing by animateFloatAsState(if (scrolled) 0.88f else 0f, label = "backing")
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .padding(top = top + 4.dp, end = 7.dp)
            .background(WindTunnel.SheetTop.copy(alpha = backing), CircleShape)
            .padding(horizontal = 4.dp)
    ) {
        IconTap(WindTunnelIcons.Qr, stringResource(R.string.downloads_scan_qr), events::scanQr)
        Box {
            IconTap(WindTunnelIcons.More, stringResource(R.string.downloads_more_options), { open = true }, Modifier.width(36.dp))
            TunnelMenu(
                open,
                { open = false },
                listOfNotNull(
                    Choice(stringResource(R.string.start_downloads), onPick = events::startAll).takeIf { state.anyPaused },
                    Choice(stringResource(R.string.pause_downloads), onPick = events::pauseAll).takeIf { state.anyRunning },
                    Choice(stringResource(R.string.folder_scan_title), onPick = events::scanFolder),
                    Choice(stringResource(R.string.clear_download_history), onPick = events::clearHistory).takeIf { state.anyFinished },
                    Choice(stringResource(R.string.settings), onPick = events::openSettings)
                )
            )
        }
    }
}

@Composable
private fun SelectionBar(count: Int, onClose: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit, onMore: (() -> Unit)?) {
    val top = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    Row(
        Modifier
            .padding(top = top + 4.dp, start = 10.dp, end = 10.dp)
            .fillMaxWidth()
            .background(WindTunnel.SheetTop, CircleShape)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTap(WindTunnelIcons.Close, stringResource(R.string.downloads_end_selection), onClose)
        Text(
            stringResource(R.string.downloads_selected, count),
            Modifier.weight(1f).padding(start = 6.dp),
            style = WindTunnel.EpisodeTitle
        )
        IconTap(WindTunnelIcons.Share, stringResource(R.string.share), onShare)
        IconTap(WindTunnelIcons.Delete, stringResource(R.string.delete), onDelete)
        IconTap(WindTunnelIcons.More, stringResource(R.string.downloads_more_options), { onMore?.invoke() }, enabled = onMore != null)
    }
}

@Composable
private fun BottomTabs(modifier: Modifier, onSearch: () -> Unit, onDownloads: () -> Unit, onPlaylists: () -> Unit) {
    val inset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    Box(
        modifier
            .fillMaxWidth()
            .height(inset + 92.dp)
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.58f to WindTunnel.Night, 1f to WindTunnel.Night)),
        contentAlignment = Alignment.BottomCenter
    ) {
        LimitedTextSize(1.3f) {
            Row(Modifier.padding(bottom = inset + 4.dp)) {
                BottomTab(stringResource(R.string.search), false, onSearch)
                BottomTab(stringResource(R.string.downloads_title), true, onDownloads)
                BottomTab(stringResource(R.string.tab_bookmarks_short), false, onPlaylists)
            }
        }
    }
}

@Composable
private fun BottomTab(label: String, current: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = current }
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (current) WindTunnel.Coral else WindTunnel.Milk.copy(alpha = 0.75f),
            style = WindTunnel.Label.copy(fontWeight = if (current) FontWeight.Bold else FontWeight.Normal)
        )
    }
}

@Composable
private fun UndoBar(pending: List<Mission>, onUndo: () -> Unit, modifier: Modifier) {
    val inset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    // keep the last text while the bar slides away
    var last by remember { mutableStateOf(pending) }
    LaunchedEffect(pending) { if (pending.isNotEmpty()) last = pending }
    val shown = pending.ifEmpty { last }

    AnimatedVisibility(pending.isNotEmpty(), modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        Row(
            Modifier
                .padding(start = 14.dp, end = 14.dp, bottom = inset + 60.dp)
                .fillMaxWidth()
                .background(WindTunnel.Milk, RoundedCornerShape(24.dp))
                .padding(start = 20.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val only = shown.singleOrNull()
            Text(
                if (only != null) {
                    stringResource(R.string.file_deleted) + ": " + DownloadsViewModel.cleanTitle(only.storage?.name.orEmpty())
                } else {
                    pluralStringResource(R.plurals.deleted_downloads_toast, shown.size, shown.size.toString())
                },
                Modifier.weight(1f).padding(vertical = 14.dp),
                WindTunnel.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = WindTunnel.LabelStrong
            )
            Text(
                stringResource(R.string.undo),
                Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onUndo).padding(14.dp),
                WindTunnel.CoralOnMilk,
                style = WindTunnel.Button
            )
        }
    }
}

@Composable
private fun EpisodeSheet(episode: Episode, progress: DownloadProgress?, choices: List<Choice>, onDismiss: () -> Unit) {
    val subtitle = if (episode.active != null) {
        val speed = progress?.bytesPerSecond?.takeIf { it > 0 }
        listOfNotNull(
            downloadStatus(progress),
            speed?.let {
                val left = progress.totalBytes - progress.doneBytes
                if (progress.fraction != null && left > 0) {
                    stringResource(R.string.downloads_speed_and_time, formatSize(it), formatClock(left / it * 1000))
                } else {
                    stringResource(R.string.downloads_speed, formatSize(it))
                }
            }
        ).joinToString("\n")
    } else {
        listOfNotNull(episode.caption, formatSize(episode.sizeBytes).takeIf { episode.sizeBytes > 0 }).joinToString(", ")
    }
    TunnelSheet(onDismiss, episode.title, subtitle) { SheetChoices(choices, onDismiss) }
}
