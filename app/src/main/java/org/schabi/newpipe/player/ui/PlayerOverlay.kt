package org.schabi.newpipe.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.schabi.newpipe.R
import org.schabi.newpipe.download.formatClock
import org.schabi.newpipe.player.Clock
import org.schabi.newpipe.player.CurrentScene
import org.schabi.newpipe.player.FULL_HEAD_RADIUS
import org.schabi.newpipe.player.FULL_TIMELINE
import org.schabi.newpipe.player.LocalPlayer
import org.schabi.newpipe.player.SHADE
import org.schabi.newpipe.player.TimeLeft
import org.schabi.newpipe.player.Timeline
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.LimitedTextSize
import org.schabi.newpipe.windtunnel.TunnelSpinner
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.WindTunnelOnVideo as WindTunnel
import org.schabi.newpipe.windtunnel.fadesWhereMoreFollows
import org.schabi.newpipe.windtunnel.roundStroke

/** Where the overlay is drawn, which decides how much fits on it. */
private enum class Room {
    /** The small window on top of other apps. */
    POPUP,

    /** At the top of the page of the video. */
    PAGE,
    FULL_SCREEN
}

/** Everything on top of an online video. */
@Composable
fun PlayerOverlay(state: PlayerOverlayState) = LimitedTextSize {
    Box(Modifier.fillMaxSize()) {
        // another video is on its way, so there is nothing to see yet
        if (state.loading == PlayerLoading.VIDEO) Box(Modifier.fillMaxSize().background(Color.Black))
        val room = when {
            state.isPopup -> Room.POPUP
            state.isFullScreen -> Room.FULL_SCREEN
            else -> Room.PAGE
        }
        AnimatedVisibility(state.isShown, enter = fadeIn(tween(state.fadeMs)), exit = fadeOut(tween(state.fadeMs))) {
            Glide(state)
            Controls(state, room)
        }
        if (state.loading != PlayerLoading.NOTHING) Spinner(room)
        Gust(state.gust)
        Slide(state.slide)
        AnimatedVisibility(state.isAboutToClose, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(WindTunnel.Coral.copy(alpha = 0.72f)), Alignment.Center) { Icon(WindTunnelIcons.Close, null, Modifier.size(40.dp), WindTunnel.CoralInk) }
        }
    }
}

/** Runs around the place of the play button, which can still be used while more is being loaded. */
@Composable
private fun Spinner(room: Room) = BoxWithConstraints(Modifier.fillMaxSize().padding(room.edges()), Alignment.Center) {
    TunnelSpinner(Modifier.padding(bottom = room.lift), (86 * room.scale(maxHeight.value) + 16).dp, 3.5.dp)
}

/** How large the buttons in the middle are. */
private fun Room.scale(height: Float) = when (this) {
    Room.FULL_SCREEN -> (height / 430f).coerceIn(0.72f, 1f)
    Room.PAGE -> (height / 330f).coerceIn(0.6f, 0.86f)
    Room.POPUP -> (height / 300f).coerceIn(0.42f, 0.8f)
}

/** Moves them up a bit where there is much below them. */
private val Room.lift get() = if (this == Room.FULL_SCREEN) 26.dp else 0.dp

/** What to keep clear of: the system bars and the camera, in full screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Room.edges(): PaddingValues {
    if (this != Room.FULL_SCREEN) return PaddingValues()
    val bars = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
    return with(LocalDensity.current) {
        // the same on both sides, to keep the buttons in the middle
        val side = maxOf(bars.getLeft(this, LayoutDirection.Ltr), bars.getRight(this, LayoutDirection.Ltr)).toDp() + 10.dp
        PaddingValues(side, bars.getTop(this).toDp(), side, bars.getBottom(this).toDp())
    }
}

/** The player tells once a second where it is. In between the marker is moved along by looking. */
@Composable
private fun Glide(state: PlayerOverlayState) {
    LaunchedEffect(state.playAction, state.isScrubbing, state.durationMs) {
        while (state.playAction == PlayAction.PAUSE && !state.isScrubbing && state.durationMs > 0) {
            delay(LocalPlayer.tickFor(state.durationMs))
            state.showPosition(state.events.currentPosition())
        }
    }
}

@Composable
private fun Controls(state: PlayerOverlayState, room: Room) {
    val density = LocalDensity.current
    val edges = room.edges()
    val side = edges.calculateLeftPadding(LayoutDirection.Ltr)
    Box(Modifier.fillMaxSize().background(if (room == Room.FULL_SCREEN) FULL_SHADE else SMALL_SHADE)) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(edges)) {
            val width = maxWidth.value
            val height = maxHeight.value
            // makes room for the preview
            AnimatedVisibility(!state.isScrubbing, enter = fadeIn(), exit = fadeOut()) { TopRow(state, room, width) }
            PlayButtons(state, room, height, Modifier.align(Alignment.Center).padding(bottom = room.lift))

            // what lies above the timeline goes with the finger
            var below by remember { mutableStateOf(0.dp) }
            if (state.isScrubbing) Preview(state, width, height, below)
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = if (room == Room.POPUP) 4.dp else 0.dp).onSizeChanged { below = with(density) { it.height.toDp() } }) { Bottom(state, room, width, height, side) }
        }
    }
}

private val FULL_SHADE = Brush.verticalGradient(0f to SHADE.copy(alpha = 0.82f), 0.3f to SHADE.copy(alpha = 0.3f), 0.55f to SHADE.copy(alpha = 0.4f), 1f to SHADE.copy(alpha = 0.94f))
private val SMALL_SHADE = Brush.verticalGradient(0f to SHADE.copy(alpha = 0.72f), 0.35f to SHADE.copy(alpha = 0.34f), 0.6f to SHADE.copy(alpha = 0.42f), 1f to SHADE.copy(alpha = 0.92f))

// ---------------------------------------------------------------------- top

@Composable
private fun TopRow(state: PlayerOverlayState, room: Room, width: Float) {
    val tap = state.events::onControl
    Row(
        Modifier
            .fillMaxWidth()
            // a finger that starts up here can pull the whole page down, even in full screen; it must not count as a tap on the video
            .then(if (room == Room.FULL_SCREEN) Modifier.pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } } else Modifier)
            .padding(horizontal = if (room == Room.POPUP) 2.dp else 5.dp, vertical = if (room == Room.POPUP) 0.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (room) {
            Room.FULL_SCREEN -> {
                IconTap(WindTunnelIcons.Back, stringResource(R.string.local_player_exit_full_screen), { tap(PlayerControl.FULL_SCREEN) })
                Column(Modifier.weight(1f).padding(start = 3.dp, end = 10.dp)) {
                    Text(state.title, Modifier.basicMarquee(iterations = Int.MAX_VALUE), maxLines = 1, style = WindTunnel.EpisodeTitle.copy(fontSize = 15.5.sp))
                    if (state.channel.isNotEmpty()) Text(state.channel, color = WindTunnel.Milk.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = WindTunnel.Small)
                }
            }

            Room.PAGE -> {
                IconTap(WindTunnelIcons.Close, stringResource(R.string.close), { tap(PlayerControl.CLOSE) }, iconSize = 20.dp)
                Spacer(Modifier.weight(1f))
                WordTap(state.quality, stringResource(R.string.player_quality)) { tap(PlayerControl.QUALITY) }
                WordTap(state.speed, stringResource(R.string.playback_speed_control)) { tap(PlayerControl.SPEED) }
            }

            Room.POPUP -> {
                WordTap(state.quality, stringResource(R.string.player_quality)) { tap(PlayerControl.QUALITY) }
                WordTap(state.speed, stringResource(R.string.playback_speed_control)) { tap(PlayerControl.SPEED) }
                if (width > 330) WordTap(state.audioTrack, stringResource(R.string.audio_track), Modifier.weight(1f, fill = false)) { tap(PlayerControl.AUDIO_TRACK) }
                Spacer(Modifier.weight(1f))
            }
        }
        if (state.hasCaptions) IconTap(WindTunnelIcons.Captions, stringResource(R.string.local_player_captions), { tap(PlayerControl.CAPTIONS) }, tint = if (state.areCaptionsOn) WindTunnel.Saffron else WindTunnel.Milk)
        if (room == Room.POPUP) {
            IconTap(WindTunnelIcons.FullScreen, stringResource(R.string.toggle_fullscreen), { tap(PlayerControl.OPEN_PAGE) }, iconSize = 20.dp)
        } else {
            if (state.hasChapters) IconTap(WindTunnelIcons.Chapters, stringResource(R.string.chapters), { tap(PlayerControl.CHAPTERS) })
            if (state.hasQueue) IconTap(WindTunnelIcons.Queue, stringResource(R.string.open_play_queue), { tap(PlayerControl.QUEUE) })
            HeldIcon(WindTunnelIcons.More, stringResource(R.string.more_options), state, PlayerControl.MORE)
        }
    }
}

/** A short word that says what is chosen, and changes it. */
@Composable
private fun WordTap(word: String, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (word.isEmpty()) return
    Text(
        word,
        modifier.clip(CircleShape).clickable(role = Role.DropdownList, onClickLabel = description, onClick = onClick).padding(horizontal = 9.dp, vertical = 14.dp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = WindTunnel.LabelStrong
    )
}

@Composable
private fun HeldIcon(icon: ImageVector, description: String, state: PlayerOverlayState, control: PlayerControl) = Box(
    Modifier
        .size(width = 40.dp, height = 48.dp)
        .clip(CircleShape)
        .combinedClickable(role = Role.Button, onLongClick = { state.events.onControlHeld(control) }) { state.events.onControl(control) },
    Alignment.Center
) { Icon(icon, description, Modifier.size(22.dp)) }

// ---------------------------------------------------------------------- middle

@Composable
private fun PlayButtons(state: PlayerOverlayState, room: Room, height: Float, modifier: Modifier) {
    val scale = room.scale(height)
    val focus = remember { FocusRequester() }
    val view = LocalView.current
    LaunchedEffect(state.focusRequests) { if (state.focusRequests > 0 && !view.isInTouchMode) runCatching { focus.requestFocus() } }
    AnimatedVisibility(
        state.arePlayButtonsShown && state.loading != PlayerLoading.VIDEO,
        modifier,
        enter = fadeIn(tween(200)) + scaleIn(tween(200), 0.7f),
        exit = fadeOut(tween(100)) + scaleOut(tween(100), 0.7f)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((30 * scale).dp), verticalAlignment = Alignment.CenterVertically) {
            SideButton(state.hasPrevious, WindTunnelIcons.NextMark, true, stringResource(R.string.previous_stream), (56 * scale).dp) { state.events.onControl(PlayerControl.PREVIOUS) }
            Box(
                Modifier
                    .size((86 * scale).dp)
                    .keepsTheTouch()
                    .clip(CircleShape)
                    .background(WindTunnel.Milk)
                    .focusRequester(focus)
                    .clickable(role = Role.Button) { state.events.onControl(PlayerControl.PLAY) },
                Alignment.Center
            ) {
                Crossfade(state.playAction, animationSpec = tween(160), label = "play") { action ->
                    Icon(
                        when (action) {
                            PlayAction.PLAY -> WindTunnelIcons.Play
                            PlayAction.PAUSE -> WindTunnelIcons.Pause
                            PlayAction.REPLAY -> WindTunnelIcons.Retry
                        },
                        stringResource(
                            when (action) {
                                PlayAction.PLAY -> R.string.play
                                PlayAction.PAUSE -> R.string.pause
                                PlayAction.REPLAY -> R.string.replay
                            }
                        ),
                        Modifier.size((31 * scale).dp),
                        WindTunnel.Ink
                    )
                }
            }
            SideButton(state.hasNext, WindTunnelIcons.NextMark, false, stringResource(R.string.next_stream), (56 * scale).dp) { state.events.onControl(PlayerControl.NEXT) }
        }
    }
}

/** Keeps its place when there is nothing to go to, so that the other buttons stay where they are. */
@Composable
private fun SideButton(exists: Boolean, icon: ImageVector, mirrored: Boolean, description: String, size: Dp, onClick: () -> Unit) {
    if (!exists) {
        Spacer(Modifier.size(size))
        return
    }
    Box(
        Modifier
            .size(size)
            .keepsTheTouch()
            .clip(CircleShape)
            .background(WindTunnel.Control.copy(alpha = 0.86f))
            .border(1.5.dp, WindTunnel.Milk.copy(alpha = 0.75f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        Alignment.Center
    ) { Icon(icon, null, Modifier.size(size * 0.46f).then(if (mirrored) Modifier.mirrored() else Modifier)) }
}

private fun Modifier.mirrored() = graphicsLayer { scaleX = -1f }

// ---------------------------------------------------------------------- bottom

@Composable
private fun Bottom(state: PlayerOverlayState, room: Room, width: Float, height: Float, side: Dp) {
    val tiny = room == Room.POPUP && height < 150
    val full = room == Room.FULL_SCREEN
    if (!tiny) {
        Row(Modifier.fillMaxWidth().padding(start = if (full) 14.dp else 13.dp, end = if (full) 14.dp else 5.dp), Arrangement.SpaceBetween, Alignment.Bottom) {
            when (room) {
                Room.FULL_SCREEN -> Clock(state, WindTunnel.Clock.copy(fontSize = 30.sp, lineHeight = 32.sp))
                Room.PAGE -> Clock(state, WindTunnel.Clock.copy(fontSize = 21.sp, lineHeight = 24.sp), Modifier.padding(bottom = 1.dp))
                Room.POPUP -> Clock(state, WindTunnel.LabelStrong)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                when {
                    state.isLive -> LiveTap(state, Modifier.padding(bottom = if (full) 3.dp else 1.dp))
                    full -> TimeLeft(state, Modifier.padding(bottom = 3.dp), oneLine = true)
                    state.durationMs > 0 -> Text(formatClock(state.durationMs), Modifier.padding(bottom = 3.dp, end = if (room == Room.PAGE && state.canChangeFullScreen) 4.dp else 8.dp), WindTunnel.Milk.copy(alpha = 0.85f), style = if (room == Room.PAGE) WindTunnel.Label else WindTunnel.Small)
                }
                if (room == Room.PAGE && state.canChangeFullScreen) {
                    Box(
                        Modifier.offset(y = 6.dp).size(width = 42.dp, height = 40.dp).clip(CircleShape).clickable(role = Role.Button) { state.events.onControl(PlayerControl.FULL_SCREEN) },
                        Alignment.Center
                    ) { Icon(WindTunnelIcons.FullScreen, stringResource(R.string.toggle_screen_orientation), Modifier.size(21.dp)) }
                }
            }
        }
    }

    val lines = when {
        full -> CurrentScene.BAND_LINES_SLIM
        room == Room.PAGE -> 6
        else -> 4
    }
    val headRadius = when {
        full -> FULL_HEAD_RADIUS
        room == Room.PAGE -> 10f
        else -> 7f
    }
    val high = when {
        full -> FULL_TIMELINE
        room == Room.PAGE -> 38f
        else -> 27f
    }
    val scene = remember(width, lines, high, side) { CurrentScene(width, high, high / 2, emptyList(), lines, side.value) }
    Timeline(state, scene, headRadius, Modifier.fillMaxWidth().height(high.dp).keepsTheTouch(), chapters = true) { state.loaded }
    if (full) FullScreenActions(state)
}

/** Says that this is live, and goes back to now if one has fallen behind. */
@Composable
private fun LiveTap(state: PlayerOverlayState, modifier: Modifier) = Row(
    modifier
        .clip(CircleShape)
        .background(if (state.isAtLiveEdge) WindTunnel.Coral else WindTunnel.Control)
        .clickable(enabled = !state.isAtLiveEdge, role = Role.Button) { state.events.onControl(PlayerControl.LIVE) }
        .padding(horizontal = 12.dp, vertical = 5.dp),
    Arrangement.spacedBy(7.dp),
    Alignment.CenterVertically
) {
    val ink = if (state.isAtLiveEdge) WindTunnel.CoralInk else WindTunnel.Milk
    Box(Modifier.size(7.dp).background(ink, CircleShape))
    Text(stringResource(R.string.duration_live), color = ink, style = WindTunnel.LabelStrong)
}

/** With their names, as there is room for them. */
@Composable
private fun FullScreenActions(state: PlayerOverlayState) = LimitedTextSize(1.05f) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val scroll = rememberScrollState()
        Row(Modifier.weight(1f).fadesWhereMoreFollows(scroll).horizontalScroll(scroll), Arrangement.spacedBy(8.dp)) {
            NamedTap(WindTunnelIcons.Film, state.quality, stringResource(R.string.player_quality)) { state.events.onControl(PlayerControl.QUALITY) }
            NamedTap(WindTunnelIcons.Speed, state.speed, stringResource(R.string.playback_speed_control)) { state.events.onControl(PlayerControl.SPEED) }
            NamedTap(WindTunnelIcons.Volume, state.audioTrack, stringResource(R.string.audio_track)) { state.events.onControl(PlayerControl.AUDIO_TRACK) }
        }
        if (state.canChangeFullScreen) NamedTap(WindTunnelIcons.ExitFullScreen, stringResource(R.string.local_player_exit_full_screen), "") { state.events.onControl(PlayerControl.FULL_SCREEN) }
    }
}

@Composable
private fun NamedTap(icon: ImageVector, name: String, description: String, onClick: () -> Unit) {
    if (name.isEmpty()) return
    Row(
        Modifier.height(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = description.ifEmpty { null }, onClick = onClick).padding(horizontal = 8.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(22.dp))
        Text(name, maxLines = 1, style = WindTunnel.Label.copy(fontSize = 13.sp))
    }
}

/** What the video looks like where the finger is, when that is, and which chapter it belongs to. */
@Composable
private fun BoxScope.Preview(state: PlayerOverlayState, width: Float, height: Float, below: Dp) {
    val time by remember(state) { derivedStateOf { formatClock(state.positionMs) } }
    val picture = state.previewPicture
    val part = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
    // small pictures look bad when they are blown up
    val density = LocalDensity.current.density
    val pictureWidth = if (picture == null) 0f else minOf(width * 0.3f, picture.width * 2.5f / density, (height - below.value - 44f).coerceAtLeast(40f) * picture.width / picture.height)
    val block = maxOf(pictureWidth, minOf(230f, width * 0.6f))
    val left = (19 + (width - 38) * part - block / 2).coerceIn(4f, (width - block - 4f).coerceAtLeast(4f))
    // the block may be wider than what is in it, so that follows the finger to the very ends
    val shift = (19 + (width - 38) * part - block / 2) - left
    Column(
        Modifier.align(Alignment.BottomStart).offset(x = left.dp).padding(bottom = below + 4.dp).width(block.dp),
        Arrangement.spacedBy(6.dp),
        when {
            shift < -8 -> Alignment.Start
            shift > 8 -> Alignment.End
            else -> Alignment.CenterHorizontally
        }
    ) {
        if (picture != null) {
            Image(
                remember(picture) { picture.asImageBitmap() },
                null,
                Modifier
                    .size(pictureWidth.dp, (pictureWidth * picture.height / picture.width).dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, WindTunnel.Milk.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                contentScale = ContentScale.FillBounds
            )
        }
        if (state.previewChapter.isNotEmpty()) {
            Text(
                state.previewChapter,
                Modifier.background(WindTunnel.Night.copy(alpha = 0.78f), CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = WindTunnel.Small
            )
        }
        if (state.isPopup && height < 150) Text(time, style = WindTunnel.LabelStrong)
    }
}

// ---------------------------------------------------------------------- gestures

/** How loud or how bright, while a finger slides up and down. */
@Composable
private fun BoxScope.Slide(slide: SlideLevel?) {
    // what was there stays while it fades out
    var last by remember { mutableStateOf(slide) }
    if (slide != null) last = slide
    AnimatedVisibility(slide != null, Modifier.align(Alignment.Center), enter = fadeIn(tween(200)) + scaleIn(tween(200), 0.8f), exit = fadeOut(tween(200, 200)) + scaleOut(tween(200, 200), 0.8f)) {
        val shown = last ?: return@AnimatedVisibility
        val color = if (shown.isVolume) WindTunnel.Coral else WindTunnel.Saffron
        Box(
            Modifier.size(128.dp).background(WindTunnel.Night.copy(alpha = 0.72f), CircleShape).drawBehind {
                val inset = 9.dp.toPx()
                val box = Size(size.width - 2 * inset, size.height - 2 * inset)
                drawCircle(WindTunnel.Milk, box.width / 2, alpha = 0.28f, style = Stroke(1.dp.toPx()))
                if (shown.level > 0f) drawArc(color, -90f, 360f * shown.level, false, Offset(inset, inset), box, style = roundStroke(5.dp.toPx()))
            },
            Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (!shown.isVolume) {
                        WindTunnelIcons.Light
                    } else if (shown.level <= 0f) {
                        WindTunnelIcons.Mute
                    } else {
                        WindTunnelIcons.Volume
                    },
                    null,
                    Modifier.size(34.dp)
                )
                Text("${(shown.level * 100).roundToInt()} %", Modifier.widthIn(min = 52.dp), textAlign = TextAlign.Center, style = WindTunnel.LabelStrong)
            }
        }
    }
}

/** Keeps the page from being dragged away when the finger on this moves a bit. */
@Composable
private fun Modifier.keepsTheTouch(): Modifier {
    val view = LocalView.current
    return pointerInput(view) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            view.parent?.requestDisallowInterceptTouchEvent(true)
        }
    }
}
