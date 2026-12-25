package org.schabi.newpipe.windtunnel

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

/**
 * Something as wide as the page, above or below the pictures of a [FlowList]. The lines part around
 * everything in it that is marked with [partsTheFlow].
 */
@Immutable
class FlowBlock(val key: String, val content: @Composable () -> Unit)

/**
 * A scrolling page with streamlines running through it.
 *
 * @param entries the pictures; the list has to be a new one when something in it changes
 * @param footer empty space at the end, for what lies on top of the page there
 * @param gap distance of the lines where nothing is in their way. Pages full of text need fewer lines, as
 *     they all have to pass beside it.
 * @param center something in the middle of what the other blocks leave of the screen: a message on an
 *     empty page, or something that turns while the page loads
 * @param flowing keys of the entries whose [Threads] are visible
 * @param dyed whether four of the lines are coloured
 * @param onEnd called when the last entries come into view
 * @param entry draws one entry; see [FlowEntryRow]
 */
@Composable
fun FlowList(
    entries: List<FlowEntry>,
    modifier: Modifier = Modifier,
    look: FlowLook = FlowLook.WINDING,
    list: LazyListState = rememberFlowListState(),
    before: List<FlowBlock> = emptyList(),
    after: List<FlowBlock> = emptyList(),
    footer: Dp = 92.dp,
    gap: Float = Stream.LINE_GAP,
    center: FlowBlock? = null,
    flowing: Set<Any> = emptySet(),
    dyed: Boolean = true,
    onEnd: (() -> Unit)? = null,
    entry: @Composable (entry: FlowEntry, spot: Spot, rowTop: Float) -> Unit = { _, _, _ -> }
) = BoxWithConstraints(modifier.fillMaxSize().clearOfTheSides()) {
    val shapes = remember { mutableStateMapOf<String, BlockShape>() }
    val flow = rememberFlow(entries, look, before, after, center, shapes, maxWidth, maxHeight, footer, if (gap < SPARSE) gap else max(gap, maxWidth.value / SPARSE_LINES), dyed)
    val rows = flow?.page?.rows.orEmpty()
    val pictures = rows.filter { it.spots.isNotEmpty() }
    val first = rows.indexOfFirst { it.spots.isNotEmpty() }
    // the page may have been laid out for an earlier list
    val known = remember(flow, entries) { entries.associateBy { it.key } }

    // coming back to a page, its entries take a moment to be laid out; then it goes on where it was
    var place by rememberSaveable { mutableStateOf(listOf(0, 0)) }
    var isThere by remember { mutableStateOf(place == listOf(0, 0)) }
    val isReady = entries.isEmpty() || pictures.isNotEmpty()
    LaunchedEffect(isReady) {
        if (!isReady) return@LaunchedEffect
        if (!isThere) list.scrollToItem(place[0], place[1])
        isThere = true
        snapshotFlow { listOf(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset) }.collect { place = it }
    }

    // The list is taller than the screen. Rows get ready before they scroll into view, and stay
    // until the last bit of a picture that sticks out of its row is gone.
    LazyColumn(Modifier.reachBeyond(BEYOND).graphicsLayer { alpha = if (isThere) 1f else 0f }, list, PaddingValues(vertical = BEYOND)) {
        for (block in before) item(block.key, "block") { Block(block, flow, flowing) { shapes[block.key] = it } }
        itemsIndexed(pictures, { _, row -> row.key }, { _, _ -> "pictures" }) { index, row ->
            FlowSlice(flow, first + index, flowing, Modifier.height(flow?.heightOf(first + index) ?: 0.dp)) {
                val drawn = flow?.drawn?.get(first + index).orEmpty()
                row.spots.forEachIndexed { i, spot ->
                    val shown = drawn.getOrNull(i)?.let { known[it.key] ?: it }
                    if (shown != null) entry(shown, spot, row.top)
                }
            }
        }
        items(after, { it.key }, { "block" }) { block -> Block(block, flow, flowing) { shapes[block.key] = it } }
        if (rows.isNotEmpty()) {
            item(FlowArranger.FOOTER, "footer") {
                FlowSlice(flow, rows.size - 1, flowing, Modifier.height(flow?.heightOf(rows.size - 1) ?: 0.dp)) {}
            }
        }
    }

    if (center != null) {
        val density = LocalDensity.current.density
        val above = before.sumOf { (shapes[it.key]?.height ?: 0f).toDouble() }.toFloat()
        val reporter = remember(density) { BlockReporter(density) { shapes[center.key] = it } }
        val top = FlowArranger.centerTop(above, maxHeight.value, footer.value, shapes[center.key]?.height ?: 0f)
        Box(Modifier.align(Alignment.TopCenter).offset(y = top.dp).then(reporter.root())) {
            CompositionLocalProvider(LocalBlockReporter provides reporter) { center.content() }
        }
    }

    if (onEnd != null) {
        val reached by rememberUpdatedState(onEnd)
        LaunchedEffect(list) {
            snapshotFlow {
                val info = list.layoutInfo
                info.totalItemsCount to (info.visibleItemsInfo.lastOrNull()?.index ?: 0)
            }.collect { (all, last) -> if (last >= all - 4) reached() }
        }
    }
}

/** For [FlowList], which remembers by itself where it was. */
@Composable
fun rememberFlowListState(): LazyListState = remember { LazyListState() }

private val BEYOND = 280.dp

/** Makes the content [distance] taller at the top and at the bottom than the space it takes. */
private fun Modifier.reachBeyond(distance: Dp) = layout { measurable, constraints ->
    val extra = distance.roundToPx()
    val height = constraints.maxHeight + 2 * extra
    val content = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
    layout(content.width, constraints.maxHeight) { content.place(0, -extra) }
}

@Composable
private fun Block(block: FlowBlock, flow: Flow?, flowing: Set<Any>, onShape: (BlockShape) -> Unit) {
    val row = flow?.rowOf?.get(block.key)
    val report by rememberUpdatedState(onShape)
    val density = LocalDensity.current
    val reporter = remember(density) { BlockReporter(density.density) { report(it) } }
    FlowSlice(flow, row ?: -1, flowing, reporter.root()) {
        CompositionLocalProvider(LocalBlockReporter provides reporter) { block.content() }
    }
}

// ---------------------------------------------------------------------- the page and its lines

/** A laid out page with its lines, which are worked out piece by piece when they are needed. */
internal class Flow(val page: FlowPage, val drawn: Map<Int, List<FlowEntry>>, private val density: Float, val dyed: Boolean, private val scope: CoroutineScope, previous: Flow?) {
    val rowOf: Map<Any, Int> = page.rows.withIndex().associate { (index, row) -> row.key to index }
    private val solver = FlowSolver(page)
    private val solved = ConcurrentHashMap<Int, Deferred<PieceLines>>()

    // most pieces stay as they are when a list grows at its end
    private val signatures = IntArray(solver.pieces) { solver.signature(it) }

    init {
        previous?.let { old ->
            val known = old.solved.entries.associate { (piece, lines) -> old.signatures[piece] to lines }
            for (piece in signatures.indices) known[signatures[piece]]?.let { solved[piece] = it }
        }
    }

    private fun topPx(row: Int) = (page.rows[row].top * density).roundToInt()

    private fun heightPx(row: Int): Int {
        val it = page.rows[row]
        return ((it.top + it.height) * density).roundToInt() - topPx(row)
    }

    fun heightOf(row: Int): Dp = (heightPx(row) / density).dp

    /** Everything the picture of a row depends on. */
    fun sliceOf(row: Int): Slice {
        val piece = solver.pieceOf(row)
        val first = page.rows.indices.first { solver.pieceOf(it) == piece }
        return Slice(signatures[piece], topPx(row) - topPx(first), heightPx(row), (page.width * density).roundToInt())
    }

    suspend fun draw(row: Int, slice: Slice, flowing: Set<Any>): ImageBitmap {
        val piece = solver.pieceOf(row)
        val lines = solved.getOrPut(piece) { scope.async(Dispatchers.Default) { solver.solve(piece) } }.await()
        return withContext(Dispatchers.Default) { drawSlice(lines, page.stream, slice, density, flowing, dyed) }
    }

    data class Slice(val signature: Int, val topPx: Int, val heightPx: Int, val widthPx: Int)
}

/** Lays the page out off the main thread. The old page stays until the new one is ready. */
@Composable
private fun rememberFlow(
    entries: List<FlowEntry>,
    look: FlowLook,
    before: List<FlowBlock>,
    after: List<FlowBlock>,
    center: FlowBlock?,
    shapes: Map<String, BlockShape>,
    width: Dp,
    height: Dp,
    footer: Dp,
    gap: Float,
    dyed: Boolean
): Flow? {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val sizes = remember(density) { HashMap<Any, TextBox>() }
    var flow by remember { mutableStateOf<Flow?>(null) }

    // blocks say how high they are once they have been on the screen
    val above = before.map { it.key to shapes[it.key] }
    val below = after.map { it.key to shapes[it.key] }
    val middle = center?.let { shapes[it.key] }
    LaunchedEffect(entries, look, above, below, middle, width, height, density, footer, gap, dyed) {
        if (above.any { it.second == null }) return@LaunchedEffect
        val previous = flow
        flow = withContext(Dispatchers.Default) {
            val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr, 0)
            val arranger = FlowArranger(width.value, Stream(0f, width.value, gap))
            for ((key, shape) in above) arranger.block(key, shape!!.height, shape.obstacles)
            arranger.pictures(entries, look, { it.key }, { it.threads }) { entry, room, big ->
                sizes.getOrPut(listOf(entry.words, room, big)) { measurer.measureEntry(entry, room, big, look == FlowLook.GRID, density) }
            }
            for ((key, shape) in below) arranger.block(key, shape?.height ?: 0f, shape?.obstacles.orEmpty())
            val page = arranger.finish(height.value, footer.value, middle)

            // which entries each row shows
            val drawn = HashMap<Int, List<FlowEntry>>()
            var next = 0
            page.rows.forEachIndexed { index, row ->
                if (row.spots.isNotEmpty()) {
                    drawn[index] = entries.subList(next, next + row.spots.size)
                    next += row.spots.size
                }
            }
            Flow(page, drawn, density.density, dyed, scope, previous)
        }
    }
    return flow
}

/**
 * Draws a stretch of the lines into a picture. Takes a few milliseconds, so it runs in the
 * background; scrolling then only has to move pictures.
 */
private fun drawSlice(piece: PieceLines, stream: Stream, slice: Flow.Slice, scale: Float, flowing: Set<Any>, dyed: Boolean): ImageBitmap {
    val picture = ImageBitmap(slice.widthPx.coerceAtLeast(1), slice.heightPx.coerceAtLeast(1))
    val size = Size(picture.width.toFloat(), picture.height.toFloat())
    val topPx = piece.start * scale + slice.topPx
    val from = topPx / scale - 8f
    val to = (topPx + slice.heightPx) / scale + 8f
    val left = stream.left * scale

    val plain = Array(LINE_OPACITY.size) { Path() }
    val coloured = ArrayList<Pair<Path, Color>>()
    val count = piece.lines.xs.size
    val dyes = if (dyed) dyesFor(count) else emptyMap()
    for (line in 0 until count) {
        val dye = dyes[line]
        val path = if (dye == null) plain[line % plain.size] else Path().also { coloured += it to dye }
        path.addStreamline(piece.lines, line, from, to) { across, along -> Offset(left + across * scale, along * scale - topPx) }
    }
    for (bundle in piece.threads) {
        if (bundle.key !in flowing) continue
        val step = bundle.lines.step
        bundle.lines.xs.forEachIndexed { thread, xs ->
            val first = (from / step).toInt().coerceAtLeast(0)
            val last = (to / step).toInt().coerceAtMost(xs.size - 1)
            if (first >= last) return@forEachIndexed
            val path = Path()
            path.addCurve(first, last, 0, xs.size - 1) { Offset(left + xs[it] * scale, it * step * scale - topPx) }
            coloured += path to WindTunnel.Threads[thread % WindTunnel.Threads.size]
        }
    }

    CanvasDrawScope().draw(Density(scale), LayoutDirection.Ltr, Canvas(picture), size) {
        val thin = roundStroke(1.dp.toPx())
        plain.forEachIndexed { i, path -> drawPath(path, WindTunnel.Milk, LINE_OPACITY[i], thin) }
        coloured.forEach { (path, color) -> drawGlowing(path, color, 1.5.dp.toPx()) }
    }
    picture.prepareToDraw()
    return picture
}

/** One row of the page with its part of the streamlines behind it. */
@Composable
private fun FlowSlice(flow: Flow?, row: Int, flowing: Set<Any>, modifier: Modifier, content: @Composable () -> Unit) {
    val usable = flow != null && row in flow.page.rows.indices
    val slice = if (usable) remember(flow, row) { flow!!.sliceOf(row) } else null
    val picture by produceState<ImageBitmap?>(null, slice, flowing, flow?.dyed) {
        if (slice != null) value = flow!!.draw(row, slice, flowing)
    }
    val shown by animateFloatAsState(if (picture != null) 1f else 0f, tween(450), label = "lines")
    Box(Modifier.fillMaxWidth().then(modifier).drawBehind { picture?.let { drawImage(it, alpha = shown) } }, Alignment.TopStart) {
        content()
    }
}
