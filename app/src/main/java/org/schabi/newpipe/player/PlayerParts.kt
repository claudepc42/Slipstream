package org.schabi.newpipe.player

import android.util.TypedValue
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.exoplayer2.ui.CaptionStyleCompat
import com.google.android.exoplayer2.ui.StyledPlayerView
import com.google.android.exoplayer2.ui.SubtitleView
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.schabi.newpipe.R
import org.schabi.newpipe.cast.AirPlayReceiver
import org.schabi.newpipe.download.formatClock
import org.schabi.newpipe.util.WatchProgressHelper
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.LimitedTextSize
import org.schabi.newpipe.windtunnel.LocalLook
import org.schabi.newpipe.windtunnel.Obstacle
import org.schabi.newpipe.windtunnel.VideoPicture
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons

/*
 * What the player for downloads and the one for online videos have in common: the timeline, the
 * clocks and the buttons around them.
 */

@Composable
internal fun RoundButton(size: Dp, description: String, onClick: () -> Unit, icon: ImageVector? = null, text: String = "") {
    val look = LocalLook.current
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(look.Control)
            .border(1.5.dp, look.Milk.copy(alpha = 0.75f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(size * 0.48f)) else Text(text, style = WindTunnel.EpisodeTitle.copy(fontSize = 15.sp))
    }
}

/** On its own, so that nothing around it has to be redone while the time runs or is dragged along. */
@Composable
internal fun Clock(player: PlayerClock, style: TextStyle, modifier: Modifier = Modifier) {
    val clock by remember(player) { derivedStateOf { formatClock(player.positionMs) } }
    Text(clock, modifier, maxLines = 1, style = style)
}

@Composable
internal fun TimeLeft(player: PlayerClock, modifier: Modifier, oneLine: Boolean = false) {
    val left by remember(player) { derivedStateOf { formatClock(player.durationMs - player.positionMs) } }
    val total = formatClock(player.durationMs)
    val sentence = stringResource(R.string.downloads_time_left, left)
    val text = buildAnnotatedString {
        append(sentence)
        val start = sentence.indexOf(left)
        if (start >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Medium), start, start + left.length)
    }
    val rest = stringResource(R.string.local_player_of_total, total)
    if (oneLine) {
        Text(text + AnnotatedString(" $rest"), modifier, style = WindTunnel.Label.copy(fontSize = 13.sp))
    } else {
        Column(modifier, horizontalAlignment = Alignment.End) {
            Text(text, style = WindTunnel.Label.copy(fontSize = 13.sp, lineHeight = 17.5.sp), textAlign = TextAlign.End)
            Text(rest, style = WindTunnel.Label.copy(fontSize = 13.sp, lineHeight = 17.5.sp), textAlign = TextAlign.End)
        }
    }
}

@Composable
internal fun Action(icon: ImageVector, label: String, onClick: () -> Unit, longClickLabel: String? = null, onLongClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .height(48.dp)
            .clip(CircleShape)
            .combinedClickable(role = Role.Button, onLongClickLabel = longClickLabel, onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = 7.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(22.dp))
        Text(label, maxLines = 1, style = WindTunnel.Label.copy(fontSize = 13.sp))
    }
}

// ---------------------------------------------------------------------- the timeline

/** Half of the current-position marker, and the least distance of the timeline's ends from the edge. */
internal const val HEAD_RADIUS = 17f
private const val EDGE = 19f

internal fun PlayerClock.xOf(ms: Long, width: Float): Float = EDGE + (width - 2 * EDGE) * if (durationMs > 0) (ms.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

private fun PlayerClock.timeAt(x: Float, width: Float): Long = (((x - EDGE) / (width - 2 * EDGE)).coerceIn(0f, 1f) * durationMs).toLong()

/**
 * The lines with the marks and the current position on them. Drag anywhere on the band to seek.
 *
 * @param chapters whether the marks only show where chapters begin; bookmarks are larger, and go to their place when tapped
 * @param loaded how much of the video has been loaded, from 0 to 1; the lines get fainter from there on
 */
@Composable
internal fun Timeline(player: PlayerClock, scene: CurrentScene, headRadius: Float, modifier: Modifier, chapters: Boolean = false, loaded: () -> Float = { 1f }) {
    // in quarters of a pixel: in a long video the marker needs seconds to move by one
    val density = LocalDensity.current.density
    val head by remember(player, scene.width, density) {
        derivedStateOf { (player.xOf(player.positionMs, scene.width) * density * 4).roundToInt() / density / 4 }
    }
    val marks = remember(player.marks, player.durationMs, scene.width) { player.marks.map { player.xOf(it, scene.width) } }
    val current = rememberStillCurrent(scene)
    val look = LocalLook.current
    val lines = remember(look) { TimelineLines(look) }
    Box(
        // the position is only looked at while drawing, so nothing else has to be redone when it moves
        modifier.drawBehind {
            val part = loaded()
            if (current != null) lines.draw(this, current, marks, head, headRadius, if (chapters) CHAPTER_RADIUS else MARK_RADIUS, if (part >= 1f) Float.MAX_VALUE else EDGE + (scene.width - 2 * EDGE) * part)
            val y = scene.timelineY.dp.toPx()
            for (mark in marks) {
                val center = Offset(mark.dp.toPx(), y)
                val passed = mark <= head
                if (chapters) {
                    drawCircle(if (passed) look.Saffron else look.Milk, CHAPTER_RADIUS.dp.toPx(), center)
                } else {
                    drawCircle(if (passed) look.Saffron else look.Well, MARK_RADIUS.dp.toPx(), center)
                    drawCircle(if (passed) look.Saffron else look.Milk, MARK_RADIUS.dp.toPx(), center, style = Stroke(1.6.dp.toPx()))
                }
            }
            val center = Offset(head.dp.toPx(), y)
            drawCircle(look.Coral, headRadius.dp.toPx(), center)
            drawCircle(look.Ink, headRadius.dp.toPx() * 0.3f, center)
        }
    ) {
        TimelineTouch(player, scene, snaps = !chapters)
    }
}

/** Listens for fingers, and tells screen readers where the video is. */
@Composable
private fun TimelineTouch(player: PlayerClock, scene: CurrentScene, snaps: Boolean) {
    val seconds by remember(player) { derivedStateOf { player.positionMs / 1000 } }
    val marks by rememberUpdatedState(player.marks)
    val description = stringResource(R.string.local_player_timeline)
    val position = stringResource(R.string.local_player_position, formatClock(seconds * 1000), formatClock(player.durationMs))
    val touch = min(TOUCH, scene.height)
    Box(
        Modifier
            .offset(y = (scene.timelineY - touch / 2).dp)
            .fillMaxWidth()
            .height(touch.dp)
            .systemGestureExclusion()
            .semantics {
                contentDescription = description
                stateDescription = position
                val duration = player.durationMs.toFloat()
                progressBarRangeInfo = ProgressBarRangeInfo((seconds * 1000f).coerceIn(0f, duration), 0f..duration)
                setProgress {
                    player.seekTo(it.toLong())
                    true
                }
            }
            .pointerInput(player, scene.width, snaps) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (player.durationMs <= 0) return@awaitEachGesture
                    down.consume()
                    val start = down.position.x.toDp().value
                    // grabbing the marker itself must not make it jump
                    val headX = player.xOf(player.positionMs, scene.width)
                    val grab = if (abs(headX - start) < GRAB) headX - start else 0f
                    var moved = false
                    var x = start + grab
                    if (grab == 0f) player.scrubTo(player.timeAt(start, scene.width))
                    var slack = 0f
                    val released = drag(down.id) {
                        val step = it.positionChange().x.toDp().value
                        if (moved) {
                            x += step
                            player.scrubTo(player.timeAt(x, scene.width))
                        } else {
                            // a finger that taps is never quite still; the marker sets off without making up for that
                            slack += step
                            moved = abs(slack) > viewConfiguration.touchSlop.toDp().value
                        }
                        it.consume()
                    }
                    val mark = if (moved || !released || !snaps) null else marks.minByOrNull { abs(player.xOf(it, scene.width) - start) }?.takeIf { abs(player.xOf(it, scene.width) - start) < GRAB }
                    if (mark != null) {
                        player.scrubTo(mark)
                        player.finishScrub(mark)
                    } else {
                        player.finishScrub()
                    }
                }
            }
    )
}

private const val TOUCH = 72f
private const val GRAB = 20f

// ---------------------------------------------------------------------- helpers

/** Behind controls that lie on top of a video. */
internal val SHADE = Color(0xFF04191F)

/** Full screen: hardly higher than the marker, to cover as little of the video as possible. */
internal const val FULL_TIMELINE = 54f
internal const val FULL_HEAD_RADIUS = 14f

internal fun String.widest() = replace(Regex("\\d"), "0")

/** Puts the middle of something at a spot of the surrounding box; null keeps the position in that direction. */
internal fun Modifier.centerAt(x: Dp?, y: Dp) = layout { measurable, constraints ->
    val content = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(content.width, 0) {
        content.place(if (x != null) x.roundToPx() - content.width / 2 else 0, y.roundToPx() - content.height / 2)
    }
}
