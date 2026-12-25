package org.schabi.newpipe.windtunnel

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Many smooth lines that can look different in every frame.
 *
 * Every line becomes a ribbon of triangles whose edges fade out over one pixel. The graphics chip
 * draws all of them in one go, which is both quicker and smoother than drawing paths. Devices with
 * Android 9 or older cannot do that and get paths after all. Everything is in pixels.
 *
 * @param asPaths whether to draw paths even though triangles would do
 */
class LineMesh(asPaths: Boolean = false) {
    private var points = FloatArray(8192)
    private var colors = IntArray(4096)
    private var corners = ShortArray(12288)
    private var pointCount = 0
    private var cornerCount = 0

    // vertex colours are multiplied with this one
    private val paint = Paint().apply { color = android.graphics.Color.WHITE }

    private val paths = if (asPaths || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) ArrayList<Pair<Path, Paint>>() else null

    fun clear() {
        pointCount = 0
        cornerCount = 0
        paths?.clear()
    }

    /**
     * Adds a line through the given points [from]..[to].
     *
     * @param opacity one value per point, applied on top of [color]; needs points from left to right
     */
    fun add(xs: FloatArray, ys: FloatArray, from: Int, to: Int, width: Float, color: Color, opacity: FloatArray? = null) {
        if (to <= from) return
        if (paths != null) {
            addPath(xs, ys, from, to, width, color, opacity)
            return
        }
        val rows = to - from + 1
        if (pointCount + rows * 4 > MOST_POINTS) return
        makeRoom(rows * 4, (rows - 1) * 18)

        val argb = color.toArgb()
        val rgb = argb and 0xffffff
        // lines thinner than a pixel get fainter instead of thinner
        val alpha = (argb ushr 24) * min(width, 1f)
        val outer = width / 2 + 0.5f
        val inner = max(width / 2 - 0.5f, 0f)
        for (i in from..to) {
            val before = max(i - 1, from)
            val after = min(i + 1, to)
            val dx = xs[after] - xs[before]
            val dy = ys[after] - ys[before]
            val length = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4f)
            val nx = -dy / length
            val ny = dx / length
            val solid = withAlpha(rgb, alpha * (opacity?.get(i) ?: 1f))
            point(xs[i] - nx * outer, ys[i] - ny * outer, rgb)
            point(xs[i] - nx * inner, ys[i] - ny * inner, solid)
            point(xs[i] + nx * inner, ys[i] + ny * inner, solid)
            point(xs[i] + nx * outer, ys[i] + ny * outer, rgb)
            if (i == from) continue
            val here = pointCount - 4
            for (side in 0 until 3) {
                val a = here - 4 + side
                val b = here + side
                corner(a)
                corner(a + 1)
                corner(b)
                corner(b)
                corner(a + 1)
                corner(b + 1)
            }
        }
    }

    private fun withAlpha(rgb: Int, alpha: Float) = ((alpha + 0.5f).toInt() shl 24) or rgb

    private fun point(x: Float, y: Float, color: Int) {
        points[2 * pointCount] = x
        points[2 * pointCount + 1] = y
        colors[pointCount] = color
        pointCount++
    }

    private fun corner(point: Int) {
        corners[cornerCount++] = point.toShort()
    }

    private fun makeRoom(morePoints: Int, moreCorners: Int) {
        if (pointCount + morePoints > colors.size) {
            val size = max(colors.size * 2, pointCount + morePoints)
            colors = colors.copyOf(size)
            points = points.copyOf(size * 2)
        }
        if (cornerCount + moreCorners > corners.size) corners = corners.copyOf(max(corners.size * 2, cornerCount + moreCorners))
    }

    private fun addPath(xs: FloatArray, ys: FloatArray, from: Int, to: Int, width: Float, color: Color, opacity: FloatArray?) {
        val path = Path()
        path.moveTo(xs[from], ys[from])
        for (i in from + 1..to) path.lineTo(xs[i], ys[i])
        val argb = color.toArgb()
        val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        pen.style = Paint.Style.STROKE
        pen.strokeWidth = width
        pen.strokeJoin = Paint.Join.ROUND
        pen.color = argb
        if (opacity != null) {
            val shades = IntArray(to - from + 1) { withAlpha(argb and 0xffffff, (argb ushr 24) * opacity[from + it]) }
            val places = FloatArray(shades.size) { (xs[from + it] - xs[from]) / (xs[to] - xs[from]) }
            pen.color = android.graphics.Color.WHITE
            pen.shader = LinearGradient(xs[from], 0f, xs[to], 0f, shades, places, Shader.TileMode.CLAMP)
        }
        paths?.add(path to pen)
    }

    fun draw(scope: DrawScope) = scope.drawIntoCanvas { canvas ->
        val target = canvas.nativeCanvas
        if (paths != null) {
            for ((path, pen) in paths) target.drawPath(path, pen)
        } else if (cornerCount > 0) {
            target.drawVertices(Canvas.VertexMode.TRIANGLES, 2 * pointCount, points, 0, null, 0, colors, 0, corners, 0, cornerCount, paint)
        }
    }

    private companion object {
        /** The corners are numbered with 16 bits. */
        const val MOST_POINTS = 65_535
    }
}
