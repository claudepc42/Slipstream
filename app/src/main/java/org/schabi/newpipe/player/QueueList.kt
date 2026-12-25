package org.schabi.newpipe.player

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.reactivex.rxjava3.disposables.Disposable
import kotlin.math.abs
import org.schabi.newpipe.R
import org.schabi.newpipe.download.formatClock
import org.schabi.newpipe.extractor.stream.StreamSegment
import org.schabi.newpipe.info_list.InfoEntries
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.player.playqueue.PlayQueueItem
import org.schabi.newpipe.util.ServiceHelper
import org.schabi.newpipe.windtunnel.VideoPicture
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.rememberSorter
import org.schabi.newpipe.windtunnel.rim
import org.schabi.newpipe.windtunnel.sortHandle

/** What is in a play queue at the moment. Has to be closed when it is no longer needed. */
@Stable
class QueueState(val queue: PlayQueue) {
    internal class Entry(val key: String, val item: PlayQueueItem)

    internal var entries by mutableStateOf(emptyList<Entry>())
        private set
    var index by mutableIntStateOf(0)
        private set
    private var changes: Disposable? = queue.broadcastReceiver?.toObservable()?.subscribe({ refresh() }, { })

    init {
        refresh()
    }

    private fun refresh() {
        // the same video may be in it more than once
        val seen = HashMap<PlayQueueItem, Int>()
        entries = queue.streams.map { item -> Entry("${System.identityHashCode(item)} ${seen.merge(item, 1, Int::plus)}", item) }
        index = queue.index
    }

    /** How long everything is, and how much of that comes before the current video. */
    val totalMs: Long get() = entries.sumOf { it.item.duration.coerceAtLeast(0) } * 1000
    val beforeMs: Long get() = entries.take(index).sumOf { it.item.duration.coerceAtLeast(0) } * 1000

    fun close() {
        changes?.dispose()
        changes = null
    }
}

/** What can be done with the videos of a queue, besides moving them around. */
interface QueueEvents {
    fun onPicked(item: PlayQueueItem)
    fun onHeld(item: PlayQueueItem)
}

/** The videos of a queue on one string. It is dyed as far as they have been played. */
@Composable
fun QueueList(state: QueueState, events: QueueEvents, modifier: Modifier = Modifier, list: LazyListState = rememberLazyListState(maxOf(0, state.index - 1)), padding: PaddingValues = PaddingValues()) {
    val sorter = rememberSorter(list, state.entries.map { it.key }) { from, to -> state.queue.move(from, to) }
    LaunchedEffect(list) {
        snapshotFlow { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) to list.layoutInfo.totalItemsCount }.collect { (last, all) ->
            if (last >= all - 3 && !state.queue.isComplete) state.queue.fetch()
        }
    }
    LazyColumn(modifier.fillMaxWidth(), list, padding) {
        itemsIndexed(state.entries, { _, entry -> entry.key }) { index, entry ->
            val item = entry.item
            val isHeld = sorter.held == entry.key
            val wipe = rememberSwipeToDismissBoxState()
            LaunchedEffect(wipe.currentValue) {
                if (wipe.currentValue != SwipeToDismissBoxValue.Settled) {
                    val now = state.queue.indexOf(item)
                    if (now != -1) state.queue.remove(now)
                }
            }
            SwipeToDismissBox(
                wipe,
                { Wiped(wipe.dismissDirection) },
                Modifier.zIndex(if (isHeld) 1f else 0f).then(if (isHeld) Modifier.graphicsLayer { translationY = sorter.shift } else Modifier.animateItem()),
                gesturesEnabled = sorter.held == null
            ) {
                StringRow(index, state.index, state.entries.size, isHeld, { events.onPicked(item) }, { events.onHeld(item) }) {
                    RowPicture(InfoEntries.pictures(item.thumbnails), index == state.index)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                        Text(item.title.orEmpty(), color = if (index == state.index) WindTunnel.Coral else WindTunnel.Milk, maxLines = 2, overflow = TextOverflow.Ellipsis, style = WindTunnel.LabelStrong)
                        val source = listOfNotNull(item.uploader, ServiceHelper.getNameOfServiceById(item.serviceId)).filter { it.isNotEmpty() }.joinToString(", ")
                        Text(source, color = WindTunnel.Milk.copy(alpha = 0.66f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.Small)
                    }
                    if (item.duration > 0) Text(formatClock(item.duration * 1000), color = WindTunnel.Saffron, style = WindTunnel.Small)
                    val handle = stringResource(R.string.sort_handle)
                    Box(Modifier.size(width = 40.dp, height = 52.dp).semantics { contentDescription = handle }.sortHandle(sorter, entry.key), Alignment.Center) {
                        Icon(WindTunnelIcons.Handle, null, Modifier.size(22.dp), if (isHeld) WindTunnel.Saffron else WindTunnel.Milk.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Wiped(direction: SwipeToDismissBoxValue) {
    // the rows are see-through, so this may only be there while one is being wiped away
    if (direction == SwipeToDismissBoxValue.Settled) return
    Box(Modifier.fillMaxSize().padding(horizontal = 26.dp), if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd) {
        Icon(WindTunnelIcons.Delete, null, Modifier.size(20.dp), WindTunnel.Coral)
    }
}

/** Scrolls to what is being played, unless it can be seen already. */
suspend fun LazyListState.showCurrent(index: Int) {
    val seen = layoutInfo.visibleItemsInfo
    if (seen.any { it.index == index && it.offset >= 0 }) return
    if (abs(index - firstVisibleItemIndex) < 30) animateScrollToItem(maxOf(0, index - 1)) else scrollToItem(maxOf(0, index - 1))
}

/** The chapters of a video on one string, dyed as far as the video has been played. */
@Composable
fun ChapterList(chapters: List<StreamSegment>, player: PlayerClock, onPicked: (StreamSegment) -> Unit, onHeld: (StreamSegment) -> Unit) {
    val current by remember(chapters, player) { derivedStateOf { chapters.indexOfLast { it.startTimeSeconds * 1000L <= player.positionMs }.coerceAtLeast(0) } }
    LazyColumn(Modifier.fillMaxWidth(), rememberLazyListState(maxOf(0, current - 1))) {
        itemsIndexed(chapters) { index, chapter ->
            StringRow(index, current, chapters.size, false, { onPicked(chapter) }, { onHeld(chapter) }) {
                RowPicture(listOfNotNull(chapter.previewUrl), index == current)
                Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                    Text(chapter.title.orEmpty(), color = if (index == current) WindTunnel.Coral else WindTunnel.Milk, maxLines = 2, overflow = TextOverflow.Ellipsis, style = WindTunnel.LabelStrong)
                    chapter.channelName?.let { Text(it, color = WindTunnel.Milk.copy(alpha = 0.66f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.Small) }
                }
                Text(formatClock(chapter.startTimeSeconds * 1000L), Modifier.padding(end = 14.dp), WindTunnel.Saffron, style = WindTunnel.Small)
            }
        }
    }
}

/** One entry on the string that runs through the pictures. */
@Composable
private fun StringRow(index: Int, current: Int, count: Int, isHeld: Boolean, onClick: () -> Unit, onHold: () -> Unit, content: @Composable RowScope.() -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .drawBehind {
            if (isHeld) return@drawBehind
            val middle = size.height / 2
            for (line in -1..1) {
                val x = PICTURE_X.toPx() + line * 3.4.dp.toPx()
                // it does not go on beyond the first and the last one
                if (index > 0) string(line, x, 0f, middle, index <= current)
                if (index < count - 1) string(line, x, middle, size.height, index < current)
            }
        }
        .padding(horizontal = 10.dp)
        .clip(RoundedCornerShape(26.dp))
        .background(WindTunnel.Control.copy(alpha = if (isHeld) 0.95f else 0f))
        .combinedClickable(role = Role.Button, onLongClick = onHold, onClick = onClick)
        .semantics { selected = index == current }
        .heightIn(min = 66.dp)
        .padding(start = PICTURE_X - 10.dp - 25.dp, top = 6.dp, bottom = 6.dp),
    Arrangement.spacedBy(14.dp),
    Alignment.CenterVertically,
    content
)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.string(line: Int, x: Float, from: Float, to: Float, played: Boolean) = drawLine(
    if (played) WindTunnel.Threads[line + 1] else WindTunnel.Milk,
    Offset(x, from),
    Offset(x, to),
    if (played) 1.6.dp.toPx() else 1.dp.toPx(),
    alpha = if (played) 0.95f else 0.32f
)

private val PICTURE_X = 48.dp

@Composable
private fun RowPicture(pictures: List<String>, isCurrent: Boolean) = Box(Modifier.size(50.dp).rim(if (isCurrent) 1f else 0f)) {
    Box(Modifier.fillMaxSize().clip(CircleShape).background(WindTunnel.Well), Alignment.Center) {
        VideoPicture(pictures, Modifier.fillMaxSize()) { Icon(WindTunnelIcons.Film, null, Modifier.size(20.dp), WindTunnel.Milk.copy(alpha = 0.5f)) }
    }
}
