package org.schabi.newpipe.download

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.R
import org.schabi.newpipe.util.WatchProgressHelper
import org.schabi.newpipe.windtunnel.LINE_OPACITY
import org.schabi.newpipe.windtunnel.Obstacle
import org.schabi.newpipe.windtunnel.VideoPicture
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.addCurve
import org.schabi.newpipe.windtunnel.addStreamline
import org.schabi.newpipe.windtunnel.drawGlowing
import org.schabi.newpipe.windtunnel.roundStroke
import org.schabi.newpipe.windtunnel.scaled

internal val TITLE_LEFT = 22.dp
private val HEADER_BODY = 76.dp
private val FOOTER_BODY = 92.dp
private val TEXT_GAP = 2.dp

// ---------------------------------------------------------------------- the page and its lines

internal class PlacedSpot(val spot: EpisodeSpot, val topPx: Int, val heightPx: Int)

/** The laid out page, cut into rows on exact pixels so that lines meet where two rows touch. */
internal class DownloadsPage(val layout: PageLayout, val density: Float, val lines: PageLines?) {
    val headerPx = (layout.headerHeight * density).roundToInt()
    val spots = layout.spots.map {
        val top = (it.top * density).roundToInt()
        PlacedSpot(it, top, ((it.top + it.height) * density).roundToInt() - top)
    }
    val footerTopPx = spots.lastOrNull()?.let { it.topPx + it.heightPx } ?: headerPx
    val heightPx = (layout.height * density).roundToInt()
}

/** Lays the page out and solves its streamlines off the main thread. The old page stays until then. */
@Composable
internal fun rememberDownloadsPage(state: DownloadsState, summary: String, width: Dp, height: Dp): DownloadsPage? {
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val top = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val bottom = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val title = stringResource(R.string.downloads_title)
    val emptyTitle = stringResource(R.string.downloads_empty_title)
    val emptyText = stringResource(R.string.downloads_empty_text, stringResource(R.string.app_name))

    // only what changes the geometry; progress and watch times are drawn on top
    val shape = remember(state.episodes) { state.episodes.map { listOf(it.key, it.title, it.caption, it.active?.threadCount) } }
    var page by remember { mutableStateOf<DownloadsPage?>(null) }
    LaunchedEffect(shape, state.loaded, summary, width, height, density, top, bottom) {
        if (!state.loaded) return@LaunchedEffect
        val layout = withContext(Dispatchers.Default) {
            val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr, 0)
            val name = measurer.measure(title, WindTunnel.PageTitle, maxLines = 1).size
            val below = measurer.measure(summary, WindTunnel.Label, maxLines = 1).size
            val nameWidth = maxOf(name.width, below.width) / density.density
            val nameHeight = (name.height + below.height) / density.density + 2f
            PageLayout.arrange(
                episodes = state.episodes,
                width = width.value,
                minHeight = height.value,
                headerHeight = top.value + maxOf(HEADER_BODY.value, nameHeight + 18f),
                footerHeight = (bottom + FOOTER_BODY).value,
                title = Obstacle(TITLE_LEFT.value + nameWidth / 2, top.value + 12f + nameHeight / 2, nameWidth / 2 + 14f, nameHeight / 2 + 11f, 24f, 57.4f),
                tools = Obstacle(width.value - 47f, top.value + 28f, 40f, 21f, 20f, width.value - 39f),
                message = if (state.episodes.isEmpty()) measurer.measureMessage(emptyTitle, emptyText, width, density) else null
            ) { episode, room, big -> measurer.measureEpisode(episode, room, big, density) }
        }
        // long lists take a moment to solve: then move the episodes first and let the lines follow
        val lines = async(Dispatchers.Default) { layout.solve() }
        page = DownloadsPage(layout, density.density, withTimeoutOrNull(LINES_MAY_TAKE_MS) { lines.await() })
        if (page?.lines == null) page = DownloadsPage(layout, density.density, lines.await())
    }

    // the rows were placed for an earlier copy of the list; fill in the latest watch positions
    return remember(page, state.episodes) {
        val current = page ?: return@remember null
        val latest = state.episodes.associateBy { it.key }
        val spots = current.layout.spots.mapNotNull { spot -> latest[spot.episode.key]?.let { spot.copy(episode = it) } }
        if (spots.size == current.layout.spots.size) DownloadsPage(current.layout.withSpots(spots), current.density, current.lines) else current
    }
}

/** Has to match what [EpisodeRow] draws. */
private fun TextMeasurer.measureEpisode(episode: Episode, room: Float, big: Boolean, density: Density): TextBox {
    val limit = Constraints(maxWidth = (room * density.density).toInt())
    val usual = titleStyle(episode, big)
    val scale = scaleForWords(episode.title, usual, limit.maxWidth)
    val title = measure(episode.title, usual.scaled(scale), TextOverflow.Ellipsis, maxLines = titleLines(big), constraints = limit)
    val caption = measure(episode.caption, WindTunnel.Small, TextOverflow.Ellipsis, maxLines = 1, constraints = limit)
    val titleWidth = (0 until title.lineCount).maxOf { title.getLineRight(it) - title.getLineLeft(it) }
    // the last line changes while a download runs, so it gets a fixed minimum
    val status = if (episode.active != null) 140f else 84f
    return TextBox(
        width = maxOf(titleWidth / density.density, caption.size.width / density.density, status).coerceAtMost(room),
        height = (title.size.height + 2 * caption.size.height) / density.density + 2 * TEXT_GAP.value,
        titleScale = scale
    )
}

/** How much smaller a title has to be so that its longest word fits into [width] pixels. */
private fun TextMeasurer.scaleForWords(title: String, style: TextStyle, width: Int): Float {
    val words = title.split(' ')
    var scale = 1f
    // Android does not enlarge big and small letters by the same factor, so this takes a few steps
    repeat(4) {
        val longest = words.maxOf { measure(it, style.scaled(scale), softWrap = false, maxLines = 1).size.width }
        if (longest <= width) return scale
        scale *= 0.98f * width / longest
    }
    return scale.coerceAtLeast(0.6f)
}

/** Has to match what [EmptyMessage] draws. */
private fun TextMeasurer.measureMessage(title: String, text: String, width: Dp, density: Density): TextBox {
    val limit = with(density) { Constraints(maxWidth = (width - EMPTY_MARGIN * 2).roundToPx().coerceAtLeast(0)) }
    val first = measure(title, WindTunnel.SheetTitle, constraints = limit)
    val second = measure(text, WindTunnel.Label, constraints = limit)
    return TextBox(
        width = maxOf(first.size.width, second.size.width) / density.density,
        height = (first.size.height + second.size.height) / density.density + EMPTY_GAP.value
    )
}

@Composable
internal fun EmptyMessage(modifier: Modifier) {
    Column(modifier.padding(horizontal = EMPTY_MARGIN), Arrangement.spacedBy(EMPTY_GAP), Alignment.CenterHorizontally) {
        Text(stringResource(R.string.downloads_empty_title), style = WindTunnel.SheetTitle, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.downloads_empty_text, stringResource(R.string.app_name)),
            color = WindTunnel.Milk.copy(alpha = 0.86f),
            style = WindTunnel.Label,
            textAlign = TextAlign.Center
        )
    }
}

private val EMPTY_MARGIN = 48.dp
private val EMPTY_GAP = 8.dp
private const val LINES_MAY_TAKE_MS = 120L
private fun titleLines(big: Boolean) = if (big) 5 else 3
private fun titleStyle(episode: Episode, big: Boolean) = when {
    !big -> WindTunnel.EpisodeTitle
    episode.title.length > 34 -> WindTunnel.HeroTitleLong
    else -> WindTunnel.HeroTitle
}

/** Four lines are dyed all the way down. The number is their place across the page. */
private val DYES = listOf(
    0.25f to WindTunnel.Mint,
    0.396f to WindTunnel.Coral,
    0.542f to WindTunnel.Saffron,
    0.625f to WindTunnel.Rose
)

/**
 * Draws a stretch of the lines into a picture. Takes a few milliseconds, so it runs in the
 * background; scrolling then only has to move pictures.
 */
private fun DownloadsPage.drawLines(topPx: Int, heightPx: Int, flowing: Set<String>): ImageBitmap? {
    val lines = lines ?: return null
    val picture = ImageBitmap((layout.width * density).roundToInt(), heightPx.coerceAtLeast(1))
    val size = Size(picture.width.toFloat(), picture.height.toFloat())
    val scale = density
    val from = topPx / scale - 8f
    val to = (topPx + heightPx) / scale + 8f

    val plain = Array(LINE_OPACITY.size) { Path() }
    val coloured = ArrayList<Pair<Path, Color>>()
    val count = lines.lines.xs.size
    val dyes = DYES.associate { (at, color) -> (at * (count - 1)).roundToInt() to color }
    for (line in 0 until count) {
        val dye = dyes[line]
        val path = if (dye == null) plain[line % plain.size] else Path().also { coloured += it to dye }
        path.addStreamline(lines.lines, line, from, to) { across, along -> Offset(across * scale, along * scale - topPx) }
    }
    for (bundle in lines.threads) {
        if (bundle.key !in flowing) continue
        val step = bundle.lines.step
        bundle.lines.xs.forEachIndexed { thread, xs ->
            val first = (from / step).toInt().coerceAtLeast(0)
            val last = (to / step).toInt().coerceAtMost(xs.size - 1)
            if (first >= last) return@forEachIndexed
            val path = Path()
            path.addCurve(first, last, 0, xs.size - 1) { Offset(xs[it] * scale, it * step * scale - topPx) }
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
internal fun PageSlice(page: DownloadsPage, topPx: Int, heightPx: Int, flowing: Set<String>, content: @Composable () -> Unit) {
    val picture by produceState<ImageBitmap?>(null, page, topPx, heightPx, flowing) {
        value = withContext(Dispatchers.Default) { page.drawLines(topPx, heightPx, flowing) }
    }
    val shown by animateFloatAsState(if (picture != null) 1f else 0f, tween(450), label = "lines")
    Box(
        Modifier
            .fillMaxWidth()
            .height(with(LocalDensity.current) { heightPx.toDp() })
            .drawBehind { picture?.let { drawImage(it, alpha = shown) } }
    ) {
        content()
    }
}

// ---------------------------------------------------------------------- one episode

@Composable
internal fun EpisodeRow(
    spot: EpisodeSpot,
    progress: DownloadProgress?,
    durationMs: Long,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val episode = spot.episode
    val haptics = LocalHapticFeedback.current
    val status = statusOf(episode, progress, durationMs)
    val tap = Modifier.combinedClickable(
        interactionSource = null,
        indication = null,
        onLongClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongClick()
        },
        onClick = onClick
    )
    val centerY = spot.circleY - spot.top
    val description = listOf(episode.title, episode.caption, status).joinToString(", ")

    Picture(
        episode,
        progress,
        selected,
        spot.big,
        Modifier
            .placeAt((spot.circleX - spot.radius).dp, (centerY - spot.radius).dp, (spot.radius * 2).dp, (spot.radius * 2).dp)
            .then(tap)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (selecting) this.selected = selected
                onClick {
                    onClick()
                    true
                }
                onLongClick {
                    onLongClick()
                    true
                }
            }
    )
    Column(
        Modifier
            .placeAt(spot.textX.dp, (centerY - spot.text.height / 2).dp, spot.textRoom.dp)
            .then(tap)
            // the picture already reads all of this out
            .clearAndSetSemantics { },
        verticalArrangement = Arrangement.spacedBy(TEXT_GAP)
    ) {
        Text(episode.caption, color = WindTunnel.Milk.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.Small)
        Text(episode.title, maxLines = titleLines(spot.big), overflow = TextOverflow.Ellipsis, style = titleStyle(episode, spot.big).scaled(spot.text.titleScale))
        Text(status, color = WindTunnel.Saffron, maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.Small)
    }
}

/** Puts something at an exact spot of the row, even where it sticks out of it. */
private fun Modifier.placeAt(x: Dp, y: Dp, width: Dp, height: Dp? = null) = layout { measurable, _ ->
    val limits = if (height != null) Constraints.fixed(width.roundToPx(), height.roundToPx()) else Constraints.fixedWidth(width.roundToPx())
    val content = measurable.measure(limits)
    layout(0, 0) { content.place(x.roundToPx(), y.roundToPx()) }
}

/** The round picture. Its rim closes as you watch; while downloading it fills up from the bottom. */
@Composable
private fun Picture(episode: Episode, progress: DownloadProgress?, selected: Boolean, big: Boolean, modifier: Modifier) {
    val downloading = episode.active != null
    val filled by animateFloatAsState(if (downloading) progress?.fraction ?: 0f else 1f, tween(700), label = "filled")
    val watched by animateFloatAsState(episode.watched, tween(700), label = "watched")

    Box(
        modifier.drawWithContent {
            drawContent()
            val radius = size.minDimension / 2 + 1.5.dp.toPx()
            if (downloading) {
                val dots = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx()))
                drawCircle(WindTunnel.Milk, radius, alpha = 0.5f, style = Stroke(1.2.dp.toPx(), pathEffect = dots))
            } else {
                drawCircle(WindTunnel.Milk, radius, alpha = 0.35f, style = Stroke(1.dp.toPx()))
                if (watched > 0f) {
                    // from the top down both sides, like a line closing around it
                    drawArc(
                        color = WindTunnel.Coral,
                        startAngle = -90f - 180f * watched,
                        sweepAngle = 360f * watched,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2, radius * 2),
                        style = roundStroke(4.dp.toPx())
                    )
                }
            }
            if (selected) drawCircle(WindTunnel.Saffron, radius, style = Stroke(3.dp.toPx()))
        }
    ) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(WindTunnel.Well), contentAlignment = Alignment.Center) {
            if (downloading) Box(Modifier.fillMaxSize().background(WindTunnel.Milk.copy(alpha = 0.07f)))
            val sources = remember(episode.thumbnailUrl, big) {
                listOfNotNull(episode.videoId?.takeIf { big }?.let(WatchProgressHelper::largeThumbnailUrlForId), episode.thumbnailUrl)
            }
            VideoPicture(
                sources,
                Modifier.fillMaxSize().drawWithContent {
                    clipRect(top = size.height * (1 - filled)) { this@drawWithContent.drawContent() }
                }
            ) {
                Icon(
                    if (episode.audioOnly) WindTunnelIcons.Sound else WindTunnelIcons.Film,
                    null,
                    Modifier.fillMaxSize(0.36f),
                    WindTunnel.Milk.copy(alpha = 0.5f)
                )
            }
            if (selected) {
                Box(Modifier.fillMaxSize().background(WindTunnel.Night.copy(alpha = 0.62f)), contentAlignment = Alignment.Center) {
                    Icon(WindTunnelIcons.Check, null, Modifier.fillMaxSize(0.38f), WindTunnel.Saffron)
                }
            }
        }
    }
}

@Composable
private fun statusOf(episode: Episode, progress: DownloadProgress?, durationMs: Long): String {
    if (progress?.status == DownloadStatus.FAILED) return stringResource(R.string.downloads_status_failed_hint)
    if (episode.active != null) return downloadStatus(progress)
    val watched = episode.watched
    return when {
        watched >= 1f && durationMs > 0 -> stringResource(R.string.downloads_watched, formatClock(durationMs))
        watched >= 1f -> stringResource(R.string.downloads_watched_unknown_length)
        watched > 0f -> stringResource(R.string.downloads_time_left, formatClock(episode.durationMs - episode.positionMs))
        durationMs > 0 -> stringResource(R.string.downloads_new, formatClock(durationMs))
        else -> stringResource(R.string.downloads_new_unknown_length)
    }
}

@Composable
internal fun downloadStatus(progress: DownloadProgress?): String {
    val percent = progress?.fraction?.let { (it * 100).toInt() }
    return when (progress?.status) {
        null -> stringResource(R.string.downloads_status_starting)

        DownloadStatus.RUNNING -> when {
            percent != null -> stringResource(R.string.downloads_status_running, percent, formatSizeOf(progress.doneBytes, progress.totalBytes))
            progress.doneBytes > 0 -> formatSize(progress.doneBytes)
            else -> stringResource(R.string.downloads_status_starting)
        }

        DownloadStatus.PAUSED -> if (percent != null) {
            stringResource(R.string.downloads_status_paused_at, percent)
        } else {
            stringResource(R.string.downloads_status_paused)
        }

        DownloadStatus.QUEUED -> stringResource(R.string.downloads_status_queued)

        DownloadStatus.FINISHING -> stringResource(R.string.downloads_status_finishing)

        DownloadStatus.RECOVERING -> stringResource(R.string.downloads_status_recovering)

        DownloadStatus.FAILED -> stringResource(R.string.downloads_status_failed)
    }
}
