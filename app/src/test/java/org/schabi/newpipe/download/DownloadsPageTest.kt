package org.schabi.newpipe.download

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.windtunnel.Obstacle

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

    private fun page(count: Int, width: Float = 360f) = PageLayout.arrange(
        episodes = (0 until count).map { episode("$it") },
        width = width,
        minHeight = 780f,
        headerHeight = 112f,
        footerHeight = 92f,
        title = Obstacle(92f, 80f, 88f, 40f, 24f, 60f),
        tools = Obstacle(width - 46f, 64f, 39f, 20f, 20f, width - 38f)
    ) { _, room, big -> TextBox(room * 0.9f, if (big) 96f else 72f) }

    @Test
    fun `rows follow each other without gaps and hold their picture and text`() {
        for (width in listOf(320f, 360f, 411f, 800f)) {
            val page = page(30, width)
            var y = page.headerHeight
            for (spot in page.spots) {
                assertEquals(y, spot.top, 0.01f)
                y += spot.height
                val picture = spot.circleY - spot.radius..spot.circleY + spot.radius
                assertTrue("picture stays near its row", picture.start >= spot.top - 20 && picture.endInclusive <= spot.top + spot.height + 20)
                val text = spot.circleY - spot.text.height / 2..spot.circleY + spot.text.height / 2
                assertTrue("text stays in its row", text.start >= spot.top && text.endInclusive <= spot.top + spot.height)
                assertTrue(spot.circleX - spot.radius >= 0 && spot.circleX + spot.radius <= width)
                assertTrue(spot.textX >= 0 && spot.textX + spot.textRoom <= width)
                assertTrue("text has room at $width", spot.textRoom >= 90f)
            }
            assertTrue(page.height >= y)
        }
    }

    @Test
    fun `nothing overlaps`() {
        for (width in listOf(320f, 360f, 411f, 800f)) {
            page(30, width).spots.zipWithNext { above, below ->
                val between = hypot(above.circleX - below.circleX, above.circleY - below.circleY)
                assertTrue("pictures touch at $width", between > above.radius + below.radius + 10)
                assertTrue("text runs into the picture below", below.circleY - below.radius > above.circleY + above.text.height / 2)
                assertTrue("picture runs into the text below", below.circleY - below.text.height / 2 > above.circleY + above.radius)
            }
        }
    }

    @Test
    fun `there is always a channel between picture and text`() {
        for (spot in page(12).spots) {
            val gap = if (spot.textOnRight) {
                spot.textX - (spot.circleX + spot.radius)
            } else {
                spot.circleX - spot.radius - (spot.textX + spot.text.width)
            }
            assertTrue("gap $gap", gap >= 17f)
        }
    }

    @Test
    fun `no streamline crosses a picture anywhere on the page`() {
        val page = page(12)
        val lines = page.solve().lines
        for (spot in page.spots) {
            for (line in lines.xs.indices) {
                var y = spot.top
                while (y < spot.top + spot.height) {
                    val distance = hypot(lines.at(line, y) - spot.circleX, y - spot.circleY)
                    assertTrue("line $line is ${spot.radius - distance} dp inside picture ${spot.episode.key}", distance >= spot.radius - 1f)
                    y += 2f
                }
            }
        }
    }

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
