package org.schabi.newpipe.player

import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.Format
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.PlaybackException
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.SeekParameters
import com.google.android.exoplayer2.Tracks
import com.google.android.exoplayer2.trackselection.TrackSelectionOverride
import com.google.android.exoplayer2.video.VideoSize
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.schabi.newpipe.util.BookmarkHelper
import org.schabi.newpipe.util.SubtitleHelper
import org.schabi.newpipe.util.WatchProgressHelper

/** How captions look; the same for every video. */
internal data class CaptionStyle(val backgroundAlpha: Int, val size: Float, val color: Int)

internal class AudioTrack(val format: Format, val selected: Boolean, val override: TrackSelectionOverride)

/**
 * Plays one downloaded file, and holds everything the screen shows about it.
 *
 * @param key what the watch position, bookmarks and captions of this video are filed under
 */
@Stable
internal class LocalPlayer(private val context: Context, private val uri: Uri, private val key: String, scope: CoroutineScope) : PlayerClock {
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context)
    val exo: ExoPlayer = ExoPlayer.Builder(context).build()

    /** Playing, or about to as soon as it can. */
    private var wantsToPlay by mutableStateOf(false)
    val isPlaying: Boolean get() = if (isScrubbing) resumeAfterScrub else wantsToPlay
    override var durationMs by mutableLongStateOf(0L)
        private set
    private var playedMs by mutableLongStateOf(0L)

    /** Where the finger holds the timeline. */
    private var scrubbedMs by mutableStateOf<Long?>(null)
    val isScrubbing: Boolean get() = scrubbedMs != null
    override val positionMs: Long get() = scrubbedMs ?: playedMs

    var speed by mutableFloatStateOf(1f)
        private set

    var isAudioOnly by mutableStateOf(false)
        private set

    /** Width divided by height, or 0 as long as there is no picture. */
    var aspectRatio by mutableFloatStateOf(0f)
        private set
    var failed by mutableStateOf(false)
        private set
    var audioTracks by mutableStateOf(emptyList<AudioTrack>())
        private set
    var bookmarks by mutableStateOf(BookmarkHelper.getBookmarks(context, key))
        private set
    override val marks: List<Long> get() = bookmarks

    var hasCaptions by mutableStateOf(SubtitleHelper.getSubtitleUri(context, key) != null)
        private set
    var captionsShown by mutableStateOf(false)
        private set
    var captionStyle by mutableStateOf(
        CaptionStyle(prefs.getInt(CAPTION_ALPHA, 128), prefs.getFloat(CAPTION_SIZE, 18f), prefs.getInt(CAPTION_COLOR, Color.WHITE))
    )
        private set

    private var triedWithoutCaptions = false
    private var resumeAfterScrub = false
    private var previewedMs = -1L
    private var previewAskedAt = 0L

    init {
        exo.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = update()

            override fun onTracksChanged(tracks: Tracks) {
                isAudioOnly = !tracks.isEmpty && !tracks.containsType(C.TRACK_TYPE_VIDEO)
                audioTracks = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.flatMap { group ->
                    (0 until group.length).map {
                        AudioTrack(group.getTrackFormat(it), group.isTrackSelected(it), TrackSelectionOverride(group.mediaTrackGroup, it))
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                previewAskedAt = 0
                showPreview()
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    aspectRatio = size.width * size.pixelWidthHeightRatio / size.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.w(TAG, "Playback failed", error)
                if (triedWithoutCaptions) {
                    failed = true
                } else {
                    // a broken caption file must not keep the video from playing
                    triedWithoutCaptions = true
                    load(captions = false, startMs = lastPosition())
                }
            }
        })
        load(captions = true, startMs = lastPosition())

        scope.launch {
            var savedAt = SystemClock.elapsedRealtime()
            while (isActive) {
                delay(tickFor(durationMs))
                if (!exo.isPlaying) continue
                update()
                if (SystemClock.elapsedRealtime() - savedAt < SAVE_EVERY_MS) continue
                savedAt = SystemClock.elapsedRealtime()
                saveProgress()
            }
        }
    }

    /** Where to go on, or the beginning for a video that was watched to the end. */
    private fun lastPosition(): Long {
        val position = prefs.getLong(WatchProgressHelper.PREFS_POSITION_PREFIX + key, 0)
        val duration = prefs.getLong(WatchProgressHelper.PREFS_DURATION_PREFIX + key, 0)
        return if (duration > 0 && position >= duration * 0.97) 0 else position
    }

    private fun load(captions: Boolean, startMs: Long) {
        val item = MediaItem.Builder().setUri(uri)
        captionsShown = false
        if (captions) {
            captionConfiguration()?.let {
                item.setSubtitleConfigurations(listOf(it))
                captionsShown = true
            }
        }
        exo.setMediaItem(item.build())
        exo.prepare()
        if (startMs > 0) exo.seekTo(startMs)
        exo.play()
    }

    private fun captionConfiguration(): MediaItem.SubtitleConfiguration? {
        val captions = SubtitleHelper.getSubtitleUri(context, key) ?: return null
        val size = try {
            context.contentResolver.openFileDescriptor(captions, "r")?.use { it.statSize } ?: 0L
        } catch (e: Exception) {
            Log.w(TAG, "Captions are gone: $captions", e)
            0L
        }
        // the file is still empty while its own download is running
        if (size <= 0) return null
        return MediaItem.SubtitleConfiguration.Builder(captions)
            .setMimeType(SubtitleHelper.mimeTypeFor(captions))
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
    }

    private fun update() {
        wantsToPlay = exo.playWhenReady && (exo.playbackState == Player.STATE_READY || exo.playbackState == Player.STATE_BUFFERING)
        durationMs = exo.duration.takeIf { it > 0 } ?: 0
        playedMs = exo.currentPosition.coerceAtLeast(0)
        speed = exo.playbackParameters.speed
    }

    // ------------------------------------------------------------------ playing

    fun togglePlaying() {
        if (wantsToPlay) {
            exo.pause()
        } else {
            if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0)
            exo.play()
        }
    }

    fun pause() = exo.pause()

    fun play() = exo.play()

    override fun seekTo(ms: Long) = exo.seekTo(if (durationMs > 0) ms.coerceIn(0, durationMs) else ms.coerceAtLeast(0))

    fun skip(ms: Long) = seekTo(exo.currentPosition + ms)

    fun chooseSpeed(value: Float) = exo.setPlaybackSpeed(value)

    fun chooseAudio(track: AudioTrack) {
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().setOverrideForType(track.override).build()
    }

    /** Follows the finger. The picture keeps up as well as it can, the sound waits. */
    override fun scrubTo(ms: Long) {
        if (!isScrubbing) {
            resumeAfterScrub = exo.playWhenReady && exo.playbackState != Player.STATE_ENDED
            exo.pause()
            exo.setSeekParameters(SeekParameters.CLOSEST_SYNC)
            previewedMs = -1
            previewAskedAt = 0
        }
        scrubbedMs = ms.coerceIn(0, durationMs)
        showPreview()
    }

    /** Jumps to where the finger is, but only after the last jump has shown its picture. */
    private fun showPreview() {
        val target = scrubbedMs ?: return
        val now = SystemClock.elapsedRealtime()
        if (isAudioOnly || target == previewedMs || now - previewAskedAt < PREVIEW_MAY_TAKE_MS) return
        previewedMs = target
        previewAskedAt = now
        exo.seekTo(target)
    }

    override fun finishScrub(ms: Long) {
        if (!isScrubbing) return
        exo.setSeekParameters(SeekParameters.DEFAULT)
        seekTo(ms)
        playedMs = ms
        scrubbedMs = null
        if (resumeAfterScrub) exo.play()
    }

    // ------------------------------------------------------------------ bookmarks

    /** @return the position of the new bookmark */
    fun addBookmark(): Long {
        val position = exo.currentPosition
        BookmarkHelper.addBookmark(context, key, position)
        bookmarks = BookmarkHelper.getBookmarks(context, key)
        return position
    }

    fun removeBookmark(ms: Long) {
        BookmarkHelper.removeBookmark(context, key, ms)
        bookmarks = BookmarkHelper.getBookmarks(context, key)
    }

    /** @return false if there is no bookmark in that direction */
    fun goToBookmark(next: Boolean): Boolean {
        val target = if (next) {
            BookmarkHelper.nextBookmark(context, key, exo.currentPosition)
        } else {
            BookmarkHelper.prevBookmark(context, key, exo.currentPosition)
        } ?: return false
        exo.seekTo(target)
        return true
    }

    // ------------------------------------------------------------------ captions

    fun showCaptions(show: Boolean) {
        captionsShown = show
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !show)
            .build()
    }

    fun useCaptions(captions: Uri) {
        SubtitleHelper.storeSubtitleUri(context, key, captions)
        hasCaptions = true
        showCaptions(true)
        triedWithoutCaptions = false
        load(captions = true, startMs = exo.currentPosition)
    }

    fun changeCaptions(style: CaptionStyle) {
        captionStyle = style
        prefs.edit {
            putInt(CAPTION_ALPHA, style.backgroundAlpha)
            putFloat(CAPTION_SIZE, style.size)
            putInt(CAPTION_COLOR, style.color)
        }
    }

    // ------------------------------------------------------------------ remembering and closing

    fun saveProgress() {
        val position = exo.currentPosition
        val duration = exo.duration
        if (position <= 0 || duration <= 0) return
        prefs.edit {
            putLong(WatchProgressHelper.PREFS_POSITION_PREFIX + key, position)
            putLong(WatchProgressHelper.PREFS_DURATION_PREFIX + key, duration)
            putLong(WatchProgressHelper.PREFS_WATCHED_AT_PREFIX + key, System.currentTimeMillis())
        }
    }

    fun release() {
        saveProgress()
        exo.release()
    }

    companion object {
        private const val TAG = "LocalPlayer"
        private const val SAVE_EVERY_MS = 10_000L
        private const val PREVIEW_MAY_TAKE_MS = 1500L

        private const val CAPTION_ALPHA = "cc_bg_alpha"
        private const val CAPTION_SIZE = "cc_font_size"
        private const val CAPTION_COLOR = "cc_text_color"

        const val BACK_MS = 5_000L
        const val FORWARD_MS = 15_000L
        val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

        /** Time between two looks at the position: often enough for the marker to glide in short videos too. */
        fun tickFor(durationMs: Long): Long = if (durationMs > 0) (durationMs / 2000).coerceIn(16, 200) else 200

        /** "1", "1.25": as short as possible. */
        fun formatSpeed(speed: Float): String = if (speed % 1f == 0f) speed.toInt().toString() else String.format(Locale.getDefault(), "%.2f", speed).trimEnd('0')
    }
}
