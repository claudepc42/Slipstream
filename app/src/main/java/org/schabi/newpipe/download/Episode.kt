package org.schabi.newpipe.download

import java.util.Locale
import kotlin.math.roundToInt
import org.schabi.newpipe.database.imported.ImportedFileEntity
import us.shandian.giga.get.DownloadMission
import us.shandian.giga.get.FinishedMission
import us.shandian.giga.get.Mission

/** One entry of the downloads page: a finished download, a running one, or an imported file. */
data class Episode(
    val key: String,
    val title: String,
    /** The channel, or for older downloads the day it was saved. */
    val caption: String,
    val channel: String?,
    val thumbnailUrl: String?,
    val audioOnly: Boolean,
    val sizeBytes: Long,
    val videoId: String?,
    /** What the player files the watch position under. */
    val progressKey: String,
    val positionMs: Long,
    val durationMs: Long,
    val watchedAt: Long,
    val mission: Mission?,
    val imported: ImportedFileEntity?
) {
    val active: DownloadMission? get() = mission as? DownloadMission
    val finished: FinishedMission? get() = mission as? FinishedMission

    /** Watched part, 0..1. The first and last few percent count as "not started" and "done". */
    val watched: Float
        get() {
            if (durationMs <= 0 || positionMs <= 0) return 0f
            val fraction = positionMs.toFloat() / durationMs
            return when {
                fraction <= 0.03f -> 0f
                fraction >= 0.97f -> 1f
                else -> fraction
            }
        }
    val inProgress: Boolean get() = active == null && watched > 0f && watched < 1f
}

enum class DownloadStatus { RUNNING, QUEUED, PAUSED, FINISHING, RECOVERING, FAILED }

data class DownloadProgress(
    /** 0..1, or null while the size is not known yet. */
    val fraction: Float?,
    val doneBytes: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long,
    val status: DownloadStatus
)

/**
 * Puts the episode you are in the middle of first, then running downloads, then everything else in
 * the order it came in (newest first).
 */
fun arrangeEpisodes(episodes: List<Episode>): List<Episode> {
    val current = episodes.filter { it.inProgress }.maxByOrNull { it.watchedAt }
    val rest = episodes.filter { it !== current }
    return listOfNotNull(current) + rest.filter { it.active != null } + rest.filter { it.active == null }
}

/** "4:07", "58:04", "1:12:20". */
fun formatClock(milliseconds: Long): String {
    val total = (milliseconds / 1000).coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
    }
}

private const val MB = 1024.0 * 1024.0
private const val GB = MB * 1024.0

private fun megabytes(bytes: Long): String {
    val mb = bytes / MB
    return if (mb < 9.95) String.format(Locale.getDefault(), "%.1f", mb) else mb.roundToInt().toString()
}

/** "33 MB", "4.0 GB": short enough for a caption. */
fun formatSize(bytes: Long): String = when {
    bytes >= 1000 * MB -> String.format(Locale.getDefault(), "%.1f GB", bytes / GB)
    bytes >= 0.1 * MB -> "${megabytes(bytes)} MB"
    else -> "${(bytes / 1024.0).roundToInt()} kB"
}

/** "341 of 533 MB", or "341 MB of 1.2 GB" when the units differ. */
fun formatSizeOf(done: Long, total: Long): String = if (done < 1000 * MB && total < 1000 * MB && total >= 0.1 * MB) {
    "${megabytes(done)} of ${megabytes(total)} MB"
} else {
    "${formatSize(done)} of ${formatSize(total)}"
}
