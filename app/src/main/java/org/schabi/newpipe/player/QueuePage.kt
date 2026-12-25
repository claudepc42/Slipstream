package org.schabi.newpipe.player

import android.app.Activity
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.exoplayer2.Player.REPEAT_MODE_OFF
import com.google.android.exoplayer2.Player.REPEAT_MODE_ONE
import kotlinx.coroutines.launch
import org.schabi.newpipe.R
import org.schabi.newpipe.download.formatClock
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.player.ui.PlayAction
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.ComposePages
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.LimitedTextSize
import org.schabi.newpipe.windtunnel.MoreMenu
import org.schabi.newpipe.windtunnel.PageBack
import org.schabi.newpipe.windtunnel.PageTools
import org.schabi.newpipe.windtunnel.TITLE_LEFT
import org.schabi.newpipe.windtunnel.TunnelSpinner
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.clearOfTheSides
import org.schabi.newpipe.windtunnel.fadesAtTheTop
import org.schabi.newpipe.windtunnel.navigationBarHeight
import org.schabi.newpipe.windtunnel.statusBarHeight
import org.schabi.newpipe.windtunnel.windTunnelPage

/** What the page of the play queue shows. The activity keeps it up to date. */
@Stable
class QueuePageState(val clock: SeekClock) {
    var queue by mutableStateOf<QueueState?>(null)
        private set
    var title by mutableStateOf("")
    var artist by mutableStateOf("")
    var playAction by mutableStateOf(PlayAction.PLAY)
    var isLoading by mutableStateOf(true)
    var repeatMode by mutableIntStateOf(REPEAT_MODE_OFF)
    var isShuffled by mutableStateOf(false)
    var isMuted by mutableStateOf(false)
    var isLive by mutableStateOf(false)
    var isAtLiveEdge by mutableStateOf(false)

    /** How far the buttons beside the large one go. */
    var skipSeconds by mutableIntStateOf(10)

    /** @param queue null if nothing is being played any more */
    fun show(queue: PlayQueue?) {
        this.queue?.close()
        this.queue = queue?.let(::QueueState)
    }
}

interface QueuePageEvents : QueueEvents {
    fun onBack()
    fun onMute()

    /** Behind the "more" button. */
    fun menu(): List<Choice>
    fun onRepeat()
    fun onPrevious()
    fun onRewind()
    fun onPlayPause()
    fun onForward()
    fun onNext()
    fun onShuffle()
    fun onLive()
}

object QueuePages {
    @JvmStatic
    fun create(activity: Activity, page: QueuePageState, events: QueuePageEvents): View = ComposePages.create(activity) { QueueScreen(page, events) }
}

/** Everything that is about to be played, with the buttons of the player below it. */
@Composable
fun QueueScreen(page: QueuePageState, events: QueuePageEvents) = BoxWithConstraints(Modifier.fillMaxSize().windTunnelPage()) {
    val sideways = maxWidth > maxHeight
    val queue = page.queue
    val list = remember(queue) { LazyListState(maxOf(0, (queue?.index ?: 0) - 1)) }
    val scope = rememberCoroutineScope()
    // another video has begun
    if (queue != null) LaunchedEffect(queue, queue.index) { list.showCurrent(queue.index) }
    val toCurrent = { if (queue != null) scope.launch { list.animateScrollToItem(maxOf(0, queue.index - 1)) } }

    val density = LocalDensity.current
    var panel by remember { mutableStateOf(0.dp) }
    val top = statusBarHeight() + 104.dp
    val fade = Modifier.fadesAtTheTop(statusBarHeight() + 78.dp)
    if (sideways) {
        Row(Modifier.fillMaxSize().clearOfTheSides()) {
            Box(Modifier.weight(1f)) {
                if (queue != null) QueueList(queue, events, fade, list, PaddingValues(top = top, bottom = navigationBarHeight() + 24.dp))
                Title(page, queue)
            }
            Panel(page, events, Modifier.weight(1f).fillMaxHeight().padding(top = statusBarHeight() + 52.dp), true) { toCurrent() }
        }
    } else {
        if (queue != null) QueueList(queue, events, fade, list, PaddingValues(top = top, bottom = panel + 12.dp))
        Title(page, queue)
        Panel(page, events, Modifier.align(Alignment.BottomCenter).onSizeChanged { panel = with(density) { it.height.toDp() } }, false) { toCurrent() }
    }
    PageBack(false, events::onBack)
    PageTools(false, Modifier.align(Alignment.TopEnd)) {
        IconTap(
            if (page.isMuted) WindTunnelIcons.Mute else WindTunnelIcons.Volume,
            stringResource(if (page.isMuted) R.string.unmute else R.string.mute),
            events::onMute,
            tint = if (page.isMuted) WindTunnel.Saffron else WindTunnel.Milk
        )
        MoreMenu(events.menu())
    }
}

/** Stays where it is while the list scrolls out of sight below it. */
@Composable
private fun Title(page: QueuePageState, queue: QueueState?) {
    val time by remember(queue, page.clock) { derivedStateOf { if (queue == null) "" else "${formatClock(queue.beforeMs + page.clock.positionMs)} / ${formatClock(queue.totalMs)}" } }
    Row(Modifier.fillMaxWidth().padding(start = TITLE_LEFT, end = TITLE_LEFT, top = statusBarHeight() + 48.dp), Arrangement.SpaceBetween, Alignment.Bottom) {
        Text(stringResource(R.string.title_activity_play_queue), Modifier.semantics { heading() }, style = WindTunnel.SheetTitle)
        if (time.isNotEmpty()) Text(time, Modifier.padding(bottom = 3.dp), WindTunnel.Saffron, style = WindTunnel.Label)
    }
}

@Composable
private fun Panel(page: QueuePageState, events: QueuePageEvents, modifier: Modifier, sideways: Boolean, onTitle: () -> Unit) {
    val shape = RoundedCornerShape(topStart = 32.dp, topEnd = if (sideways) 0.dp else 32.dp)
    LimitedTextSize {
        Column(
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(WindTunnel.SheetBackground)
                // the list must not notice touches here
                .clickable(interactionSource = null, indication = null) { }
                .padding(top = 16.dp, bottom = navigationBarHeight() + 14.dp),
            if (sideways) Arrangement.SpaceEvenly else Arrangement.Top
        ) {
            Column(Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null, onClick = onTitle).padding(horizontal = 24.dp), Arrangement.spacedBy(2.dp)) {
                Text(page.title, Modifier.basicMarquee(iterations = Int.MAX_VALUE), maxLines = 1, style = WindTunnel.HeroTitle)
                Text(page.artist, color = WindTunnel.Milk.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.Label)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                val width = maxWidth.value
                val scene = remember(width) { CurrentScene(width, TIMELINE, TIMELINE / 2, emptyList(), CurrentScene.BAND_LINES_SLIM) }
                Timeline(page.clock, scene, FULL_HEAD_RADIUS, Modifier.fillMaxWidth().height(TIMELINE.dp)) { page.clock.loaded }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Clock(page.clock, WindTunnel.Clock.copy(fontSize = 24.sp, lineHeight = 27.sp))
                if (page.isLive) {
                    Text(
                        stringResource(R.string.duration_live),
                        Modifier
                            .clip(CircleShape)
                            .background(if (page.isAtLiveEdge) WindTunnel.Coral else WindTunnel.Control)
                            .clickable(enabled = !page.isAtLiveEdge, role = Role.Button, onClick = events::onLive)
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                        if (page.isAtLiveEdge) WindTunnel.CoralInk else WindTunnel.Milk,
                        style = WindTunnel.LabelStrong
                    )
                } else {
                    Text(formatClock(page.clock.durationMs), color = WindTunnel.Milk.copy(alpha = 0.8f), style = WindTunnel.Label)
                }
            }
            PanelButtons(page, events)
        }
    }
}

private const val TIMELINE = 58f

@Composable
private fun PanelButtons(page: QueuePageState, events: QueuePageEvents) = Row(
    Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp),
    Arrangement.SpaceEvenly,
    Alignment.CenterVertically
) {
    IconTap(
        if (page.repeatMode == REPEAT_MODE_ONE) WindTunnelIcons.RepeatOne else WindTunnelIcons.Repeat,
        stringResource(R.string.notification_action_repeat),
        events::onRepeat,
        tint = if (page.repeatMode == REPEAT_MODE_OFF) WindTunnel.Milk.copy(alpha = 0.5f) else WindTunnel.Saffron
    )
    PanelButton(WindTunnelIcons.NextMark, stringResource(R.string.previous_stream), 41.dp, true, events::onPrevious)
    RoundButton(41.dp, stringResource(R.string.rewind), events::onRewind, text = page.skipSeconds.toString())
    Box(Modifier.size(70.dp), Alignment.Center) {
        if (page.isLoading) {
            TunnelSpinner(size = 58.dp)
        } else {
            Box(Modifier.size(66.dp).clip(CircleShape).background(WindTunnel.Milk).clickable(role = Role.Button, onClick = events::onPlayPause), Alignment.Center) {
                val (icon, name) = when (page.playAction) {
                    PlayAction.PLAY -> WindTunnelIcons.Play to R.string.play
                    PlayAction.PAUSE -> WindTunnelIcons.Pause to R.string.pause
                    PlayAction.REPLAY -> WindTunnelIcons.Retry to R.string.replay
                }
                Icon(icon, stringResource(name), Modifier.size(27.dp), WindTunnel.Ink)
            }
        }
    }
    RoundButton(41.dp, stringResource(R.string.forward), events::onForward, text = page.skipSeconds.toString())
    PanelButton(WindTunnelIcons.NextMark, stringResource(R.string.next_stream), 41.dp, false, events::onNext)
    IconTap(
        WindTunnelIcons.Shuffle,
        stringResource(R.string.notification_action_shuffle),
        events::onShuffle,
        tint = if (page.isShuffled) WindTunnel.Saffron else WindTunnel.Milk.copy(alpha = 0.5f)
    )
}

@Composable
private fun PanelButton(icon: ImageVector, description: String, size: Dp, mirrored: Boolean, onClick: () -> Unit) = Box(
    Modifier
        .size(size)
        .clip(CircleShape)
        .background(WindTunnel.Control)
        .border(1.3.dp, WindTunnel.Milk.copy(alpha = 0.6f), CircleShape)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description },
    Alignment.Center
) { Icon(icon, null, Modifier.size(size * 0.46f).graphicsLayer { scaleX = if (mirrored) -1f else 1f }) }
