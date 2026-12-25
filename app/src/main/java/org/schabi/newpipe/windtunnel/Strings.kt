package org.schabi.newpipe.windtunnel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/*
 * A bundle of lines at the left of a page, with round things on it like beads. Unlike the lines of a
 * [FlowList] these do not depend on what is on the page. That suits lists that are being sorted, and
 * pages that have to work whatever happens.
 */

/** Middle of the bundle. */
private val STRINGS_AT = 48.dp

private const val STRINGS = 9

/** Draws all of them; [shape] puts one of them into a path, and gets its number, its distance from the left edge, and the scale. */
private fun DrawScope.strings(shape: Path.(number: Int, x: Float, size: Size, dp: Float) -> Unit) {
    val dp = 1.dp.toPx()
    for (number in 0 until STRINGS) {
        val path = Path().apply { shape(number, STRINGS_AT.toPx() + (number - STRINGS / 2) * 3 * dp, size, dp) }
        // every other one is a plain line
        val color = when (number) {
            1 -> WindTunnel.Mint
            3 -> WindTunnel.Coral
            5 -> WindTunnel.Saffron
            7 -> WindTunnel.Rose
            else -> null
        }
        drawPath(path, color ?: WindTunnel.Milk, if (color == null) 0.3f else 0.9f, Stroke(if (color == null) dp else 1.5f * dp, cap = StrokeCap.Round))
    }
}

/** Lets them run down behind something that is as wide as the page. */
fun Modifier.stringsPassing() = drawBehind {
    strings { _, x, size, _ ->
        moveTo(x, 0f)
        lineTo(x, size.height)
    }
}

/** They come in from the right side of the page, in one bend. */
@Composable
fun StringsArriving() = Spacer(
    Modifier.fillMaxWidth().height(58.dp).drawBehind {
        strings { number, x, size, dp ->
            val bend = (STRINGS - 1 - number) * 3 * dp + 14 * dp
            val level = size.height - bend
            moveTo(size.width + 20 * dp, level - 6 * dp + (number - STRINGS / 2) * 5 * dp)
            cubicTo(size.width * 0.7f, level + (number - STRINGS / 2) * 4 * dp, size.width * 0.45f, level, x + bend, level)
            quadraticTo(x, level, x, size.height)
        }
    }
)

/** They spread on their way down to the end of the page, which may be far below this element. */
fun Modifier.stringsLeaving() = drawBehind {
    strings { number, x, size, dp ->
        val end = size.width * (0.02f + 0.085f * number)
        moveTo(x, 0f)
        cubicTo(x, 130 * dp, end, 130 * dp, end, 330 * dp)
        lineTo(end, 3000 * dp)
    }
}

/** A sign on the strings, with a title and more beside it. */
@Composable
fun StringSection(sign: ImageVector, title: String, content: @Composable ColumnScope.() -> Unit) = Row(Modifier.fillMaxWidth().stringsPassing().padding(bottom = 26.dp)) {
    Box(Modifier.padding(start = 28.dp).size(40.dp)) { Sign(sign) }
    Column(Modifier.padding(start = STATION_WORDS - 68.dp, end = 17.dp).widthIn(max = 620.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Box(Modifier.height(40.dp), Alignment.CenterStart) { Text(title, Modifier.semantics { heading() }, WindTunnel.Saffron, style = WindTunnel.LabelStrong) }
        content()
    }
}
