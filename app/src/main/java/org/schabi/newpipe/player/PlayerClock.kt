package org.schabi.newpipe.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.function.LongConsumer

/** What the timeline and the clocks need to know about a player, and how they move it. */
interface PlayerClock {
    /** Where the video is, or the finger while it drags the marker along. */
    val positionMs: Long
    val durationMs: Long

    /** Places on the timeline worth finding again: bookmarks, or where chapters begin. */
    val marks: List<Long>

    /** Follows the finger. */
    fun scrubTo(ms: Long)

    /** The finger has let go. */
    fun finishScrub(ms: Long = positionMs)

    fun seekTo(ms: Long)
}

/** Keeps the time of a player that only hears of the finger once it has let go. */
@Stable
class SeekClock(private val onSeek: LongConsumer) : PlayerClock {
    private var playedMs by mutableLongStateOf(0L)
    private var scrubbedMs by mutableStateOf<Long?>(null)
    override val positionMs: Long get() = scrubbedMs ?: playedMs
    override var durationMs by mutableLongStateOf(0L)
    override val marks: List<Long> get() = emptyList()

    /** How much has been loaded, from 0 to 1. */
    var loaded by mutableFloatStateOf(0f)

    fun showPosition(ms: Long) {
        playedMs = ms
    }

    override fun scrubTo(ms: Long) {
        scrubbedMs = ms
    }

    override fun finishScrub(ms: Long) {
        playedMs = ms
        scrubbedMs = null
        onSeek.accept(ms)
    }

    override fun seekTo(ms: Long) = finishScrub(ms)
}
