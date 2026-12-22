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
    fun `lines keep clear of each other and of what they run around`() {
        for (height in listOf(300f, 484f, 620f)) {
            val scene = CurrentScene(360f, height, 78f, emptyList(), 17f, emptyList())
            val all = (scene.plain.toList() + scene.band.toList()).sorted()
            assertTrue("lines too close at $height", all.zipWithNext().all { (above, below) -> below - above >= 4f })
            assertTrue(scene.plain.all { it < height })
            // whatever sits among the lines gets a value that no line has
            for (y in listOf(150f, 178f, 250f)) assertTrue(scene.betweenLines(y) !in all)
            assertTrue("the marker sits between two lines", scene.timelineY !in all)
        }
    }
}
