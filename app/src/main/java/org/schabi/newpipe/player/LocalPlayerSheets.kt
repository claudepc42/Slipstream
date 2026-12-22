package org.schabi.newpipe.player

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.util.Locale
import org.schabi.newpipe.R
import org.schabi.newpipe.cast.AirPlayReceiver
import org.schabi.newpipe.download.formatClock
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.SheetChoices
import org.schabi.newpipe.windtunnel.TunnelChip
import org.schabi.newpipe.windtunnel.TunnelSheet
import org.schabi.newpipe.windtunnel.TunnelSlider
import org.schabi.newpipe.windtunnel.TunnelToggle
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons

internal enum class PlayerSheet { CAPTIONS, AIRPLAY, SPEED, BOOKMARKS }

@Composable
internal fun PlayerSheets(sheet: PlayerSheet, player: LocalPlayer, receivers: List<AirPlayReceiver>, events: LocalPlayerEvents, onDismiss: () -> Unit) {
    when (sheet) {
        PlayerSheet.CAPTIONS -> CaptionsSheet(player, events, onDismiss)
        PlayerSheet.AIRPLAY -> AirPlaySheet(receivers, events, onDismiss)
        PlayerSheet.SPEED -> SpeedSheet(player, onDismiss)
        PlayerSheet.BOOKMARKS -> BookmarksSheet(player, onDismiss)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedSheet(player: LocalPlayer, onDismiss: () -> Unit) {
    TunnelSheet(onDismiss, stringResource(R.string.local_player_speed_title)) {
        FlowRow(Modifier.padding(horizontal = 22.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            for (speed in LocalPlayer.SPEEDS) {
                TunnelChip(LocalPlayer.formatSpeed(speed) + "×", player.speed == speed, { player.chooseSpeed(speed) })
            }
        }
        if (player.audioTracks.size > 1) {
            Text(stringResource(R.string.local_player_audio_title), Modifier.padding(start = 24.dp, top = 24.dp, bottom = 4.dp), WindTunnel.Saffron, style = WindTunnel.Label)
            SheetChoices(
                player.audioTracks.mapIndexed { index, track ->
                    val language = track.format.language?.let { Locale.forLanguageTag(it).displayName }?.ifBlank { null }
                    val name = listOfNotNull(track.format.label, language).distinct().joinToString(", ")
                    Choice(name.ifEmpty { stringResource(R.string.local_player_audio_track, index + 1) }, checked = track.selected) { player.chooseAudio(track) }
                },
                onDismiss
            )
        }
    }
}

@Composable
private fun BookmarksSheet(player: LocalPlayer, onDismiss: () -> Unit) {
    TunnelSheet(
        onDismiss,
        stringResource(R.string.local_player_bookmarks),
        if (player.bookmarks.isEmpty()) stringResource(R.string.local_player_bookmarks_empty) else null
    ) {
        for (mark in player.bookmarks) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) {
                        player.seekTo(mark)
                        onDismiss()
                    }
                    .padding(start = 24.dp, end = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(formatClock(mark), Modifier.weight(1f), style = WindTunnel.HeroTitle)
                IconTap(WindTunnelIcons.Delete, stringResource(R.string.local_player_bookmark_delete, formatClock(mark)), { player.removeBookmark(mark) })
            }
        }
    }
}

@Composable
private fun AirPlaySheet(receivers: List<AirPlayReceiver>, events: LocalPlayerEvents, onDismiss: () -> Unit) {
    TunnelSheet(
        onDismiss,
        stringResource(R.string.local_player_airplay),
        if (receivers.isEmpty()) stringResource(R.string.local_player_airplay_searching) else null
    ) {
        SheetChoices(receivers.map { Choice(it.name, WindTunnelIcons.AirPlay) { events.castTo(it) } }, onDismiss)
    }
}

/** Changes show at once, so the video above stays visible. */
@Composable
private fun CaptionsSheet(player: LocalPlayer, events: LocalPlayerEvents, onDismiss: () -> Unit) {
    val style = player.captionStyle
    TunnelSheet(
        onDismiss,
        stringResource(R.string.local_player_captions),
        if (player.hasCaptions) null else stringResource(R.string.local_player_captions_none),
        shade = 0.12f
    ) {
        if (player.hasCaptions) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(player.captionsShown, role = Role.Switch, onValueChange = player::showCaptions)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.local_player_captions_show), Modifier.weight(1f), style = WindTunnel.MenuItem)
                TunnelToggle(player.captionsShown)
            }
            LabelledSlider(R.string.local_player_captions_size, style.size, 8f..48f) { player.changeCaptions(style.copy(size = it)) }
            LabelledSlider(R.string.local_player_captions_background, style.backgroundAlpha.toFloat(), 0f..255f) {
                player.changeCaptions(style.copy(backgroundAlpha = it.toInt()))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp)) {
                for ((name, color) in CAPTION_COLORS) {
                    TunnelChip(stringResource(name), style.color == color, { player.changeCaptions(style.copy(color = color)) }, Modifier.weight(1f), 4.dp)
                }
            }
        }
        val pick = if (player.hasCaptions) R.string.local_player_captions_replace else R.string.local_player_captions_pick
        SheetChoices(listOf(Choice(stringResource(pick), WindTunnelIcons.Captions, onPick = events::pickCaptions)), onDismiss)
    }
}

private val CAPTION_COLORS = listOf(
    R.string.local_player_color_white to AndroidColor.WHITE,
    R.string.local_player_color_yellow to AndroidColor.YELLOW,
    R.string.local_player_color_green to AndroidColor.GREEN,
    R.string.local_player_color_cyan to AndroidColor.CYAN
)

@Composable
private fun LabelledSlider(label: Int, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val name = stringResource(label)
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(name, Modifier.width(92.dp), style = WindTunnel.MenuItem)
        TunnelSlider(value, onChange, range, Modifier.weight(1f).semantics { contentDescription = name })
    }
}
