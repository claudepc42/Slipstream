package org.schabi.newpipe.fragments.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.info_list.InfoEntries
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.LimitedTextSize
import org.schabi.newpipe.windtunnel.VideoPicture
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.clearOfTheSides
import org.schabi.newpipe.windtunnel.rim

/** What the small player above the tabs shows. */
@Stable
class MiniPlayerState {
    var title by mutableStateOf("")
        private set
    var channel by mutableStateOf("")
        private set
    var pictures by mutableStateOf(emptyList<String>())
        private set
    var isPlaying by mutableStateOf(false)
    var hasQueue by mutableStateOf(false)

    /** How much of the video has been played, from 0 to 1. */
    var played by mutableFloatStateOf(0f)

    fun show(title: String?, channel: String?, images: List<Image>) {
        if (title != this.title) played = 0f
        this.title = title.orEmpty()
        this.channel = channel.orEmpty()
        pictures = InfoEntries.pictures(images)
    }

    fun showProgress(position: Int, duration: Int) {
        played = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    }
}

interface MiniPlayerEvents {
    fun onMiniOpen()
    fun onMiniHeld()
    fun onMiniQueue()
    fun onMiniPlayPause()
    fun onMiniClose()
}

/** Lets a line that is too long run past, with soft ends. */
private fun Modifier.runsAlong(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val end = 7.dp.toPx() / size.width
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, end to Color.Black, 1f - end to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }
    .basicMarquee(iterations = Int.MAX_VALUE)
    .padding(horizontal = 7.dp)

/** The video in a strip above the tabs, while another page is open. */
@Composable
fun MiniPlayer(mini: MiniPlayerState, events: MiniPlayerEvents) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.mini_player_height))
            .background(Brush.verticalGradient(0f to WindTunnel.Night.copy(alpha = 0f), 0.6f to WindTunnel.Night))
            .clearOfTheSides()
            .padding(horizontal = 12.dp),
        Alignment.Center
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(WindTunnel.Glow, WindTunnel.Deep)))
                .border(1.dp, WindTunnel.Milk.copy(alpha = 0.32f), CircleShape)
                .combinedClickable(role = Role.Button, onLongClick = events::onMiniHeld, onClick = events::onMiniOpen)
                .padding(start = 6.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(48.dp).rim(mini.played)) {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(WindTunnel.Well), Alignment.Center) {
                    VideoPicture(mini.pictures, Modifier.fillMaxSize()) { Icon(WindTunnelIcons.Film, null, Modifier.size(20.dp), WindTunnel.Milk.copy(alpha = 0.5f)) }
                }
            }
            LimitedTextSize(1.15f) {
                Column(Modifier.weight(1f).padding(start = 6.dp, end = 2.dp), Arrangement.spacedBy(1.dp)) {
                    Text(mini.title, Modifier.runsAlong(), maxLines = 1, style = WindTunnel.LabelStrong)
                    if (mini.channel.isNotEmpty()) Text(mini.channel, Modifier.runsAlong(), WindTunnel.Milk.copy(alpha = 0.7f), maxLines = 1, style = WindTunnel.Small)
                }
            }
            if (mini.hasQueue) IconTap(WindTunnelIcons.Queue, stringResource(R.string.title_activity_play_queue), events::onMiniQueue)
            Box(
                Modifier.padding(horizontal = 3.dp).size(42.dp).clip(CircleShape).background(WindTunnel.Milk).clickable(role = Role.Button, onClick = events::onMiniPlayPause),
                Alignment.Center
            ) {
                Icon(
                    if (mini.isPlaying) WindTunnelIcons.Pause else WindTunnelIcons.Play,
                    stringResource(if (mini.isPlaying) R.string.pause else R.string.play),
                    Modifier.size(20.dp),
                    WindTunnel.Ink
                )
            }
            IconTap(WindTunnelIcons.Close, stringResource(R.string.close), events::onMiniClose, iconSize = 18.dp)
        }
    }
}
