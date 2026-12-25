package org.schabi.newpipe.download

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.schabi.newpipe.R
import org.schabi.newpipe.util.WatchProgressHelper
import org.schabi.newpipe.windtunnel.EntryKind
import org.schabi.newpipe.windtunnel.EntryState
import org.schabi.newpipe.windtunnel.EntryWords
import org.schabi.newpipe.windtunnel.FlowEntry

/** What of an episode needs room on the page. Progress and watch times are drawn on top. */
internal fun Episode.toEntry() = FlowEntry(
    key = key,
    // the last line changes while a download runs, so it gets a fixed minimum
    words = EntryWords(title, caption, statusRoom = if (active != null) 140f else 84f),
    pictures = listOfNotNull(thumbnailUrl),
    largePictures = listOfNotNull(videoId?.let(WatchProgressHelper::largeThumbnailUrlForId)),
    kind = if (audioOnly) EntryKind.SOUND else EntryKind.VIDEO,
    threads = active?.threadCount?.coerceAtLeast(1) ?: 0
)

/** @param selected null while nothing can be selected */
@Composable
internal fun Episode.entryState(progress: DownloadProgress?, durationMs: Long, selected: Boolean?) = EntryState(
    status = statusOf(this, progress, durationMs),
    watched = watched,
    filled = if (active != null) progress?.fraction ?: 0f else null,
    selected = selected
)

@Composable
private fun statusOf(episode: Episode, progress: DownloadProgress?, durationMs: Long): String {
    if (progress?.status == DownloadStatus.FAILED) return stringResource(R.string.downloads_status_failed_hint)
    if (episode.active != null) return downloadStatus(progress)
    val watched = episode.watched
    return when {
        watched >= 1f && durationMs > 0 -> stringResource(R.string.downloads_watched, formatClock(durationMs))
        watched >= 1f -> stringResource(R.string.downloads_watched_unknown_length)
        watched > 0f -> stringResource(R.string.downloads_time_left, formatClock(episode.durationMs - episode.positionMs))
        durationMs > 0 -> stringResource(R.string.downloads_new, formatClock(durationMs))
        else -> stringResource(R.string.downloads_new_unknown_length)
    }
}

@Composable
internal fun downloadStatus(progress: DownloadProgress?): String {
    val percent = progress?.fraction?.let { (it * 100).toInt() }
    return when (progress?.status) {
        null -> stringResource(R.string.downloads_status_starting)

        DownloadStatus.RUNNING -> when {
            percent != null -> stringResource(R.string.downloads_status_running, percent, formatSizeOf(progress.doneBytes, progress.totalBytes))
            progress.doneBytes > 0 -> formatSize(progress.doneBytes)
            else -> stringResource(R.string.downloads_status_starting)
        }

        DownloadStatus.PAUSED -> if (percent != null) {
            stringResource(R.string.downloads_status_paused_at, percent)
        } else {
            stringResource(R.string.downloads_status_paused)
        }

        DownloadStatus.QUEUED -> stringResource(R.string.downloads_status_queued)

        DownloadStatus.FINISHING -> stringResource(R.string.downloads_status_finishing)

        DownloadStatus.RECOVERING -> stringResource(R.string.downloads_status_recovering)

        DownloadStatus.FAILED -> stringResource(R.string.downloads_status_failed)
    }
}
