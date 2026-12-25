package org.schabi.newpipe.windtunnel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlowFieldTest {

    private val seeds = FloatArray(49) { 4f + it * 7.2f }

    private fun solve(vararg obstacles: Obstacle, height: Float = 600f): Streamlines {
        val field = FlowField(360f, height)
        field.setObstacles(obstacles.toList())
        field.relax()
        return field.streamlines(seeds)
    }

    @Test
    fun `without obstacles every line runs straight down`() {
        val lines = solve()
        for (line in seeds.indices) {
            for (x in lines.xs[line]) assertEquals(seeds[line], x, 0.05f)
        }
    }

    @Test
    fun `no line touches the picture or the text it parts around`() {
        // the first episode of the page: obstacles are a few dp larger than what is drawn, with a
        // channel left open between the two
        val picture = Obstacle.circle(254f, 300f, 92f)
        val words = Obstacle(84f, 300f, 60f, 54f, 0f, 0f) // 2 dp tolerance at the corners
        val lines = solve(
            Obstacle.circle(254f, 300f, 92f + 5f, 270f),
            Obstacle(79f, 300f, 70f, 56f + 9f, 14f, 36f)
        )
        for (line in seeds.indices) {
            for (y in 0..590) {
                val x = lines.at(line, y.toFloat())
                assertFalse("line $line touches the picture at $y", picture.contains(x, y.toFloat()))
                assertFalse("line $line touches the text at $y", words.contains(x, y.toFloat()))
            }
        }
    }

    @Test
    fun `the default number of passes is close to the exact solution`() {
        val obstacles = listOf(Obstacle.circle(254f, 300f, 97f, 270f), Obstacle(85f, 300f, 76f, 65f, 20f, 36f))
        val exact = FlowField(360f, 600f).apply {
            setObstacles(obstacles)
            relax(2000)
        }.streamlines(seeds)
        val used = solve(*obstacles.toTypedArray())
        for (line in seeds.indices) {
            for (y in 0..590 step 10) assertEquals(exact.at(line, y.toFloat()), used.at(line, y.toFloat()), 0.5f)
        }
    }

    @Test
    fun `lines pass on the side their value says and never cross`() {
        val circle = Obstacle.circle(180f, 300f, 60f, 150f)
        val lines = solve(circle)
        for (line in seeds.indices) {
            val beside = lines.at(line, 300f)
            if (seeds[line] < 149f) assertTrue(beside <= 125f)
            if (seeds[line] > 151f) assertTrue(beside >= 235f)
        }
        for (y in 0..590 step 5) {
            for (line in 1 until seeds.size) {
                assertTrue(lines.at(line, y.toFloat()) >= lines.at(line - 1, y.toFloat()) - 0.01f)
            }
        }
    }

    @Test
    fun `a disturbance fades out further down the page`() {
        val lines = solve(Obstacle.circle(180f, 200f, 60f), height = 1200f)
        for (line in seeds.indices) assertEquals(seeds[line], lines.at(line, 1000f), 2f)
    }

    @Test
    fun `a few extra passes are enough after an obstacle moves a little`() {
        val field = FlowField(360f, 480f)
        field.setObstacles(listOf(Obstacle.circle(180f, 240f, 20f)))
        field.relax()
        val moved = listOf(Obstacle.circle(190f, 240f, 20f))
        field.setObstacles(moved)
        field.relax(40)
        val quick = field.streamlines(seeds)
        val exact = FlowField(360f, 480f).apply {
            setObstacles(moved)
            relax(600)
        }.streamlines(seeds)
        for (line in seeds.indices) {
            for (y in 0..470 step 10) assertEquals(exact.at(line, y.toFloat()), quick.at(line, y.toFloat()), 1.5f)
        }
    }

    @Test
    fun `a line can be kept straight beside an obstacle`() {
        val field = FlowField(200f, 300f)
        field.setObstacles(listOf(Obstacle.circle(120f, 150f, 40f)), straight = 60f)
        field.relax(400)
        val lines = field.streamlines(floatArrayOf(40f, 60f, 70f))
        for (sample in 0 until lines.samples) {
            assertEquals(40f, lines.xs[0][sample], 0.5f)
            assertEquals(60f, lines.xs[1][sample], 0.5f)
        }
        // the next one is pushed towards it, but stays on its side
        assertTrue(lines.at(2, 150f) in 60.5f..69f)
    }
}
