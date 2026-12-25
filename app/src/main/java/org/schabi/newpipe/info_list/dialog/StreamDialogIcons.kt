package org.schabi.newpipe.info_list.dialog

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import org.schabi.newpipe.R
import org.schabi.newpipe.windtunnel.WindTunnelIcons

/** Icons for what can be done with a video. */
internal object StreamDialogIcons {
    /** @param entry the name of a [StreamDialogEntry] */
    @JvmStatic
    fun of(@StringRes entry: Int): ImageVector? = when (entry) {
        R.string.show_channel_details -> WindTunnelIcons.Person
        R.string.enqueue_stream -> WindTunnelIcons.Queue
        R.string.enqueue_next_stream -> WindTunnelIcons.NextMark
        R.string.start_here_on_background -> WindTunnelIcons.Sound
        R.string.start_here_on_popup -> WindTunnelIcons.PopOut
        R.string.set_as_playlist_thumbnail -> WindTunnelIcons.Image
        R.string.delete -> WindTunnelIcons.Delete
        R.string.add_to_playlist -> WindTunnelIcons.Playlist
        R.string.play_with_kodi_title -> WindTunnelIcons.Kodi
        R.string.share -> WindTunnelIcons.Share
        R.string.download -> WindTunnelIcons.Download
        R.string.open_in_browser -> WindTunnelIcons.External
        R.string.mark_as_watched -> WindTunnelIcons.Eye
        else -> null
    }
}
