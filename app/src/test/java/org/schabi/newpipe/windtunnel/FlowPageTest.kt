package org.schabi.newpipe.windtunnel

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlowPageTest {
    private val widths = listOf(320f, 360f, 411f, 800f)

    private fun page(count: Int, width: Float = 360f, look: FlowLook = FlowLook.WINDING, header: Float = 112f, threads: Int = -1): FlowPage {
        val arranger = FlowArranger(width)
        arranger.block("header", header, listOf(Obstacle(92f, 80f, 88f, 40f, 24f, 60f), Obstacle(width - 46f, 64f, 39f, 20f, 20f, width - 38f)))
        arranger.pictures((0 until count).toList(), look, { "$it" }, { if (it == threads) 4 else 0 }) { item, room, big ->
            TextBox(room * (0.55f + 0.1f * (item % 5)), if (big) 96f else 56f + 12f * (item % 3))
        }
        return arranger.finish(780f, 92f)
    }

    private val FlowPage.spots get() = rows.flatMap { it.spots }

    @Test
    fun `rows follow each other without gaps and hold their pictures and words`() {
        for (width in widths) {
            for (look in FlowLook.entries) {
                val page = page(30, width, look)
                var y = 0f
                for (row in page.rows) {
                    assertEquals(y, row.top, 0.01f)
                    y += row.height
                    for (spot in row.spots) {
                        val what = "$look at $width"
                        assertTrue("$what: picture stays near its row", spot.circleY - spot.radius >= row.top - 30 && spot.circleY + spot.radius <= row.top + row.height + 30)
                        assertTrue("$what: words stay in their row", spot.textTop >= row.top && spot.textTop + spot.text.height <= row.top + row.height)
                        assertTrue("$what: picture on the page", spot.circleX - spot.radius >= 0 && spot.circleX + spot.radius <= width)
                        assertTrue("$what: words on the page", spot.textX >= 0 && spot.textX + spot.textRoom <= width)
                        assertTrue("$what: words have room", spot.textRoom >= 90f)
                    }
                }
                assertEquals(page.height, y, 0.01f)
                assertEquals(30, page.spots.size)
            }
        }
    }

    @Test
    fun `nothing overlaps`() {
        for (width in widths) {
            for (look in listOf(FlowLook.WINDING, FlowLook.WINDING_EVEN, FlowLook.LARGE)) {
                page(30, width, look).spots.zipWithNext { above, below ->
                    val between = hypot(above.circleX - below.circleX, above.circleY - below.circleY)
                    assertTrue("pictures touch at $width", between > above.radius + below.radius + 10)
                    assertTrue("words run into the picture below", below.circleY - below.radius > above.circleY + above.text.height / 2)
                    assertTrue("picture runs into the words below", below.circleY - below.text.height / 2 > above.circleY + above.radius)
                }
            }
            for (row in page(30, width, FlowLook.GRID).rows) {
                row.spots.zipWithNext { a, b -> assertTrue("pictures touch in the grid at $width", b.circleX - a.circleX > a.radius + b.radius + 14) }
            }
        }
    }

    @Test
    fun `there is always a channel between picture and words`() {
        for (spot in page(12).spots) {
            val gap = if (spot.textOnRight) spot.textX - (spot.circleX + spot.radius) else spot.circleX - spot.radius - (spot.textX + spot.text.width)
            assertTrue("gap $gap", gap >= 17f)
        }
    }

    @Test
    fun `no streamline crosses a picture anywhere on the page`() {
        for (look in listOf(FlowLook.WINDING, FlowLook.GRID)) {
            val page = page(24, look = look)
            val solver = FlowSolver(page)
            val pieces = (0 until solver.pieces).map { solver.solve(it) }
            page.rows.forEachIndexed { index, row ->
                val piece = pieces[solver.pieceOf(index)]
                val begin = page.rows.indices.first { solver.pieceOf(it) == solver.pieceOf(index) }.let { page.rows[it].top }
                for (spot in row.spots) {
                    for (line in piece.lines.xs.indices) {
                        var y = row.top
                        while (y < row.top + row.height) {
                            val distance = hypot(piece.lines.at(line, piece.start + y - begin) - spot.circleX, y - spot.circleY)
                            assertTrue("line $line is ${spot.radius - distance} dp inside a picture at $y ($look)", distance >= spot.radius - 1f)
                            y += 2f
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `lines meet where two pieces of a long page touch`() {
        for (width in listOf(360f, 800f)) {
            val page = page(80, width)
            val solver = FlowSolver(page)
            assertTrue(solver.pieces >= 6)
            var before: PieceLines? = null
            for (piece in 0 until solver.pieces) {
                val lines = solver.solve(piece)
                before?.let { above ->
                    val first = page.rows.indices.first { solver.pieceOf(it) == piece }
                    val previous = page.rows.indices.first { solver.pieceOf(it) == piece - 1 }
                    val height = page.rows[first].top - page.rows[previous].top
                    for (line in lines.lines.xs.indices) {
                        val gap = abs(above.lines.at(line, above.start + height) - lines.lines.at(line, lines.start))
                        assertTrue("line $line jumps by $gap dp at $width", gap < 0.4f)
                    }
                }
                before = lines
            }
        }
    }

    @Test
    fun `a list that grows keeps the lines it has`() {
        val before = FlowSolver(page(40))
        val after = FlowSolver(page(60))
        // the last pieces see what is new, the others do not
        for (piece in 0 until before.pieces - 2) assertEquals("piece $piece", before.signature(piece), after.signature(piece))
        assertNotEquals(before.signature(before.pieces - 1), after.signature(before.pieces - 1))
    }

    @Test
    fun `the lines of a download end at its picture`() {
        val page = page(30, threads = 14)
        val solver = FlowSolver(page)
        val row = page.rows.indexOfFirst { it.threads.isNotEmpty() }
        val spot = page.rows[row].spots.single()
        val piece = solver.solve(solver.pieceOf(row))
        val bundle = piece.threads.single()
        assertEquals(4, bundle.lines.xs.size)
        val begin = page.rows.indices.first { solver.pieceOf(it) == solver.pieceOf(row) }.let { page.rows[it].top }
        val end = (bundle.lines.samples - 1) * bundle.lines.step - piece.start + begin
        assertEquals(spot.circleY - spot.radius, end, 9f)
        for (line in bundle.lines.xs) assertEquals(spot.circleX, line.last(), 14f)
        // pieces further down have nothing to do with it
        assertTrue(solver.solve(solver.pieces - 1).threads.isEmpty())
    }

    @Test
    fun `something in the middle sits between what is above and the tabs`() {
        val top = FlowArranger.centerTop(200f, 800f, 100f, 100f)
        assertEquals(400f, top, 0f)
        // a long message begins right below
        assertEquals(200f, FlowArranger.centerTop(200f, 400f, 100f, 300f), 0f)
    }
}
