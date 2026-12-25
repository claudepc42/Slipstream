package org.schabi.newpipe.download

import android.app.Dialog
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.fragment.app.DialogFragment
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.schabi.newpipe.R
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.LimitedTextSize
import org.schabi.newpipe.windtunnel.TunnelMenu
import org.schabi.newpipe.windtunnel.TunnelSlider
import org.schabi.newpipe.windtunnel.TunnelToggle
import org.schabi.newpipe.windtunnel.VideoPicture
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.WindTunnelTheme
import org.schabi.newpipe.windtunnel.roundStroke

/** Creates the views for the dialogs that are still written in Java. */
internal object DownloadSheets {
    @JvmStatic
    fun download(dialog: DialogFragment, state: DownloadSheetState, events: DownloadSheetEvents): View = host(dialog) { DownloadSheet(state, events) }

    @JvmStatic
    fun loading(dialog: DialogFragment, @StringRes title: Int, onDismiss: Runnable): View = host(dialog) { LoadingSheet(stringResource(title), onDismiss::run) }

    /** Lets a dialog have the whole screen, including what is behind the system bars. */
    @JvmStatic
    fun fillScreen(dialog: Dialog?) {
        val window = dialog?.window ?: return
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = WindTunnel.isLight
    }

    private fun host(dialog: DialogFragment, content: @Composable () -> Unit) = ComposeView(dialog.requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent { WindTunnelTheme { LimitedTextSize(content = content) } }
    }
}

// ---------------------------------------------------------------------- the panel

/**
 * Sizes of the upper edge, which bulges around the round picture with a few lines running over it.
 * Without a picture there is only a low wave.
 */
private class Crest(val picture: Dp, val bulge: Dp) {
    /** Room above the panel for the lines. */
    val lines = 42.dp
    val pictureTop = lines + 11.dp
    val height = if (picture > 0.dp) pictureTop + picture + 7.dp else lines + bulge + 6.dp

    /** Where the panel begins, at a fraction of its width. Close to the curve that is drawn. */
    fun edgeAt(x: Float): Dp = lines + bulge * ((1 - cos(PI.toFloat() * 2 * (x - 0.5f))) / 2)
}

/**
 * A panel at the bottom of the screen. It slides in, and goes away when it is pulled down or when
 * something else is touched.
 *
 * @param canBeWide whether the content has a layout for a phone on its side
 * @param content gets the height that is left for it, and whether to use that layout
 */
@Composable
private fun CrestedSheet(
    onDismiss: () -> Unit,
    canBeWide: Boolean,
    picture: @Composable (Modifier) -> Unit,
    content: @Composable ColumnScope.(room: Dp, wide: Boolean) -> Unit
) {
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { opened = true }
    val away by animateFloatAsState(if (opened) 0f else 1f, tween(300, easing = FastOutSlowInEasing), label = "sheet")
    val pulled = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val far = with(LocalDensity.current) { 110.dp.toPx() }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.58f * (1 - away)) }
            .clickable(interactionSource = null, indication = null, onClickLabel = stringResource(R.string.close), onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        val statusBar = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
        val room = maxHeight - statusBar - 8.dp
        val wide = canBeWide && room < 440.dp && maxWidth > 600.dp
        val crest = remember(room, wide) {
            when {
                wide -> Crest(0.dp, 24.dp)
                room < 520.dp -> Crest(64.dp, 50.dp)
                else -> Crest(106.dp, 84.dp)
            }
        }
        val beside = with(LocalDensity.current) {
            val cutout = WindowInsets.displayCutout
            maxOf(cutout.getLeft(this, LayoutDirection.Ltr), cutout.getRight(this, LayoutDirection.Ltr)).toDp()
        }
        Column(
            Modifier
                .width(min(maxWidth - beside * 2, if (wide) 760.dp else 480.dp))
                .graphicsLayer { translationY = size.height * away + pulled.value }
                .drawBehind { drawPanel(crest) }
                .pointerInput(crest) {
                    detectTapGestures { if (it.y < crest.edgeAt(it.x / size.width).toPx()) onDismiss() }
                }
                .imePadding()
                .heightIn(max = room),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(crest.height)
                    .draggable(
                        rememberDraggableState { scope.launch { pulled.snapTo((pulled.value + it).coerceAtLeast(0f)) } },
                        Orientation.Vertical,
                        onDragStopped = { velocity -> if (pulled.value > far || velocity > 1800f) onDismiss() else pulled.animateTo(0f) }
                    ),
                contentAlignment = Alignment.TopCenter
            ) {
                if (!wide) picture(Modifier.padding(top = crest.pictureTop).size(crest.picture))
            }
            content(room - crest.height, wide)
        }
    }
}

private fun DrawScope.drawPanel(crest: Crest) {
    val scale = size.width / 360f
    val top = crest.lines.toPx()
    val side = top + crest.bulge.toPx()
    val panel = Path().apply {
        moveTo(0f, side)
        cubicTo(78f * scale, side, 92f * scale, top, size.width / 2, top)
        cubicTo(268f * scale, top, 282f * scale, side, size.width, side)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(panel, Brush.verticalGradient(listOf(WindTunnel.SheetTop, WindTunnel.SheetBottom), top, size.height))
    for (i in 0..4) {
        val up = (7 + i * 7).dp.toPx()
        val line = Path().apply {
            moveTo(0f, side - up)
            cubicTo((78f - i) * scale, side - up, (92f - i * 3) * scale, top - up, size.width / 2, top - up)
            cubicTo((268f + i * 3) * scale, top - up, (282f + i) * scale, side - up, size.width, side - up)
        }
        drawPath(line, WindTunnel.Milk, 0.6f - i * 0.1f, roundStroke(1.dp.toPx()))
    }
}

// ---------------------------------------------------------------------- downloading

@Composable
internal fun DownloadSheet(state: DownloadSheetState, events: DownloadSheetEvents) {
    CrestedSheet(
        onDismiss = events::onDismiss,
        canBeWide = true,
        picture = { place ->
            Box(place.clip(CircleShape).background(WindTunnel.Well), contentAlignment = Alignment.Center) {
                VideoPicture(remember(state) { listOfNotNull(state.thumbnailUrl) }, Modifier.fillMaxSize()) {
                    Icon(WindTunnelIcons.Film, null, Modifier.fillMaxSize(0.36f), WindTunnel.Milk.copy(alpha = 0.5f))
                }
            }
        }
    ) { room, wide ->
        val inset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
        val below = if (state.canOpenWith) OPEN_WITH + (inset - 7.dp).coerceAtLeast(0.dp) else inset + 14.dp
        val qualityScroll = rememberScrollState()

        if (wide) {
            Row(Modifier.padding(bottom = 4.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    Choices(state, events)
                }
                Column(Modifier.weight(1f)) {
                    val fall = (room - 17.dp - QUALITY - BUTTON - below).coerceIn(30.dp, 136.dp)
                    Qualities(state, qualityScroll, fall, events::onOptionChosen)
                    Actions(state, events, below)
                }
            }
        } else {
            // Whatever is left between the qualities and the button belongs to the lines. They also
            // make up for missing rows, so that nothing moves when another kind is chosen.
            val rows = state.rowsFor(state.kind)
            val missing = (state.kinds.maxOfOrNull(state::rowsFor) ?: rows) - rows
            val used = 74.dp + 56.dp + ROW * rows + 14.dp + QUALITY + BUTTON + below
            val fall = (room - used).coerceIn(56.dp, 136.dp + ROW * missing)
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Choices(state, events)
                Qualities(state, qualityScroll, fall, events::onOptionChosen)
            }
            Actions(state, events, below)
        }
    }
}

@Composable
private fun Choices(state: DownloadSheetState, events: DownloadSheetEvents) {
    Heading(state.title, listOfNotNull(state.channel, state.durationMs.takeIf { it > 0 }?.let(::formatClock)).joinToString(", "))
    KindSwitch(state, events::onKindChosen)
    Column(Modifier.padding(horizontal = 24.dp)) {
        FileNameRow(state)
        if (state.showsCaptionRow) CaptionsRow(state)
        if (state.showsTrackRow) AudioTrackRow(state, events::onAudioTrackChosen)
        if (state.kind != DownloadKind.CAPTIONS) ThreadsRow(state, events::onThreadsChosen)
    }
}

/** The button, with other things to do with the video below it. */
@Composable
private fun Actions(state: DownloadSheetState, events: DownloadSheetEvents, below: Dp) {
    DownloadButton(state, events::onDownload)
    Box(Modifier.height(below)) { if (state.canOpenWith) OpenWith(events::onOpenWith) }
}

private val ROW = 42.dp
private val QUALITY = 50.dp
private val BUTTON = 48.dp
private val OPEN_WITH = 44.dp

private val DownloadSheetState.showsCaptionRow get() = kind == DownloadKind.VIDEO && captionLanguages.isNotEmpty()

private val DownloadSheetState.showsTrackRow get() = audioTracks.size > 1 && kind != DownloadKind.CAPTIONS

private fun DownloadSheetState.rowsFor(kind: DownloadKind?): Int = when (kind) {
    DownloadKind.VIDEO -> 2 + (if (captionLanguages.isNotEmpty()) 1 else 0) + (if (audioTracks.size > 1) 1 else 0)
    DownloadKind.AUDIO -> 2 + if (audioTracks.size > 1) 1 else 0
    else -> 1
}

@Composable
private fun Heading(title: String, subtitle: String) {
    Text(
        title,
        Modifier.padding(horizontal = 24.dp).semantics { heading() },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        style = if (title.length > 26) WindTunnel.HeroTitle else WindTunnel.SheetTitle
    )
    Text(
        subtitle,
        Modifier.padding(start = 24.dp, top = 3.dp, end = 24.dp),
        WindTunnel.Milk.copy(alpha = 0.85f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = WindTunnel.Label.copy(fontSize = 13.sp)
    )
}

@Composable
private fun KindSwitch(state: DownloadSheetState, onChosen: (DownloadKind) -> Unit) {
    val kinds = state.kinds
    val at by animateFloatAsState(kinds.indexOf(state.kind).coerceAtLeast(0).toFloat(), tween(260), label = "kind")
    Row(
        Modifier
            .padding(start = 24.dp, top = 9.dp, end = 24.dp)
            .fillMaxWidth()
            .height(48.dp)
            .padding(vertical = 5.dp)
            .border(1.dp, WindTunnel.Milk.copy(alpha = 0.35f), CircleShape)
            .drawBehind {
                if (kinds.isEmpty()) return@drawBehind
                val part = size.width / kinds.size
                drawRoundRect(WindTunnel.Milk, Offset(part * at, 0f), Size(part, size.height), CornerRadius(size.height / 2))
            }
    ) {
        for (kind in kinds) {
            val selected = kind == state.kind
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .selectable(selected, role = Role.Tab) { onChosen(kind) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(
                        when (kind) {
                            DownloadKind.VIDEO -> R.string.video
                            DownloadKind.AUDIO -> R.string.audio
                            DownloadKind.CAPTIONS -> R.string.caption_setting_title
                        }
                    ),
                    color = if (selected) WindTunnel.Ink else WindTunnel.Milk,
                    style = WindTunnel.Label.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------- the rows

private val RowLabel = WindTunnel.Label.copy(fontSize = 13.5.sp)
private val RowValue = WindTunnel.LabelStrong.copy(fontSize = 13.5.sp)

@Composable
private fun SheetRow(label: String?, modifier: Modifier = Modifier, value: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .height(ROW)
            .drawBehind { drawLine(WindTunnel.Milk.copy(alpha = 0.16f), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) },
        Arrangement.spacedBy(9.dp),
        Alignment.CenterVertically
    ) {
        if (label != null) Text(label, Modifier.padding(end = 7.dp), WindTunnel.Milk.copy(alpha = 0.8f), maxLines = 1, style = RowLabel)
        value()
    }
}

/** Shows the beginning of the name until it is tapped; then the whole row becomes a text field. */
@Composable
private fun FileNameRow(state: DownloadSheetState) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val extension = state.option?.fileExtension?.let { ".$it" }.orEmpty()
    if (!editing) {
        SheetRow(stringResource(R.string.download_sheet_file_name), Modifier.clickable(role = Role.Button) { editing = true }) {
            Row(Modifier.weight(1f), Arrangement.End) {
                Text(state.fileName, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = RowValue)
                Text(extension, color = WindTunnel.Milk.copy(alpha = 0.6f), maxLines = 1, style = RowValue)
            }
        }
        return
    }

    val focus = remember { FocusRequester() }
    var text by remember { mutableStateOf(TextFieldValue(state.fileName, TextRange(state.fileName.length))) }
    var hadFocus by remember { mutableStateOf(false) }
    val name = stringResource(R.string.download_sheet_file_name)
    LaunchedEffect(Unit) { focus.requestFocus() }
    SheetRow(null) {
        BasicTextField(
            value = text,
            onValueChange = {
                text = it
                state.fileName = it.text
            },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .onFocusChanged {
                    if (hadFocus && !it.isFocused) editing = false
                    hadFocus = hadFocus || it.isFocused
                }
                .semantics { contentDescription = name },
            textStyle = RowValue.copy(color = WindTunnel.Milk),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { editing = false }),
            singleLine = true,
            cursorBrush = SolidColor(WindTunnel.Coral)
        )
        Icon(
            WindTunnelIcons.Check,
            stringResource(R.string.ok),
            Modifier.clip(CircleShape).clickable(role = Role.Button) { editing = false }.padding(8.dp).size(20.dp),
            WindTunnel.Saffron
        )
    }
}

@Composable
private fun CaptionsRow(state: DownloadSheetState) {
    SheetRow(stringResource(R.string.download_sheet_save_captions)) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Picker(state.captionLanguages, state.selectedCaptions) {
                state.selectedCaptions = it
                state.saveCaptions = true
            }
        }
        val label = stringResource(R.string.download_sheet_save_captions)
        TunnelToggle(
            state.saveCaptions,
            Modifier
                .clip(CircleShape)
                .toggleable(state.saveCaptions, role = Role.Switch) { state.saveCaptions = it }
                .semantics { contentDescription = label }
                .padding(vertical = 11.dp)
        )
    }
}

@Composable
private fun AudioTrackRow(state: DownloadSheetState, onChosen: (Int) -> Unit) {
    SheetRow(stringResource(R.string.download_sheet_audio_track)) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (state.kind == DownloadKind.VIDEO && state.option?.hasOwnSound == true) {
                Text(stringResource(R.string.download_sheet_track_built_in), color = WindTunnel.Milk.copy(alpha = 0.6f), style = RowValue)
            } else {
                Picker(state.audioTracks, state.selectedAudioTrack, onChosen)
            }
        }
    }
}

/** The chosen one of several names; tapping it opens the list. */
@Composable
private fun Picker(names: List<String>, selected: Int, onChosen: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            names.getOrNull(selected).orEmpty(),
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.DropdownList) { open = true }
                .padding(horizontal = 4.dp, vertical = 11.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = RowValue
        )
        TunnelMenu(open, { open = false }, names.mapIndexed { index, name -> Choice(name, checked = index == selected) { onChosen(index) } })
    }
}

/** As many coloured lines as there are connections. Tapping them brings up a slider. */
@Composable
private fun ThreadsRow(state: DownloadSheetState, onChosen: (Int) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val name = stringResource(R.string.msg_threads)
    val threads = state.threads
    SheetRow(name, Modifier.clickable(role = Role.Button) { choosing = !choosing }.semantics { stateDescription = "$threads" }) {
        if (choosing) {
            TunnelSlider(
                threads.toFloat(),
                { onChosen(it.roundToInt()) },
                1f..MOST_THREADS,
                Modifier.weight(1f).semantics { contentDescription = name },
                steps = MOST_THREADS.toInt() - 2
            )
        } else {
            Box(Modifier.weight(1f))
            Canvas(Modifier.size(74.dp, 26.dp)) {
                val shown = min(threads, 8)
                val gap = min(6.dp.toPx(), size.height / shown)
                repeat(shown) {
                    val y = center.y + (it - (shown - 1) / 2f) * gap
                    drawLine(WindTunnel.Threads[it % WindTunnel.Threads.size], Offset(0f, y), Offset(size.width, y), min(2.2.dp.toPx(), gap * 0.6f), StrokeCap.Round)
                }
            }
        }
        Text("$threads", Modifier.width(20.dp), textAlign = TextAlign.End, style = RowValue)
    }
}

private const val MOST_THREADS = 32f

// ---------------------------------------------------------------------- quality

/** The qualities as columns, from which lines pour down. Those of the chosen one end in the button below. */
@Composable
private fun Qualities(state: DownloadSheetState, scroll: ScrollState, fall: Dp, onChosen: (Int) -> Unit) {
    val options = state.options
    BoxWithConstraints(Modifier.padding(top = 13.dp).fillMaxWidth()) {
        val margin = 8.dp
        val narrowest = if (state.kind == DownloadKind.CAPTIONS) 104.dp else 68.dp
        val column = if (options.isEmpty()) narrowest else maxOf(narrowest, (maxWidth - margin * 2) / options.size)
        val density = LocalDensity.current
        val at = options.indexOfFirst { it.index == state.selectedOption }

        // bring the chosen one into the middle, as far as the ends allow
        LaunchedEffect(at, options.size, column, scroll.maxValue) {
            if (at >= 0) with(density) { scroll.animateScrollTo((margin + column * at + column / 2 - maxWidth / 2).roundToPx()) }
        }

        val weights = options.map {
            animateFloatAsState(if (it.index == state.selectedOption) 1f else 0f, tween(420, easing = FastOutSlowInEasing), label = "line")
        }
        Column {
            Row(Modifier.horizontalScroll(scroll).padding(horizontal = margin)) {
                for (option in options) {
                    val selected = option.index == state.selectedOption
                    val color = if (selected) WindTunnel.Saffron else WindTunnel.Milk
                    Column(
                        Modifier
                            .width(column)
                            .height(QUALITY)
                            .clip(RoundedCornerShape(14.dp))
                            .selectable(selected, role = Role.RadioButton) { onChosen(option.index) },
                        Arrangement.Center,
                        Alignment.CenterHorizontally
                    ) {
                        Text(
                            option.label,
                            Modifier.padding(horizontal = 4.dp),
                            color,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = WindTunnel.LabelStrong.copy(fontSize = 14.5.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                        )
                        val detail = when {
                            option.isSilent -> stringResource(R.string.download_sheet_no_sound)

                            option.bytes > 0 -> formatSize(option.bytes)

                            // nobody tells the size of captions, and it hardly matters
                            state.kind == DownloadKind.CAPTIONS -> null

                            else -> "–"
                        }
                        if (detail != null) {
                            Text(detail, color = color.copy(alpha = if (selected) 1f else 0.78f), maxLines = 1, style = WindTunnel.Small.copy(fontSize = 12.sp))
                        }
                    }
                }
            }
            Canvas(Modifier.fillMaxWidth().height(fall)) {
                // sideways only: the ends may reach under the button
                clipRect(bottom = size.height + 4.dp.toPx()) {
                    options.forEachIndexed { i, option ->
                        val x = (margin + column * i + column / 2).toPx() - scroll.value
                        drawFall(x, option.lines, weights[i].value)
                    }
                }
            }
        }
    }
}

/**
 * Lines falling from a column at [x].
 *
 * @param chosen 0: they fade away on the way down. 1: they spread out over the button. In between
 *     they swing from one to the other.
 */
private fun DrawScope.drawFall(x: Float, lines: Int, chosen: Float) {
    if (x < -60.dp.toPx() || x > size.width + 60.dp.toPx()) return
    val stretch = size.height / 136.dp.toPx()
    val spread = (3 * lines).coerceAtMost(46).dp.toPx()
    val target = min(size.width - 48.dp.toPx(), 340.dp.toPx()) * 0.76f
    fun mix(free: Float, caught: Float) = free + (caught - free) * chosen
    fun down(dp: Float) = dp.dp.toPx() * stretch

    val fade = Brush.verticalGradient(listOf(WindTunnel.Milk.copy(alpha = 0.75f), WindTunnel.Milk.copy(alpha = 0f)), 0f, down(116f))
    for (i in 0 until lines) {
        val t = if (lines == 1) 0f else i / (lines - 1f) - 0.5f
        val from = x + t * spread
        val drift = from - center.x
        val end = center.x + t * target
        val path = Path().apply {
            moveTo(from, 0f)
            cubicTo(
                from,
                mix(down(40f), down(56f)),
                mix(from + drift * 0.10f, end),
                mix(down(60f), down(48f)),
                mix(from + drift * 0.16f, end),
                mix(down(116f), size.height + 4.dp.toPx())
            )
        }
        if (chosen < 1f) drawPath(path, fade, alpha = 1 - chosen, style = roundStroke(1.2.dp.toPx()))
        if (chosen > 0f) {
            val color = FALL_COLORS[i % FALL_COLORS.size]
            drawPath(path, color, 0.12f * chosen, roundStroke(6.dp.toPx()))
            drawPath(path, color, chosen, roundStroke(2.dp.toPx()))
        }
    }
}

private val FALL_COLORS get() = listOf(WindTunnel.Coral, WindTunnel.Saffron, WindTunnel.Coral, WindTunnel.Rose)

@Composable
private fun DownloadButton(state: DownloadSheetState, onClick: () -> Unit) {
    val enabled = state.isReady && state.option != null
    val size = state.option?.bytes ?: 0
    Box(
        Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .height(BUTTON)
            .clip(CircleShape)
            .background(WindTunnel.Coral)
            .clickable(enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (size > 0) stringResource(R.string.download_sheet_start, formatSize(size)) else stringResource(R.string.download),
            color = WindTunnel.CoralInk.copy(alpha = if (enabled) 1f else 0.5f),
            style = WindTunnel.Button
        )
    }
}

@Composable
private fun OpenWith(onChosen: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().height(OPEN_WITH).padding(horizontal = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        for ((label, key) in OPEN_WITH_CHOICES) {
            Text(
                stringResource(label),
                Modifier.clip(CircleShape).clickable(role = Role.Button) { onChosen(key) }.padding(horizontal = 9.dp, vertical = 11.dp),
                WindTunnel.Milk.copy(alpha = 0.9f),
                maxLines = 1,
                style = WindTunnel.Small
            )
        }
    }
}

private val OPEN_WITH_CHOICES = listOf(
    R.string.play to R.string.video_player_key,
    R.string.download_sheet_background to R.string.background_player_key,
    R.string.download_sheet_popup to R.string.popup_player_key,
    R.string.download_sheet_playlist to R.string.add_to_playlist_key,
    R.string.download_sheet_info to R.string.show_info_key
)

// ---------------------------------------------------------------------- while the streams are looked up

/** The same panel, only lower: a ring closes in the place of the picture. */
@Composable
private fun LoadingSheet(title: String, onDismiss: () -> Unit) {
    val turning = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            turning.snapTo(0f)
            turning.animateTo(1f, tween(1700, easing = FastOutSlowInEasing))
        }
    }
    CrestedSheet(
        onDismiss = onDismiss,
        canBeWide = false,
        picture = { place ->
            Canvas(place) {
                val width = 4.dp.toPx()
                val box = Size(size.width - width, size.height - width)
                val start = Offset(width / 2, width / 2)
                drawCircle(WindTunnel.Well)
                drawArc(WindTunnel.Milk, 0f, 360f, false, start, box, 0.3f, roundStroke(1.dp.toPx()))
                // closes from the top down both sides, then opens again the same way
                val t = turning.value
                val from = if (t < 0.5f) 0f else (t - 0.5f) * 360f
                val to = if (t < 0.5f) t * 360f else 180f
                for (side in listOf(1f, -1f)) {
                    drawArc(WindTunnel.Coral, -90f + side * from, side * (to - from), false, start, box, style = roundStroke(width))
                }
            }
        }
    ) { _, _ ->
        Text(title, Modifier.padding(horizontal = 24.dp), textAlign = TextAlign.Center, style = WindTunnel.HeroTitle)
        Box(Modifier.navigationBarsPadding().height(34.dp))
    }
}
