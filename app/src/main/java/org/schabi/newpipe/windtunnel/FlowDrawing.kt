package org.schabi.newpipe.windtunnel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.ceil
import kotlin.math.floor

/** Opacity of the plain lines, repeating across the page so that they do not look ruled. */
val LINE_OPACITY = floatArrayOf(0.2f, 0.34f, 0.24f, 0.42f, 0.28f)

/**
 * Adds one streamline to this path as a smooth curve through its samples, for the stretch between
 * the distances [from] and [to] along the flow (whole samples, so it may overshoot a little).
 * [place] turns "across, along" into pixels.
 */
inline fun Path.addStreamline(
    lines: Streamlines,
    line: Int,
    from: Float,
    to: Float,
    place: (across: Float, along: Float) -> Offset
) {
    val row = lines.xs[line]
    val first = floor(from / lines.step).toInt().coerceIn(0, row.size - 1)
    val last = ceil(to / lines.step).toInt().coerceIn(first, row.size - 1)
    addCurve(first, last, 0, row.size - 1) { place(row[it], it * lines.step) }
}

/** Catmull-Rom curve through `point(first)..point(last)`, looking at neighbours in `min..max`. */
inline fun Path.addCurve(first: Int, last: Int, min: Int, max: Int, point: (Int) -> Offset) {
    var a = point((first - 1).coerceAtLeast(min))
    var b = point(first)
    moveTo(b.x, b.y)
    for (i in first until last) {
        val c = point(i + 1)
        val d = point((i + 2).coerceAtMost(max))
        cubicTo(
            b.x + (c.x - a.x) / 6,
            b.y + (c.y - a.y) / 6,
            c.x - (d.x - b.x) / 6,
            c.y - (d.y - b.y) / 6,
            c.x,
            c.y
        )
        a = b
        b = c
    }
}

fun DrawScope.roundStroke(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** A coloured line with a soft halo: three strokes of the same path. */
fun DrawScope.drawGlowing(path: Path, color: Color, width: Float) = drawGlowing(path, SolidColor(color), width)

fun DrawScope.drawGlowing(path: Path, brush: Brush, width: Float) {
    drawPath(path, brush, alpha = 0.09f, style = roundStroke(width * 5))
    drawPath(path, brush, alpha = 0.16f, style = roundStroke(width * 2.6f))
    drawPath(path, brush, style = roundStroke(width))
}
