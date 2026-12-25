package org.schabi.newpipe.windtunnel

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Something the current has to part around: a box with rounded corners, or a circle when [corner]
 * is as large as the half sizes. Streamlines whose value is below [split] pass on its left side,
 * those above it on its right side. All values share one unit, dp in the app.
 */
data class Obstacle(
    val cx: Float,
    val cy: Float,
    val halfWidth: Float,
    val halfHeight: Float,
    val corner: Float,
    val split: Float
) {
    fun contains(x: Float, y: Float): Boolean {
        val r = min(corner, min(halfWidth, halfHeight))
        val dx = max(abs(x - cx) - (halfWidth - r), 0f)
        val dy = max(abs(y - cy) - (halfHeight - r), 0f)
        return dx * dx + dy * dy < r * r || (r == 0f && dx == 0f && dy == 0f)
    }

    companion object {
        fun circle(cx: Float, cy: Float, radius: Float, split: Float = cx) = Obstacle(cx, cy, radius, radius, radius, split)
    }
}

/**
 * Streamlines sampled every [step] along the flow. `xs[line][sample]` is the position of a line
 * across the flow at `sample * step`.
 */
class Streamlines(val step: Float, val xs: Array<FloatArray>) {
    val samples: Int get() = xs.firstOrNull()?.size ?: 0

    /** Position across the flow of [line] at the distance [along], linearly interpolated. */
    fun at(line: Int, along: Float): Float {
        val row = xs[line]
        val f = (along / step).coerceIn(0f, (row.size - 1).toFloat())
        val i = min(f.toInt(), row.size - 2).coerceAtLeast(0)
        return if (row.size < 2) row[0] else row[i] + (row[i + 1] - row[i]) * (f - i)
    }
}

/**
 * A slow, smooth current running down a [width] x [height] page.
 *
 * It solves Laplace's equation for the stream function on a coarse grid (successive
 * over-relaxation); the level lines of that function are the streamlines. Undisturbed, the line
 * with value `v` runs straight down at `x = v`. Obstacles hold one value each, so lines close up
 * around them the way smoke does in a wind tunnel.
 */
class FlowField(val width: Float, val height: Float, val cell: Float = DEFAULT_CELL) {
    private val columns = max((width / cell).roundToInt(), 2) + 1
    private val rows = max((height / cell).roundToInt(), 2) + 1
    private val stepX = width / (columns - 1)
    private val psi = FloatArray(columns * rows) { (it % columns) * stepX }
    private val fixed = BooleanArray(columns * rows)
    private var obstacles = emptyList<Obstacle>()
    private var straight: Float? = null

    init {
        pinEdges()
    }

    private fun pinEdges() {
        for (i in 0 until columns) fixed[i] = true
        for (j in 0 until rows) {
            fixed[j * columns] = true
            fixed[j * columns + columns - 1] = true
        }
    }

    /**
     * Replaces all obstacles. The previous solution stays as the starting point for [relax].
     *
     * @param straight the line with this value keeps running straight, whatever is beside it
     */
    fun setObstacles(obstacles: List<Obstacle>, straight: Float? = null) {
        this.obstacles = obstacles
        this.straight = straight
        fixed.fill(false)
        pinEdges()
        if (straight != null) {
            val column = (straight / stepX).roundToInt().coerceIn(1, columns - 2)
            for (j in 0 until rows) {
                fixed[j * columns + column] = true
                psi[j * columns + column] = column * stepX
            }
        }
        for (o in obstacles) {
            val firstRow = floor((o.cy - o.halfHeight) / cell).toInt().coerceAtLeast(1)
            val lastRow = ceil((o.cy + o.halfHeight) / cell).toInt().coerceAtMost(rows - 1)
            val firstColumn = floor((o.cx - o.halfWidth) / stepX).toInt().coerceAtLeast(1)
            val lastColumn = ceil((o.cx + o.halfWidth) / stepX).toInt().coerceAtMost(columns - 2)
            for (j in firstRow..lastRow) {
                for (i in firstColumn..lastColumn) {
                    if (o.contains(i * stepX, j * cell)) {
                        val k = j * columns + i
                        fixed[k] = true
                        psi[k] = o.split
                    }
                }
            }
        }
    }

    /**
     * Finds the solution from scratch: first roughly, then in detail. Much quicker than [relax] alone,
     * which passes on what it knows by only one cell at a time.
     */
    fun solve() {
        if (columns < 24 || cell >= width / 12) {
            relax()
            return
        }
        val rough = FlowField(width, height, cell * 2)
        rough.setObstacles(obstacles, straight)
        rough.solve()
        for (j in 0 until rows) {
            val y = (j * cell / rough.cell).coerceAtMost((rough.rows - 1).toFloat())
            val row = min(y.toInt(), rough.rows - 2)
            val fy = y - row
            for (i in 0 until columns) {
                val k = j * columns + i
                if (fixed[k]) continue
                val x = (i * stepX / rough.stepX).coerceAtMost((rough.columns - 1).toFloat())
                val column = min(x.toInt(), rough.columns - 2)
                val fx = x - column
                val at = row * rough.columns + column
                val above = rough.psi[at] + (rough.psi[at + 1] - rough.psi[at]) * fx
                val below = rough.psi[at + rough.columns] + (rough.psi[at + rough.columns + 1] - rough.psi[at + rough.columns]) * fx
                psi[k] = above + (below - above) * fy
            }
        }
        // what is still wrong now is small in extent
        relax(30 + columns / 3, (2.0 / (1.0 + Math.sin(Math.PI * 3 / columns))).toFloat())
    }

    /** Moves the solution closer to the exact one. Cheap to repeat after a small change. */
    fun relax(iterations: Int = DEFAULT_ITERATIONS, omega: Float = (2.0 / (1.0 + Math.sin(Math.PI / columns))).toFloat()) {
        repeat(iterations) {
            for (j in 1 until rows) {
                var k = j * columns + 1
                val end = k + columns - 2
                val below = if (j < rows - 1) columns else -columns
                while (k < end) {
                    if (!fixed[k]) {
                        val mean = (psi[k - 1] + psi[k + 1] + psi[k - columns] + psi[k + below]) * 0.25f
                        psi[k] += omega * (mean - psi[k])
                    }
                    k++
                }
            }
        }
    }

    /** Reads off the streamlines with the given [values], one sample every [every] grid rows. */
    fun streamlines(values: FloatArray, every: Int = 2): Streamlines {
        val samples = (rows - 1) / every + 1
        val fine = FloatArray(rows)
        val xs = Array(values.size) { line ->
            for (row in 0 until rows) fine[row] = crossing(row, values[line])
            // Light passes remove the stair steps left by the grid. They work on every row, before
            // thinning out, so that lines are not dragged into the obstacle they bend around.
            repeat(3) {
                var before = fine[0]
                for (row in 1 until rows - 1) {
                    val here = fine[row]
                    fine[row] = (before + 2 * here + fine[row + 1]) / 4
                    before = here
                }
            }
            FloatArray(samples) { fine[it * every] }
        }
        return Streamlines(every * cell, xs)
    }

    private fun crossing(row: Int, value: Float): Float {
        val base = row * columns
        for (i in 0 until columns - 1) {
            val a = psi[base + i]
            val b = psi[base + i + 1]
            if (a <= value && b > value) return (i + (value - a) / (b - a)) * stepX
        }
        return value
    }

    companion object {
        const val DEFAULT_CELL = 4f
        const val DEFAULT_ITERATIONS = 220
    }
}
