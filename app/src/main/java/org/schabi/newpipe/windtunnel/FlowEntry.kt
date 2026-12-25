package org.schabi.newpipe.windtunnel

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.schabi.newpipe.R

enum class EntryKind { VIDEO, SOUND, CHANNEL, PLAYLIST }

/** Everything about an entry that needs room. */
@Immutable
data class EntryWords(
    val title: String,
    /** A small line above the title. */
    val caption: String = "",
    /** The coloured line below the title. */
    val status: String = "",
    /** More, in a quieter colour. Up to two lines. */
    val detail: String = "",
    /** Least width kept free for a [status] that changes while it is on the screen. */
    val statusRoom: Float = 0f
)

/**
 * A round picture with words, one entry of a [FlowList].
 *
 * @param key has to be different for every entry of a list, and something that fits into a Bundle
 * @param pictures addresses to try, best first
 * @param largePictures the same for a large picture; [pictures] are tried after them
 * @param threads connections of a running download that lead to this picture
 */
@Immutable
data class FlowEntry(
    val key: Any,
    val words: EntryWords,
    val pictures: List<String> = emptyList(),
    val largePictures: List<String> = emptyList(),
    val kind: EntryKind = EntryKind.VIDEO,
    val threads: Int = 0
)

/** What can change about an entry without anything having to move. */
@Immutable
data class EntryState(
    /** Replaces [EntryWords.status]. */
    val status: String? = null,
    val statusColor: Color = Color.Unspecified,
    /** How much has been watched, from 0 to 1. The rim of the picture closes with it. */
    val watched: Float = 0f,
    /** How much of a running download is there. The picture fills up with it. */
    val filled: Float? = null,
    /** null while nothing can be selected */
    val selected: Boolean? = null,
    /** Marks it with a small dot. */
    val isNew: Boolean = false
)

private val TEXT_GAP = 2.dp
private fun titleLines(big: Boolean) = if (big) 5 else 3
private fun titleStyle(title: String, big: Boolean) = when {
    !big -> WindTunnel.EpisodeTitle
    title.length > 34 -> WindTunnel.HeroTitleLong
    else -> WindTunnel.HeroTitle
}

/** Has to match what [FlowEntryRow] draws. */
internal fun TextMeasurer.measureEntry(entry: FlowEntry, room: Float, big: Boolean, below: Boolean, density: Density): TextBox {
    val words = entry.words
    val limit = Constraints(maxWidth = (room * density.density).toInt())
    val usual = titleStyle(words.title, big)
    val scale = scaleForWords(words.title, usual, limit.maxWidth)
    val title = measure(words.title, usual.scaled(scale), TextOverflow.Ellipsis, maxLines = titleLines(big), constraints = limit)
    var width = (0 until title.lineCount).maxOf { title.getLineRight(it) - title.getLineLeft(it) }.coerceAtLeast(words.statusRoom * density.density)
    var height = title.size.height.toFloat()
    fun add(text: String, lines: Int) {
        val size = measure(text, WindTunnel.Small, TextOverflow.Ellipsis, maxLines = lines, constraints = limit).size
        width = maxOf(width, size.width.toFloat())
        height += size.height + TEXT_GAP.value * density.density
    }
    if (words.caption.isNotEmpty() || words.statusRoom > 0) add(words.caption, 1)
    if (words.status.isNotEmpty() || words.statusRoom > 0) add(words.status, if (below) 2 else 1)
    if (words.detail.isNotEmpty()) add(words.detail, 2)
    return TextBox((width / density.density).coerceAtMost(room), height / density.density, scale)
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

/**
 * Draws one entry of a [FlowList].
 *
 * @param rowTop where the row begins that this is part of
 */
@Composable
fun FlowEntryRow(entry: FlowEntry, spot: Spot, rowTop: Float, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, state: EntryState = EntryState()) {
    val haptics = LocalHapticFeedback.current
    val words = entry.words
    val status = state.status ?: words.status
    val hold = onLongClick?.let {
        {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            it()
        }
    }
    val tap = Modifier.combinedClickable(interactionSource = null, indication = null, onLongClick = hold, onClick = onClick)
    val description = listOf(if (state.isNew) stringResource(R.string.entry_new) else "", words.title, words.caption, status, words.detail).filter { it.isNotEmpty() }.joinToString(", ")

    EntryPicture(
        entry,
        state,
        spot.big,
        Modifier
            .placeAt((spot.circleX - spot.radius).dp, (spot.circleY - rowTop - spot.radius).dp, (spot.radius * 2).dp, (spot.radius * 2).dp)
            .then(tap)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                state.selected?.let { this.selected = it }
                onClick {
                    onClick()
                    true
                }
                if (hold != null) {
                    onLongClick {
                        hold()
                        true
                    }
                }
            }
    )
    val align = if (spot.below) TextAlign.Center else TextAlign.Unspecified
    Column(
        Modifier
            .placeAt(spot.textX.dp, (spot.textTop - rowTop).dp, spot.textRoom.dp)
            .then(tap)
            // the picture already reads all of this out
            .clearAndSetSemantics { },
        Arrangement.spacedBy(TEXT_GAP),
        if (spot.below) Alignment.CenterHorizontally else Alignment.Start
    ) {
        if (words.caption.isNotEmpty() || words.statusRoom > 0) {
            Text(words.caption, color = WindTunnel.Milk.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align, style = WindTunnel.Small)
        }
        Text(words.title, maxLines = titleLines(spot.big), overflow = TextOverflow.Ellipsis, textAlign = align, style = titleStyle(words.title, spot.big).scaled(spot.text.titleScale))
        if (status.isNotEmpty() || words.statusRoom > 0) {
            val color = if (state.statusColor == Color.Unspecified) WindTunnel.Saffron else state.statusColor
            Text(status, color = color, maxLines = if (spot.below) 2 else 1, overflow = TextOverflow.Ellipsis, textAlign = align, style = WindTunnel.Small)
        }
        if (words.detail.isNotEmpty()) {
            Text(words.detail, color = WindTunnel.Milk.copy(alpha = 0.66f), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = align, style = WindTunnel.Small)
        }
    }
}

/** Puts something at an exact spot of the row, even where it sticks out of it. */
internal fun Modifier.placeAt(x: Dp, y: Dp, width: Dp, height: Dp? = null) = layout { measurable, _ ->
    val limits = if (height != null) Constraints.fixed(width.roundToPx(), height.roundToPx()) else Constraints.fixedWidth(width.roundToPx())
    val content = measurable.measure(limits)
    layout(0, 0) { content.place(x.roundToPx(), y.roundToPx()) }
}

/** The round picture. Its rim closes as you watch; while downloading it fills up from the bottom. */
@Composable
private fun EntryPicture(entry: FlowEntry, state: EntryState, big: Boolean, modifier: Modifier) {
    val downloading = state.filled != null
    val filled by animateFloatAsState(state.filled ?: 1f, tween(700), label = "filled")
    val selected = state.selected == true

    Box(modifier.rim(state.watched, dotted = downloading, stacked = entry.kind == EntryKind.PLAYLIST, selected = selected).then(if (state.isNew) Modifier.newDot() else Modifier)) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(WindTunnel.Well), contentAlignment = Alignment.Center) {
            if (downloading) Box(Modifier.fillMaxSize().background(WindTunnel.Milk.copy(alpha = 0.07f)))
            VideoPicture(
                if (big) entry.largePictures + entry.pictures else entry.pictures,
                Modifier.fillMaxSize().drawWithContent {
                    clipRect(top = size.height * (1 - filled)) { this@drawWithContent.drawContent() }
                },
                trim = entry.kind != EntryKind.CHANNEL
            ) {
                Icon(
                    when (entry.kind) {
                        EntryKind.VIDEO -> WindTunnelIcons.Film
                        EntryKind.SOUND -> WindTunnelIcons.Sound
                        EntryKind.CHANNEL -> WindTunnelIcons.Person
                        EntryKind.PLAYLIST -> WindTunnelIcons.Playlist
                    },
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

/** A dot on the rim of a round picture, in its upper right. */
private fun Modifier.newDot() = drawWithContent {
    drawContent()
    val radius = size.minDimension / 2 + 1.5.dp.toPx()
    val at = Offset(center.x + radius * 0.707f, center.y - radius * 0.707f)
    drawCircle(WindTunnel.Night, 8.5.dp.toPx(), at)
    drawCircle(WindTunnel.Coral, 5.5.dp.toPx(), at)
}

/**
 * The rim of a round picture.
 *
 * @param watched closes a coral line around it, from the top down both sides
 * @param stacked draws a second, fainter rim, as if there was more below
 */
@Composable
fun Modifier.rim(watched: Float = 0f, dotted: Boolean = false, stacked: Boolean = false, selected: Boolean = false): Modifier {
    val closed by animateFloatAsState(watched, tween(700), label = "watched")
    return drawWithContent {
        drawContent()
        val radius = size.minDimension / 2 + 1.5.dp.toPx()
        if (dotted) {
            val dots = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx()))
            drawCircle(WindTunnel.Milk, radius, alpha = 0.5f, style = Stroke(1.2.dp.toPx(), pathEffect = dots))
        } else {
            drawCircle(WindTunnel.Milk, radius, alpha = 0.35f, style = Stroke(1.dp.toPx()))
            if (stacked) {
                for (step in 1..2) {
                    val more = radius + 3.4.dp.toPx() * step
                    drawArc(WindTunnel.Milk, 20f, 140f, false, Offset(center.x - more, center.y - more), Size(more * 2, more * 2), 0.5f - 0.17f * step, roundStroke(1.6.dp.toPx()))
                }
            }
            if (closed > 0f) {
                drawArc(
                    color = WindTunnel.Coral,
                    startAngle = -90f - 180f * closed,
                    sweepAngle = 360f * closed,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2, radius * 2),
                    style = roundStroke(4.dp.toPx())
                )
            }
        }
        if (selected) drawCircle(WindTunnel.Saffron, radius, style = Stroke(3.dp.toPx()))
    }
}
