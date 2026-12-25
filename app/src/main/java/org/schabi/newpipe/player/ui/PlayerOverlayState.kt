package org.schabi.newpipe.player.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.schabi.newpipe.player.PlayerClock

/** Everything that can be tapped on top of a video. */
enum class PlayerControl {
    PLAY,
    PREVIOUS,
    NEXT,
    CLOSE,

    /** From the popup back to the page of the video. */
    OPEN_PAGE,
    FULL_SCREEN,
    LIVE,
    QUEUE,
    CHAPTERS,
    QUALITY,
    AUDIO_TRACK,
    SPEED,
    CAPTIONS,
    MORE
}

/** What the player does about it. */
interface PlayerOverlayEvents {
    fun onControl(control: PlayerControl)

    /** @return whether holding does anything for this one */
    fun onControlHeld(control: PlayerControl): Boolean
    fun onScrubStart()
    fun onScrub(ms: Long)
    fun onScrubEnd(ms: Long)

    /** Where the video is right now, for the marker to glide instead of jumping once a second. */
    fun currentPosition(): Long
}

/** What the round button in the middle does next. */
enum class PlayAction { PLAY, PAUSE, REPLAY }

enum class PlayerLoading {
    NOTHING,

    /** Another video is on its way, so there is not even a picture. */
    VIDEO,
    MORE
}

/** Something that is changed by sliding a finger up or down the video. */
class SlideLevel(val isVolume: Boolean, val level: Float)

/**
 * What lies on top of an online video: the controls, and what gestures show. [VideoPlayerUi] keeps
 * it up to date, and [PlayerOverlay] draws it.
 *
 * @param isPopup whether this is the small window on top of other apps
 */
@Stable
class PlayerOverlayState(val isPopup: Boolean, val events: PlayerOverlayEvents) : PlayerClock {
    // ------------------------------------------------------------------ time
    private var playedMs by mutableLongStateOf(0L)
    private var scrubbedMs by mutableStateOf<Long?>(null)
    override val positionMs: Long get() = scrubbedMs ?: playedMs
    override var durationMs by mutableLongStateOf(0L)

    /** Where the chapters begin, except the first one. */
    override var marks by mutableStateOf(emptyList<Long>())

    /** How much has been loaded, from 0 to 1. */
    var loaded by mutableFloatStateOf(0f)

    /** Nothing can be dragged while the next video is on its way. */
    var canScrub by mutableStateOf(false)
    val isScrubbing: Boolean get() = scrubbedMs != null
    var isLive by mutableStateOf(false)
    var isAtLiveEdge by mutableStateOf(false)

    fun showPosition(ms: Long) {
        playedMs = ms
    }

    override fun scrubTo(ms: Long) {
        if (!canScrub) return
        val isNew = scrubbedMs == null
        scrubbedMs = ms
        if (isNew) events.onScrubStart()
        events.onScrub(ms)
    }

    override fun finishScrub(ms: Long) {
        if (scrubbedMs == null) return
        playedMs = ms
        scrubbedMs = null
        events.onScrubEnd(ms)
    }

    override fun seekTo(ms: Long) {
        scrubTo(ms)
        finishScrub(ms)
    }

    // ------------------------------------------------------------------ whether the controls are there
    var isShown by mutableStateOf(false)
        private set
    internal var fadeMs by mutableIntStateOf(300)
        private set

    fun fade(show: Boolean, durationMs: Long) {
        fadeMs = durationMs.toInt()
        isShown = show
    }

    // ------------------------------------------------------------------ what is played, empty if there is nothing to choose from
    var title by mutableStateOf("")
    var channel by mutableStateOf("")
    var quality by mutableStateOf("")
    var audioTrack by mutableStateOf("")
    var speed by mutableStateOf("")
    var hasCaptions by mutableStateOf(false)
    var areCaptionsOn by mutableStateOf(false)

    // ------------------------------------------------------------------ buttons
    var playAction by mutableStateOf(PlayAction.PLAY)

    /** Those in the middle; they step aside while the timeline is dragged. */
    var arePlayButtonsShown by mutableStateOf(true)
    var hasPrevious by mutableStateOf(false)
    var hasNext by mutableStateOf(false)
    var hasQueue by mutableStateOf(false)
    var hasChapters by mutableStateOf(false)
    var isFullScreen by mutableStateOf(false)
    var canChangeFullScreen by mutableStateOf(false)
    var loading by mutableStateOf(PlayerLoading.NOTHING)

    /** For remote controls: puts the focus on the button in the middle. */
    internal var focusRequests by mutableIntStateOf(0)
        private set

    fun focusPlayButton() {
        focusRequests++
    }

    // ------------------------------------------------------------------ gestures

    /** The picture at the place the finger is dragging to. */
    var previewPicture by mutableStateOf<Bitmap?>(null)
    var previewChapter by mutableStateOf("")
    var slide by mutableStateOf<SlideLevel?>(null)

    /** The popup is above the button that closes it. */
    var isAboutToClose by mutableStateOf(false)
    val gust = GustState()
}
