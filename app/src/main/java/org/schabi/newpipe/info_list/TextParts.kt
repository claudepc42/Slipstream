package org.schabi.newpipe.info_list

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.schabi.newpipe.R
import org.schabi.newpipe.util.text.LinkedText
import org.schabi.newpipe.windtunnel.VideoPicture
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.rim

/** The round picture of a channel or a person. */
@Composable
fun SmallPicture(pictures: List<String>, modifier: Modifier = Modifier, size: Dp = 26.dp) {
    Box(modifier.size(size).rim()) {
        Box(Modifier.fillMaxSize().clip(CircleShape).background(WindTunnel.Well), Alignment.Center) {
            VideoPicture(pictures, Modifier.fillMaxSize(), trim = false) {
                Icon(WindTunnelIcons.Person, null, Modifier.fillMaxSize(0.6f), WindTunnel.Milk.copy(alpha = 0.6f))
            }
        }
    }
}

/** A text that starts with a few lines and shows the rest when it is tapped. */
@Composable
fun ExpandingText(text: CharSequence, modifier: Modifier = Modifier, lines: Int = 3, style: TextStyle = WindTunnel.Label) {
    var open by rememberSaveable { mutableStateOf(false) }
    var isLong by remember(text) { mutableStateOf(false) }
    Column(modifier.animateContentSize()) {
        LinkedText(
            text,
            Modifier.clickable(enabled = isLong || open, interactionSource = null, indication = null) { open = !open },
            style,
            WindTunnel.Milk.copy(alpha = 0.88f),
            if (open) Int.MAX_VALUE else lines,
            onTextLayout = { if (!open) isLong = it.hasVisualOverflow }
        )
        if (isLong || open) {
            Text(
                stringResource(if (open) R.string.show_less else R.string.show_more),
                Modifier.clip(CircleShape).clickable(role = Role.Button) { open = !open }.padding(vertical = 8.dp, horizontal = 2.dp),
                WindTunnel.Mint,
                style = WindTunnel.LabelStrong
            )
        }
    }
}
