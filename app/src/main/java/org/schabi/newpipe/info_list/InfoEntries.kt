package org.schabi.newpipe.info_list

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.rx3.awaitSingleOrNull
import kotlinx.coroutines.withContext
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.local.history.HistoryRecordManager
import org.schabi.newpipe.util.DependentPreferenceHelper
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.StreamTypeUtil
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.util.image.PreferredImageQuality
import org.schabi.newpipe.windtunnel.EntryKind
import org.schabi.newpipe.windtunnel.EntryState
import org.schabi.newpipe.windtunnel.EntryWords
import org.schabi.newpipe.windtunnel.FlowEntry
import org.schabi.newpipe.windtunnel.WindTunnel

/** Turns what an online service found into entries of a flowing page. */
object InfoEntries {
    /**
     * @param key see [FlowEntry.key]; the same video can be in a list more than once
     * @param isMixed whether there are other kinds of items around it
     */
    fun of(item: InfoItem, key: String, context: Context, isMixed: Boolean = true): FlowEntry = when (item) {
        is StreamInfoItem -> stream(item, key, context)

        is ChannelInfoItem -> FlowEntry(
            key = key,
            words = EntryWords(
                title = item.name.orEmpty(),
                caption = if (isMixed) context.getString(R.string.entry_channel) else "",
                status = when {
                    item.subscriberCount >= 0 -> Localization.shortSubscriberCount(context, item.subscriberCount)
                    item.streamCount >= 0 -> Localization.localizeStreamCount(context, item.streamCount)
                    else -> ""
                },
                detail = if (isMixed) item.description.orEmpty().trim().replace(Regex("\\s+"), " ") else ""
            ),
            pictures = pictures(item.thumbnails),
            largePictures = largePictures(item.thumbnails),
            kind = EntryKind.CHANNEL
        )

        is PlaylistInfoItem -> FlowEntry(
            key = key,
            words = EntryWords(
                title = item.name.orEmpty(),
                caption = item.uploaderName.orEmpty().ifEmpty { context.getString(R.string.entry_playlist) },
                status = Localization.localizeStreamCount(context, item.streamCount)
            ),
            pictures = pictures(item.thumbnails),
            largePictures = largePictures(item.thumbnails),
            kind = EntryKind.PLAYLIST
        )

        else -> FlowEntry(key, EntryWords(item.name.orEmpty()), pictures(item.thumbnails))
    }

    private fun stream(item: StreamInfoItem, key: String, context: Context) = FlowEntry(
        key = key,
        words = EntryWords(
            title = item.name.orEmpty(),
            caption = item.uploaderName.orEmpty(),
            status = when {
                StreamTypeUtil.isLiveStream(item.streamType) -> context.getString(R.string.entry_live)
                item.duration > 0 -> Localization.getDurationString(item.duration)
                else -> ""
            },
            detail = viewsAndDate(item, context)
        ),
        pictures = pictures(item.thumbnails),
        largePictures = largePictures(item.thumbnails),
        kind = if (StreamTypeUtil.isAudio(item.streamType)) EntryKind.SOUND else EntryKind.VIDEO
    )

    private fun viewsAndDate(item: StreamInfoItem, context: Context): String {
        val views = when {
            item.viewCount < 0 -> ""
            item.streamType == StreamType.AUDIO_LIVE_STREAM -> Localization.listeningCount(context, item.viewCount)
            item.streamType == StreamType.LIVE_STREAM -> Localization.shortWatchingCount(context, item.viewCount)
            else -> Localization.shortViewCount(context, item.viewCount)
        }
        val date = Localization.relativeTimeOrTextual(context, item.uploadDate, item.textualUploadDate).orEmpty()
        return listOf(views, date).filter { it.isNotEmpty() }.joinToString(", ", transform = ::unbroken)
    }

    /** Short facts may only be divided between each other, not within. */
    fun unbroken(fact: String): String = fact.replace(' ', '\u00a0')

    fun pictures(images: List<Image>?): List<String> = listOfNotNull(images?.let(ImageStrategy::choosePreferredImage))

    /** A better picture for where it is shown large. */
    fun largePictures(images: List<Image>?): List<String> = listOfNotNull(images?.let { ImageStrategy.choosePreferredImage(it, PreferredImageQuality.HIGH) })
}

/** Keeps the entries of items that are already on the page when more are added. */
@Composable
fun rememberInfoEntries(items: List<InfoItem>, isMixed: Boolean = true): List<Pair<InfoItem, FlowEntry>> {
    val context = LocalContext.current
    val made = remember(context) { HashMap<String, Pair<InfoItem, FlowEntry>>() }
    return remember(items, context) {
        val seen = HashMap<String, Int>()
        items.map { item ->
            val address = item.url.orEmpty()
            val count = seen.merge(address, 1, Int::plus) ?: 1
            val key = if (count == 1) address else "$address#$count"
            made[key]?.takeIf { it.first === item } ?: (item to InfoEntries.of(item, key, context, isMixed)).also { made[key] = it }
        }
    }
}

/** How much of a video has been watched, and what else can change about it. */
@Composable
fun infoEntryState(item: InfoItem): EntryState {
    if (item !is StreamInfoItem) return EntryState()
    if (StreamTypeUtil.isLiveStream(item.streamType)) return EntryState(statusColor = WindTunnel.Coral)
    val context = LocalContext.current
    // it may have been watched in the meantime
    var visits by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        visits++
        onPauseOrDispose { }
    }
    val watched by produceState(0f, item, visits) {
        if (item.duration <= 0) return@produceState
        value = withContext(Dispatchers.IO) {
            if (!DependentPreferenceHelper.getPositionsInListsEnabled(context)) return@withContext 0f
            // the list is worth more than the rim around a picture, so it does without if this fails
            val state = HistoryRecordManager(context).loadStreamState(item).onErrorComplete().awaitSingleOrNull()
            if (state == null) 0f else (state.progressMillis / 1000f / item.duration).coerceIn(0f, 1f)
        }
    }
    return EntryState(watched = watched)
}
