package org.schabi.newpipe.windtunnel

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * Geometry of a flowing page, in dp and without any Android classes. Round pictures alternate
 * between the two sides with their words opposite, blocks take the full width, and the streamlines
 * run through all of it unbroken while the page scrolls.
 */

/**
 * Size of the words beside a picture: the widest line and the total height. [titleScale] is below 1
 * where the title has to be smaller than usual to keep a long word in one piece.
 */
data class TextBox(val width: Float, val height: Float, val titleScale: Float = 1f)

/** Where a round picture and its words sit, measured from the top left corner of the page. */
data class Spot(
    val big: Boolean,
    val circleX: Float,
    val circleY: Float,
    val radius: Float,
    val textX: Float,
    val textTop: Float,
    /** Room for the words; [text] is what they really take. */
    val textRoom: Float,
    val text: TextBox,
    /** The words are centred below the picture instead of beside it. */
    val below: Boolean = false
) {
    val textOnRight: Boolean get() = !below && textX > circleX
}

/** The water: the strip of the page the lines run in, and how close they are. */
data class Stream(val left: Float, val width: Float, val gap: Float = LINE_GAP) {
    val lineCount: Int get() = ((width - 2 * FIRST_LINE) / gap).toInt() + 1

    fun seeds() = FloatArray(lineCount) { FIRST_LINE + it * gap }

    /**
     * Half way between two lines, so that none runs head-on into an obstacle. Values on or beyond the
     * edges stay there: then all lines pass on the other side.
     */
    fun betweenLines(value: Float): Float {
        if (value <= left) return 0f
        if (value >= left + width) return width
        val inside = (value - left).coerceIn(FIRST_LINE + gap, max(width - FIRST_LINE - gap, FIRST_LINE + gap))
        val index = floor((inside - FIRST_LINE) / gap)
        return FIRST_LINE + (index + 0.5f) * gap
    }

    companion object {
        const val FIRST_LINE = 4f
        const val LINE_GAP = 7.2f
    }
}

/** Lines that come down the page and close in on a picture, one per download connection. */
data class Threads(val key: Any, val count: Int, val x: Float, val end: Float, val value: Float)

/**
 * A stretch of the page as wide as the page. Pictures may stick out of theirs a little.
 *
 * @param obstacles in page coordinates; their line values are relative to the [Stream]
 * @param spots one for every picture in this stretch, in the order they were given
 */
data class FlowRow(
    val key: Any,
    val top: Float,
    val height: Float,
    val obstacles: List<Obstacle>,
    val spots: List<Spot> = emptyList(),
    val threads: List<Threads> = emptyList()
)

/** Size of a part of a page, and what the lines go around in it. All in dp, from its top left corner. */
data class BlockShape(val width: Float, val height: Float, val obstacles: List<Obstacle>)

class FlowPage(val width: Float, val height: Float, val stream: Stream, val rows: List<FlowRow>)

/** How pictures are laid out. */
enum class FlowLook {
    /** From side to side, the first one large. */
    WINDING,

    /** The same, all of one kind. For lists that follow a large picture. */
    WINDING_EVEN,

    /** Large ones only. */
    LARGE,

    /** Next to each other, with the words below. */
    GRID
}

/**
 * Puts a page together from top to bottom.
 *
 * Rows are pushed together until a picture or some words reach what is above them, so pictures sit
 * beside each other.
 */
class FlowArranger(private val width: Float, private val stream: Stream = Stream(0f, width)) {
    private val rows = ArrayList<FlowRow>()
    private var end = 0f

    /** On wide screens the content stays in a column of this width; the lines fill the rest. */
    val column = min(width, MAX_COLUMN)
    val left = (width - column) / 2

    /**
     * Something as wide as the page.
     *
     * @param obstacles measured from the top left corner of the block; their line value is ignored
     *     and chosen here, [Obstacle.split] says where on the page they part the lines
     */
    fun block(key: Any, height: Float, obstacles: List<Obstacle> = emptyList()) {
        rows += FlowRow(key, end, height, obstacles.map { it.copy(cy = it.cy + end, split = stream.betweenLines(it.split)) })
        end += height
    }

    /**
     * @param measure size of the words when they may take the given width; the flag says whether
     *     they belong to a large picture
     * @param threads number of download connections, or 0
     */
    fun <T> pictures(items: List<T>, look: FlowLook, key: (T) -> Any, threads: (T) -> Int = { 0 }, measure: (item: T, room: Float, big: Boolean) -> TextBox) {
        if (items.isEmpty()) return
        if (look == FlowLook.GRID) grid(items, key, measure) else winding(items, look, key, threads, measure)
    }

    private fun <T> winding(items: List<T>, look: FlowLook, key: (T) -> Any, threads: (T) -> Int, measure: (T, Float, Boolean) -> TextBox) {
        val scale = (column / 360f).coerceIn(0.85f, 1.2f)
        val start = end

        // lowest points so far of the words and the picture
        var textEnd = start - TEXT_TO_NEXT_PICTURE + CIRCLE_MARGIN + 2f
        var pictureEnd = start - PICTURE_TO_NEXT_TEXT + TEXT_MARGIN_VERTICAL + 2f
        val spots = items.mapIndexed { index, item ->
            val big = look == FlowLook.LARGE || (look == FlowLook.WINDING && index == 0)
            val style = (if (look == FlowLook.WINDING) (index - 1).coerceAtLeast(0) else index) % RADII.size
            val radius = (if (big) HERO_RADIUS else RADII[style]) * scale
            val margin = if (big) 14f else MARGINS[style]
            val pictureOnRight = if (look == FlowLook.WINDING_EVEN) index % 2 == 1 else index % 2 == 0

            val circleX = if (pictureOnRight) left + column - margin - radius else left + margin + radius
            val textX = if (pictureOnRight) left + (if (big) 22f else 24f) else circleX + radius + PICTURE_TO_TEXT
            val room = if (pictureOnRight) circleX - radius - PICTURE_TO_TEXT - textX else left + column - 20f - textX
            val text = measure(item, room, big)

            val center = max(textEnd + TEXT_TO_NEXT_PICTURE + radius, pictureEnd + PICTURE_TO_NEXT_TEXT + text.height / 2)
            textEnd = center + text.height / 2
            pictureEnd = center + radius
            Spot(big, circleX, center, radius, textX, center - text.height / 2, room, text)
        }

        // a row reaches from half way to the row above to half way to the row below
        var top = start
        spots.forEachIndexed { index, spot ->
            val next = spots.getOrNull(index + 1)
            val bottom = if (next != null) (spot.lowerEdge + next.upperEdge) / 2 else spot.lowerEdge
            val item = items[index]
            val count = threads(item).coerceAtMost(MAX_THREADS)
            val bundle = if (count > 0) listOf(Threads(key(item), count, spot.circleX, spot.circleY - spot.radius - 4f, circleSplit(spot))) else emptyList()
            rows += FlowRow(key(item), top, bottom - top, obstaclesOf(spot), listOf(spot), bundle)
            top = bottom
        }
        end = top
    }

    private fun obstaclesOf(spot: Spot): List<Obstacle> {
        val circle = Obstacle.circle(spot.circleX, spot.circleY, spot.radius + CIRCLE_MARGIN, circleSplit(spot))
        // hug the words, but stay clear of the picture beside them
        val left = spot.textX - if (spot.textOnRight) TEXT_MARGIN_INNER else TEXT_MARGIN_OUTER
        val right = spot.textX + spot.text.width + if (spot.textOnRight) TEXT_MARGIN_OUTER else TEXT_MARGIN_INNER
        val words = Obstacle(
            cx = (left + right) / 2,
            cy = spot.circleY,
            halfWidth = (right - left) / 2,
            halfHeight = spot.text.height / 2 + TEXT_MARGIN_VERTICAL,
            corner = TEXT_CORNER,
            split = stream.betweenLines((left + right) / 2 + if (spot.textOnRight) 7f else -45f)
        )
        return listOf(circle, words)
    }

    /** The line value a picture sits on. More lines squeeze between picture and words than outside. */
    private fun circleSplit(spot: Spot) = stream.betweenLines(spot.circleX + if (spot.textOnRight) -5f else 14f)

    private fun <T> grid(items: List<T>, key: (T) -> Any, measure: (T, Float, Boolean) -> TextBox) {
        val columns = max((width / GRID_CELL).toInt(), 2)
        val cell = (width - 2 * GRID_SIDE) / columns
        val radius = min(cell / 2 - 14f, GRID_RADIUS)
        for (line in items.chunked(columns)) {
            val top = end + GRID_GAP / 2
            val spots = line.mapIndexed { index, item ->
                val x = GRID_SIDE + cell * (index + 0.5f)
                val room = cell - 20f
                val text = measure(item, room, false)
                Spot(false, x, top + radius + CIRCLE_MARGIN, radius, x - room / 2, top + 2 * (radius + CIRCLE_MARGIN) + 5f, room, text, below = true)
            }
            val height = spots.maxOf { it.textTop + it.text.height } + GRID_GAP / 2 + TEXT_MARGIN_VERTICAL - end
            val obstacles = spots.flatMap { spot ->
                val value = stream.betweenLines(spot.circleX)
                val reach = max(spot.text.width / 2 + 10f, 24f)
                listOf(
                    Obstacle.circle(spot.circleX, spot.circleY, radius + CIRCLE_MARGIN, value),
                    Obstacle(spot.circleX, spot.textTop + spot.text.height / 2, reach, spot.text.height / 2 + TEXT_MARGIN_VERTICAL, TEXT_CORNER, value)
                )
            }
            rows += FlowRow(line.map(key), end, height, obstacles, spots)
            end += height
        }
    }

    /**
     * @param footer empty space at the end, for what lies on top of the page there
     * @param center something in the middle of what is left of the page, see [centerTop]
     */
    fun finish(minHeight: Float, footer: Float, center: BlockShape? = null): FlowPage {
        val height = max(end + footer, minHeight)
        val inTheMiddle = center?.let {
            val x = (width - it.width) / 2
            val y = centerTop(end, minHeight, footer, it.height)
            it.obstacles.map { o -> o.copy(cx = o.cx + x, cy = o.cy + y, split = stream.betweenLines(o.split + x)) }
        }
        rows += FlowRow(FOOTER, end, height - end, inTheMiddle.orEmpty())
        return FlowPage(width, height, stream, rows.toList())
    }

    private val Spot.upperEdge get() = circleY - max(radius + CIRCLE_MARGIN, text.height / 2 + TEXT_MARGIN_VERTICAL)
    private val Spot.lowerEdge get() = circleY + max(radius + CIRCLE_MARGIN, text.height / 2 + TEXT_MARGIN_VERTICAL)

    companion object {
        /** Key of the empty row at the end. */
        const val FOOTER = "footer"

        /** Where something [size] high has to begin to sit in the middle between [from] and the footer. */
        fun centerTop(from: Float, pageHeight: Float, footer: Float, size: Float) = max(from + (pageHeight - footer - from - size) / 2, from)

        private const val CIRCLE_MARGIN = 5f
        private const val TEXT_MARGIN_OUTER = 13f
        private const val TEXT_MARGIN_INNER = 11f
        private const val TEXT_MARGIN_VERTICAL = 9f
        private const val TEXT_CORNER = 14f

        /** From a picture to its words: both margins and open water for the lines in between. */
        private const val PICTURE_TO_TEXT = CIRCLE_MARGIN + 8f + TEXT_MARGIN_INNER

        /** From the words of one row to the picture below them, and from a picture to the words below it. */
        private const val TEXT_TO_NEXT_PICTURE = 22f
        private const val PICTURE_TO_NEXT_TEXT = 18f

        private const val MAX_THREADS = 8
        private const val MAX_COLUMN = 460f

        private const val HERO_RADIUS = 92f
        private val RADII = floatArrayOf(63f, 54f, 46f, 60f, 50f, 44f)
        private val MARGINS = floatArrayOf(23f, 16f, 22f, 18f, 26f, 20f)

        private const val GRID_CELL = 168f
        private const val GRID_SIDE = 10f
        private const val GRID_RADIUS = 74f
        private const val GRID_GAP = 20f
    }
}

/**
 * Works out the streamlines of a page, a few rows at a time. Every piece looks far enough beyond its
 * own ends that the lines meet where two pieces touch, so long pages cost no more than short ones.
 */
class FlowSolver(private val page: FlowPage) {
    private val pieceOf = IntArray(page.rows.size)
    private val firstRows = ArrayList<Int>()

    init {
        var reached = Float.NEGATIVE_INFINITY
        page.rows.forEachIndexed { index, row ->
            if (firstRows.isEmpty() || row.top - reached >= PIECE) {
                firstRows += index
                reached = row.top
            }
            pieceOf[index] = firstRows.size - 1
        }
    }

    val pieces: Int get() = firstRows.size

    fun pieceOf(row: Int): Int = pieceOf[row]

    private fun top(piece: Int) = page.rows[firstRows[piece]].top
    private fun bottom(piece: Int) = if (piece + 1 < firstRows.size) top(piece + 1) else page.height
    private val overlap = max(OVERLAP, page.stream.width * 1.4f)

    // on the same grid for all pieces, so that they agree about the shape of what they both see
    private fun from(piece: Int) = floor(max(top(piece) - overlap, 0f) / GRID) * GRID
    private fun to(piece: Int) = min(bottom(piece) + overlap, page.height)

    private fun obstacles(piece: Int): List<Obstacle> {
        val from = from(piece)
        val to = to(piece)
        val result = ArrayList<Obstacle>()
        for (row in page.rows) {
            // pictures stick out of their rows a little
            if (row.top + row.height < from - 200f) continue
            if (row.top > to + 200f) break
            for (o in row.obstacles) if (o.cy + o.halfHeight > from && o.cy - o.halfHeight < to) result += o
        }
        return result
    }

    private fun threads(piece: Int) = page.rows.asSequence().flatMap { it.threads }.take(MAX_BUNDLES).filter { it.end > from(piece) }.toList()

    /** The same number as long as the lines of this piece stay the same, wherever it lies on the page. */
    fun signature(piece: Int): Int {
        val base = top(piece)
        var hash = (from(piece) - base).hashCode() * 31 + (to(piece) - base).hashCode()
        hash = hash * 31 + page.stream.hashCode()
        for (o in obstacles(piece)) hash = hash * 31 + o.copy(cy = o.cy - base).hashCode()
        for (t in threads(piece)) hash = hash * 31 + t.copy(end = t.end - base).hashCode()
        return hash
    }

    /** Takes a moment; run it in the background. */
    fun solve(piece: Int): PieceLines {
        val from = from(piece)
        val stream = page.stream
        val field = FlowField(stream.width, max(to(piece) - from, FlowField.DEFAULT_CELL * 2))
        field.setObstacles(obstacles(piece).map { it.copy(cx = it.cx - stream.left, cy = it.cy - from) })
        field.solve()
        val bundles = threads(piece).map { bundle(field, it, from) }
        return PieceLines(top(piece) - from, field.streamlines(stream.seeds()), bundles)
    }

    /** The connections of a running download: they come down the page and close in on its picture. */
    private fun bundle(field: FlowField, threads: Threads, from: Float): ThreadBundle {
        val count = threads.count
        val seeds = FloatArray(count) { threads.value - 5f + (if (count > 1) 4.6f * it / (count - 1) else 4.6f) }
        val lines = field.streamlines(seeds, 1)
        val end = threads.end - from
        val samples = (floor(end / lines.step).toInt() + 1).coerceIn(0, lines.samples)
        val xs = Array(count) { thread ->
            val offset = (thread - (count - 1) / 2f) * min(3.4f, 13.6f / count)
            FloatArray(samples) { i ->
                val t = ((i * lines.step - (end - 68f)) / 60f).coerceIn(0f, 1f)
                val ease = t * t * (3 - 2 * t)
                lines.xs[thread][i] * (1 - ease) + (threads.x - page.stream.left) * ease + offset * (1 + 0.9f * ease)
            }
        }
        return ThreadBundle(threads.key, Streamlines(lines.step, xs))
    }

    private companion object {
        /** Least height of a piece. */
        const val PIECE = 1100f

        /** How far beyond its ends a piece looks. */
        const val OVERLAP = 420f

        /** The roughest grid that [FlowField.solve] starts with. */
        const val GRID = FlowField.DEFAULT_CELL * 8
        const val MAX_BUNDLES = 4
    }
}

/** Coloured lines of one running download, ending at its picture. */
class ThreadBundle(val key: Any, val lines: Streamlines)

/**
 * The lines of a few rows.
 *
 * @param start where the first of these rows begins, measured along the lines
 */
class PieceLines(val start: Float, val lines: Streamlines, val threads: List<ThreadBundle>)
