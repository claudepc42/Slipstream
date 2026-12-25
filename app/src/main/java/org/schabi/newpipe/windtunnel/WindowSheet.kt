package org.schabi.newpipe.windtunnel

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.DialogFragment
import kotlinx.coroutines.launch
import org.schabi.newpipe.R

/**
 * Looks like [TunnelSheet], for dialog fragments: they have a window of their own already, which
 * survives turning the phone. The window should use `WindTunnelSheetTheme` and fill the screen.
 *
 * @param scrolls whether the content scrolls as a whole; false if there is a list in it
 * @param leaves lets it slide out of sight; [onLeft] is called after that
 */
@Composable
fun WindowSheet(
    onDismiss: () -> Unit,
    title: String,
    subtitle: String? = null,
    scrolls: Boolean = true,
    leaves: Boolean = false,
    onLeft: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { opened = true }
    val away by animateFloatAsState(if (opened && !leaves) 0f else 1f, tween(if (leaves) 200 else 300, easing = FastOutSlowInEasing), label = "sheet") { if (it == 1f) onLeft() }
    val pulled = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val far = with(LocalDensity.current) { 110.dp.toPx() }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.58f * (1 - away)) }
            .clickable(interactionSource = null, indication = null, onClickLabel = stringResource(R.string.close), onClick = onDismiss),
        Alignment.BottomCenter
    ) {
        val room = maxHeight - statusBarHeight() - 8.dp
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .graphicsLayer { translationY = size.height * away + pulled.value }
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                .background(WindTunnel.SheetBackground)
                // touches between the buttons must not close it
                .pointerInput(Unit) { detectTapGestures { } }
                .imePadding()
                .heightIn(max = room)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .draggable(
                        rememberDraggableState { scope.launch { pulled.snapTo((pulled.value + it).coerceAtLeast(0f)) } },
                        Orientation.Vertical,
                        onDragStopped = { velocity -> if (pulled.value > far || velocity > 1800f) onDismiss() else pulled.animateTo(0f) }
                    )
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 12.dp, bottom = 18.dp)
                        .size(36.dp, 4.dp)
                        .background(WindTunnel.Milk.copy(alpha = 0.45f), CircleShape)
                )
                Column(Modifier.padding(horizontal = 24.dp)) {
                    Text(title, Modifier.semantics { heading() }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = WindTunnel.HeroTitle)
                    if (!subtitle.isNullOrEmpty()) Text(subtitle, Modifier.padding(top = 4.dp), WindTunnel.Saffron, style = WindTunnel.Label)
                }
            }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .navigationBarsPadding()
                    .padding(top = 14.dp, bottom = 16.dp),
                content = content
            )
        }
    }
}

/** The view of a dialog fragment that shows a [WindowSheet]. */
fun DialogFragment.sheetView(content: @Composable () -> Unit): View = ComposePages.create(requireContext(), content)

/** A [WindowSheet] on top of everything an activity shows, see [OverlaySheets]. */
class OverlaySheet internal constructor(internal val activity: Activity, private val view: ComposeView, private val onClosed: Runnable?) {
    internal var leaves by mutableStateOf(false)
        private set
    private var isClosed = false

    fun close() {
        if (isClosed) return
        isClosed = true
        OverlaySheets.open.remove(this)
        leaves = true
        onClosed?.run()
    }

    internal fun remove() {
        (view.parent as? ViewGroup)?.removeView(view)
    }
}

/**
 * Sheets that are part of the window of an activity. A window of their own would bring the system
 * bars back in full screen. The activity has to ask [closeTopmost] when the back button is pressed.
 */
object OverlaySheets {
    internal val open = ArrayList<OverlaySheet>()

    /** @param onClosed called when it is closed in any way */
    fun show(activity: Activity, title: String, subtitle: String? = null, scrolls: Boolean = true, onClosed: Runnable? = null, content: @Composable ColumnScope.(sheet: OverlaySheet) -> Unit): OverlaySheet {
        val view = ComposeView(activity)
        val sheet = OverlaySheet(activity, view, onClosed)
        open += sheet
        view.setContent {
            WindTunnelTheme {
                BackHandler(!sheet.leaves, sheet::close)
                WindowSheet(sheet::close, title, subtitle, scrolls, sheet.leaves, sheet::remove) { content(sheet) }
            }
        }
        (activity.window.decorView as ViewGroup).addView(view)
        return sheet
    }

    /** Something to pick from a list. */
    @JvmStatic
    fun choose(activity: Activity, title: String, subtitle: String?, choices: List<Choice>, onClosed: Runnable?): OverlaySheet = show(activity, title, subtitle, onClosed = onClosed) { sheet -> SheetChoices(choices, sheet::close) }

    /** @return whether there was one */
    @JvmStatic
    fun closeTopmost(activity: Activity): Boolean {
        val sheet = open.lastOrNull { it.activity === activity } ?: return false
        sheet.close()
        return true
    }

    /** For activities that are about to go away. */
    @JvmStatic
    fun forget(activity: Activity) {
        open.removeAll { it.activity === activity }
    }
}
