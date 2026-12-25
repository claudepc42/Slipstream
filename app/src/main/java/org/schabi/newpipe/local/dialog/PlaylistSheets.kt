package org.schabi.newpipe.local.dialog

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import java.util.function.Consumer
import org.schabi.newpipe.R
import org.schabi.newpipe.database.playlist.PlaylistDuplicatesEntry
import org.schabi.newpipe.info_list.InfoEntries
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.windtunnel.TunnelButton
import org.schabi.newpipe.windtunnel.TunnelSpinner
import org.schabi.newpipe.windtunnel.TunnelTextField
import org.schabi.newpipe.windtunnel.VideoPicture
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.WindowSheet
import org.schabi.newpipe.windtunnel.rim
import org.schabi.newpipe.windtunnel.sheetView

/** The playlists a video can be added to, or null as long as they are being looked up. */
@Stable
class PlaylistChoiceState {
    var playlists by mutableStateOf<List<PlaylistDuplicatesEntry>?>(null)
}

object PlaylistSheets {
    @JvmStatic
    fun append(dialog: DialogFragment, state: PlaylistChoiceState, title: String, onPicked: Consumer<PlaylistDuplicatesEntry>, onNew: Runnable): View = dialog.sheetView {
        AppendSheet(state, title, onPicked::accept, onNew::run) { dialog.dismiss() }
    }

    @JvmStatic
    fun create(dialog: DialogFragment, title: String, onNamed: Consumer<String>): View = dialog.sheetView {
        CreateSheet(title, onNamed::accept) { dialog.dismiss() }
    }
}

@Composable
fun AppendSheet(state: PlaylistChoiceState, title: String, onPicked: (PlaylistDuplicatesEntry) -> Unit, onNew: () -> Unit, onDismiss: () -> Unit) {
    WindowSheet(onDismiss, stringResource(R.string.add_to_playlist), title, scrolls = false) {
        val playlists = state.playlists
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 6.dp)) {
            item("new") {
                Line(onNew) {
                    Box(Modifier.size(48.dp).background(WindTunnel.Coral, CircleShape), Alignment.Center) { Icon(WindTunnelIcons.Add, null, Modifier.size(24.dp), WindTunnel.CoralInk) }
                    Text(stringResource(R.string.create_playlist), style = WindTunnel.EpisodeTitle)
                }
            }
            if (playlists == null) {
                item("loading") { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { TunnelSpinner(size = 40.dp) } }
            } else {
                items(playlists, { it.uid }) { playlist -> PlaylistLine(playlist) { onPicked(playlist) } }
            }
        }
    }
}

@Composable
private fun PlaylistLine(playlist: PlaylistDuplicatesEntry, onClick: () -> Unit) {
    val context = LocalContext.current
    val pictures = remember(playlist) { InfoEntries.pictures(ImageStrategy.dbUrlToImageList(playlist.thumbnailUrl)) }
    val times = playlist.timesStreamIsContained
    Line(onClick) {
        Box(Modifier.size(48.dp).rim(stacked = true).graphicsLayer { alpha = if (times > 0) 0.55f else 1f }) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(WindTunnel.Well), Alignment.Center) {
                VideoPicture(pictures, Modifier.fillMaxSize()) { Icon(WindTunnelIcons.Playlist, null, Modifier.size(22.dp), WindTunnel.Milk.copy(alpha = 0.5f)) }
            }
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(playlist.orderingName.orEmpty(), color = WindTunnel.Milk.copy(alpha = if (times > 0) 0.66f else 1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = WindTunnel.EpisodeTitle)
            Text(
                if (times > 0) stringResource(R.string.playlist_already_contains) else Localization.localizeStreamCount(context, playlist.streamCount),
                color = if (times > 0) WindTunnel.Saffron else WindTunnel.Milk.copy(alpha = 0.66f),
                style = WindTunnel.Small
            )
        }
        if (times > 0) Icon(WindTunnelIcons.Check, null, Modifier.size(20.dp), WindTunnel.Saffron)
    }
}

@Composable
private fun Line(onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 68.dp).padding(horizontal = 24.dp, vertical = 9.dp),
    Arrangement.spacedBy(18.dp),
    Alignment.CenterVertically,
    content
)

@Composable
fun CreateSheet(title: String, onNamed: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val done = {
        onNamed(name.text)
        onDismiss()
    }
    WindowSheet(onDismiss, stringResource(R.string.create_playlist), title) {
        Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(16.dp)) {
            TunnelTextField(name, { name = it }, stringResource(R.string.name), onDone = done, grabFocus = true)
            TunnelButton(stringResource(R.string.create), done, Modifier.fillMaxWidth())
            TunnelButton(stringResource(R.string.cancel), onDismiss, Modifier.fillMaxWidth(), primary = false)
        }
    }
}
