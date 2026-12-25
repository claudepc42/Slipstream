package org.schabi.newpipe.download

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.localization.Localization as ContentLanguage
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import org.schabi.newpipe.extractor.stream.VideoStream
import org.schabi.newpipe.util.AudioTracksWrapper
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.SecondaryStreamHelper
import org.schabi.newpipe.util.StreamItemAdapter.StreamInfoWrapper
import org.schabi.newpipe.util.image.ImageStrategy

enum class DownloadKind { VIDEO, AUDIO, CAPTIONS }

/**
 * One quality (or caption language) to choose from.
 *
 * @param index place in the list of streams this was made from
 * @param bytes size of the download including its sound, or 0 if it is not known (yet)
 * @param lines how many lines pour out of it: the better the quality, the more
 * @param isSilent a video without any sound that could go with it
 * @param hasOwnSound a video that already contains its sound, so that no other track can be added
 */
data class DownloadOption(
    val index: Int,
    val label: String,
    val bytes: Long,
    val lines: Int,
    val fileExtension: String?,
    val isSilent: Boolean = false,
    val hasOwnSound: Boolean = false
)

/** What the user can do on the sheet. Implemented by [DownloadDialog]. */
interface DownloadSheetEvents {
    fun onKindChosen(kind: DownloadKind)
    fun onOptionChosen(index: Int)
    fun onAudioTrackChosen(index: Int)
    fun onThreadsChosen(threads: Int)
    fun onDownload()

    /** Something else than downloading; the key is a value of the "preferred open action" setting. */
    fun onOpenWith(@StringRes key: Int)
    fun onDismiss()
}

/** Everything the download sheet shows. [DownloadDialog] fills it in and reads the choices back. */
@Stable
class DownloadSheetState(info: StreamInfo) {
    val title: String = info.name.orEmpty()
    val channel: String? = info.uploaderName?.ifBlank { null }
    val durationMs: Long = info.duration.coerceAtLeast(0) * 1000
    val thumbnailUrl: String? = ImageStrategy.choosePreferredImage(info.thumbnails)

    /** Whether the download service has answered, so that a download can start. */
    var isReady by mutableStateOf(false)

    var kinds by mutableStateOf(emptyList<DownloadKind>())
    var kind by mutableStateOf<DownloadKind?>(null)

    var options by mutableStateOf(emptyList<DownloadOption>())
    var selectedOption by mutableIntStateOf(0)
    val option: DownloadOption? get() = options.find { it.index == selectedOption }

    /** Without the extension, which depends on what is chosen. */
    var fileName by mutableStateOf("")

    var audioTracks by mutableStateOf(emptyList<String>())
    var selectedAudioTrack by mutableIntStateOf(0)

    /** Languages of the captions that can be saved along with a video. */
    var captionLanguages by mutableStateOf(emptyList<String>())
    var selectedCaptions by mutableIntStateOf(0)
    var saveCaptions by mutableStateOf(false)

    var threads by mutableIntStateOf(3)

    /** Whether there are other things to do with the video, as opposed to only downloading it. */
    var canOpenWith by mutableStateOf(false)
}

/** Turns the streams of a video into the columns of the sheet. */
internal object DownloadOptions {

    /** Video streams come best first; the sheet goes from small to large. */
    @JvmStatic
    fun ofVideo(streams: StreamInfoWrapper<VideoStream>, secondary: (Int) -> SecondaryStreamHelper<AudioStream>?): List<DownloadOption> = streams.streamsList.mapIndexed { index, stream ->
        val sound = secondary(index)
        val size = streams.sizeAt(index)
        DownloadOption(
            index = index,
            label = stream.resolution.orEmpty(),
            bytes = if (size > 0) size + (sound?.sizeInBytes ?: 0).coerceAtLeast(0) else 0,
            lines = linesForHeight(stream.resolution.orEmpty()),
            fileExtension = streams.getFormat(index)?.suffix,
            isSilent = stream.isVideoOnly && sound == null,
            hasOwnSound = !stream.isVideoOnly
        )
    }.reversed()

    @JvmStatic
    fun ofAudio(context: Context, streams: StreamInfoWrapper<AudioStream>): List<DownloadOption> = streams.streamsList.mapIndexed { index, stream ->
        val format = streams.getFormat(index)
        val name = when (format) {
            null -> null
            MediaFormat.WEBMA_OPUS -> "Opus"
            else -> format.getName().substringBefore(' ').let { if (it.length <= 4) it.uppercase() else it }
        }
        val rate = stream.averageBitrate
        DownloadOption(
            index = index,
            label = listOfNotNull(name, rate.takeIf { it > 0 }?.toString()).joinToString(" ")
                .ifEmpty { context.getString(R.string.unknown_quality) },
            bytes = streams.sizeAt(index),
            lines = (1 + rate / 24).coerceIn(2, 10),
            fileExtension = if (format == MediaFormat.WEBMA_OPUS) "opus" else format?.suffix
        )
    }.sortedBy { streams.streamsList[it.index].averageBitrate }

    @JvmStatic
    fun ofCaptions(context: Context, streams: StreamInfoWrapper<SubtitlesStream>): List<DownloadOption> = streams.streamsList.mapIndexed { index, stream ->
        val format = streams.getFormat(index)
        DownloadOption(
            index = index,
            label = captionName(context, stream),
            bytes = streams.sizeAt(index),
            lines = 1,
            // captions in this format are converted on the way
            fileExtension = if (format == MediaFormat.TTML) MediaFormat.SRT.suffix else format?.suffix
        )
    }

    @JvmStatic
    fun captionNames(context: Context, streams: StreamInfoWrapper<SubtitlesStream>): List<String> = streams.streamsList.map { captionName(context, it) }

    @JvmStatic
    fun audioTrackNames(context: Context, tracks: AudioTracksWrapper): List<String> = tracks.tracksList.map { Localization.audioTrackName(context, it.streamsList.first()) }

    /**
     * The captions to start with: in the user's language, else in English, else in the language of
     * the video (that is what automatic captions are written in), else simply the first ones.
     * Captions written by a person come before automatic ones.
     */
    @JvmStatic
    fun preferredCaptions(streams: List<SubtitlesStream>, wanted: ContentLanguage): Int {
        fun SubtitlesStream.speaks(language: String) = Locale(locale.language).language == Locale(language).language
        val order = listOf<(SubtitlesStream) -> Boolean>(
            { it.speaks(wanted.languageCode) && !it.isAutoGenerated && it.locale.country == wanted.countryCode },
            { it.speaks(wanted.languageCode) && !it.isAutoGenerated },
            { it.speaks(wanted.languageCode) },
            { it.speaks("en") && !it.isAutoGenerated },
            { it.speaks("en") },
            { it.isAutoGenerated }
        )
        return order.firstNotNullOfOrNull { fits -> streams.indexOfFirst(fits).takeIf { it >= 0 } } ?: 0
    }

    private fun captionName(context: Context, stream: SubtitlesStream): String {
        val language = stream.displayLanguageName.orEmpty().ifEmpty { stream.languageTag }
        return if (stream.isAutoGenerated) context.getString(R.string.download_sheet_auto_captions, language) else language
    }

    private fun StreamInfoWrapper<*>.sizeAt(index: Int) = getSizeInBytes(index).coerceAtLeast(0)

    /** From a trickle for 144p to a flood for 2160p. High frame rates get a little more. */
    internal fun linesForHeight(resolution: String): Int {
        val height = resolution.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        val isFast = resolution.substringAfter('p', "").takeWhile { it.isDigit() }.toIntOrNull().let { it != null && it > 30 }
        val lines = when {
            height < 240 -> 1
            height < 480 -> 2
            height < 720 -> 3
            height < 1080 -> 5
            height < 1440 -> 8
            height < 2160 -> 14
            else -> 18
        }
        return if (isFast && lines >= 5) lines + 2 else lines
    }
}
