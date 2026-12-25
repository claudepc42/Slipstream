package org.schabi.newpipe.windtunnel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Collects what is marked with [partsTheFlow] while a part of a page is laid out. */
internal class BlockReporter(private val density: Float, private val onShape: (BlockShape) -> Unit) {
    private var root: LayoutCoordinates? = null
    private val parts = LinkedHashMap<Any, Obstacle>()
    private var last: BlockShape? = null

    /** Belongs on the element that all positions are measured from. */
    fun root(): Modifier = Modifier.onPlaced {
        root = it
        publish()
    }

    /** @param split where the lines part, depending on the middle of the element and the width of the page */
    fun put(id: Any, part: LayoutCoordinates, corner: Float, side: Float, above: Float, split: (Float, Float) -> Float) {
        val from = root?.takeIf { it.isAttached } ?: return
        val box = from.localBoundingBoxOf(part, clipBounds = false)
        val cx = box.center.x / density
        val obstacle = Obstacle(cx, box.center.y / density, box.width / density / 2 + side, box.height / density / 2 + above, corner, split(cx, from.size.width / density))
        if (parts.put(id, obstacle) != obstacle) publish()
    }

    /** Is noticed with the next change: a page that goes away as a whole does not need new lines. */
    fun remove(id: Any) {
        parts.remove(id)
    }

    private fun publish() {
        val size = root?.size ?: return
        val shape = BlockShape(size.width / density, size.height / density, parts.values.toList())
        if (shape == last) return
        last = shape
        onShape(shape)
    }
}

internal val LocalBlockReporter = compositionLocalOf<BlockReporter?> { null }

/** For [partsTheFlow]: as round as it can be. */
val ROUND = 10_000.dp

/** For [partsTheFlow]: for what reaches to the right edge of the page. */
val LEFT_ONLY = 10_000.dp

/**
 * Lets the streamlines behind it part around this element.
 *
 * @param corner how round the corners of the gap in the lines are
 * @param side distance of the lines on the left and on the right
 * @param above the same at the top and at the bottom
 * @param shift moves the place where the lines part, to send more of them to one side
 * @param at puts that place at a fixed distance from the left edge of the page instead;
 *     [LEFT_ONLY] sends all lines past the left side
 * @param share lets this part of all lines pass on the left, wherever the element is
 */
fun Modifier.partsTheFlow(corner: Dp = 14.dp, side: Dp = 12.dp, above: Dp = 8.dp, shift: Dp = 0.dp, at: Dp = Dp.Unspecified, share: Float = Float.NaN): Modifier = this then PartsElement(corner, side, above, shift, at, share)

private data class PartsElement(val corner: Dp, val side: Dp, val above: Dp, val shift: Dp, val at: Dp, val share: Float) : ModifierNodeElement<PartsNode>() {
    override fun create() = PartsNode(this)
    override fun update(node: PartsNode) {
        node.element = this
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "partsTheFlow"
    }
}

private class PartsNode(var element: PartsElement) : Modifier.Node(), LayoutAwareModifierNode, CompositionLocalConsumerModifierNode {
    private var reporter: BlockReporter? = null

    override fun onPlaced(coordinates: LayoutCoordinates) {
        val current = currentValueOf(LocalBlockReporter)
        if (current !== reporter) reporter?.remove(this)
        reporter = current
        current?.put(this, coordinates, element.corner.value, element.side.value, element.above.value) { center, width ->
            when {
                !element.share.isNaN() -> element.share * width
                element.at.isSpecified -> element.at.value
                else -> center + element.shift.value
            }
        }
    }

    override fun onDetach() {
        reporter?.remove(this)
        reporter = null
    }
}

/**
 * A page that fits on the screen, with streamlines running down behind it. They part around whatever
 * is marked with [partsTheFlow]. For pages that scroll there is [FlowList].
 *
 * @param gap distance of the lines
 * @param dyed whether four of them are coloured
 * @param sideways whether they run from left to right
 */
@Composable
fun FlowSurface(
    modifier: Modifier = Modifier,
    gap: Dp = Stream.LINE_GAP.dp,
    dyed: Boolean = true,
    sideways: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current.density
    val look = LocalLook.current
    var shape by remember { mutableStateOf<BlockShape?>(null) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    val reporter = remember(density) { BlockReporter(density) { shape = it } }
    LaunchedEffect(shape, gap, dyed, sideways) {
        val now = shape ?: return@LaunchedEffect
        picture = withContext(Dispatchers.Default) { now.drawLines(density, gap.value, dyed, sideways, look) }
    }
    Box(modifier.then(reporter.root()).drawBehind { picture?.let { drawImage(it) } }) {
        CompositionLocalProvider(LocalBlockReporter provides reporter) { content() }
    }
}

private fun BlockShape.drawLines(density: Float, gap: Float, dyed: Boolean, sideways: Boolean, look: Look): ImageBitmap? {
    if (width < 1 || height < 1) return null
    val across = if (sideways) height else width
    val along = if (sideways) width else height
    val stream = Stream(0f, across, gap)
    val field = FlowField(across, along + 2 * RUN_UP)
    field.setObstacles(
        obstacles.map {
            if (sideways) {
                Obstacle(it.cy, it.cx + RUN_UP, it.halfHeight, it.halfWidth, it.corner, stream.betweenLines(it.cy))
            } else {
                it.copy(cy = it.cy + RUN_UP, split = stream.betweenLines(it.split))
            }
        }
    )
    field.solve()
    val lines = field.streamlines(stream.seeds())
    val picture = ImageBitmap(max((width * density).roundToInt(), 1), max((height * density).roundToInt(), 1))
    val size = Size(picture.width.toFloat(), picture.height.toFloat())
    CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(picture), size) {
        val thin = roundStroke(1.dp.toPx())
        val dyes = if (dyed) dyesFor(lines.xs.size, look) else emptyMap()
        for (line in lines.xs.indices) {
            val path = Path()
            path.addStreamline(lines, line, RUN_UP - lines.step, RUN_UP + along + lines.step) { a, l ->
                if (sideways) Offset((l - RUN_UP) * density, a * density) else Offset(a * density, (l - RUN_UP) * density)
            }
            val dye = dyes[line]
            if (dye != null) drawGlowing(path, dye, 1.5.dp.toPx()) else drawPath(path, look.Milk, LINE_OPACITY[line % LINE_OPACITY.size], thin)
        }
    }
    picture.prepareToDraw()
    return picture
}

/** Beyond what can be seen, so that the lines have already parted where they come into view. */
private const val RUN_UP = 60f
