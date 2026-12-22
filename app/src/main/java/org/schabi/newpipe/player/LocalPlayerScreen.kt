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
import org.schabi.newpipe.windtunnel.Obstacle
import org.schabi.newpipe.windtunnel.VideoPicture
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons

/** What the screen has to leave to the activity. */
internal interface LocalPlayerEvents {
    val canPopOut: Boolean
    fun close()
    fun showFullScreen(full: Boolean)
    fun popOut()
    fun addBookmark()
    fun goToBookmark(next: Boolean)
    fun pickCaptions()
    fun castTo(receiver: AirPlayReceiver)
}

/** What is known about the video from outside. */
internal class VideoLabel(val title: String, val channel: String?, val videoId: String?)

/**
 * @param full the video takes the whole screen, with controls on top that hide by themselves
 * @param popped the activity is only a small floating window, so there is no room for controls
 */
@Composable
internal fun LocalPlayerScreen(
    player: LocalPlayer,
    view: StyledPlayerView,
    label: VideoLabel,
    receivers: List<AirPlayReceiver>,
    full: Boolean,
    popped: Boolean,
    events: LocalPlayerEvents
) {
    var sheet by rememberSaveable { mutableStateOf<PlayerSheet?>(null) }

    /** Whether the controls are up in full screen. They step aside while captions are adjusted. */
    var controls by rememberSaveable { mutableStateOf(true) }
    val controlsShown = controls && sheet != PlayerSheet.CAPTIONS
    BackHandler(full && !popped) { events.showFullScreen(false) }

    val wide = full || popped
    BoxWithConstraints(Modifier.fillMaxSize().background(if (wide) Brush.verticalGradient(listOf(Color.Black, Color.Black)) else WindTunnel.PlayerBackground)) {
        val statusBar = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
        val videoTop = statusBar + TOP_BAR
        val videoHeight = maxWidth * 9 / 16

        // one and the same view in every mode, so that playback goes on undisturbed
        val place = if (wide) Modifier.fillMaxSize() else Modifier.padding(top = videoTop).fillMaxWidth().height(videoHeight)
        Box(place.background(Color.Black), contentAlignment = Alignment.Center) {
            AndroidView({ view }, Modifier.fillMaxSize(), update = {
                it.subtitleView?.apply(player.captionStyle, popped)
                // the captions sit where the full screen timeline is
                it.subtitleView?.alpha = if (full && !popped && controlsShown) 0f else 1f
            })
            if (player.isAudioOnly) SoundCover(label.videoId, wide)
            if (player.failed) Text(stringResource(R.string.local_player_failed), style = WindTunnel.Label)
        }

        when {
            popped -> Unit

            full -> LimitedTextSize { FullScreenControls(player, label, controlsShown, { controls = it }, sheet != null, events) { sheet = it } }

            else -> LimitedTextSize {
                TopBar(label, player.captionsShown, events, Modifier.padding(top = statusBar + 2.dp), events::close) { sheet = it }
                Box(
                    place.clickable(
                        interactionSource = null,
                        indication = null,
                        onClickLabel = stringResource(if (player.isPlaying) R.string.pause else R.string.local_player_play),
                        onClick = player::togglePlaying
                    )
                )
                PageControls(player, Modifier.padding(top = videoTop + videoHeight), events) { sheet = it }
            }
        }
    }

    if (!popped) sheet?.let { PlayerSheets(it, player, receivers, events) { sheet = null } }
}

private fun SubtitleView.apply(style: CaptionStyle, popped: Boolean) {
    setApplyEmbeddedStyles(false)
    setStyle(
        CaptionStyleCompat(
            style.color,
            android.graphics.Color.argb(style.backgroundAlpha, 0, 0, 0),
            android.graphics.Color.TRANSPARENT,
            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
            android.graphics.Color.BLACK,
            null
        )
    )
    if (popped) {
        setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION)
    } else {
        setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, style.size)
    }
}

/** The preview picture, where there is only sound. */
@Composable
private fun SoundCover(videoId: String?, wide: Boolean) {
    val pictures = remember(videoId) {
        if (videoId != null) listOf(WatchProgressHelper.largeThumbnailUrlForId(videoId), WatchProgressHelper.thumbnailUrlForId(videoId)) else emptyList()
    }
    Box(Modifier.fillMaxSize().background(if (wide) Color.Black else WindTunnel.Well), contentAlignment = Alignment.Center) {
        VideoPicture(pictures, Modifier.fillMaxSize(), if (wide) ContentScale.Fit else ContentScale.Crop) {
            Icon(WindTunnelIcons.Sound, null, Modifier.size(64.dp), WindTunnel.Milk.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun TopBar(
    label: VideoLabel,
    captionsShown: Boolean,
    events: LocalPlayerEvents,
    modifier: Modifier,
    onBack: () -> Unit,
    onSheet: (PlayerSheet) -> Unit
) {
    Row(modifier.fillMaxWidth().padding(start = 5.dp, end = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTap(WindTunnelIcons.Back, stringResource(R.string.close), onBack)
        Column(Modifier.weight(1f).padding(start = 3.dp, end = 6.dp)) {
            Text(label.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.EpisodeTitle.copy(fontSize = 15.5.sp))
            if (label.channel != null) {
                Text(label.channel, color = WindTunnel.Milk.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.Small)
            }
        }
        IconTap(
            WindTunnelIcons.Captions,
            stringResource(R.string.local_player_captions),
            { onSheet(PlayerSheet.CAPTIONS) },
            tint = if (captionsShown) WindTunnel.Saffron else WindTunnel.Milk
        )
        IconTap(WindTunnelIcons.AirPlay, stringResource(R.string.local_player_airplay), { onSheet(PlayerSheet.AIRPLAY) })
        if (events.canPopOut) IconTap(WindTunnelIcons.PopOut, stringResource(R.string.local_player_pop_out), events::popOut)
    }
}

// ---------------------------------------------------------------------- upright: everything below the video

@Composable
private fun PageControls(player: LocalPlayer, modifier: Modifier, events: LocalPlayerEvents, onSheet: (PlayerSheet) -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val inset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
        val width = maxWidth.value
        val height = maxHeight.value

        // centres of the rows, spread over the space there is
        val timelineY = 78f
        val actionsY = height - inset.value - 22f
        val room = actionsY - 138f
        val clockY = 112f + room * 0.22f
        val controlsY = 112f + room * 0.66f
        val scale = min(width / 360f, room / 290f).coerceIn(0.7f, 1.15f)

        val clock by remember(player) { derivedStateOf { formatClock(player.positionMs) } }
        val left by remember(player) { derivedStateOf { formatClock(player.durationMs - player.positionMs) } }
        val total = formatClock(player.durationMs)

        // the lines leave room for the widest digits, so that they do not twitch every second
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current.density
        val clockWidth = remember(clock.length, density) { measurer.measure(clock.widest(), WindTunnel.Clock).size.width / density }
        val widestLeft = stringResource(R.string.downloads_time_left, left.widest())
        val widestTotal = stringResource(R.string.local_player_of_total, total.widest())
        val leftWidth = remember(widestLeft, widestTotal, density) {
            listOf(widestLeft, widestTotal).maxOf { measurer.measure(it, WindTunnel.LabelStrong).size.width } / density
        }

        val scene = remember(width, height, player.bookmarks, player.durationMs, clockWidth, leftWidth, controlsY, scale) {
            CurrentScene(
                width = width,
                height = height,
                timelineY = timelineY,
                marks = player.bookmarks.map { player.xOf(it, width) },
                headRadius = HEAD_RADIUS,
                still = listOf(
                    box(17f, 24f + clockWidth + 22f, clockY, 25f),
                    box(width - 24f - leftWidth - 12f, width - 18f, clockY, 22f)
                ) + CONTROLS.map { (x, radius) ->
                    Obstacle.circle(width / 2 + x * scale, controlsY, (radius + 4f) * scale)
                }
            )
        }
        Timeline(player, scene, Modifier.fillMaxSize())

        // times of the bookmarks, as far as they have room next to each other
        var last = -100f
        for (mark in player.bookmarks) {
            val x = player.xOf(mark, width)
            if (x - last < 42f) continue
            last = x
            Text(
                formatClock(mark),
                Modifier.centerAt(x.dp, (timelineY - 54f).dp),
                WindTunnel.Milk.copy(alpha = 0.85f),
                style = WindTunnel.Small.copy(fontSize = 12.sp)
            )
        }

        Text(clock, Modifier.padding(start = 24.dp).centerAt(null, clockY.dp), style = WindTunnel.Clock)
        TimeLeft(left, total, Modifier.align(Alignment.TopEnd).padding(end = 24.dp).centerAt(null, clockY.dp))

        PlayControls(player, events, scale) { index, control ->
            Box(Modifier.centerAt((width / 2 + CONTROLS[index].first * scale).dp, controlsY.dp)) { control() }
        }

        Actions(
            player,
            events,
            false,
            Modifier.align(Alignment.BottomCenter).padding(start = 17.dp, end = 17.dp, bottom = (inset - 2.dp).coerceAtLeast(0.dp)),
            onSheet
        )
    }
}

private fun box(left: Float, right: Float, y: Float, halfHeight: Float) = Obstacle((left + right) / 2, y, (right - left) / 2, halfHeight, 24f, y)

/** Distance from the middle and radius of the round buttons: bookmark, back, play, forward, bookmark. */
private val CONTROLS = listOf(-142f to 21f, -77f to 25f, 0f to 45f, 77f to 25f, 142f to 21f)

@Composable
private fun PlayControls(player: LocalPlayer, events: LocalPlayerEvents, scale: Float, place: @Composable (index: Int, control: @Composable () -> Unit) -> Unit) {
    fun size(index: Int) = (CONTROLS[index].second * 2 * scale).dp
    val back = (LocalPlayer.BACK_MS / 1000).toInt()
    val forward = (LocalPlayer.FORWARD_MS / 1000).toInt()

    place(0) { RoundButton(size(0), stringResource(R.string.local_player_bookmark_previous), { events.goToBookmark(false) }, icon = WindTunnelIcons.PreviousMark) }
    place(1) { RoundButton(size(1), stringResource(R.string.local_player_back_seconds, back), { player.skip(-LocalPlayer.BACK_MS) }, text = "$back") }
    place(2) {
        Box(
            Modifier
                .size(size(2))
                .clip(CircleShape)
                .background(WindTunnel.Milk)
                .clickable(role = Role.Button, onClick = player::togglePlaying),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (player.isPlaying) WindTunnelIcons.Pause else WindTunnelIcons.Play,
                stringResource(if (player.isPlaying) R.string.pause else R.string.local_player_play),
                Modifier.size((30 * scale).dp),
                WindTunnel.Ink
            )
        }
    }
    place(3) { RoundButton(size(3), stringResource(R.string.local_player_forward_seconds, forward), { player.skip(LocalPlayer.FORWARD_MS) }, text = "$forward") }
    place(4) { RoundButton(size(4), stringResource(R.string.local_player_bookmark_next), { events.goToBookmark(true) }, icon = WindTunnelIcons.NextMark) }
}

@Composable
private fun RoundButton(size: Dp, description: String, onClick: () -> Unit, icon: ImageVector? = null, text: String = "") {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(WindTunnel.Control)
            .border(1.5.dp, WindTunnel.Milk.copy(alpha = 0.75f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(size * 0.48f)) else Text(text, style = WindTunnel.EpisodeTitle.copy(fontSize = 15.sp))
    }
}

@Composable
private fun TimeLeft(left: String, total: String, modifier: Modifier, oneLine: Boolean = false) {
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
private fun Actions(
    player: LocalPlayer,
    events: LocalPlayerEvents,
    full: Boolean,
    modifier: Modifier,
    onSheet: (PlayerSheet) -> Unit,
    brief: Boolean = false
) {
    // three labels in one row leave no room for larger letters
    LimitedTextSize(1.05f) {
        Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Action(WindTunnelIcons.Bookmark, stringResource(R.string.local_player_bookmark), events::addBookmark, stringResource(R.string.local_player_bookmarks)) {
                onSheet(PlayerSheet.BOOKMARKS)
            }
            Action(WindTunnelIcons.Speed, stringResource(R.string.local_player_speed, LocalPlayer.formatSpeed(player.speed)), { onSheet(PlayerSheet.SPEED) })
            Action(
                if (full) WindTunnelIcons.ExitFullScreen else WindTunnelIcons.FullScreen,
                stringResource(
                    when {
                        !full -> R.string.local_player_full_screen
                        brief -> R.string.local_player_exit
                        else -> R.string.local_player_exit_full_screen
                    }
                ),
                { events.showFullScreen(!full) }
            )
        }
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit, longClickLabel: String? = null, onLongClick: (() -> Unit)? = null) {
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
private const val HEAD_RADIUS = 17f
private const val EDGE = 19f

private fun LocalPlayer.xOf(ms: Long, width: Float): Float = EDGE + (width - 2 * EDGE) * if (durationMs > 0) (ms.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

private fun LocalPlayer.timeAt(x: Float, width: Float): Long = (((x - EDGE) / (width - 2 * EDGE)).coerceIn(0f, 1f) * durationMs).toLong()

/** The lines with the bookmarks and the current position on them. Drag anywhere on the band to seek, tap a bookmark to go there. */
@Composable
private fun Timeline(player: LocalPlayer, scene: CurrentScene, modifier: Modifier) {
    // in whole pixels: in a long video the marker needs seconds to move by one
    val density = LocalDensity.current.density
    val head by remember(player, scene.width, density) {
        derivedStateOf { (player.xOf(player.positionMs, scene.width) * density).roundToInt() / density }
    }
    val seconds by remember(player) { derivedStateOf { player.positionMs / 1000 } }
    val picture = rememberCurrent(scene) { head }
    Box(
        modifier.drawBehind {
            val start = Offset(-scene.bleed.dp.toPx(), 0f)
            picture.rest?.let { drawImage(it, start) }
            picture.timeline?.let { drawImage(it, start) }
            val y = scene.timelineY.dp.toPx()
            for (mark in scene.marks) {
                val center = Offset(mark.dp.toPx(), y)
                val passed = mark <= head
                drawCircle(if (passed) WindTunnel.Saffron else MARK_AHEAD, MARK_RADIUS.dp.toPx(), center)
                drawCircle(if (passed) WindTunnel.Saffron else WindTunnel.Milk, MARK_RADIUS.dp.toPx(), center, style = Stroke(1.6.dp.toPx()))
            }
            val center = Offset(head.dp.toPx(), y)
            drawCircle(WindTunnel.Coral, scene.headRadius.dp.toPx(), center)
            drawCircle(WindTunnel.Ink, scene.headRadius.dp.toPx() * 0.3f, center)
        }
    ) {
        val marks by rememberUpdatedState(player.bookmarks)
        val description = stringResource(R.string.local_player_timeline)
        val position = stringResource(R.string.local_player_position, formatClock(seconds * 1000), formatClock(player.durationMs))
        Box(
            Modifier
                .offset(y = (scene.timelineY - TOUCH / 2).dp)
                .fillMaxWidth()
                .height(TOUCH.dp)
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
                .pointerInput(player, scene.width) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (player.durationMs <= 0) return@awaitEachGesture
                        down.consume()
                        val start = down.position.x.toDp().value
                        // grabbing the marker itself must not make it jump
                        val headX = player.xOf(player.positionMs, scene.width)
                        val grab = if (abs(headX - start) < GRAB) headX - start else 0f
                        var moved = false
                        var x = start
                        if (grab == 0f) player.scrubTo(player.timeAt(start, scene.width))
                        val released = drag(down.id) {
                            x += it.positionChange().x.toDp().value
                            moved = moved || abs(x - start) > viewConfiguration.touchSlop.toDp().value
                            if (moved) player.scrubTo(player.timeAt(x + grab, scene.width))
                            it.consume()
                        }
                        val mark = if (moved || !released) null else marks.minByOrNull { abs(player.xOf(it, scene.width) - start) }?.takeIf { abs(player.xOf(it, scene.width) - start) < GRAB }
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
}

private const val TOUCH = 72f
private const val GRAB = 20f
private val MARK_AHEAD = Color(0xFF0A3A42)

// ---------------------------------------------------------------------- full screen

@Composable
private fun FullScreenControls(
    player: LocalPlayer,
    label: VideoLabel,
    shown: Boolean,
    onShow: (Boolean) -> Unit,
    sheetOpen: Boolean,
    events: LocalPlayerEvents,
    onSheet: (PlayerSheet) -> Unit
) {
    var touches by remember { mutableIntStateOf(0) }
    val stay = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(CONTROLS_STAY_MS, containsControls = true) ?: CONTROLS_STAY_MS
    LaunchedEffect(shown, touches, player.isPlaying, player.isScrubbing, sheetOpen) {
        if (shown && player.isPlaying && !player.isScrubbing && !sheetOpen) {
            delay(stay)
            onShow(false)
        }
    }

    // as much room beside the camera as on the other side, to keep the buttons in the middle
    val side = with(LocalDensity.current) {
        val cutout = WindowInsets.displayCutout
        maxOf(cutout.getLeft(this, LayoutDirection.Ltr), cutout.getRight(this, LayoutDirection.Ltr)).toDp() + 10.dp
    }
    val toggle by rememberUpdatedState { onShow(!shown) }
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { toggle() } }
            // every touch of a button starts the countdown again
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).also { touches++ } } }
    ) {
        AnimatedVisibility(shown, enter = fadeIn(), exit = fadeOut()) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0f to SHADE.copy(alpha = 0.82f), 0.3f to SHADE.copy(alpha = 0.3f), 0.55f to SHADE.copy(alpha = 0.4f), 1f to SHADE.copy(alpha = 0.94f)))
                    .padding(horizontal = side, vertical = 6.dp)
            ) {
                val width = maxWidth.value
                val scale = (maxHeight.value / 430f).coerceIn(0.72f, 1f)
                val gap = ((width - CONTROLS.sumOf { it.second * 2.0 }.toFloat() * scale) / (CONTROLS.size + 1)).coerceIn(4f, 22f * scale)
                TopBar(label, player.captionsShown, events, Modifier, { events.showFullScreen(false) }, onSheet)

                Row(
                    Modifier.align(Alignment.Center).padding(bottom = 30.dp),
                    Arrangement.spacedBy(gap.dp),
                    Alignment.CenterVertically
                ) {
                    PlayControls(player, events, scale) { _, control -> control() }
                }

                Column(Modifier.align(Alignment.BottomCenter)) {
                    val clock by remember(player) { derivedStateOf { formatClock(player.positionMs) } }
                    val left by remember(player) { derivedStateOf { formatClock(player.durationMs - player.positionMs) } }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), Arrangement.SpaceBetween, Alignment.Bottom) {
                        Text(clock, style = WindTunnel.Clock.copy(fontSize = 30.sp, lineHeight = 32.sp))
                        TimeLeft(left, formatClock(player.durationMs), Modifier.padding(bottom = 3.dp), oneLine = true)
                    }
                    val scene = remember(width, side, player.bookmarks, player.durationMs) {
                        CurrentScene(width, FULL_TIMELINE, FULL_TIMELINE / 2, player.bookmarks.map { player.xOf(it, width) }, 14f, emptyList(), side.value)
                    }
                    Timeline(player, scene, Modifier.fillMaxWidth().height(FULL_TIMELINE.dp))
                    Actions(player, events, true, Modifier.padding(horizontal = 4.dp), onSheet, brief = width < 420)
                }
            }
        }
    }
}

private const val FULL_TIMELINE = 78f
private const val CONTROLS_STAY_MS = 3500L
private val SHADE = Color(0xFF04191F)

// ---------------------------------------------------------------------- helpers

private val TOP_BAR = 58.dp

private fun String.widest() = replace(Regex("\\d"), "0")

/** Puts the middle of something at a spot of the surrounding box; null keeps the position in that direction. */
private fun Modifier.centerAt(x: Dp?, y: Dp) = layout { measurable, constraints ->
    val content = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(content.width, 0) {
        content.place(if (x != null) x.roundToPx() - content.width / 2 else 0, y.roundToPx() - content.height / 2)
    }
}
