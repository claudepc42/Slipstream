package org.schabi.newpipe.local

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.schabi.newpipe.R
import org.schabi.newpipe.database.LocalItem
import org.schabi.newpipe.database.playlist.PlaylistLocalItem
import org.schabi.newpipe.database.playlist.PlaylistMetadataEntry
import org.schabi.newpipe.database.playlist.PlaylistStreamEntry
import org.schabi.newpipe.database.playlist.model.PlaylistRemoteEntity
import org.schabi.newpipe.database.stream.StreamStatisticsEntry
import org.schabi.newpipe.database.stream.model.StreamEntity
import org.schabi.newpipe.info_list.InfoEntries
import org.schabi.newpipe.info_list.ItemViewMode
import org.schabi.newpipe.util.DependentPreferenceHelper
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.ServiceHelper
import org.schabi.newpipe.util.StreamTypeUtil
import org.schabi.newpipe.util.image.ImageStrategy
import org.schabi.newpipe.windtunnel.EntryKind
import org.schabi.newpipe.windtunnel.EntryState
import org.schabi.newpipe.windtunnel.EntryWords
import org.schabi.newpipe.windtunnel.FlowEntry
import org.schabi.newpipe.windtunnel.SortItem

/** The playlists or videos of a list that is kept on the phone. */
@Stable
class LocalItems {
    /** Always a new list when something changes, so that the page notices. */
    var itemsList: List<LocalItem> by mutableStateOf(emptyList())
        private set

    var viewMode by mutableStateOf(ItemViewMode.LIST)

    /** Whether the page for putting the list into another order is open. */
    var isSorting by mutableStateOf(false)

    fun set(items: List<LocalItem>) {
        itemsList = items.toList()
    }

    fun clearStreamItemList() {
        itemsList = emptyList()
    }

    fun removeItem(item: LocalItem) {
        val index = itemsList.indexOf(item)
        if (index >= 0) itemsList = itemsList.toMutableList().apply { removeAt(index) }
    }

    /** @return false if there is nothing at one of the places */
    fun move(from: Int, to: Int): Boolean {
        if (from !in itemsList.indices || to !in itemsList.indices) return false
        itemsList = itemsList.toMutableList().apply { add(to, removeAt(from)) }
        return true
    }
}

/** Turns what is kept on the phone into entries of a flowing page. */
object LocalEntries {
    /** Something that stays the same for an entry while the list around it changes. */
    private fun idOf(item: LocalItem): String = when (item) {
        is PlaylistRemoteEntity -> "remote ${item.uid}"
        is PlaylistLocalItem -> "local ${item.uid}"
        is PlaylistStreamEntry -> "video ${item.streamId}"
        is StreamStatisticsEntry -> "video ${item.streamId}"
        else -> "item ${item.hashCode()}"
    }

    /** One key for every item; the same video can be in a playlist more than once. */
    fun keys(items: List<LocalItem>): List<String> {
        val seen = HashMap<String, Int>()
        return items.map { item ->
            val id = idOf(item)
            val count = seen.merge(id, 1, Int::plus) ?: 1
            if (count == 1) id else "$id#$count"
        }
    }

    fun of(item: LocalItem, key: String, context: Context): FlowEntry = when (item) {
        is PlaylistRemoteEntity -> playlist(
            item,
            key,
            listOf(item.uploader.orEmpty(), ServiceHelper.getNameOfServiceById(item.serviceId)).filter { it.isNotEmpty() }.joinToString(", "),
            Localization.localizeStreamCount(context, item.streamCount ?: -1)
        )

        is PlaylistMetadataEntry -> playlist(item, key, context.getString(R.string.entry_own_playlist), Localization.localizeStreamCount(context, item.streamCount))

        is PlaylistStreamEntry -> video(item.streamEntity, key, "")

        is StreamStatisticsEntry -> video(
            item.streamEntity,
            key,
            listOf(Localization.shortViewCount(context, item.watchCount), Localization.relativeTime(item.latestAccessDate)).joinToString(", ", transform = InfoEntries::unbroken)
        )

        else -> FlowEntry(key, EntryWords(""))
    }

    private fun playlist(item: PlaylistLocalItem, key: String, caption: String, status: String) = FlowEntry(
        key,
        EntryWords(item.orderingName.orEmpty(), caption, status),
        InfoEntries.pictures(ImageStrategy.dbUrlToImageList(item.thumbnailUrl)),
        InfoEntries.largePictures(ImageStrategy.dbUrlToImageList(item.thumbnailUrl)),
        EntryKind.PLAYLIST
    )

    private fun video(stream: StreamEntity, key: String, detail: String) = FlowEntry(
        key,
        EntryWords(stream.title, stream.uploader, if (stream.duration > 0) Localization.getDurationString(stream.duration) else "", detail),
        InfoEntries.pictures(ImageStrategy.dbUrlToImageList(stream.thumbnailUrl)),
        InfoEntries.largePictures(ImageStrategy.dbUrlToImageList(stream.thumbnailUrl)),
        if (StreamTypeUtil.isAudio(stream.streamType)) EntryKind.SOUND else EntryKind.VIDEO
    )

    fun state(item: LocalItem, context: Context): EntryState {
        val (stream, progress) = when (item) {
            is PlaylistStreamEntry -> item.streamEntity to item.progressMillis
            is StreamStatisticsEntry -> item.streamEntity to item.progressMillis
            else -> return EntryState()
        }
        if (stream.duration <= 0 || progress <= 0 || !DependentPreferenceHelper.getPositionsInListsEnabled(context)) return EntryState()
        return EntryState(watched = (progress / 1000f / stream.duration).coerceIn(0f, 1f))
    }

    /** The same entry for the page where it can be moved. */
    fun forSorting(entry: FlowEntry) = SortItem(entry.key, entry.words.title, listOf(entry.words.caption, entry.words.status).filter { it.isNotEmpty() }.joinToString(", "), entry.pictures)
}
