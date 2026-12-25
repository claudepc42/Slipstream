package org.schabi.newpipe.windtunnel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.schabi.newpipe.R

/** Ways to start a list of videos. Holding a button adds the list to what is playing already. */
interface PlayEvents {
    fun playAll()
    fun playInBackground()
    fun playInPopup()
    fun addToPlayer()
    fun addToBackground()
    fun addToPopup()
}

/** The round buttons of the player, for starting a whole list. */
@Composable
fun PlayButtons(events: PlayEvents, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally), Alignment.Top) {
        RoundAction(WindTunnelIcons.Sound, stringResource(R.string.controls_background_title), events::playInBackground, onHold = events::addToBackground)
        RoundAction(WindTunnelIcons.Play, stringResource(R.string.play_all), events::playAll, size = 68.dp, primary = true, onHold = events::addToPlayer)
        RoundAction(WindTunnelIcons.PopOut, stringResource(R.string.controls_popup_title), events::playInPopup, onHold = events::addToPopup)
    }
}

/**
 * A round button with its name below. The streamlines part around it.
 *
 * @param primary filled, for the one that is most likely wanted
 * @param on whether what it stands for is switched on, or null if it is not a switch
 */
@Composable
fun RoundAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    primary: Boolean = false,
    on: Boolean? = null,
    enabled: Boolean = true,
    onHold: (() -> Unit)? = null
) {
    val look = LocalLook.current
    val filled = primary || on == true
    Column(
        modifier.widthIn(min = 64.dp, max = 92.dp).partsTheFlow(corner = 15.dp, side = 7.dp, above = 5.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        Arrangement.spacedBy(5.dp),
        Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    if (primary) {
                        look.Milk
                    } else if (filled) {
                        look.Coral
                    } else {
                        look.Control
                    }
                )
                .then(if (filled) Modifier else Modifier.border(1.5.dp, look.Milk.copy(alpha = 0.75f), CircleShape))
                .combinedClickable(enabled, role = Role.Button, onLongClick = onHold, onClick = onClick)
                .semantics { contentDescription = label },
            Alignment.Center
        ) {
            Icon(icon, null, Modifier.size(size * 0.46f), if (filled) look.Ink else look.Milk)
        }
        Text(
            label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = WindTunnel.Small
        )
    }
}
