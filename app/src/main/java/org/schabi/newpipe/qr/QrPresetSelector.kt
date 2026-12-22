package org.schabi.newpipe.qr

import kotlin.math.abs
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.VideoStream

/**
 * Picks the stream a QR preset asks for out of the streams the download dialog already lists.
 * This only chooses an index; it does not fetch or parse anything itself.
 */
object QrPresetSelector {

    private fun heightOf(stream: VideoStream): Int = stream.resolution.orEmpty().takeWhile { it.isDigit() }.toIntOrNull() ?: 0

    /** Frame rate from a resolution label such as "720p60"; labels without one count as 30. */
    private fun fpsOf(stream: VideoStream): Int = stream.resolution.orEmpty().substringAfter('p', "").takeWhile { it.isDigit() }
        .toIntOrNull() ?: 30

    /**
     * Index of the best video stream for [targetHeight]: the tallest one that does not exceed the
     * target (or, if every stream is taller, the shortest one), preferring MP4 over WebM and
     * normal frame rates over high ones. Returns 0 for an empty list.
     */
    @JvmStatic
    fun pickVideoIndex(streams: List<VideoStream>, targetHeight: Int): Int {
        if (streams.isEmpty()) {
            return 0
        }
        return streams.indices.minWithOrNull(
            compareBy<Int>(
                { if (heightOf(streams[it]) <= targetHeight) 0 else 1 },
                { abs(heightOf(streams[it]) - targetHeight) },
                { if (streams[it].format == MediaFormat.MPEG_4) 0 else 1 },
                { fpsOf(streams[it]) },
                { it }
            )
        ) ?: 0
    }

    /**
     * Index of the audio stream whose bitrate is closest to [targetKbps]. M4A is preferred when
     * YouTube offers it; otherwise any format is considered. Streams with an unknown bitrate are
     * only chosen when nothing else is left. Returns 0 for an empty list.
     */
    @JvmStatic
    fun pickAudioIndex(streams: List<AudioStream>, targetKbps: Int): Int {
        if (streams.isEmpty()) {
            return 0
        }
        val m4a = streams.indices.filter { streams[it].format == MediaFormat.M4A }
        val pool = if (m4a.isNotEmpty()) m4a else streams.indices.toList()
        return pool.minWithOrNull(
            compareBy<Int>(
                {
                    val bitrate = streams[it].averageBitrate
                    if (bitrate > 0) abs(bitrate - targetKbps) else Int.MAX_VALUE
                },
                { -streams[it].averageBitrate },
                { it }
            )
        ) ?: 0
    }
}
