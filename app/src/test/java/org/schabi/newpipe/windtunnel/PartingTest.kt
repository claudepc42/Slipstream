package org.schabi.newpipe.windtunnel

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PartingTest {
    private val values = FloatArray(16) { (it - 7.5f) * 4.5f }

    private fun Parting.at(x: Float, value: Float): Float {
        moveTo(x)
        return part(value)
    }

    @Test
    fun `lines are straight where nothing is near`() {
        val parting = Parting()
        for (value in values) assertEquals(value, parting.at(100f, value), 0f)
        parting.add(300f, 17f)
        for (value in values) assertEquals(value, parting.at(300f - 17f * Parting.REACH, value), 0f)
    }

    @Test
    fun `lines keep outside, in order and mirrored`() {
        // a marker about to touch one bookmark while it covers another one
        val parting = Parting()
        val things = listOf(200f to 17f, 206f to 9f, 224f to 9f)
        for ((center, radius) in things) parting.add(center, radius)
        var x = 80f
        while (x < 340f) {
            val here = values.map { parting.at(x, it) }
            assertTrue("in order at $x", here.zipWithNext().all { (above, below) -> below - above > 0.5f })
            for (i in values.indices) {
                assertEquals("mirrored at $x", -here[i], here[values.size - 1 - i], 0.01f)
                for ((center, radius) in things) {
                    assertTrue("outside at $x", hypot(x - center, here[i]) >= radius - 0.05f)
                }
            }
            x += 0.5f
        }
    }

    @Test
    fun `nothing jumps while the marker moves`() {
        val parting = Parting()
        fun put(head: Float) {
            parting.clear()
            parting.add(120f, 9f)
            parting.add(180f, 9f)
            parting.add(head, 17f)
        }
        var head = 40f
        while (head < 320f) {
            for (x in 20..340 step 4) {
                for (value in values) {
                    put(head)
                    val here = parting.at(x.toFloat(), value)
                    // how steep the line is; beside the marker it runs almost straight up
                    val steep = maxOf(abs(parting.at(x + 0.4f, value) - here), abs(parting.at(x - 0.4f, value) - here))
                    put(head + 0.2f)
                    val moved = abs(parting.at(x.toFloat(), value) - here)
                    // apart from that, nothing moves further than the marker itself
                    assertTrue("$moved at $x with the marker at $head", moved < steep + 0.2f)
                }
            }
            head += 0.7f
        }
    }
}
