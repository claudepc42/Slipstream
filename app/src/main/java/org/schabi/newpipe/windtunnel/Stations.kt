package org.schabi.newpipe.windtunnel

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.schabi.newpipe.util.text.LinkedText

/*
 * Pages on which everything hangs on the lines at the left, like beads on strings: a round sign on
 * the lines, and words beside it. For the blocks of a [FlowList] with [SPARSE] lines, which have no
 * trouble to pass where there are only words.
 */

/** So few lines that all of them fit beside the text. On wide pages there are not more than [SPARSE_LINES]. */
const val SPARSE = 21f
internal const val SPARSE_LINES = 19

/** This part of the lines passes the signs on the left. */
internal const val LEFT_OF_SIGNS = 0.37f

/** Room for the lines on their way from the right side of the title to the left side of the page. */
val SWEEP = 40.dp

/** How far words are from the left edge of such a page. */
val STATION_WORDS = 84.dp

/** Distance of the words from the lines beside them. */
internal val CLEAR = 7.dp

/**
 * One entry.
 *
 * @param sign what is on the lines, usually a [Sign]
 * @param enabled whether it can be used right now
 */
@Composable
fun Station(
    sign: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onHold: (() -> Unit)? = null,
    enabled: Boolean = true,
    role: Role = Role.Button,
    alignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable RowScope.() -> Unit
) = Row(
    modifier
        .widthIn(max = 680.dp)
        .fillMaxWidth()
        .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
        .padding(start = 6.dp)
        .clip(RoundedCornerShape(topStart = 30.dp, bottomStart = 30.dp))
        .then(if (onClick != null || onHold != null) Modifier.combinedClickable(enabled = enabled, role = role, onLongClick = onHold, onClick = { onClick?.invoke() }) else Modifier),
    verticalAlignment = alignment
) {
    Box(Modifier.padding(start = 4.dp).size(56.dp), Alignment.Center) { sign() }
    Row(
        Modifier
            .weight(1f)
            .padding(start = STATION_WORDS - CLEAR - 66.dp)
            .partsTheFlow(corner = 18.dp, side = 0.dp, above = 3.dp, at = LEFT_ONLY)
            .heightIn(min = 56.dp)
            .padding(start = CLEAR, end = 17.dp, top = 8.dp, bottom = 8.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
        content
    )
}

/**
 * A round sign on the lines.
 *
 * @param on filled for something that is switched on, or null if it cannot be switched
 */
@Composable
fun Sign(icon: ImageVector? = null, on: Boolean? = null, size: Dp = 40.dp, modifier: Modifier = Modifier) = Box(
    modifier
        .partsTheFlow(ROUND, 3.dp, 3.dp, share = LEFT_OF_SIGNS)
        .size(size)
        .background(if (on == true) WindTunnel.Coral else WindTunnel.Control, CircleShape)
        .border(1.3.dp, if (on == true) Color.Transparent else WindTunnel.Milk.copy(alpha = if (on == null) 0.5f else 0.7f), CircleShape),
    Alignment.Center
) {
    if (icon != null) Icon(icon, null, Modifier.size(size * 0.5f), if (on == true) WindTunnel.CoralInk else WindTunnel.Milk)
}

/** A round sign with a picture from the resources, or an empty one for 0. */
@Composable
fun DrawableSign(@DrawableRes drawable: Int, size: Dp = 40.dp) = Box(contentAlignment = Alignment.Center) {
    Sign(null, null, size)
    SignIcon(drawable, Modifier.size(size * 0.5f))
}

/** For entries without a sign of their own: a small bead. */
@Composable
fun Bead(on: Boolean? = null) = Sign(null, on, if (on == null) 9.dp else 16.dp)

/** A round picture on the lines. */
@Composable
fun SignPicture(pictures: List<String>, modifier: Modifier = Modifier, icon: ImageVector = WindTunnelIcons.Person, size: Dp = 42.dp) = Box(modifier.partsTheFlow(ROUND, 3.dp, 3.dp, share = LEFT_OF_SIGNS).size(size).rim()) {
    Box(Modifier.fillMaxSize().clip(CircleShape).background(WindTunnel.Well), Alignment.Center) {
        VideoPicture(pictures, Modifier.fillMaxSize(), trim = false) { Icon(icon, null, Modifier.fillMaxSize(0.5f), WindTunnel.Milk.copy(alpha = 0.6f)) }
    }
}

/** Words above a few entries that belong together. */
@Composable
fun StationHeading(text: String) = Box(Modifier.fillMaxWidth().padding(start = STATION_WORDS - CLEAR)) {
    Text(
        text,
        Modifier
            .fillMaxWidth()
            .partsTheFlow(corner = 18.dp, side = 0.dp, above = 0.dp, at = LEFT_ONLY)
            .padding(start = CLEAR, end = 17.dp, top = 20.dp, bottom = 6.dp)
            .semantics { heading() },
        WindTunnel.Saffron,
        style = WindTunnel.LabelStrong
    )
}

/** More than a few words, beside the lines like everything else. */
@Composable
fun StationText(text: CharSequence, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().padding(start = STATION_WORDS - CLEAR)) {
    LinkedText(
        text,
        Modifier.fillMaxWidth().partsTheFlow(corner = 18.dp, side = 0.dp, above = 0.dp, at = LEFT_ONLY).padding(start = CLEAR, end = 22.dp, top = 6.dp, bottom = 12.dp),
        color = WindTunnel.Milk.copy(alpha = 0.78f)
    )
}
