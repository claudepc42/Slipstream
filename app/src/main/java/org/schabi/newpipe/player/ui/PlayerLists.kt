package org.schabi.newpipe.player.ui

import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.exoplayer2.Player.REPEAT_MODE_OFF
import com.google.android.exoplayer2.Player.REPEAT_MODE_ONE
import java.util.function.IntConsumer
import org.schabi.newpipe.QueueItemMenu
import org.schabi.newpipe.R
import org.schabi.newpipe.download.formatClock
import org.schabi.newpipe.extractor.stream.StreamSegment
import org.schabi.newpipe.local.dialog.PlaylistDialog
import org.schabi.newpipe.player.ChapterList
import org.schabi.newpipe.player.Player
import org.schabi.newpipe.player.PlayerClock
import org.schabi.newpipe.player.QueueEvents
import org.schabi.newpipe.player.QueueList
import org.schabi.newpipe.player.QueueState
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.player.playqueue.PlayQueueItem
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.OverlaySheet
import org.schabi.newpipe.windtunnel.OverlaySheets
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons

/** What the player shows in a sheet on top of the video: what comes next, and its chapters. */
object PlayerLists {
    @JvmStatic
    fun showQueue(activity: AppCompatActivity, player: Player, queue: PlayQueue, clock: PlayerClock, onClosed: Runnable): OverlaySheet {
        val state = QueueState(queue)
        val events = object : QueueEvents {
            override fun onPicked(item: PlayQueueItem) = player.selectQueueItem(item)
            override fun onHeld(item: PlayQueueItem) = QueueItemMenu.show(activity, queue, item, true, activity.supportFragmentManager)
        }
        return OverlaySheets.show(activity, activity.getString(R.string.title_activity_play_queue), scrolls = false, onClosed = {
            state.close()
            onClosed.run()
        }) {
            QueueTools(player, state, clock) { PlaylistDialog.showForPlayQueue(player, activity.supportFragmentManager) }
            QueueList(state, events)
        }
    }

    /** @param onHeld gets the time at which a chapter begins, as does [onPicked] */
    @JvmStatic
    fun showChapters(activity: AppCompatActivity, chapters: List<StreamSegment>, clock: PlayerClock, onPicked: IntConsumer, onHeld: IntConsumer, onClosed: Runnable): OverlaySheet = OverlaySheets.show(activity, activity.getString(R.string.chapters), scrolls = false, onClosed = onClosed) {
        ChapterList(chapters, clock, { onPicked.accept(it.startTimeSeconds) }, { onHeld.accept(it.startTimeSeconds) })
    }
}

/** How far the queue has been played, and what happens at its end. */
@Composable
private fun QueueTools(player: Player, state: QueueState, clock: PlayerClock, onAddToPlaylist: () -> Unit) {
    var repeat by remember { mutableIntStateOf(player.repeatMode) }
    var shuffled by remember { mutableStateOf(player.exoPlayer?.shuffleModeEnabled == true) }
    val time by remember(state, clock) { derivedStateOf { "${formatClock(state.beforeMs + clock.positionMs)} / ${formatClock(state.totalMs)}" } }
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(time, color = WindTunnel.Saffron, style = WindTunnel.Label)
        Row {
            IconTap(
                if (repeat == REPEAT_MODE_ONE) WindTunnelIcons.RepeatOne else WindTunnelIcons.Repeat,
                stringResource(R.string.notification_action_repeat),
                {
                    player.cycleNextRepeatMode()
                    repeat = player.repeatMode
                },
                tint = if (repeat == REPEAT_MODE_OFF) WindTunnel.Milk.copy(alpha = 0.5f) else WindTunnel.Saffron
            )
            IconTap(
                WindTunnelIcons.Shuffle,
                stringResource(R.string.notification_action_shuffle),
                {
                    player.toggleShuffleModeEnabled()
                    shuffled = player.exoPlayer?.shuffleModeEnabled == true
                },
                tint = if (shuffled) WindTunnel.Saffron else WindTunnel.Milk.copy(alpha = 0.5f)
            )
            IconTap(WindTunnelIcons.Playlist, stringResource(R.string.add_to_playlist), onAddToPlaylist)
        }
    }
}
