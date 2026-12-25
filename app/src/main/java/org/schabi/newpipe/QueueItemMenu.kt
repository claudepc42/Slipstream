package org.schabi.newpipe

import android.app.Activity
import androidx.fragment.app.FragmentManager
import org.schabi.newpipe.database.stream.model.StreamEntity
import org.schabi.newpipe.download.DownloadDialog
import org.schabi.newpipe.local.dialog.PlaylistDialog
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.player.playqueue.PlayQueueItem
import org.schabi.newpipe.util.NavigationHelper
import org.schabi.newpipe.util.SparseItemUtil
import org.schabi.newpipe.util.external_communication.ShareUtils
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.OverlaySheets
import org.schabi.newpipe.windtunnel.WindTunnelIcons

/** What can be done with one video in a play queue. */
object QueueItemMenu {
    /** @param hideDetails whether the page of the video is what is being shown anyway */
    @JvmStatic
    fun show(activity: Activity, queue: PlayQueue, item: PlayQueueItem, hideDetails: Boolean, fragments: FragmentManager) {
        val choices = listOfNotNull(
            Choice(activity.getString(R.string.play_queue_stream_detail), WindTunnelIcons.Info) {
                // playQueue is null since we don't want any queue change
                NavigationHelper.openVideoDetail(activity, item.serviceId, item.url, item.title, null, false)
            }.takeIf { !hideDetails },
            Choice(activity.getString(R.string.add_to_playlist), WindTunnelIcons.Playlist) {
                PlaylistDialog.createCorrespondingDialog(activity, listOf(StreamEntity(item))) { it.show(fragments, "QueueItemMenu@append_playlist") }
            },
            Choice(activity.getString(R.string.download), WindTunnelIcons.Download) {
                SparseItemUtil.fetchStreamInfoAndSaveToDatabase(activity, item.serviceId, item.url) { DownloadDialog(activity, it).show(fragments, "downloadDialog") }
            },
            Choice(activity.getString(R.string.show_channel_details), WindTunnelIcons.Person) {
                SparseItemUtil.fetchUploaderUrlIfSparse(activity, item.serviceId, item.url, item.uploaderUrl) {
                    // An intent must be used here.
                    // Opening with FragmentManager transactions is not working,
                    // as PlayQueueActivity doesn't use fragments.
                    NavigationHelper.openChannelFragmentUsingIntent(activity, item.serviceId, it, item.uploader)
                }
            },
            Choice(activity.getString(R.string.share), WindTunnelIcons.Share) { ShareUtils.shareText(activity, item.title, item.url, item.thumbnails) },
            Choice(activity.getString(R.string.play_queue_remove), WindTunnelIcons.Delete) {
                val index = queue.indexOf(item)
                if (index != -1) queue.remove(index)
            }
        )
        OverlaySheets.choose(activity, item.title.orEmpty(), item.uploader, choices, null)
    }
}
