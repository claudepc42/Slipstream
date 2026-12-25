package org.schabi.newpipe.windtunnel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A round, borderless button around one of the line icons. */
@Composable
fun IconTap(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 22.dp,
    tint: Color = LocalContentColor.current,
    enabled: Boolean = true
) {
    Box(
        modifier
            .size(width = 40.dp, height = 48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, Modifier.size(iconSize).graphicsLayer { alpha = if (enabled) 1f else 0.4f }, tint)
    }
}

/** One entry of a menu or an action sheet. */
class Choice(val label: String, val icon: ImageVector? = null, val checked: Boolean = false, val onPick: () -> Unit)

/** A small menu next to the button that opened it. Place it in the same box as that button. */
@Composable
fun TunnelMenu(open: Boolean, onDismiss: () -> Unit, choices: List<Choice>) {
    DropdownMenu(
        expanded = open,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = WindTunnel.SheetTop
    ) {
        for (choice in choices) {
            DropdownMenuItem(
                text = { Text(choice.label, style = WindTunnel.MenuItem) },
                trailingIcon = if (choice.checked) {
                    { Icon(WindTunnelIcons.Check, null, Modifier.size(20.dp), WindTunnel.Saffron) }
                } else {
                    null
                },
                onClick = {
                    onDismiss()
                    choice.onPick()
                }
            )
        }
    }
}

/** A panel that slides up from the bottom, for menus and settings that need more room. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TunnelSheet(
    onDismiss: () -> Unit,
    title: String,
    subtitle: String? = null,
    shade: Float = 0.58f,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = WindTunnel.SheetTop,
        contentColor = WindTunnel.Milk,
        scrimColor = Color.Black.copy(alpha = shade),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(WindTunnel.SheetBackground)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 12.dp, bottom = 18.dp)
                    .size(36.dp, 4.dp)
                    .background(WindTunnel.Milk.copy(alpha = 0.45f), CircleShape)
            )
            Column(Modifier.padding(horizontal = 24.dp)) {
                Text(title, style = WindTunnel.HeroTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrEmpty()) {
                    Text(subtitle, Modifier.padding(top = 4.dp), WindTunnel.Saffron, style = WindTunnel.Label)
                }
            }
            Column(Modifier.padding(top = 12.dp), content = content)
        }
    }
}

@Composable
fun SheetChoices(choices: List<Choice>, onDismiss: () -> Unit) {
    for (choice in choices) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) {
                    onDismiss()
                    choice.onPick()
                }
                .heightIn(min = 52.dp)
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (choice.icon != null) Icon(choice.icon, null, Modifier.size(22.dp), WindTunnel.Milk)
            Text(choice.label, Modifier.weight(1f), style = WindTunnel.MenuItem)
            if (choice.checked) Icon(WindTunnelIcons.Check, null, Modifier.size(20.dp), WindTunnel.Saffron)
        }
    }
}

/** One of several short options next to each other. */
@Composable
fun TunnelChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, sidePadding: Dp = 18.dp) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(if (selected) WindTunnel.Milk else Color.Transparent)
            .border(1.dp, WindTunnel.Milk.copy(alpha = if (selected) 1f else 0.35f), CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = sidePadding),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) WindTunnel.Ink else WindTunnel.Milk, maxLines = 1, style = WindTunnel.LabelStrong)
    }
}

/** A slider that looks like the timeline of the player: a line with a round marker on it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TunnelSlider(value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier, steps: Int = 0) {
    Slider(
        value = value.coerceIn(range),
        onValueChange = onChange,
        modifier = modifier,
        valueRange = range,
        steps = steps,
        thumb = {
            Box(Modifier.size(24.dp).background(WindTunnel.Coral, CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size(7.dp).background(WindTunnel.Ink, CircleShape))
            }
        },
        track = { state ->
            val part = (state.value - range.start) / (range.endInclusive - range.start)
            Canvas(Modifier.fillMaxWidth().height(24.dp)) {
                val at = Offset(size.width * part, center.y)
                drawLine(WindTunnel.Milk.copy(alpha = 0.35f), at, Offset(size.width, center.y), 1.5.dp.toPx(), StrokeCap.Round)
                drawLine(WindTunnel.Coral.copy(alpha = 0.16f), Offset(0f, center.y), at, 8.dp.toPx(), StrokeCap.Round)
                drawLine(WindTunnel.Coral, Offset(0f, center.y), at, 2.5.dp.toPx(), StrokeCap.Round)
            }
        }
    )
}

/** On/off switch in the colours of the page. The row around it should handle the tap. */
@Composable
fun TunnelToggle(on: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(36.dp, 20.dp)
            .background(if (on) WindTunnel.Coral else WindTunnel.Milk.copy(alpha = 0.28f), CircleShape)
            .padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(Modifier.size(14.dp).background(if (on) WindTunnel.Ink else WindTunnel.Milk, CircleShape))
    }
}
