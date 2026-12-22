package org.schabi.newpipe.qr

import org.junit.Assert.assertEquals
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.VideoStream

class QrPresetSelectorTest {

    private fun video(id: String, format: MediaFormat, resolution: String) = VideoStream.Builder()
        .setId(id)
        .setContent("", true)
        .setIsVideoOnly(false)
        .setResolution(resolution)
        .setMediaFormat(format)
        .build()

    private fun audio(id: String, format: MediaFormat, bitrate: Int? = null): AudioStream {
        val builder = AudioStream.Builder()
            .setId(id)
            .setContent("", true)
            .setMediaFormat(format)
        if (bitrate != null) {
            builder.setAverageBitrate(bitrate)
        }
        return builder.build()
    }

    // index: 0 1080p mp4, 1 720p webm, 2 720p mp4, 3 720p60 mp4, 4 480p mp4, 5 360p mp4
    private val videos = listOf(
        video("a", MediaFormat.MPEG_4, "1080p"),
        video("b", MediaFormat.WEBM, "720p"),
        video("c", MediaFormat.MPEG_4, "720p"),
        video("d", MediaFormat.MPEG_4, "720p60"),
        video("e", MediaFormat.MPEG_4, "480p"),
        video("f", MediaFormat.MPEG_4, "360p")
    )

    @Test
    fun videoExactMatchPrefersMp4AndNormalFrameRate() {
        assertEquals(2, QrPresetSelector.pickVideoIndex(videos, 720))
    }

    @Test
    fun videoOtherExactMatches() {
        assertEquals(0, QrPresetSelector.pickVideoIndex(videos, 1080))
        assertEquals(4, QrPresetSelector.pickVideoIndex(videos, 480))
        assertEquals(5, QrPresetSelector.pickVideoIndex(videos, 360))
    }

    @Test
    fun videoNeverGoesAboveTheTargetWhenAvoidable() {
        // 700 is between 480 and 720: take 480, not 720
        assertEquals(4, QrPresetSelector.pickVideoIndex(videos, 700))
        // above everything: the tallest available
        assertEquals(0, QrPresetSelector.pickVideoIndex(videos, 4320))
    }

    @Test
    fun videoTargetBelowEverythingTakesTheSmallest() {
        assertEquals(5, QrPresetSelector.pickVideoIndex(videos, 144))
    }

    @Test
    fun videoEmptyListGivesZero() {
        assertEquals(0, QrPresetSelector.pickVideoIndex(emptyList(), 720))
    }

    // index: 0 opus 160, 1 m4a 128, 2 m4a 48, 3 opus 70, 4 opus 50
    private val audios = listOf(
        audio("a", MediaFormat.WEBMA_OPUS, 160),
        audio("b", MediaFormat.M4A, 128),
        audio("c", MediaFormat.M4A, 48),
        audio("d", MediaFormat.WEBMA_OPUS, 70),
        audio("e", MediaFormat.WEBMA_OPUS, 50)
    )

    @Test
    fun audioPrefersM4aAndTheClosestBitrate() {
        assertEquals(1, QrPresetSelector.pickAudioIndex(audios, 128))
        assertEquals(1, QrPresetSelector.pickAudioIndex(audios, 256))
        assertEquals(2, QrPresetSelector.pickAudioIndex(audios, 64))
    }

    @Test
    fun audioFallsBackToOtherFormatsWhenThereIsNoM4a() {
        val opusOnly = listOf(
            audio("a", MediaFormat.WEBMA_OPUS, 160),
            audio("b", MediaFormat.WEBMA_OPUS, 70)
        )
        assertEquals(0, QrPresetSelector.pickAudioIndex(opusOnly, 128))
        assertEquals(1, QrPresetSelector.pickAudioIndex(opusOnly, 64))
    }

    @Test
    fun audioUnknownBitrateIsChosenLast() {
        val mixed = listOf(
            audio("a", MediaFormat.M4A),
            audio("b", MediaFormat.M4A, 128)
        )
        assertEquals(1, QrPresetSelector.pickAudioIndex(mixed, 64))
        val onlyUnknown = listOf(audio("a", MediaFormat.M4A))
        assertEquals(0, QrPresetSelector.pickAudioIndex(onlyUnknown, 64))
    }

    @Test
    fun audioEmptyListGivesZero() {
        assertEquals(0, QrPresetSelector.pickAudioIndex(emptyList(), 128))
    }
}
