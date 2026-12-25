package org.schabi.newpipe.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import org.schabi.newpipe.R
import org.schabi.newpipe.player.gesture.DisplayPortion
import org.schabi.newpipe.player.gesture.DoubleTapListener
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.WindTunnelOnVideo as WindTunnel
import org.schabi.newpipe.windtunnel.drawGlowing
import org.schabi.newpipe.windtunnel.roundStroke

/** Which way tapping one side of the video twice goes, and going there. */
interface GustEvents {
    /** @return 1 for forwards, -1 for backwards, or 0 if there is nowhere to go */
    fun directionFor(portion: DisplayPortion): Int

    /** How far each tap goes. */
    fun secondsPerTap(): Int
    fun go(forward: Boolean)
}

/** Tapping one side of the video twice blows it forwards or backwards. More taps go further. */
@Stable
class GustState : DoubleTapListener {
    var events: GustEvents? = null
    internal var isShown by mutableStateOf(false)
        private set
    internal var isForward by mutableStateOf(true)
        private set
    internal var seconds by mutableIntStateOf(0)
        private set

    /** Whether there has been a tap that counts since the first two. */
    private var hasBegun = false

    override fun onDoubleTapStarted(portion: DisplayPortion) {
        hasBegun = false
    }

    override fun onDoubleTapProgressDown(portion: DisplayPortion) {
        val events = events ?: return
        val direction = events.directionFor(portion)
        if (direction == 0) return
        val forward = direction > 0
        if (!hasBegun || isForward != forward) seconds = 0
        hasBegun = true
        isForward = forward
        isShown = true
        seconds += events.secondsPerTap()
        events.go(forward)
    }

    override fun onDoubleTapFinished() {
        hasBegun = false
        isShown = false
    }

    fun stop() = onDoubleTapFinished()
}

/** Lines that blow across the side of the video that was tapped, and how far it went. */
@Composable
internal fun Gust(gust: GustState, modifier: Modifier = Modifier) = AnimatedVisibility(gust.isShown, modifier, enter = fadeIn(tween(200)), exit = fadeOut(tween(450))) {
    val time by rememberInfiniteTransition(label = "gust").animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "time")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val forward = gust.isForward
        val small = maxWidth < 320.dp
        Canvas(Modifier.fillMaxSize()) { drawGust(forward, time) }
        Box(Modifier.align(if (forward) Alignment.CenterEnd else Alignment.CenterStart).fillMaxWidth(0.36f), Alignment.Center) {
            Column(
                // the lines fade away around the words
                Modifier.drawBehind {
                    val radius = size.width
                    drawCircle(Brush.radialGradient(0f to CALM, 0.5f to CALM, 1f to CALM.copy(alpha = 0f), center = center, radius = radius), radius)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(Modifier.graphicsLayer { scaleX = if (forward) 1f else -1f }) {
                    repeat(3) { index ->
                        // one after the other
                        val lit = ((time * 3 - index + 3) % 3).let { if (it < 1) 1f else 0.35f }
                        Icon(WindTunnelIcons.Play, null, Modifier.size(17.dp).graphicsLayer { alpha = lit }, WindTunnel.Milk)
                    }
                }
                Text(pluralStringResource(R.plurals.seconds, gust.seconds, gust.seconds), style = if (small) WindTunnel.Small else WindTunnel.EpisodeTitle)
            }
        }
    }
}

private val CALM = Color(0xFF0B2F38)

private fun DrawScope.drawGust(forward: Boolean, time: Float) {
    // a bow that bulges into the video from the side that was tapped
    fun edge(depth: Float) = Path().apply {
        val outside = if (forward) size.width else 0f
        val inwards = if (forward) -1 else 1
        val reach = size.width * depth
        moveTo(outside + inwards * reach * 0.62f, -2f)
        quadraticTo(outside + inwards * reach * 1.38f, size.height / 2, outside + inwards * reach * 0.62f, size.height + 2f)
    }

    val area = edge(0.38f).apply {
        lineTo(if (forward) size.width else 0f, size.height + 2f)
        lineTo(if (forward) size.width else 0f, -2f)
        close()
    }
    drawPath(area, WindTunnel.Night, alpha = 0.5f)
    drawGlowing(edge(0.38f), WindTunnel.Coral, 2.dp.toPx())

    // lines on their way in the direction the video goes
    val lines = 7
    for (line in 0 until lines) {
        val part = ((line + if (forward) time else 1 - time) / lines).coerceIn(0f, 1f)
        val depth = if (forward) 0.36f * (1 - part) else 0.36f * part
        val strength = sin(part * Math.PI).toFloat()
        val dye = WindTunnel.Threads[line % WindTunnel.Threads.size]
        if (line % 3 == 0) drawPath(edge(depth), dye, 0.9f * strength, roundStroke(1.6.dp.toPx())) else drawPath(edge(depth), WindTunnel.Milk, 0.34f * strength, roundStroke(1.dp.toPx()))
    }
}
