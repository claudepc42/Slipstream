package org.schabi.newpipe.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.windtunnel.FlowField
import org.schabi.newpipe.windtunnel.LineMesh
import org.schabi.newpipe.windtunnel.LocalLook
import org.schabi.newpipe.windtunnel.Look
import org.schabi.newpipe.windtunnel.Obstacle
import org.schabi.newpipe.windtunnel.Parting
import org.schabi.newpipe.windtunnel.Streamlines
import org.schabi.newpipe.windtunnel.addStreamline
import org.schabi.newpipe.windtunnel.roundStroke

/**
 * What the current of the player runs around, in dp. It flows from left to right; the lines of the
 * timeline are the narrow band around [timelineY], which is dyed up to the current position.
 */
internal data class CurrentScene(
    val width: Float,
    val height: Float,
    val timelineY: Float,
    /** The clock and the buttons. Their line value is chosen here, [Obstacle.split] is ignored. */
    val still: List<Obstacle>,
    val bandLines: Int = BAND_LINES,
    /** How far the lines go on beyond both sides, for a timeline that does not fill the screen. */
    val bleed: Float = 0f
) {
    val band = FloatArray(bandLines) { timelineY + (it - (bandLines - 1) / 2f) * BAND_GAP }

    /** The lines above and below the timeline. */
    val plain: FloatArray = buildList {
        var y = 8f
        while (y < band.first() - 8f) {
            add(y)
            y += 11f
        }
        y = band.last() + 12f
        while (y < height - 2f) {
            add(y)
            y += 12.5f
        }
    }.toFloatArray()

    /** Half way between the two lines next to [y], so that none runs head-on into something. */
    fun betweenLines(y: Float): Float {
        val below = plain.indexOfFirst { it > y }
        return if (below > 0) (plain[below - 1] + plain[below]) / 2 else y
    }

    companion object {
        const val BAND_LINES = 16

        /** Full screen: without the three outermost lines on either side, to cover less of the video. */
        const val BAND_LINES_SLIM = 10
        const val BAND_GAP = 4.5f
    }
}

/**
 * The lines as they run while nothing moves, that is around the clock and the buttons.
 *
 * @param near the lines that notice the marker, first those of the timeline; null if they are straight
 * @param rest a finished picture of the other ones
 */
internal class StillCurrent(val scene: CurrentScene, val near: Streamlines?, val rest: ImageBitmap?) {
    companion object {
        /** Lines further than this from the timeline do not notice what moves there. */
        const val FAR = 100f

        /** Beyond what can be seen, so that the lines have already parted where they come into view. */
        const val RUN_UP = 48f
        private const val CELL = 3f

        private fun CurrentScene.isNear(value: Float) = value < timelineY + FAR

        fun nearValues(scene: CurrentScene) = scene.band + scene.plain.filter { scene.isNear(it) }

        /** Takes a moment; run it in the background. */
        fun of(scene: CurrentScene, density: Float, look: Look): StillCurrent {
            if (scene.still.isEmpty() && scene.plain.all { scene.isNear(it) }) return StillCurrent(scene, null, null)
            // the field lies on its side: it runs along the screen, with a run-up beyond both edges
            val lead = RUN_UP + scene.bleed
            val field = FlowField(scene.height, scene.width + 2 * lead, CELL)
            val still = scene.still.map { Obstacle(it.cy, it.cx + lead, it.halfHeight, it.halfWidth, it.corner, scene.betweenLines(it.cy)) }
            field.setObstacles(still, straight = scene.timelineY)
            field.solve()
            return StillCurrent(scene, field.streamlines(nearValues(scene), 1), scene.drawRest(field, lead, density, look))
        }

        private fun CurrentScene.drawRest(field: FlowField, lead: Float, density: Float, look: Look): ImageBitmap? {
            val far = plain.indices.filter { !isNear(plain[it]) }
            if (far.isEmpty()) return null
            val lines = field.streamlines(plain)
            val picture = ImageBitmap(ceil((width + 2 * bleed) * density).toInt().coerceAtLeast(1), ceil(height * density).toInt().coerceAtLeast(1))
            val size = Size(picture.width.toFloat(), picture.height.toFloat())
            CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(picture), size) {
                val stroke = roundStroke(1.dp.toPx())
                for (line in far) {
                    val path = Path().apply {
                        addStreamline(lines, line, lead - bleed - lines.step, lead + width + bleed + lines.step) { across, along ->
                            Offset((along - lead + bleed) * density, across * density)
                        }
                    }
                    drawPath(path, look.Milk, plainOpacity(line), stroke)
                }
            }
            picture.prepareToDraw()
            return picture
        }

        private val OPACITY = floatArrayOf(0.18f, 0.3f, 0.22f, 0.36f)

        /** @param line index in [CurrentScene.plain] */
        fun plainOpacity(line: Int) = OPACITY[line % OPACITY.size]
    }
}

/** The lines without anything moving in them, worked out in the background where that takes long. */
@Composable
internal fun rememberStillCurrent(scene: CurrentScene): StillCurrent? {
    val density = LocalDensity.current.density
    if (scene.still.isEmpty()) return remember(scene) { StillCurrent(scene, null, null) }
    var current by remember { mutableStateOf<StillCurrent?>(null) }
    val look = LocalLook.current
    LaunchedEffect(scene, density, look) { current = withContext(Dispatchers.Default) { StillCurrent.of(scene, density, look) } }
    return current
}

/**
 * Draws the timeline: lines that part around the bookmarks and the marker. All of it happens while
 * the frame is drawn, so the lines never lag behind the marker, however fast it is dragged along.
 */
internal class TimelineLines(private val look: Look) {
    /** The lines right of the marker. */
    private val notYet = look.Milk.copy(alpha = 0.42f)

    /** Those left of it. */
    private val dyes = listOf(look.Coral, look.Saffron, look.Coral, look.Rose, look.Saffron)

    private val mesh = LineMesh()
    private val parting = Parting()

    // where the lines are looked at, from left to right, and what they look like there
    private var count = 0
    private var xs = FloatArray(512)
    private var across = FloatArray(512)
    private var along = FloatArray(512)
    private var dyed = FloatArray(512)
    private var ready = FloatArray(512)
    private var ys = emptyArray<FloatArray>()

    /**
     * @param marks distances of the bookmarks from the left edge, in dp
     * @param head the same for the current position
     * @param loaded the same for the end of what has been loaded
     */
    fun draw(scope: DrawScope, current: StillCurrent, marks: List<Float>, head: Float, headRadius: Float, markRadius: Float = MARK_RADIUS, loaded: Float = Float.MAX_VALUE) {
        current.rest?.let { scope.drawImage(it, Offset(-current.scene.bleed * scope.density, 0f)) }
        shape(current, marks, head, headRadius, markRadius, loaded)
        paint(scope, current.scene, head)
    }

    /** Works out where the lines run. */
    private fun shape(current: StillCurrent, marks: List<Float>, head: Float, headRadius: Float, markRadius: Float, loaded: Float) {
        val scene = current.scene
        parting.clear()
        for (mark in marks) parting.add(mark, markRadius + 2.5f)
        parting.add(head, headRadius + 3f)

        count = 0
        var x = -scene.bleed - 2
        val end = scene.width + scene.bleed + 2
        while (true) {
            if (count == xs.size) grow()
            xs[count++] = x
            if (x >= end) break
            // closely where the lines are bent, and where the dye runs out
            val bent = parting.closeness(x) < 3.2f || (x > head - 10 && x < head + FADE + 4)
            x = min(x + if (bent) 2.5f else 6f, end)
        }

        val values = nearValues(scene)
        if (ys.size < values.size || (ys.isNotEmpty() && ys[0].size < xs.size)) ys = Array(values.size) { FloatArray(xs.size) }
        val edge = scene.band.last() - scene.timelineY
        val lead = StillCurrent.RUN_UP + scene.bleed
        for (i in 0 until count) {
            parting.moveTo(xs[i])
            dyed[i] = (1 - (xs[i] - head) / FADE).coerceIn(0f, 1f)
            ready[i] = 1 - 0.55f * ((xs[i] - loaded) / 12f).coerceIn(0f, 1f)
            for (line in values.indices) {
                val still = current.near?.at(line, xs[i] + lead) ?: values[line]
                val away = still - scene.timelineY
                ys[line][i] = still + (parting.part(away) - away) * noticing(away, edge, scene.timelineY)
            }
        }
    }

    /** How much a line gives way: fully within the band, and less and less further out. */
    private fun noticing(away: Float, edge: Float, above: Float): Float {
        val distance = abs(away)
        if (distance <= edge) return 1f
        // what is above the timeline ends at the video
        val end = if (away < 0) min(above, StillCurrent.FAR) else StillCurrent.FAR
        if (distance >= end) return 0f
        val t = (distance - edge) / (end - edge)
        return 1 - t * t * (3 - 2 * t)
    }

    private fun paint(scope: DrawScope, scene: CurrentScene, head: Float) {
        val density = scope.density
        mesh.clear()
        for (i in 0 until count) along[i] = xs[i] * density
        val lines = nearValues(scene).size
        for (line in scene.band.size until lines) {
            place(line, density)
            mesh.add(along, across, 0, count - 1, density, look.Milk.copy(alpha = StillCurrent.plainOpacity(line - scene.band.size)))
        }

        var ahead = 0
        while (ahead < count - 1 && xs[ahead + 1] < head - 8) ahead++
        var last = ahead
        while (last < count - 1 && dyed[last] > 0f) last++
        for (line in scene.band.indices) {
            place(line, density)
            mesh.add(along, across, ahead, count - 1, 1.1f * density, notYet, ready)
            // the slim band looks like the middle of the full one
            val color = dyes[(line + (CurrentScene.BAND_LINES - scene.band.size) / 2) % dyes.size]
            mesh.add(along, across, 0, last, 5f * density, color.copy(alpha = 0.14f), dyed)
            mesh.add(along, across, 0, last, 1.9f * density, color, dyed)
        }
        mesh.draw(scope)
    }

    private fun place(line: Int, density: Float) {
        val from = ys[line]
        for (i in 0 until count) across[i] = from[i] * density
    }

    private fun grow() {
        xs = xs.copyOf(count * 2)
        across = FloatArray(count * 2)
        along = FloatArray(count * 2)
        dyed = FloatArray(count * 2)
        ready = FloatArray(count * 2)
    }

    // the list of lines only changes with the scene
    private var valuesOf: CurrentScene? = null
    private var values = FloatArray(0)
    private fun nearValues(scene: CurrentScene): FloatArray {
        if (valuesOf !== scene) {
            values = StillCurrent.nearValues(scene)
            valuesOf = scene
        }
        return values
    }

    private companion object {
        /** How far the dye runs past the current position. */
        const val FADE = 42f
    }
}

/** Size of a bookmark on the timeline. */
internal const val MARK_RADIUS = 6.5f

/** Size of the dot where a chapter begins. */
internal const val CHAPTER_RADIUS = 2.2f
