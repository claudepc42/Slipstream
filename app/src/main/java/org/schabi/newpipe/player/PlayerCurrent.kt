package org.schabi.newpipe.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.schabi.newpipe.windtunnel.FlowField
import org.schabi.newpipe.windtunnel.Obstacle
import org.schabi.newpipe.windtunnel.Streamlines
import org.schabi.newpipe.windtunnel.WindTunnel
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
    /** Distances of the bookmarks from the left edge. */
    val marks: List<Float>,
    val headRadius: Float,
    /** The clock and the buttons. Their line value is chosen here, [Obstacle.split] is ignored. */
    val still: List<Obstacle>,
    /** How far the lines go on beyond both sides, for a timeline that does not fill the screen. */
    val bleed: Float = 0f
) {
    val band = FloatArray(BAND_LINES) { timelineY + (it - (BAND_LINES - 1) / 2f) * BAND_GAP }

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

    // compared by what they are made from
    override fun equals(other: Any?) = other is CurrentScene && width == other.width && height == other.height &&
        timelineY == other.timelineY && marks == other.marks && headRadius == other.headRadius && still == other.still && bleed == other.bleed

    override fun hashCode() = 31 * (31 * width.hashCode() + height.hashCode()) + marks.hashCode()

    private companion object {
        const val BAND_LINES = 16
        const val BAND_GAP = 4.5f
    }
}

/** The finished pictures of the lines. */
internal class CurrentPicture {
    /** The timeline and what is close to it; redrawn whenever the position moves. */
    var timeline: ImageBitmap? by mutableStateOf(null, neverEqualPolicy())

    /** The lines further down, which hardly notice. */
    var rest: ImageBitmap? by mutableStateOf(null)
}

/**
 * Keeps the lines up to date in the background while [head], the distance of the current position
 * from the left edge, moves.
 */
@Composable
internal fun rememberCurrent(scene: CurrentScene, head: () -> Float): CurrentPicture {
    val picture = remember { CurrentPicture() }
    val density = LocalDensity.current.density
    // Pictures are handed over on the main thread. There, a calculation for an earlier scene is known
    // to be cancelled, so it cannot replace a newer picture when it finishes late.
    LaunchedEffect(scene, density) {
        val current = PlayerCurrent(scene, density)
        val at = head()
        val rest = withContext(Dispatchers.Default) {
            current.moveTo(at, 260)
            current.drawRest()
        }
        picture.rest = rest
        snapshotFlow(head).collectLatest { position ->
            picture.timeline = withContext(Dispatchers.Default) {
                current.moveTo(position, 36)
                current.drawTimeline()
            }
            // let the lines settle once the position rests
            picture.timeline = withContext(Dispatchers.Default) {
                repeat(4) {
                    current.moveTo(position, 50)
                    yield()
                }
                current.drawTimeline()
            }
        }
    }
    return picture
}

/** Solves and draws the lines of one [CurrentScene]. Not safe to use from two threads at once. */
private class PlayerCurrent(private val scene: CurrentScene, private val density: Float) {
    // the field lies on its side: it runs along the screen, with a run-up beyond both edges
    private val lead = RUN_UP + scene.bleed
    private val field = FlowField(scene.height, scene.width + 2 * lead, CELL)
    private val still = scene.still.map { turn(it, scene.betweenLines(it.cy)) }
    private var head = 0f

    // a frame may still be on its way to the screen while the next one is drawn
    private val frames = arrayOfNulls<ImageBitmap>(3)
    private var frame = 0

    /** Lines above this value belong to the timeline picture. */
    private val nearLimit = scene.timelineY + 86f

    private fun turn(o: Obstacle, split: Float) = Obstacle(o.cy, o.cx + lead, o.halfHeight, o.halfWidth, o.corner, split)

    fun moveTo(position: Float, iterations: Int) {
        head = position
        field.setObstacles(
            still +
                scene.marks.map { Obstacle.circle(scene.timelineY, it + lead, MARK_RADIUS + 2.5f, scene.timelineY) } +
                Obstacle.circle(scene.timelineY, position + lead, scene.headRadius + 3f, scene.timelineY)
        )
        field.relax(iterations)
    }

    fun drawTimeline(): ImageBitmap {
        val picture = frames[frame] ?: newPicture(nearLimit + 40f).also { frames[frame] = it }
        frame = (frame + 1) % frames.size
        picture.asAndroidBitmap().eraseColor(0)
        draw(picture) {
            drawPlain(true)
            drawBand()
        }
        return picture
    }

    fun drawRest(): ImageBitmap? {
        if (scene.plain.none { it >= nearLimit }) return null
        val picture = newPicture(scene.height)
        draw(picture) { drawPlain(false) }
        picture.prepareToDraw()
        return picture
    }

    private fun newPicture(height: Float) = ImageBitmap(
        ceil((scene.width + 2 * scene.bleed) * density).toInt().coerceAtLeast(1),
        ceil(min(height, scene.height) * density).toInt().coerceAtLeast(1)
    )

    private fun draw(picture: ImageBitmap, block: DrawScope.() -> Unit) = CanvasDrawScope().draw(
        Density(density),
        LayoutDirection.Ltr,
        Canvas(picture),
        Size(picture.width.toFloat(), picture.height.toFloat()),
        block
    )

    private fun DrawScope.drawPlain(near: Boolean) {
        val lines = field.streamlines(scene.plain)
        val stroke = roundStroke(1.dp.toPx())
        for (line in scene.plain.indices) {
            if ((scene.plain[line] < nearLimit) != near) continue
            drawPath(stretch(lines, line, -scene.bleed, scene.width + scene.bleed), WindTunnel.Milk, OPACITY[line % OPACITY.size], stroke)
        }
    }

    private fun DrawScope.drawBand() {
        val lines = field.streamlines(scene.band)
        val fadeEnd = head + FADE
        for (line in scene.band.indices) {
            val ahead = stretch(lines, line, head - 8f, scene.width + scene.bleed)
            drawPath(ahead, WindTunnel.Milk, 0.42f, roundStroke(1.1.dp.toPx()))
            val color = DYE[line % DYE.size]
            val dye = Brush.horizontalGradient(listOf(color, color.copy(alpha = 0f)), (head + scene.bleed) * density, (fadeEnd + scene.bleed) * density)
            val passed = stretch(lines, line, -scene.bleed, fadeEnd + 2f)
            drawPath(passed, dye, 0.14f, roundStroke(5.dp.toPx()))
            drawPath(passed, dye, 1f, roundStroke(1.9.dp.toPx()))
        }
    }

    private fun stretch(lines: Streamlines, line: Int, from: Float, to: Float) = Path().apply {
        addStreamline(lines, line, from + lead - lines.step, to + lead + lines.step) { across, along ->
            Offset((along - lead + scene.bleed) * density, across * density)
        }
    }

    private companion object {
        const val CELL = 3f

        /** Beyond what can be seen, so that the lines have already parted where they come into view. */
        const val RUN_UP = 48f

        /** How far the dye runs past the current position. */
        const val FADE = 42f
        val OPACITY = floatArrayOf(0.18f, 0.3f, 0.22f, 0.36f)
        val DYE: List<Color> = listOf(WindTunnel.Coral, WindTunnel.Saffron, WindTunnel.Coral, WindTunnel.Rose, WindTunnel.Saffron)
    }
}

/** Size of a bookmark on the timeline. */
internal const val MARK_RADIUS = 6.5f
