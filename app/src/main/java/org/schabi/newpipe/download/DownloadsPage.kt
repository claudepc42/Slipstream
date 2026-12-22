package org.schabi.newpipe.download

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import org.schabi.newpipe.windtunnel.FlowField
import org.schabi.newpipe.windtunnel.Obstacle
import org.schabi.newpipe.windtunnel.Streamlines

/*
 * Geometry of the downloads page, in dp and without any Android classes. Pictures alternate between
 * the two sides with their text opposite, and the streamlines are solved for the whole page at once
 * so that they run through unbroken while the list scrolls.
 */

/**
 * Size of an episode's text: the widest line and the total height. [titleScale] is below 1 where the
 * title has to be smaller than usual to keep a long word in one piece.
 */
internal data class TextBox(val width: Float, val height: Float, val titleScale: Float = 1f)

/** Where one episode sits, measured from the top left corner of the page. */
internal data class EpisodeSpot(
    val episode: Episode,
    val big: Boolean,
    /** The stretch of the page this row stands for. Its picture may stick out a little, see [arrange][PageLayout.arrange]. */
    val top: Float,
    val height: Float,
    val circleX: Float,
    val circleY: Float,
    val radius: Float,
    val textX: Float,
    /** Room for the text; [text] is what it really takes. */
    val textRoom: Float,
    val text: TextBox
) {
    val textOnRight: Boolean get() = textX > circleX
}

internal class PageLayout(
    val width: Float,
    val height: Float,
    val headerHeight: Float,
    val spots: List<EpisodeSpot>,
    private val fixedObstacles: List<Obstacle>
) {
    /** The same page with updated episodes, for changes that do not move anything. */
    fun withSpots(spots: List<EpisodeSpot>) = PageLayout(width, height, headerHeight, spots, fixedObstacles)

    fun obstacles(): List<Obstacle> = fixedObstacles + spots.flatMap { spot ->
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
            split = betweenLines((left + right) / 2 + if (spot.textOnRight) 7f else -45f)
        )
        listOf(circle, words)
    }

    /** The line value a picture sits on. More lines squeeze between picture and text than outside. */
    private fun circleSplit(spot: EpisodeSpot) = betweenLines(spot.circleX + if (spot.textOnRight) -5f else 14f)

    /** Half way between two lines, so that none runs head-on into the obstacle. */
    private fun betweenLines(value: Float) = betweenLines(value, width)

    /** Solves the current for this page. Takes a moment for long lists; run it in the background. */
    fun solve(): PageLines {
        val field = FlowField(width, height)
        field.setObstacles(obstacles())
        field.relax()

        val seeds = FloatArray(lineCount(width)) { FIRST_LINE + it * LINE_GAP }
        val bundles = spots.filter { it.episode.active != null }.take(MAX_BUNDLES).map { spot -> threads(field, spot) }
        return PageLines(field.streamlines(seeds), bundles)
    }

    /** The connections of a running download: they come down the page and close in on its picture. */
    private fun threads(field: FlowField, spot: EpisodeSpot): ThreadBundle {
        val count = (spot.episode.active?.threadCount ?: 1).coerceIn(1, MAX_THREADS)
        val split = circleSplit(spot)
        val seeds = FloatArray(count) { split - 5f + (if (count > 1) 4.6f * it / (count - 1) else 4.6f) }
        val lines = field.streamlines(seeds, 1)
        val end = spot.circleY - spot.radius - 4f
        val samples = floor(end / lines.step).toInt() + 1
        val xs = Array(count) { thread ->
            val offset = (thread - (count - 1) / 2f) * min(3.4f, 13.6f / count)
            FloatArray(samples) { i ->
                val t = ((i * lines.step - (end - 68f)) / 60f).coerceIn(0f, 1f)
                val ease = t * t * (3 - 2 * t)
                lines.xs[thread][i] * (1 - ease) + spot.circleX * ease + offset * (1 + 0.9f * ease)
            }
        }
        return ThreadBundle(spot.episode.key, Streamlines(lines.step, xs))
    }

    companion object {
        const val FIRST_LINE = 4f
        const val LINE_GAP = 7.2f
        private const val CIRCLE_MARGIN = 5f
        private const val TEXT_MARGIN_OUTER = 13f
        private const val TEXT_MARGIN_INNER = 11f
        private const val TEXT_MARGIN_VERTICAL = 9f
        private const val TEXT_CORNER = 14f

        /** From a picture to its text: both margins and open water for the lines in between. */
        private const val PICTURE_TO_TEXT = CIRCLE_MARGIN + 8f + TEXT_MARGIN_INNER

        /**
         * From the text of one row to the picture below it, and from a picture to the text below it.
         * Rows are pushed together until one of them is reached, so pictures sit beside each other.
         */
        private const val TEXT_TO_NEXT_PICTURE = 22f
        private const val PICTURE_TO_NEXT_TEXT = 18f

        private const val MAX_BUNDLES = 4
        private const val MAX_THREADS = 8

        /** On wide screens the episodes stay in a column of this width; the lines fill the rest. */
        private const val MAX_COLUMN = 460f

        private const val HERO_RADIUS = 92f
        private val RADII = floatArrayOf(63f, 54f, 46f, 60f, 50f, 44f)
        private val MARGINS = floatArrayOf(23f, 16f, 22f, 18f, 26f, 20f)

        fun lineCount(width: Float) = ((width - 2 * FIRST_LINE) / LINE_GAP).toInt() + 1

        private fun betweenLines(value: Float, width: Float): Float {
            val index = floor((value.coerceIn(FIRST_LINE + LINE_GAP, width - FIRST_LINE - LINE_GAP) - FIRST_LINE) / LINE_GAP)
            return FIRST_LINE + (index + 0.5f) * LINE_GAP
        }

        /**
         * Places the episodes below each other. A row reaches from half way to the row above to half
         * way to the row below, so its picture can stick out of it by a few dp.
         *
         * @param measure size of an episode's text when it may take the given width; the flag says
         *     whether it is the large first one
         * @param title area of the page title, in page coordinates, to flow around
         * @param message size of the text in the middle of an empty page
         */
        fun arrange(
            episodes: List<Episode>,
            width: Float,
            minHeight: Float,
            headerHeight: Float,
            footerHeight: Float,
            title: Obstacle,
            tools: Obstacle,
            message: TextBox? = null,
            measure: (episode: Episode, room: Float, big: Boolean) -> TextBox
        ): PageLayout {
            val column = min(width, MAX_COLUMN)
            val left = (width - column) / 2
            val scale = (column / 360f).coerceIn(0.85f, 1.2f)

            // lowest points so far of the text and the picture
            var textEnd = headerHeight - TEXT_TO_NEXT_PICTURE + CIRCLE_MARGIN + 2f
            var pictureEnd = headerHeight - PICTURE_TO_NEXT_TEXT + TEXT_MARGIN_VERTICAL + 2f
            val placed = episodes.mapIndexed { index, episode ->
                val big = index == 0
                val style = (index - 1).coerceAtLeast(0) % RADII.size
                val radius = (if (big) HERO_RADIUS else RADII[style]) * scale
                val margin = if (big) 14f else MARGINS[style]
                val pictureOnRight = big || index % 2 == 0

                val circleX = if (pictureOnRight) left + column - margin - radius else left + margin + radius
                val textX = if (pictureOnRight) left + (if (big) 22f else 24f) else circleX + radius + PICTURE_TO_TEXT
                val room = if (pictureOnRight) circleX - radius - PICTURE_TO_TEXT - textX else left + column - 20f - textX
                val text = measure(episode, room, big)

                val center = max(textEnd + TEXT_TO_NEXT_PICTURE + radius, pictureEnd + PICTURE_TO_NEXT_TEXT + text.height / 2)
                textEnd = center + text.height / 2
                pictureEnd = center + radius
                EpisodeSpot(episode, big, 0f, 0f, circleX, center, radius, textX, room, text)
            }

            val pageEnd = placed.lastOrNull()?.lowerEdge ?: headerHeight
            var top = headerHeight
            val spots = placed.mapIndexed { index, spot ->
                val next = placed.getOrNull(index + 1)
                val bottom = if (next != null) (spot.lowerEdge + next.upperEdge) / 2 else pageEnd
                spot.copy(top = top, height = bottom - top).also { top = bottom }
            }

            val height = max(pageEnd + footerHeight, minHeight)
            val note = message?.let {
                Obstacle(width / 2, height / 2, it.width / 2 + 16f, it.height / 2 + 14f, 28f, betweenLines(width / 2, width))
            }
            return PageLayout(width, height, headerHeight, spots, listOfNotNull(title, tools, note))
        }

        private val EpisodeSpot.upperEdge get() = circleY - max(radius + CIRCLE_MARGIN, text.height / 2 + TEXT_MARGIN_VERTICAL)
        private val EpisodeSpot.lowerEdge get() = circleY + max(radius + CIRCLE_MARGIN, text.height / 2 + TEXT_MARGIN_VERTICAL)
    }
}

/** Coloured lines of one running download, ending at its picture. */
internal class ThreadBundle(val key: String, val lines: Streamlines)

internal class PageLines(val lines: Streamlines, val threads: List<ThreadBundle>)
