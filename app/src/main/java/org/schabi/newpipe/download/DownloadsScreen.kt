package org.schabi.newpipe.download

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.schabi.newpipe.R
import org.schabi.newpipe.windtunnel.BottomTabs
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.FlowBlock
import org.schabi.newpipe.windtunnel.FlowEntryRow
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.MainTab
import org.schabi.newpipe.windtunnel.MoreMenu
import org.schabi.newpipe.windtunnel.PageHeader
import org.schabi.newpipe.windtunnel.PageMessage
import org.schabi.newpipe.windtunnel.PageTools
import org.schabi.newpipe.windtunnel.SheetChoices
import org.schabi.newpipe.windtunnel.TopShade
import org.schabi.newpipe.windtunnel.TunnelSheet
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.bottomTabsHeight
import org.schabi.newpipe.windtunnel.scrolled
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

    val summary = summaryOf(state)
    val header = remember(summary, selection.isEmpty()) { FlowBlock("header") { PageHeader(stringResource(R.string.downloads_title), summary, selection.isEmpty()) } }
    val empty = remember { FlowBlock("empty") { PageMessage(stringResource(R.string.downloads_empty_title), stringResource(R.string.downloads_empty_text, stringResource(R.string.app_name))) } }
    val entries = remember(state.episodes) { state.episodes.map { it.toEntry() } }
    val flowing = remember(progress.runningKey()) { progress.filterValues { it.isFlowing }.keys }
    Box(Modifier.fillMaxSize().windTunnelPage()) {
        FlowList(
            entries = entries,
            list = list,
            before = listOf(header),
            center = empty.takeIf { state.loaded && state.episodes.isEmpty() },
            footer = bottomTabsHeight(),
            flowing = flowing
        ) { entry, spot, rowTop ->
            val episode = known[entry.key] ?: return@FlowList
            FlowEntryRow(
                entry,
                spot,
                rowTop,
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
                },
                state = episode.entryState(
                    progress[episode.key],
                    episode.durationMs.takeIf { it > 0 } ?: durations[episode.key] ?: 0,
                    if (selection.isNotEmpty()) episode.key in selection else null
                )
            )
            LaunchedEffect(episode.key) { events.needDuration(episode) }
        }

        val scrolled by list.scrolled()
        TopShade(scrolled)
        AnimatedVisibility(selection.isEmpty(), Modifier.align(Alignment.TopEnd), enter = fadeIn(), exit = fadeOut()) {
            PageTools(scrolled) {
                IconTap(WindTunnelIcons.Qr, stringResource(R.string.downloads_scan_qr), events::scanQr)
                MoreMenu(moreChoices(state, events))
            }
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
        BottomTabs(MainTab.DOWNLOADS, Modifier.align(Alignment.BottomCenter)) {
            when (it) {
                MainTab.SEARCH -> events.openSearch()
                MainTab.DOWNLOADS -> scope.launch { list.animateScrollToItem(0) }
                MainTab.PLAYLISTS -> events.openPlaylists()
            }
        }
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
private fun moreChoices(state: DownloadsState, events: DownloadsEvents) = listOfNotNull(
    Choice(stringResource(R.string.start_downloads), onPick = events::startAll).takeIf { state.anyPaused },
    Choice(stringResource(R.string.pause_downloads), onPick = events::pauseAll).takeIf { state.anyRunning },
    Choice(stringResource(R.string.folder_scan_title), onPick = events::scanFolder),
    Choice(stringResource(R.string.clear_download_history), onPick = events::clearHistory).takeIf { state.anyFinished },
    Choice(stringResource(R.string.settings), onPick = events::openSettings)
)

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
