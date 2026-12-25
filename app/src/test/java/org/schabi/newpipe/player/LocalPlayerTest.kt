package org.schabi.newpipe.player

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocalPlayerTest {
    private val usual = Locale.getDefault()

    @Before
    fun useEnglish() = Locale.setDefault(Locale.US)

    @After
    fun restore() = Locale.setDefault(usual)

    @Test
    fun `speeds are written as short as possible`() {
        assertEquals(
            listOf("0.25", "0.5", "0.75", "1", "1.25", "1.5", "1.75", "2"),
            LocalPlayer.SPEEDS.map(LocalPlayer::formatSpeed)
        )
    }

    @Test
    fun `the full screen timeline is hardly higher than its marker`() {
        val usual = CurrentScene(360f, 484f, 78f, emptyList())
        val slim = CurrentScene(800f, 54f, 27f, emptyList(), CurrentScene.BAND_LINES_SLIM)
        // three lines fewer above and below, the others stay as they are
        assertEquals(usual.band.map { it - 78f }.drop(3).dropLast(3), slim.band.map { it - 27f })
        assertTrue(slim.plain.isEmpty())
    }

    @Test
    fun `the marker glides in short videos and rests in long ones`() {
        assertEquals(200, LocalPlayer.tickFor(0))
        assertEquals(16, LocalPlayer.tickFor(20_000))
        assertEquals(60, LocalPlayer.tickFor(120_000))
        assertEquals(200, LocalPlayer.tickFor(3_600_000))
    }

    @Test
    fun `lines keep clear of each other and of what they run around`() {
        for (height in listOf(300f, 484f, 620f)) {
            val scene = CurrentScene(360f, height, 78f, emptyList())
            val all = (scene.plain.toList() + scene.band.toList()).sorted()
            assertTrue("lines too close at $height", all.zipWithNext().all { (above, below) -> below - above >= 4f })
            assertTrue(scene.plain.all { it < height })
            // whatever sits among the lines gets a value that no line has
            for (y in listOf(150f, 178f, 250f)) assertTrue(scene.betweenLines(y) !in all)
            assertTrue("the marker sits between two lines", scene.timelineY !in all)
        }
    }
}
