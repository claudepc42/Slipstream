package org.schabi.newpipe.fragments.detail

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.fragments.PageStatus
import org.schabi.newpipe.info_list.InfoEntries
import org.schabi.newpipe.info_list.SmallPicture
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.StreamTypeUtil
import org.schabi.newpipe.util.text.LinkedText
import org.schabi.newpipe.windtunnel.Choice
import org.schabi.newpipe.windtunnel.FlowList
import org.schabi.newpipe.windtunnel.IconTap
import org.schabi.newpipe.windtunnel.MoreMenu
import org.schabi.newpipe.windtunnel.PinnedTabs
import org.schabi.newpipe.windtunnel.RoundAction
import org.schabi.newpipe.windtunnel.TITLE_LEFT
import org.schabi.newpipe.windtunnel.TabbedPageState
import org.schabi.newpipe.windtunnel.VideoPicture
import org.schabi.newpipe.windtunnel.WindTunnel
import org.schabi.newpipe.windtunnel.WindTunnelIcons
import org.schabi.newpipe.windtunnel.WindTunnelOnVideo
import org.schabi.newpipe.windtunnel.navigationBarHeight
import org.schabi.newpipe.windtunnel.partsTheFlow
import org.schabi.newpipe.windtunnel.rememberFlowListState
import org.schabi.newpipe.windtunnel.windTunnelPage

/** What the page of a video shows on the picture and above its tabs. The fragment fills it in. */
@Stable
class VideoPageState {
    var title by mutableStateOf("")

    /** Whether everything else is known. Until then there is only the title. */
    var isReady by mutableStateOf(false)
        private set

    /** How often it was watched, and how old it is. */
    var facts by mutableStateOf("")
        private set
    var likes by mutableStateOf("")
        private set
    var dislikes by mutableStateOf("")
        private set

    /** Whether the service says anything about likes. */
    var isRated by mutableStateOf(true)
        private set

    var channel by mutableStateOf("")
        private set
    var channelFacts by mutableStateOf("")
        private set
    var channelPicture by mutableStateOf(emptyList<String>())
        private set

    /** Who the channel belongs to, if that is somebody with a picture of their own. */
    var ownerPicture by mutableStateOf<List<String>?>(null)
        private set

    /** What the service wants to tell about the video. */
    var note by mutableStateOf<CharSequence?>(null)
        private set

    var canDownload by mutableStateOf(true)
        private set
    var canPlayInBackground by mutableStateOf(true)
        private set
    var hasPicture by mutableStateOf(true)
        private set

    // ---------------------------------------------------------------- on the picture
    var pictures by mutableStateOf(emptyList<String>())
        private set
    var duration by mutableStateOf("")
        private set
    var isLive by mutableStateOf(false)
        private set

    /** Where it was left off, as a clock and as a part of the whole. */
    var position by mutableStateOf("")
        private set
    var watched by mutableFloatStateOf(0f)
        private set
    internal var tips by mutableIntStateOf(0)
        private set

    /** Whether the picture has been scrolled out of sight. */
    var isPictureGone by mutableStateOf(false)

    /** How much of the page the picture pushes off the screen, in dp. */
    var pictureHeight by mutableFloatStateOf(0f)

    /** Goes back to nothing but a title. */
    fun clear(title: String) {
        this.title = title
        isReady = false
        pictures = emptyList()
        duration = ""
        clearPosition()
    }

    fun show(context: Context, info: StreamInfo, note: CharSequence?) {
        title = info.name
        val views = when {
            info.viewCount < 0 -> ""
            info.streamType == StreamType.AUDIO_LIVE_STREAM -> Localization.listeningCount(context, info.viewCount)
            info.streamType == StreamType.LIVE_STREAM -> Localization.localizeWatchingCount(context, info.viewCount)
            else -> Localization.localizeViewCount(context, info.viewCount)
        }
        val age = Localization.relativeTimeOrTextual(context, info.uploadDate, info.textualUploadDate).orEmpty()
        facts = listOf(views, age).filter { it.isNotEmpty() }.joinToString(", ", transform = InfoEntries::unbroken)
        likes = if (info.likeCount >= 0) Localization.shortCount(context, info.likeCount) else ""
        dislikes = if (info.dislikeCount >= 0) Localization.shortCount(context, info.dislikeCount) else ""
        isRated = info.likeCount != -1L || info.dislikeCount != -1L

        val subscribers = if (info.uploaderSubscriberCount > -1) Localization.shortSubscriberCount(context, info.uploaderSubscriberCount) else ""
        if (info.subChannelName.isNullOrEmpty()) {
            channel = info.uploaderName.orEmpty()
            channelFacts = subscribers
            channelPicture = InfoEntries.pictures(info.uploaderAvatars)
            ownerPicture = null
        } else {
            val owner = if (info.uploaderName.isNullOrEmpty()) "" else context.getString(R.string.video_detail_by, info.uploaderName)
            channel = info.subChannelName
            channelFacts = listOf(owner, subscribers).filter { it.isNotEmpty() }.joinToString(", ")
            channelPicture = InfoEntries.pictures(info.subChannelAvatars)
            ownerPicture = InfoEntries.pictures(info.uploaderAvatars)
        }

        isLive = info.streamType == StreamType.LIVE_STREAM
        duration = when {
            info.duration > 0 -> Localization.getDurationString(info.duration)
            isLive -> context.getString(R.string.duration_live)
            else -> ""
        }
        canDownload = !StreamTypeUtil.isLiveStream(info.streamType)
        canPlayInBackground = info.audioStreams.isNotEmpty() || info.videoStreams.isNotEmpty()
        hasPicture = info.videoStreams.isNotEmpty() || info.videoOnlyStreams.isNotEmpty()
        showPictures(info.thumbnails)
        this.note = note
        isReady = true
    }

    private fun showPictures(images: List<Image>) {
        pictures = InfoEntries.pictures(images)
    }

    /** @param seconds how far it has been watched */
    fun showPosition(seconds: Long, ofSeconds: Long) {
        position = Localization.getDurationString(seconds)
        watched = if (ofSeconds > 0) (seconds.toFloat() / ofSeconds).coerceIn(0f, 1f) else 0f
    }

    fun clearPosition() {
        position = ""
        watched = 0f
    }

    /** Mentions for a moment that holding a button does something else than tapping it. */
    fun showHoldTip() {
        tips++
    }
}

interface VideoPageEvents {
    fun onPlay()
    fun onTitleHeld()
    fun onChannel()
    fun onChannelHeld()
    fun onDownload()
    fun onDownloadHeld()
    fun onAddToPlaylist()
    fun onBackground()
    fun onBackgroundHeld()
    fun onPopup()
    fun onPopupHeld()
    fun onShare()

    /** Behind the "more" button. */
    fun moreChoices(): List<Choice>
}

// ---------------------------------------------------------------------- the picture

/** Dark like the video that belongs here, but already a bit like the page below. */
private val NO_PICTURE = Brush.verticalGradient(0f to Color.Black, 1f to WindTunnelOnVideo.Night)

/** Where the video will be: its picture with a button to start it. The player lies on top of this later. */
@Composable
fun VideoStart(page: VideoPageState, events: VideoPageEvents, hasFailed: Boolean = false) {
    val play = stringResource(R.string.detail_thumbnail_view_description) + " " + page.duration
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(NO_PICTURE)
            .clickable(enabled = page.isReady, interactionSource = null, indication = null, onClickLabel = stringResource(R.string.play), role = Role.Button, onClick = events::onPlay)
            .semantics { contentDescription = play }
    ) {
        // sideways there is not enough height for a picture as wide as the screen
        val isWide = maxWidth > maxHeight * 2
        if (page.pictures.isNotEmpty()) VideoPicture(page.pictures, Modifier.fillMaxSize(), if (isWide) ContentScale.Fit else ContentScale.Crop)
        if (hasFailed) Icon(WindTunnelIcons.Warning, null, Modifier.align(Alignment.Center).size(38.dp), WindTunnelOnVideo.Milk.copy(alpha = 0.4f))
        AnimatedVisibility(page.isReady, Modifier.align(Alignment.Center), enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.8f), exit = fadeOut(tween(50)) + scaleOut(targetScale = 0.8f)) {
            Box(Modifier.size(74.dp).background(WindTunnel.Milk, CircleShape), Alignment.Center) {
                Icon(if (page.hasPicture) WindTunnelIcons.Play else WindTunnelIcons.Sound, null, Modifier.size(34.dp), WindTunnel.Ink)
            }
        }
        if (page.position.isNotEmpty()) Badge(page.position, WindTunnel.Coral, WindTunnel.CoralInk, Modifier.align(Alignment.BottomStart))
        if (page.duration.isNotEmpty()) {
            Badge(page.duration, if (page.isLive) WindTunnel.Coral else WindTunnel.Night.copy(alpha = 0.76f), if (page.isLive) WindTunnel.CoralInk else WindTunnel.Milk, Modifier.align(Alignment.BottomEnd))
        }
        HoldTip(page, Modifier.align(Alignment.TopCenter))
        Watched(page, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun Badge(text: String, back: Color, ink: Color, modifier: Modifier) = Text(
    text,
    modifier.padding(start = 14.dp, end = 14.dp, bottom = 16.dp).background(back, CircleShape).padding(horizontal = 11.dp, vertical = 4.dp),
    ink,
    style = WindTunnel.LabelStrong
)

/** A line along the lower edge, as long as the part that has been watched. */
@Composable
private fun Watched(page: VideoPageState, modifier: Modifier) {
    val part by animateFloatAsState(page.watched, tween(500), label = "watched")
    Box(
        modifier.fillMaxWidth().height(4.dp).drawBehind {
            if (part > 0f) drawLine(WindTunnel.Coral, Offset(0f, center.y), Offset(size.width * part, center.y), size.height, StrokeCap.Round)
        }
    )
}

@Composable
private fun HoldTip(page: VideoPageState, modifier: Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(page.tips) {
        if (page.tips == 0) return@LaunchedEffect
        shown = true
        delay(1600)
        shown = false
    }
    AnimatedVisibility(shown, modifier, enter = fadeIn(tween(250)), exit = fadeOut(tween(900))) {
        Text(
            stringResource(R.string.hold_to_append),
            Modifier.padding(top = 14.dp).background(WindTunnel.Night.copy(alpha = 0.84f), CircleShape).padding(horizontal = 18.dp, vertical = 8.dp),
            style = WindTunnel.EpisodeTitle
        )
    }
}

// ---------------------------------------------------------------------- above the tabs

/** Title, channel and what can be done with the video. */
@Composable
fun VideoHeader(page: VideoPageState, events: VideoPageEvents) {
    Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 2.dp)) {
        VideoTitle(page, events)
        if (page.isReady) {
            ChannelRow(page, events)
            Actions(page, events)
            page.note?.let {
                LinkedText(
                    it,
                    Modifier.padding(start = TITLE_LEFT, end = TITLE_LEFT, top = 4.dp, bottom = 10.dp).widthIn(max = 440.dp).partsTheFlow(at = 57.4.dp),
                    WindTunnel.Small,
                    WindTunnel.Milk.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun VideoTitle(page: VideoPageState, events: VideoPageEvents) {
    var open by remember(page.title) { mutableStateOf(false) }
    var isLong by remember(page.title) { mutableStateOf(false) }
    Column(
        Modifier
            .padding(start = TITLE_LEFT, end = 46.dp)
            // sideways the lines need more room beside it
            .widthIn(max = 440.dp)
            .partsTheFlow(corner = 24.dp, side = 14.dp, above = 10.dp, at = 57.4.dp)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onLongClickLabel = stringResource(android.R.string.copy),
                onLongClick = events::onTitleHeld,
                onClick = { if (isLong || open) open = !open }
            )
            .animateContentSize(),
        Arrangement.spacedBy(6.dp)
    ) {
        Text(
            page.title,
            Modifier.semantics { heading() },
            maxLines = if (open) 12 else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!open) isLong = it.hasVisualOverflow },
            style = WindTunnel.HeroTitle
        )
        if (page.isReady) Facts(page)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Facts(page: VideoPageState) = FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
    if (page.facts.isNotEmpty()) Text(page.facts, color = WindTunnel.Saffron, style = WindTunnel.Small)
    if (page.likes.isNotEmpty() || !page.isRated) {
        Vote(WindTunnelIcons.ThumbUp, stringResource(R.string.detail_likes_img_view_description), if (page.isRated) page.likes else stringResource(R.string.disabled))
    }
    if (page.dislikes.isNotEmpty()) Vote(WindTunnelIcons.ThumbDown, stringResource(R.string.detail_dislikes_img_view_description), page.dislikes)
}

@Composable
private fun Vote(icon: ImageVector, description: String, count: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Icon(icon, description, Modifier.size(15.dp), WindTunnel.Milk.copy(alpha = 0.8f))
    Text(count, color = WindTunnel.Milk.copy(alpha = 0.8f), style = WindTunnel.Small)
}

@Composable
private fun ChannelRow(page: VideoPageState, events: VideoPageEvents) {
    Row(Modifier.fillMaxWidth().padding(start = TITLE_LEFT - 5.dp, end = 9.dp, top = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f, fill = false)
                .partsTheFlow(corner = 30.dp, side = 8.dp, above = 5.dp, at = 57.4.dp)
                .clip(CircleShape)
                .combinedClickable(role = Role.Button, onLongClick = events::onChannelHeld, onClick = events::onChannel)
                .padding(start = 5.dp, top = 4.dp, bottom = 4.dp, end = 14.dp),
            Arrangement.spacedBy(13.dp),
            Alignment.CenterVertically
        ) {
            Box {
                SmallPicture(page.channelPicture, size = 46.dp)
                page.ownerPicture?.let { SmallPicture(it, Modifier.align(Alignment.BottomEnd).offset(5.dp, 4.dp), 22.dp) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(page.channel, maxLines = 2, overflow = TextOverflow.Ellipsis, style = WindTunnel.EpisodeTitle)
                if (page.channelFacts.isNotEmpty()) Text(page.channelFacts, color = WindTunnel.Milk.copy(alpha = 0.7f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = WindTunnel.Small)
            }
        }
        Row(Modifier.partsTheFlow(corner = 22.dp, side = 0.dp, above = (-2).dp, shift = 10.dp)) {
            IconTap(WindTunnelIcons.Share, stringResource(R.string.share), events::onShare)
            MoreMenu(events.moreChoices())
        }
    }
}

@Composable
private fun Actions(page: VideoPageState, events: VideoPageEvents) {
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 12.dp), Arrangement.SpaceEvenly, Alignment.Top) {
        if (page.canDownload) RoundAction(WindTunnelIcons.Download, stringResource(R.string.download), events::onDownload, on = true, onHold = events::onDownloadHeld)
        RoundAction(WindTunnelIcons.Playlist, stringResource(R.string.controls_add_to_playlist_title), events::onAddToPlaylist)
        if (page.canPlayInBackground) RoundAction(WindTunnelIcons.Sound, stringResource(R.string.controls_background_title), events::onBackground, onHold = events::onBackgroundHeld)
        if (page.hasPicture) RoundAction(WindTunnelIcons.PopOut, stringResource(R.string.controls_popup_title), events::onPopup, onHold = events::onPopupHeld)
    }
}

// ---------------------------------------------------------------------- the page around it

/** Shown until the tabs are there, or instead of them if something went wrong. */
@Composable
fun VideoWaiting(page: VideoPageState, tabs: TabbedPageState, status: PageStatus) {
    Box(Modifier.fillMaxSize().windTunnelPage().nestedScroll(rememberNestedScrollInteropConnection())) {
        FlowList(
            emptyList(),
            list = rememberFlowListState(),
            before = tabs.header,
            center = status.center(),
            // the lower end of this page is below the edge of the screen as long as there is a picture
            footer = navigationBarHeight() + 24.dp + page.pictureHeight.dp
        )
    }
}

/** The upper edge of the page once the picture is gone, with the tabs if they are gone as well. */
@Composable
fun VideoTopEdge(page: VideoPageState, tabs: TabbedPageState) = Box(Modifier.fillMaxWidth()) {
    AnimatedVisibility(page.isPictureGone, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxWidth().height(34.dp).background(Brush.verticalGradient(listOf(WindTunnel.Night, WindTunnel.Night.copy(alpha = 0f)))))
    }
    if (page.isPictureGone) PinnedTabs(tabs, Modifier.align(Alignment.TopCenter), top = 10.dp)
}
