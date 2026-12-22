package org.schabi.newpipe.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadSheetTest {

    @Test
    fun `better qualities get more lines`() {
        val lines = listOf("144p", "240p", "480p", "720p", "720p60", "1080p", "1080p60", "1440p", "2160p").map(DownloadOptions::linesForHeight)
        assertEquals(lines.sorted(), lines)
        assertTrue(lines.first() >= 1 && lines.last() <= 20)
    }

    @Test
    fun `unusual labels still get a line`() {
        assertEquals(1, DownloadOptions.linesForHeight(""))
        assertEquals(1, DownloadOptions.linesForHeight("unknown"))
        // 30 frames per second are nothing special
        assertEquals(DownloadOptions.linesForHeight("1080p"), DownloadOptions.linesForHeight("1080p30"))
    }
}
