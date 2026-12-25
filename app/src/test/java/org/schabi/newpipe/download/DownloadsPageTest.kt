package org.schabi.newpipe.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadsPageTest {

    private fun episode(
        key: String,
        positionMs: Long = 0,
        durationMs: Long = 100_000,
        watchedAt: Long = 0
    ) = Episode(
        key = key, title = "Title $key", caption = "Channel", channel = "Channel", thumbnailUrl = null, audioOnly = false,
        sizeBytes = 0, videoId = null, progressKey = key, positionMs = positionMs, durationMs = durationMs,
        watchedAt = watchedAt, mission = null, imported = null
    )

    @Test
    fun `the episode being watched comes first`() {
        val list = listOf(
            episode("new"),
            episode("older", positionMs = 50_000, watchedAt = 10),
            episode("latest", positionMs = 20_000, watchedAt = 20),
            episode("done", positionMs = 99_000, watchedAt = 30)
        )
        assertEquals(listOf("latest", "new", "older", "done"), arrangeEpisodes(list).map { it.key })
    }

    @Test
    fun `file names become titles`() {
        assertEquals("Reading the Canyon Wall", DownloadsViewModel.cleanTitle("Reading the Canyon Wall [aB3_-x9Kq1Z].mp4"))
        assertEquals("What Now Part 2", DownloadsViewModel.cleanTitle("What Now_ Part 2.webm"))
        assertEquals("Vol. 2", DownloadsViewModel.cleanTitle("Vol. 2.m4a"))
        assertEquals("Dr. Who", DownloadsViewModel.cleanTitle("Dr. Who"))
        assertEquals("aB3_-x9Kq1Z", DownloadsViewModel.videoIdInName("Clip (aB3_-x9Kq1Z).mp4"))
        assertNull(DownloadsViewModel.videoIdInName("Battlefield tour.mp4"))
    }

    @Test
    fun `times and sizes are short`() {
        assertEquals("4:07", formatClock(247_000))
        assertEquals("1:12:20", formatClock(4_340_000))
        assertEquals("341 of 533 MB", formatSizeOf(341L shl 20, 533L shl 20))
        assertEquals("4.0 GB", formatSize(4L shl 30))
        assertEquals("612 MB", formatSize(612L shl 20))
    }
}
